# Relatório - SmartLamp

## 1. Introdução

A SmartLamp é um candeeiro de secretária inteligente que liga sozinho quando deteta alguém, ajusta o brilho à luz ambiente e avisa quando a sala está fria ou o ar está poluído. É controlada e monitorizada a partir de um telemóvel Android, por Bluetooth.

**Problema.** Estudar com luz inadequada causa fadiga visual, e é comum deixar o candeeiro ligado quando ninguém está à secretária, o que desperdiça energia. Além disso, quem passa muitas horas a estudar raramente repara que a divisão está fria ou mal arejada.

**Objetivos:**

- Ligar e desligar a luz automaticamente com base na presença do utilizador
- Ajustar o brilho do LED à luz natural disponível
- Monitorizar a temperatura, a humidade e a qualidade do ar e alertar com som e mensagem no ecrã
- Permitir o controlo e a consulta do estado a partir do telemóvel, com comunicação nos dois sentidos

**Grupo:** João Oliveira (a046461) e Marta Vieira (a046756).

## 2. Da proposta à versão implementada

A ideia central da proposta manteve-se: luz automática por presença e luz ambiente, com controlo por Bluetooth. Durante as aulas o professor entregou componentes extra, e o projeto foi alargado com um ecrã, dois sensores de ambiente e um alarme sonoro.

| Elemento | Proposta inicial | Versão implementada |
| --- | --- | --- |
| Presença | Sensor PIR | Sensor PIR HC-SR501 |
| Luz ambiente | LDR | LDR com divisor de tensão |
| Atuador principal | LED com brilho ajustável | LED controlado por PWM |
| Comunicação | Bluetooth ou Wi-Fi, com app e histórico | Bluetooth HC-06 com app de terminal, sem histórico |
| Ecrã | Não previsto | LCD 16x2 com páginas rotativas |
| Temperatura e humidade | Não previsto | Sensor AM2302 (DHT22) |
| Qualidade do ar | Não previsto | Sensor de gás MQ |
| Alarme | Não previsto | Buzzer com dois ritmos de alerta |

## 3. Componentes e ligações

Todos os componentes são alimentados pelos 5 V do Arduino Uno, através das linhas + e - da breadboard.

| Componente | Função | Pino no Arduino | Notas |
| --- | --- | --- | --- |
| LDR | Mede a luz ambiente | A0 | Divisor de tensão com resistência de 10 kΩ para o GND |
| Sensor MQ | Mede a qualidade do ar | A1 | Saída analógica A0 do módulo, D0 sem ligação |
| AM2302 (DHT22) | Temperatura e humidade | A2 | Fio vermelho 5 V, preto GND, amarelo dados, resistência de 10 kΩ entre dados e 5 V |
| PIR HC-SR501 | Deteta movimento | 2 | Jumper em H, potenciómetros no mínimo |
| Buzzer | Alarme sonoro | 3 | Perna + no pino, perna - no GND |
| LED | Luz do candeeiro | 9 (PWM) | Perna comprida no pino 9, curta no GND |
| HC-06 TXD | Bluetooth, módulo para Arduino | 10 | Ligação direta |
| HC-06 RXD | Bluetooth, Arduino para módulo | 11 | Divisor 1 kΩ + 2 kΩ para baixar de 5 V para cerca de 3,3 V |
| LCD 16x2 | Ecrã de estado | RS 12, E 8, D4 a D7 nos pinos 7, 6, 5, 4 | RW e VSS no GND, V0 com 1 kΩ para o GND (contraste), A e K para a luz de fundo |

Os pinos 0 e 1 ficam livres porque são usados pelo USB para carregar o programa. O Bluetooth usa a biblioteca SoftwareSerial nos pinos 10 e 11 pelo mesmo motivo.

**Protótipo montado.** As fotos seguintes mostram o protótipo final na breadboard, com o LCD em cada um dos estados principais.

![Protótipo com presença detetada: lâmpada ligada e LCD a mostrar ON AUTO](../images/lampada-ligada.jpg)

*Figura 1. Presença detetada: a lâmpada liga e o LCD mostra o estado, o modo, o brilho, a luz e o PIR.*

![Protótipo sem presença: lâmpada desligada](../images/lampada-desligada.jpg)

*Figura 2. Sem presença: a lâmpada desliga sozinha (OFF, brilho 0, PIR 0).*

![LCD na página do ambiente com temperatura, humidade e qualidade do ar](../images/ecra-ambiente.jpg)

*Figura 3. Página do ambiente no LCD: temperatura, humidade e leitura do sensor de ar.*

## 4. Funcionamento autónomo

Sem nenhum comando do telemóvel, a SmartLamp decide sozinha quando acender, com que brilho e quando alertar.

**Lâmpada (modo automático):**

1. Quando o PIR deteta movimento, a lâmpada liga.
2. O brilho é calculado a partir do LDR: leitura de 300 ou menos (pouca luz) dá brilho máximo (255), leitura de 800 ou mais (muita luz) dá brilho 0. Entre os dois valores o brilho varia de forma linear.
3. Se passarem 5 segundos sem movimento, a lâmpada desliga. Na demonstração usamos um valor curto para se ver o efeito. Numa utilização real seriam alguns minutos.

**Monitorização do ambiente:**

- A temperatura e a humidade são lidas a cada 2 segundos, o intervalo mínimo do sensor.
- A qualidade do ar é lida continuamente. Durante o primeiro minuto o sensor MQ está a aquecer, por isso o ecrã mostra "Ar: a aquecer" e não há alertas.
- Alerta de frio abaixo de 15 °C. Alerta de ar mau acima de 750 (leitura analógica de 0 a 1023, calibrada a partir do valor normal da sala, cerca de 730). Cada alerta só desliga com uma pequena margem (15,5 °C e 745) para não ficar a ligar e desligar.

**Alertas:**

- Um alerta ativo: o buzzer apita 200 ms a cada segundo.
- Dois alertas ao mesmo tempo: o buzzer apita mais depressa, 150 ms a cada 300 ms.
- Cada mudança de alerta é enviada para a app (por exemplo "ALERTA muito frio" ou "OK ar normal").

**Ecrã LCD:** alterna sozinho a cada 5 segundos entre duas páginas, e uma terceira quando há alerta.

| Página | Linha 1 | Linha 2 |
| --- | --- | --- |
| Lâmpada | Estado, modo e brilho (ex.: ON AUTO B:180) | Luz e PIR (ex.: Luz:450 PIR:1) |
| Ambiente | Temperatura e humidade (ex.: Temp:21.5C H:48%) | Ar e avaliação (ex.: Ar:730 OK) |
| Alerta | Frio: "Muito frio!". Ar: "Ar poluido!". Ambos: "PERIGO!" | "Liga o aquecedor", "Areja a sala" ou "Sai da divisao" |

## 5. Comunicação Bluetooth nos dois sentidos

O telemóvel Android liga-se ao módulo HC-06 através da app Serial Bluetooth Terminal, a 9600 baud. O telemóvel envia comandos e o Arduino responde a cada um, e envia também alertas e eventos por iniciativa própria.

**Comandos (telemóvel para Arduino).** Cada comando pode ser enviado como letra ou como palavra, em maiúsculas ou minúsculas. O Arduino lê a mensagem inteira até ao fim de linha, ou 150 ms depois da última letra se a app não enviar fim de linha.

| Comando | Palavra | O que faz | Resposta |
| --- | --- | --- | --- |
| A | AUTO | Modo automático (PIR + LDR) | Mode AUTO |
| 1 | ON | Liga a lâmpada em modo manual | ON Mode Manual |
| 0 | OFF | Desliga a lâmpada em modo manual | OFF Mode Manual |
| + | UP | Mais brilho (+50) | Brightness: 205 |
| - | DOWN | Menos brilho (-50), desliga ao chegar a 0 | Brightness: 155 |
| L | LAMP | Ecrã fixo na página da lâmpada | Display LED |
| T | TEMP | Ecrã fixo na página do ambiente | Display Ambient |
| R | ROTATE | Ecrã volta a alternar sozinho | Display Auto |
| M | MUTE | Liga ou silencia o buzzer | Sound ON / Sound OFF |
| E | ENV | Pede temperatura, humidade e ar | TEMP:21.5,HUM:48,AR:730 |
| S | STATUS | Pede o estado da lâmpada uma vez | OFF,MANUAL,0,159,0 |
| P | REPEAT | Liga ou desliga o envio do estado a cada 2 s | Status toggle ON / OFF |
| H | HELP | Mostra a lista de comandos | Lista de comandos |

Um comando desconhecido devolve "Invalid command. Send H for help".

**Formato do estado.** Uma linha com 5 campos separados por vírgulas: estado (ON ou OFF), modo (AUTO ou MANUAL), brilho (0 a 255), luz do LDR (0 a 1023) e PIR (1 com movimento, 0 sem). Exemplo: `ON,AUTO,180,450,1`.

**Mensagens por iniciativa do Arduino (Arduino para telemóvel):** "Presence Detection - LED ON", "No Presence Detection - LED OFF" e as mudanças de alerta descritas na secção 4.

## 6. Testes realizados

Cada função foi testada isoladamente com o Serial Monitor do Arduino IDE e com a app Serial Bluetooth Terminal. Para forçar os alertas sem frio ou poluição reais, os limites foram alterados temporariamente (por exemplo TEMP\_FRIO = 35 °C e AR\_MAU = 450).

| Teste | Como foi feito | Resultado esperado | Resultado |
| --- | --- | --- | --- |
| Ligação Bluetooth | Emparelhar e ligar na app | LED do módulo pisca devagar e chegam mensagens | Confirmado |
| Presença | Passar a mão à frente do PIR e depois ficar parado | Liga com movimento, desliga 5 s depois | Confirmado, após ajustar o jumper do PIR |
| Brilho automático | Tapar o LDR com a mão | O LED fica mais forte | Confirmado |
| Comandos manuais | Enviar 1, 0, + e - | Liga, desliga e muda o brilho, com resposta na app | Confirmado |
| Estado a pedido | Enviar S e P | Uma linha com o estado, ou uma a cada 2 s | Confirmado |
| Comando inválido | Enviar uma palavra desconhecida | "Invalid command. Send H for help"&#32; | Confirmado |
| Qualidade do ar | Soprar e aproximar álcool gel do sensor | O valor sobe acima do normal | Valor normal cerca de 730, sobe para cerca de 750 ao soprar |
| Alerta de frio | Limite temporário acima da temperatura da sala | Buzzer lento e ecrã "Muito frio!" | Confirmado |
| Alerta duplo | Os dois limites temporários | Buzzer rápido e ecrã "PERIGO!" | Confirmado |
| Ecrã | Enviar L, T e R | Fixa ou alterna as páginas | Confirmado |

Todos os testes foram confirmados com o protótipo final.

## 7. Dificuldades e soluções

A maior parte dos problemas foi de montagem e não de código.

| Problema | Causa | Solução |
| --- | --- | --- |
| O módulo Bluetooth não acendia | As linhas + e - da breadboard estão cortadas a meio e o módulo estava na metade sem energia | Dois fios a fazer a ponte entre as duas metades |
| O LED não apagava com o comando 0 | A perna do LED partilhava a coluna com uma ligação aos 5 V | LED mudado para uma zona livre, ligado só ao pino 9 e ao GND |
| O PIR estava sempre a 1 | Potenciómetro do tempo no máximo (até cerca de 5 min de sinal ativo) | Potenciómetros rodados para o mínimo (cerca de 3 s) |
| A lâmpada apagava mesmo com movimento | Jumper do PIR em L (disparo único), que desliga a saída ao fim de 3 s mesmo com movimento | Jumper em H (disparo repetido) |
| Erro ao carregar o programa | Fio ligado aos pinos 0 ou 1, usados pelo USB | Pinos 0 e 1 deixados livres |
| Temperatura e humidade davam erro | Fio preto (GND) do sensor desligado e tipo de sensor errado no código | Fio ligado ao GND e tipo mudado de DHT21 para DHT22 |
| Alerta de ar sempre ativo | Limite inicial de 400, abaixo do valor normal do sensor (cerca de 730) | Limite calibrado para 750 |
| Escrever "status" na app dava várias respostas de erro | O código lia cada letra como um comando | Leitura da mensagem completa e comandos sem distinção de maiúsculas |
| O ecrã ficava parado em "Starting..." | O bloco que atualiza o LCD foi apagado por engano no loop() | Bloco reposto |

## 8. Evolução numa versão completa

Numa versão completa, a SmartLamp passaria de protótipo de breadboard a um produto ligado à rede, com app própria e histórico.

- **Wi-Fi em vez de Bluetooth:** trocar o Arduino Uno + HC-06 por um ESP32, que tem Wi-Fi e Bluetooth integrados. A lâmpada podia ser controlada fora de casa e integrada em sistemas como o Home Assistant.
- **App própria:** botões em vez de comandos de texto, gráficos de temperatura e ar, e notificações no telemóvel quando há alertas.
- **Histórico de utilização:** guardar as horas de uso, o consumo estimado e os valores do ambiente numa base de dados, como previa a proposta.
- **Luz a sério:** substituir o LED de 5 mm por uma fita LED ou um LED de potência controlado por um MOSFET, e permitir escolher a cor da luz (mais quente à noite).
- **Sensores melhores:** um sensor de presença por radar (mmWave), que deteta uma pessoa parada a estudar, ao contrário do PIR, e um sensor de CO₂ calibrado em vez do MQ, que só dá uma leitura relativa.
- **Configuração sem reprogramar:** mudar os limites de frio, de ar e o tempo sem presença a partir da app, com os valores guardados na memória EEPROM.
- **Caixa e alimentação:** circuito numa placa soldada dentro de uma caixa impressa em 3D, alimentado por uma fonte de 5 V em vez do USB do computador.

## 9. Escalabilidade e novas funcionalidades

A SmartLamp pode crescer de um candeeiro para um sistema de várias lâmpadas, sem mudar a lógica: o formato do estado (`ON,AUTO,180,450,1`) e os comandos de texto que já usamos por Bluetooth passam a ir por Wi-Fi e MQTT.

**Escalar em três fases:**

| Fase | Âmbito | O que acrescenta |
| --- | --- | --- |
| 1. Casa | Produto individual | ESP32 com Wi-Fi, app própria, caixa 3D, configuração sem reprogramar |
| 2. Casa inteligente | Várias lâmpadas, um sistema | Comunicação por MQTT e Matter, assistentes de voz, todas as lâmpadas na mesma app |
| 3. Campus e escritórios | Bibliotecas e salas de estudo | Dezenas de lâmpadas por sala, painel central de energia e ocupação, alertas de ar por sala para a manutenção |

**Novas funcionalidades para quem estuda:**

- **Modo estudo:** a luz avisa as pausas, por exemplo 25 minutos de foco e 5 de descanso.
- **Luz circadiana:** branca e fria de dia, quente à noite para não prejudicar o sono.
- **Assistentes de voz:** integração com Google Home, Alexa e Matter.
- **Relatório semanal:** horas de estudo, energia poupada e qualidade do ar da semana.
- **Calendário:** acende antes de uma sessão de estudo marcada e lembra os prazos.
- **Aprende hábitos:** conhece os horários de uso e o brilho preferido de cada pessoa.

## 10. Conclusão

A SmartLamp cumpre os objetivos propostos: acende e apaga sozinha conforme a presença, ajusta o brilho à luz ambiente e comunica com o telemóvel nos dois sentidos. Com os componentes extra, passou também a vigiar a temperatura e o ar e a alertar com som e mensagem no ecrã.

O projeto mostrou que a parte mais demorada de um objeto inteligente é a montagem e a calibração dos sensores, mais do que a programação. Ainda assim, a SmartLamp resultou num protótipo funcional, com uma base sólida e potencial para evoluir para um produto completo.
