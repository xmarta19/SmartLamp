# SmartLamp v2: ESP32 + Azure IoT Hub

## 1. Introdução

A SmartLamp é um candeeiro de secretária inteligente. Acende quando deteta presença, ajusta o brilho à luz ambiente e avisa quando a temperatura ou a qualidade do ar saem dos limites definidos. Nesta versão é controlada e monitorizada pela internet, a partir do portal do Azure e de uma app Android.

**Problema.** A versão anterior usava um Arduino Uno e Bluetooth. Só podia ser controlada a poucos metros, através de uma app de terminal com comandos de texto, não guardava histórico e os limites dos alertas só mudavam reprogramando o Arduino. Para esta versão, o professor pediu que o Arduino e o Bluetooth fossem retirados, que se usasse um ESP32 e que a lâmpada fosse controlada através do portal do Azure.

**Objetivos:**

- Substituir o Arduino Uno e o módulo HC-06 por um ESP32 com Wi-Fi
- Ligar a lâmpada ao Azure IoT Hub e enviar as leituras dos sensores para a cloud
- Controlar a lâmpada a partir do portal do Azure
- Alterar os limites sem reprogramar o ESP32
- Guardar o histórico das leituras e mostrá-lo numa app Android própria

## 2. Da v1 à v2

A secção 8 do relatório da v1 já previa a evolução para um ESP32 com Wi-Fi, uma app própria, histórico de utilização e configuração sem reprogramar. A v2 implementa esses quatro pontos e mantém os mesmos sensores, o LCD e o buzzer.

| Elemento | v1 | v2 |
| --- | --- | --- |
| Microcontrolador | Arduino Uno | ESP32 DevKit V1 |
| Comunicação | Bluetooth HC-06 | Wi-Fi, com MQTT sobre TLS para o Azure IoT Hub |
| Controlo | App Serial Bluetooth Terminal, com comandos de texto | Portal do Azure e app Android própria |
| Limites dos alertas | No código, só mudam reprogramando | Device Twin, alteráveis no portal ou na app |
| Histórico | Não havia | Azure Table Storage |
| Sensores e atuadores | PIR, LDR, DHT22, MQ, LCD 16x2, LED e buzzer | Os mesmos |

## 3. Componentes e ligações

O LCD, o PIR e o sensor MQ são alimentados a 5 V, pelo pino VIN do ESP32. O LDR e o DHT22 usam 3,3 V.

| Componente | Função | Pino no ESP32 | Notas |
| --- | --- | --- | --- |
| LDR | Mede a luz ambiente | GPIO 34 | Divisor de tensão com resistência de 10 kΩ |
| Sensor MQ | Mede a qualidade do ar | GPIO 35 | Divisor de tensão com 3 resistências de 10 kΩ, porque a saída do módulo vai até 5 V e o ESP32 só aceita 3,3 V |
| DHT22 | Temperatura e humidade | GPIO 4 | Alimentado a 3,3 V |
| PIR HC-SR501 | Deteta movimento | GPIO 27 | Alimentado a 5 V |
| Buzzer | Alarme sonoro | GPIO 26 | Ligação direta, sem resistência |
| LED | Luz do candeeiro | GPIO 25 (PWM) | Resistência de 220 Ω |
| LCD 16x2 | Ecrã de estado | RS 22, E 21, D4 a D7 nos pinos 19, 18, 17 e 16 | Alimentado a 5 V |

## 4. Funcionamento autónomo

Sem nenhum comando, a SmartLamp decide sozinha quando acender, com que brilho e quando alertar, tal como na v1. A diferença é que os limites passaram a ser definições do Device Twin (secção 5.3) e podem ser mudados à distância.

**Lâmpada (modo automático):**

1. Quando o PIR deteta movimento, a lâmpada liga.
2. O brilho é calculado a partir do LDR, que no ESP32 dá leituras de 0 a 4095. Uma leitura de 1200 ou menos dá brilho máximo (255) e uma de 3200 ou mais dá brilho 0. Entre os dois valores, o brilho varia de forma linear.
3. Se passarem 5 segundos sem movimento, a lâmpada desliga.

**Alertas:**

- Alerta de frio abaixo de 15 °C, que só desliga acima de 15,5 °C.
- Alerta de ar mau acima de 3000, que só desliga abaixo de 2960. No primeiro minuto o sensor MQ está a aquecer e não há alertas de ar.
- Com um alerta, o buzzer apita 200 ms a cada segundo. Com dois, apita 150 ms a cada 300 ms.
- Cada mudança de alerta é enviada logo para o Azure.

**Ecrã LCD:** ao arrancar mostra a ligação ao Wi-Fi e ao Azure. Depois alterna a cada 5 segundos entre a página da lâmpada e a do ambiente, e acrescenta uma página de alerta ("""Muito frio!""", """Ar poluido!""" ou """PERIGO!""") quando é preciso.

## 5. Comunicação com o Azure

O ESP32 liga-se ao Azure IoT Hub por Wi-Fi, com MQTT sobre TLS na porta 8883. A autenticação usa um token SAS do dispositivo, e as credenciais ficam num ficheiro `secrets.h` que não é publicado no GitHub. O portal do Azure e a API usam o IoT Hub para enviar comandos e alterar limites, e a app fala apenas com a API e com o SignalR.

![Arquitetura da SmartLamp v2](arquitetura.png)

*Figura 1. Arquitetura da SmartLamp v2: tudo passa pelo IoT Hub, o ESP32 envia leituras e a app controla a lâmpada através da API.*

Cada mensagem do ESP32 é lida pela função `guardarTelemetria`, que a guarda no Table Storage e a envia para a app pelo SignalR. A API lê o histórico dessa tabela para os eventos e os gráficos da app.

### 5.1 Mensagens do ESP32 para o Azure

| Tipo | Quando é enviada |
| --- | --- |
| `leitura` | De 30 em 30 segundos (valor por defeito, mínimo 10 s) |
| `alerta` | Logo que um alerta de frio ou de ar começa ou termina |
| `evento` | Logo que a lâmpada, o modo, o brilho ou a presença mudam, no máximo uma vez a cada 2 s |

### 5.2 Comandos do Azure para o ESP32

Os métodos diretos são invocados no portal do Azure ou pela app e recebem sempre uma resposta. Os comandos de texto da v1 (`A`, `1`, `0`, `+`, `-`, `M`, `L`, `T`, `R`) continuam a funcionar, enviados como mensagem cloud-to-device.

| Método | Payload | O que faz |
| --- | --- | --- |
| `ligar` / `desligar` | `{}` | Liga ou desliga a lâmpada |
| `auto` | `{}` | Ativa o modo automático |
| `brilho` | `{"valor": 0-255}` | Define o brilho |
| `mais` / `menos` | `{}` | Aumenta ou diminui o brilho |
| `som` | `{"ligado": true}` | Ativa ou desativa o buzzer |
| `ecra` | `{"pagina": "ambiente"}` | Fixa a página do LCD |
| `estado` | `{}` | Devolve o estado e as leituras atuais |

### 5.3 Definições remotas (Device Twin)

Os limites ficam nas propriedades """desired""" do Device Twin. Quando são alterados no portal ou na app, o ESP32 aplica-os sem ser reprogramado e confirma-os nas propriedades """reported""".

| Definição | Descrição | Valor inicial |
| --- | --- | --- |
| `tempFrio` | Temperatura abaixo da qual há alerta de frio (°C) | 15 |
| `arMau` | Valor do sensor de gás acima do qual há alerta | 3000 |
| `ldrEscuro` | Abaixo deste valor de luz, o brilho é máximo | 1200 |
| `ldrClaro` | Acima deste valor de luz, o brilho é 0 | 3200 |
| `semPresencaSeg` | Segundos sem presença até apagar | 5 |
| `intervaloEnvioSeg` | Segundos entre leituras periódicas | 30 |

### 5.4 Porquê o Azure

Escolhemos o Azure porque o enunciado pedia o controlo pelo portal do Azure e porque o IoT Hub já inclui telemetria, comandos com resposta e definições remotas, sem servidor próprio. Os outros serviços completam o que o IoT Hub não faz:

- **Azure Functions:** a API usada pela app, que guarda as chaves do hub para a app não as ter.
- **Azure Table Storage:** o histórico das leituras.
- **Azure SignalR Service:** envia cada leitura para a app no momento em que chega.

O IoT Hub usa o plano gratuito F1, que permite 8000 mensagens por dia. Por isso as leituras periódicas são de 30 em 30 segundos e os eventos imediatos estão limitados a um a cada 2 segundos.

## 6. App Android

A app foi feita em Kotlin com Jetpack Compose e tem quatro ecrãs, acessíveis pela barra inferior ou deslizando para os lados.

| Ecrã | Conteúdo |
| --- | --- |
| Início | Estado da lâmpada, presença, leituras dos sensores e eventos recentes com filtros |
| Painel | Ligar, desligar, modo automático, brilho, som dos alertas e página do LCD |
| Estatísticas | Tempo ligada, presenças e alertas, com gráficos de 24 horas, 7 dias ou 30 dias |
| Definições | Limites do Device Twin, com um botão """Aplicar""" para guardar |

A app pode ser instalada a partir do ficheiro `SmartLamp.apk`, na página Releases do repositório. O APK publicado inclui a chave da função. A chave será renovada no portal depois da avaliação.

## 7. Testes realizados

Cada função foi testada no portal do Azure, com pedidos à API e na app. As capturas de ecrã estão na pasta `docs/testes` do repositório.

| Teste | Como foi feito | Resultado |
| --- | --- | --- |
| Ligação ao Azure | Ligar o ESP32 a um hotspot | O LCD mostra a ligação ao Wi-Fi e ao Azure, e as mensagens chegam ao IoT Hub |
| Ligar e desligar | Métodos diretos `ligar` e `desligar` no portal | O LED acende e apaga, com resposta no portal |
| Brilho | Método direto `brilho` com valor 40 | O brilho muda para o valor pedido |
| Som e ecrã | Métodos diretos `som` e `ecra` | O buzzer silencia e o LCD fica na página do ambiente |
| Modo automático | Método direto `auto` | A lâmpada volta ao modo automático |
| Comando inexistente | Invocar um método que não existe | O dispositivo responde com o erro 404 |
| Comandos da v1 | Mensagem cloud-to-device `1` | A lâmpada liga |
| Definições remotas | `tempFrio` alterado para 30 no Device Twin | O ESP32 aplica o valor e entra em alerta de frio, no LCD e nas propriedades """reported""" |
| API | Pedidos a cada endpoint | 200 nos pedidos válidos, 400 com dados inválidos, 401 sem chave e 503 com a lâmpada fora da rede |
| Tempo real | Ligar a lâmpada e passar a mão pelo PIR com a app aberta | As mudanças aparecem na app sem a atualizar |

## 8. Dificuldades e soluções

| Problema | Causa | Solução |
| --- | --- | --- |
| O ESP32 não ligava ao Azure na universidade | A rede eduroam bloqueia a porta 8883, usada pelo MQTT sobre TLS | Ligação a um hotspot com dados móveis |
| O sensor MQ não podia ser ligado diretamente ao ESP32 | A saída do módulo vai até 5 V e o ESP32 só aceita 3,3 V | Divisor de tensão com 3 resistências de 10 kΩ |
| A API não conseguia ler o Device Twin nem enviar comandos | A connection string usava o endereço do dispositivo em vez do endereço de serviço do IoT Hub | Connection string com o endereço de serviço |
| A app mostrava a lâmpada desligada muito depois de acender | O ESP32 só enviava leituras de 30 em 30 segundos | Envio imediato de eventos, valor direto do PIR e SignalR |
| A lista de eventos ficava cheia de repetições | No modo automático, os impulsos curtos do PIR ligam e desligam a lâmpada várias vezes seguidas | A API só conta um evento novo se o estado anterior durou pelo menos 60 segundos |
| O filtro """Lâmpada""" aparecia vazio | Os eventos de presença enchiam o limite de 100 eventos | Limite de 50 eventos por tipo |

## 9. Conclusão

O Arduino e o Bluetooth foram substituídos por um ESP32, e a lâmpada é controlada e configurada a partir do portal do Azure. O projeto ganhou também histórico das leituras e uma app Android que mostra o estado em tempo real.

O maior desafio foi a latência entre a lâmpada e a app, resolvida com o envio imediato de eventos e com o SignalR.

Melhorias possíveis:

- Autenticação de utilizadores na app, em vez de uma chave de API incluída no APK.
- Notificações no telemóvel quando há um alerta de frio ou de ar.
- Configuração do Wi-Fi do ESP32 sem reprogramar.
- Suporte para várias lâmpadas na mesma app.

## Autores

- Marta Vieira (a046756)
- João Oliveira (a046461)
