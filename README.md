# SmartLamp

Protótipo de candeeiro de secretária inteligente feito com Arduino, desenvolvido na UMAIA.

Liga sozinho quando deteta alguém, ajusta o brilho à luz ambiente, avisa quando a sala está fria ou o ar está mau e pode ser controlado pelo telemóvel por Bluetooth.

**Relatório:** [Relatório - SmartLamp](docs/Relatorio_SmartLamp.md)

## Protótipo

| Presença detetada, lâmpada ligada | Sem presença, lâmpada desligada | Ecrã do ambiente |
|---|---|---|
| ![Lâmpada ligada](images/lampada-ligada.jpg) | ![Lâmpada desligada](images/lampada-desligada.jpg) | ![Ecrã do ambiente](images/ecra-ambiente.jpg) |

## Documentos

- [Relatório](docs/Relatorio_SmartLamp.md)
- [Apresentação (PowerPoint)](docs/Apresentacao_SmartLamp.pptx)
- [Proposta inicial (PDF)](docs/Proposta_SmartDesk_Lamp.pdf)

## Estrutura

```
SmartLamp/SmartLamp.ino   código do Arduino
docs/                     relatório, apresentação e proposta
images/                   fotos do protótipo
```

## Componentes e pinos

| Pino | Componente |
|------|------------|
| A0   | LDR (com resistência de 10 kΩ) |
| A1   | Sensor de gás MQ |
| A2   | DHT22 |
| 2    | PIR HC-SR501 |
| 3    | Buzzer |
| 4    | LCD - D7 |
| 5    | LCD - D6 |
| 6    | LCD - D5 |
| 7    | LCD - D4 |
| 8    | LCD - E |
| 9    | LED |
| 10   | Bluetooth HC-06 - TX |
| 11   | Bluetooth HC-06 - RX |
| 12   | LCD - RS |

## Bibliotecas

- SoftwareSerial (já vem com o Arduino IDE)
- LiquidCrystal (já vem com o Arduino IDE)
- DHT sensor library, da Adafruit (instalar pelo Library Manager)

## Como usar

1. Abrir o ficheiro `.ino` no Arduino IDE, escolher a placa Arduino Uno e carregar o programa.
2. Emparelhar o telemóvel com o módulo HC-06 e abrir a app Serial Bluetooth Terminal a 9600 baud.
3. Enviar `H` para ver a lista de comandos.

## Comandos

Cada comando pode ser enviado como letra ou como palavra, em maiúsculas ou minúsculas.

| Letra | Palavra | O que faz |
|-------|---------|-----------|
| `A`   | `AUTO`   | Modo automático |
| `1`   | `ON`     | Liga a lâmpada (manual) |
| `0`   | `OFF`    | Desliga a lâmpada (manual) |
| `+`   | `UP`     | Mais brilho |
| `-`   | `DOWN`   | Menos brilho |
| `M`   | `MUTE`   | Som on/off |
| `L`   | `LAMP`   | Ecrã fixo na lâmpada |
| `T`   | `TEMP`   | Ecrã fixo no ambiente |
| `R`   | `ROTATE` | Ecrã a alternar |
| `S`   | `STATUS` | Estado uma vez |
| `P`   | `REPEAT` | Estado a cada 2 s |
| `E`   | `ENV`    | Temperatura, humidade e ar |
| `H`   | `HELP`   | Lista de comandos |

Nota: o sensor MQ precisa de cerca de 1 minuto a aquecer antes de dar alertas.

## Autores

- Marta Vieira (a046756)
- João Oliveira (a046461)
