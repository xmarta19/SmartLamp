# SmartLamp

Candeeiro de secretária inteligente ligado à cloud. Acende quando deteta presença, ajusta o brilho à luz ambiente e avisa quando a temperatura ou a qualidade do ar saem dos limites. É controlado e configurado através do Azure IoT Hub e de uma app Android.

**Relatório:** [Relatório - SmartLamp v2](docs/Relatorio_SmartLamp.md)  
**Apresentação:** [Apresentação - SmartLamp v2](docs/Apresentacao_SmartLamp.pptx)

https://github.com/user-attachments/assets/ca273acc-f443-4843-9d79-8cd0476a14db

## Fotos do Protótipo

| Lâmpada ligada | Ecrã do ambiente | Alerta de frio |
|---|---|---|
| ![Lâmpada ligada](docs/testes/06-led-aceso-lcd-manual.jpg) | ![Ecrã do ambiente](docs/testes/04-lcd-ambiente.jpg) | ![Alerta de frio](docs/testes/10-alerta-frio-lcd.jpg) |

## Funcionalidades

- Modo automático com sensor de presença (PIR) e sensor de luz (LDR)
- Monitorização de temperatura, humidade e qualidade do ar
- Alertas no LCD e no buzzer
- Envio de leituras para o Azure IoT Hub, de forma periódica e sempre que algo muda
- Controlo remoto através de métodos diretos e mensagens cloud-to-device
- Configuração remota dos limites, sem reprogramar
- App Android com o estado em tempo real, controlo, estatísticas e definições

## Tecnologias

| Componente | Tecnologia |
|---|---|
| Microcontrolador | ESP32 DevKit V1 (ESP-WROOM-32) |
| Cloud | Azure IoT Hub (plano F1) |
| Comunicação | MQTT sobre TLS 1.2 |
| Firmware | C++ (Arduino core para ESP32) |
| API | Azure Functions (Node.js) |
| Histórico | Azure Table Storage |
| Tempo real | Azure SignalR Service |
| App | Android (Kotlin, Jetpack Compose) |

## Componentes e pinos

| Pino | Componente |
|---|---|
| GPIO 34 | LDR (com resistência de 10 kΩ) |
| GPIO 35 | Sensor de gás MQ (com divisor de tensão de 3 resistências de 10 kΩ) |
| GPIO 4 | DHT22 |
| GPIO 27 | PIR HC-SR501 |
| GPIO 26 | Buzzer |
| GPIO 25 | LED (com resistência de 220 Ω) |
| GPIO 22 | LCD - RS |
| GPIO 21 | LCD - E |
| GPIO 19 | LCD - D4 |
| GPIO 18 | LCD - D5 |
| GPIO 17 (TX2) | LCD - D6 |
| GPIO 16 (RX2) | LCD - D7 |

O LCD, o PIR e o sensor MQ são alimentados a 5 V (pino VIN). O LDR e o DHT22 usam 3,3 V.

## Bibliotecas

- PubSubClient, de Nick O'Leary
- ArduinoJson (v7), de Benoit Blanchon
- DHT sensor library, da Adafruit
- LiquidCrystal (já vem com o Arduino IDE)

## Instalação

| Passo | O que fazer |
|---|---|
| **1. Placa** | No Boards Manager, instalar `esp32` (Espressif Systems) e escolher `DOIT ESP32 DEVKIT V1` |
| **2. Bibliotecas** | Instalar as da secção Bibliotecas pelo Library Manager |
| **3. Credenciais** | Copiar `secrets.example.h` para `secrets.h` e preencher o Wi-Fi (2.4 GHz) e o token |
| **4. Carregar** | Abrir `SmartLamp_Cloud.ino`, carregar para o ESP32 e abrir o Serial Monitor a 115200 |

## Controlo pela cloud

| Método direto | Payload | Descrição |
|---|---|---|
| `ligar` / `desligar` | `{}` | Liga ou desliga a lâmpada |
| `auto` | `{}` | Ativa o modo automático |
| `brilho` | `{"valor": 0-255}` | Define o brilho |
| `mais` / `menos` | `{}` | Aumenta ou diminui o brilho |
| `som` | `{"ligado": true}` | Ativa ou desativa o buzzer |
| `ecra` | `{"pagina": "ambiente"}` | Fixa a página do LCD |
| `estado` | `{}` | Devolve o estado e as leituras atuais |

### Definições remotas

Os limites da lâmpada podem ser alterados no portal da Azure, sem reprogramar o ESP32 (Device Twin).

| Definição | Descrição | Valor inicial |
|---|---|---|
| `tempFrio` | Temperatura abaixo da qual há alerta de frio (°C) | 15 |
| `arMau` | Valor do sensor de gás acima do qual há alerta | 3000 |
| `ldrEscuro` | Abaixo deste valor de luz, o brilho é máximo | 1200 |
| `ldrClaro` | Acima deste valor de luz, a lâmpada apaga | 3200 |
| `semPresencaSeg` | Segundos sem presença até apagar | 5 |
| `intervaloEnvioSeg` | Segundos entre envios de leituras | 30 |

### Comandos de texto

Os comandos da versão com Bluetooth continuam disponíveis, enviados como mensagem cloud-to-device no portal ou pelo Serial Monitor.

| Letra | Palavra | O que faz |
|---|---|---|
| `A` | `AUTO` | Modo automático |
| `1` | `ON` | Liga a lâmpada (manual) |
| `0` | `OFF` | Desliga a lâmpada (manual) |
| `+` | `UP` | Mais brilho |
| `-` | `DOWN` | Menos brilho |
| `M` | `MUTE` | Som on/off |
| `L` | `LAMP` | Ecrã fixo na lâmpada |
| `T` | `TEMP` | Ecrã fixo no ambiente |
| `R` | `ROTATE` | Ecrã a alternar |

Nota: o sensor MQ precisa de cerca de 1 minuto a aquecer antes de dar alertas.

## API (Azure Functions)

A app não fala diretamente com o IoT Hub. Passa por esta API, que guarda as chaves do hub.

| Endpoint | O que faz |
|---|---|
| `GET /api/estado` | Estado da lâmpada e definições (Device Twin) |
| `POST /api/comando` | Invoca um método direto, por exemplo `{"metodo": "brilho", "payload": {"valor": 128}}` |
| `POST /api/config` | Altera as definições remotas |
| `GET /api/painel?horas=24` | Última leitura, eventos, resumo e dados para os gráficos |
| `GET /api/historico?horas=24` | Leituras guardadas |
| `POST /api/negotiate` | Ligação ao SignalR, para a app receber as leituras em tempo real |

Uma função à parte recebe a telemetria do IoT Hub, guarda cada leitura na tabela `leituras` e envia-a para a app pelo SignalR.

## App Android

<table>
  <tr>
    <th>Início</th>
    <th>Painel</th>
    <th>Estatísticas</th>
    <th>Definições</th>
  </tr>
  <tr>
    <td><img src="docs/app/01-inicio.png" width="200" alt="Ecrã Início"></td>
    <td><img src="docs/app/02-painel.png" width="200" alt="Ecrã Painel"></td>
    <td><img src="docs/app/03-estatisticas.png" width="200" alt="Ecrã Estatísticas"></td>
    <td><img src="docs/app/04-definicoes.png" width="200" alt="Ecrã Definições"></td>
  </tr>
</table>

### Instalar

| Onde | Como |
|---|---|
| Telemóvel Android | Descarregar o `SmartLamp.apk` da página [Releases](https://github.com/xmarta19/SmartLamp/releases/latest), abrir o ficheiro e permitir a instalação de apps de fontes desconhecidas quando o Android pedir |
| PC | Abrir a pasta `android` no Android Studio, copiar `local.properties.example` para `local.properties`, preencher o endereço e a chave da API e carregar em Run (emulador) |

## Testes

<table>
<tr><th>LCD com os dados do ambiente</th><th>Método direto <code>ligar</code> no portal</th></tr>
<tr><td><img src="docs/testes/04-lcd-ambiente.jpg" width="400"></td><td><img src="docs/testes/01-metodo-direto-ligar.jpg" width="400"></td></tr>
<tr><th>Device Twin: alterar <code>tempFrio</code></th><th>Telemetria a chegar ao IoT Hub</th></tr>
<tr><td><img src="docs/testes/08-device-twin-desired-tempfrio-30.jpg" width="400"></td><td><img src="docs/testes/19-telemetria-a-chegar.jpg" width="400"></td></tr>
</table>

Os restantes prints estão em [`docs/testes/`](docs/testes/).

## Estrutura

| Pasta | Conteúdo |
|---|---|
| [`firmware/SmartLamp_Cloud/`](firmware/SmartLamp_Cloud/) | Firmware do ESP32 |
| [`api/`](api/) | API (Azure Functions) |
| [`android/`](android/) | App Android |
| [`docs/`](docs/) | Relatório, apresentação, diagrama da arquitetura e prints da app |
| [`docs/testes/`](docs/testes/) | Prints dos testes |

## Autores

- Marta Vieira (a046756)
- João Oliveira (a046461)
