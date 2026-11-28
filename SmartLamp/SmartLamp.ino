#include <SoftwareSerial.h>
#include <LiquidCrystal.h>
#include <DHT.h>

#define LDR_PIN A0
#define MQ_PIN A1
#define DHT_PIN A2
#define PIR_PIN 2
#define BUZZER_PIN 3
#define LED_PIN 9

SoftwareSerial bt(10, 11);              // RX, TX
LiquidCrystal lcd(12, 8, 7, 6, 5, 4);   // RS, E, D4, D5, D6, D7
DHT dht(DHT_PIN, DHT22);

// Lampada
const int LUZ_MINIMA = 300;
const int LUZ_MAXIMA = 800;
const unsigned long TEMPO_SEM_PRESENCA = 5000;

// Ambiente
const float TEMP_FRIO = 15.0;                 // abaixo disto = muito frio
const int AR_MAU = 750;                       // acima disto = ar mau
const unsigned long AQUECIMENTO_MQ = 30000;   // MQ precisa de 30s a aquecer

// Ecra
const unsigned long TEMPO_PAGINA = 5000;      // troca de pagina a cada 5 s

// Envio repetido do estado
const unsigned long INTERVALO_ESTADO = 2000;  // a cada 2 s quando ligado

bool modoAuto = true;
bool lampadaLigada = false;
int brilhoManual = 255;
int brilho = 0;
unsigned long ultimaPresenca = 0;

float temperatura = NAN;
float humidade = NAN;
int ar = 0;
bool alertaFrio = false;
bool alertaAr = false;
bool somLigado = true;
bool aTocar = false;

int pagina = 0;            // 0 = lampada, 1 = ambiente, 2 = alerta
bool rodarPaginas = true;

bool estadoRepetido = false;
unsigned long ultimoEstadoRepetido = 0;

unsigned long ultimoDHT = 0;
unsigned long ultimoLCD = 0;
unsigned long ultimaTrocaPagina = 0;

String bufferCmd = "";
unsigned long ultimoCaracter = 0;

void mensagem(const char* texto) {
  bt.println(texto);
  Serial.println(texto);
}

void linhaAjuda(const __FlashStringHelper* texto) {
  bt.println(texto);
  Serial.println(texto);
}

void mostrarAjuda() {
  linhaAjuda(F("--- SmartLamp commands ---"));
  linhaAjuda(F("A / AUTO    Auto mode (PIR + LDR)"));
  linhaAjuda(F("1 / ON      Lamp ON (manual)"));
  linhaAjuda(F("0 / OFF     Lamp OFF (manual)"));
  linhaAjuda(F("+ / UP      Brightness up"));
  linhaAjuda(F("- / DOWN    Brightness down"));
  linhaAjuda(F("L / LAMP    Display: lamp"));
  linhaAjuda(F("T / TEMP    Display: ambient"));
  linhaAjuda(F("R / ROTATE  Display: rotate"));
  linhaAjuda(F("M / MUTE    Sound ON/OFF"));
  linhaAjuda(F("E / ENV     Temp, humidity, air"));
  linhaAjuda(F("S / STATUS  Status"));
  linhaAjuda(F("P / REPEAT  Status toggle ON/OFF"));
  linhaAjuda(F("H / HELP    This help"));
  linhaAjuda(F("Status = STATE,MODE,BRIGHT,LDR,PIR"));
}

void enviarEstado() {
  String msg = String(brilho > 0 ? "ON" : "OFF") + "," +
               (modoAuto ? "AUTO" : "MANUAL") + "," +
               brilho + "," + analogRead(LDR_PIN) + "," + digitalRead(PIR_PIN);
  bt.println(msg);
  Serial.println(msg);
}

void enviarAmbiente() {
  String msg = String("TEMP:") + (isnan(temperatura) ? String("erro") : String(temperatura, 1)) +
               ",HUM:" + (isnan(humidade) ? String("erro") : String(humidade, 0)) +
               ",AR:" + ar;
  bt.println(msg);
  Serial.println(msg);
}

void mostrarBrilho() {
  char buf[20];
  snprintf(buf, sizeof(buf), "Brightness: %d", brilhoManual);
  mensagem(buf);
}

void lerAmbiente() {
  if (millis() - ultimoDHT >= 2000) {          // o DHT22 so le a cada 2 s
    ultimoDHT = millis();
    float t = dht.readTemperature();
    float h = dht.readHumidity();
    if (!isnan(t)) temperatura = t;
    if (!isnan(h)) humidade = h;
  }
  ar = analogRead(MQ_PIN);

  // pequena margem para o alerta nao estar sempre a ligar e desligar
  bool frio = !isnan(temperatura) &&
              (alertaFrio ? temperatura < TEMP_FRIO + 0.5 : temperatura < TEMP_FRIO);
  bool arMau = millis() > AQUECIMENTO_MQ &&
               (alertaAr ? ar > AR_MAU - 5 : ar > AR_MAU);

  if (frio != alertaFrio) {
    alertaFrio = frio;
    mensagem(frio ? "ALERTA muito frio" : "OK temperatura normal");
  }
  if (arMau != alertaAr) {
    alertaAr = arMau;
    mensagem(arMau ? "ALERTA ar de ma qualidade" : "OK ar normal");
  }
}

void atualizarBuzzer() {
  int alertas = alertaFrio + alertaAr;
  bool ligar = false;
  if (alertas > 0 && somLigado) {
    unsigned long periodo = (alertas == 2) ? 300 : 1000;   // 2 alertas = mais rapido
    unsigned long duracao = (alertas == 2) ? 150 : 200;
    ligar = (millis() % periodo) < duracao;
  }
  if (ligar && !aTocar) { tone(BUZZER_PIN, 2000); aTocar = true; }
  else if (!ligar && aTocar) { noTone(BUZZER_PIN); aTocar = false; }
}

void escreverLinhas(const char* l1, const char* l2) {
  char b1[17], b2[17];
  snprintf(b1, 17, "%-16s", l1);
  snprintf(b2, 17, "%-16s", l2);
  lcd.setCursor(0, 0); lcd.print(b1);
  lcd.setCursor(0, 1); lcd.print(b2);
}

void atualizarLCD(int luz, bool presenca) {
  bool haAlerta = alertaFrio || alertaAr;
  int numPaginas = haAlerta ? 3 : 2;
  if (pagina >= numPaginas) pagina = 0;

  // com alerta, roda sempre (mesmo em pagina fixa) para o aviso aparecer
  if ((rodarPaginas || haAlerta) && millis() - ultimaTrocaPagina >= TEMPO_PAGINA) {
    ultimaTrocaPagina = millis();
    pagina = (pagina + 1) % numPaginas;
  }

  char l1[17], l2[17];

  if (pagina == 0) {
    snprintf(l1, 17, "%-3s %-6s B:%3d", brilho > 0 ? "ON" : "OFF",
             modoAuto ? "AUTO" : "MANUAL", brilho);
    snprintf(l2, 17, "Luz:%-4d PIR:%d", luz, presenca);
    escreverLinhas(l1, l2);
  } else if (pagina == 1) {
    char t[8];
    if (isnan(temperatura)) strcpy(t, "--.-");
    else dtostrf(temperatura, 4, 1, t);
    char h[5];
    if (isnan(humidade)) strcpy(h, "--");
    else itoa((int)humidade, h, 10);
    snprintf(l1, 17, "Temp:%sC H:%s%%", t, h);
    if (millis() < AQUECIMENTO_MQ) strcpy(l2, "Ar: a aquecer");
    else snprintf(l2, 17, "Ar:%d %s", ar, alertaAr ? "MAU" : "OK");
    escreverLinhas(l1, l2);
  } else {
    if (alertaFrio && alertaAr) escreverLinhas("PERIGO!", "Sai da divisao");
    else if (alertaFrio)        escreverLinhas("Muito frio!", "Liga o aquecedor");
    else                        escreverLinhas("Ar poluido!", "Areja a sala");
  }
}

char traduzirComando(String cmd) {
  cmd.trim();
  cmd.toUpperCase();
  if (cmd == "A" || cmd == "AUTO")   return 'A';
  if (cmd == "1" || cmd == "ON")     return '1';
  if (cmd == "0" || cmd == "OFF")    return '0';
  if (cmd == "+" || cmd == "UP")     return '+';
  if (cmd == "-" || cmd == "DOWN")   return '-';
  if (cmd == "L" || cmd == "LAMP")   return 'L';
  if (cmd == "T" || cmd == "TEMP")   return 'T';
  if (cmd == "R" || cmd == "ROTATE") return 'R';
  if (cmd == "M" || cmd == "MUTE")   return 'M';
  if (cmd == "E" || cmd == "ENV")    return 'E';
  if (cmd == "S" || cmd == "STATUS") return 'S';
  if (cmd == "P" || cmd == "REPEAT") return 'P';
  if (cmd == "H" || cmd == "HELP" || cmd == "?") return 'H';
  return 0;
}

void executarComando(char c) {
  switch (c) {
    // Lampada
    case 'A':
      modoAuto = true;
      ultimaPresenca = millis();
      mensagem("Mode AUTO");
      break;
    case '1':
      modoAuto = false;
      lampadaLigada = true;
      if (brilhoManual == 0) brilhoManual = 255;
      mensagem("ON Mode Manual");
      break;
    case '0':
      modoAuto = false;
      lampadaLigada = false;
      mensagem("OFF Mode Manual");
      break;
    case '+':
      modoAuto = false;
      lampadaLigada = true;
      brilhoManual = min(brilhoManual + 50, 255);
      mostrarBrilho();
      break;
    case '-':
      modoAuto = false;
      brilhoManual = max(brilhoManual - 50, 0);
      lampadaLigada = brilhoManual > 0;
      if (lampadaLigada) mostrarBrilho();
      else mensagem("Brightness: 0 (OFF)");
      break;
    // Ecra
    case 'L':
      pagina = 0; rodarPaginas = false; ultimaTrocaPagina = millis();
      mensagem("Display LED");
      break;
    case 'T':
      pagina = 1; rodarPaginas = false; ultimaTrocaPagina = millis();
      mensagem("Display Ambient");
      break;
    case 'R':
      rodarPaginas = true;
      mensagem("Display Auto");
      break;
    // Buzzer e dados
    case 'M':
      somLigado = !somLigado;
      mensagem(somLigado ? "Sound ON" : "Sound OFF");
      break;
    case 'E':
      enviarAmbiente();
      break;
    // Estado
    case 'S':
      enviarEstado();
      break;
    case 'P':
      estadoRepetido = !estadoRepetido;
      ultimoEstadoRepetido = millis();
      mensagem(estadoRepetido ? "Status toggle ON" : "Status toggle OFF");
      break;
    // Ajuda
    case 'H':
      mostrarAjuda();
      break;
    default:
      mensagem("Invalid command. Send H for help");
  }
}

void processarComando() {
  String cmd = bufferCmd;
  bufferCmd = "";
  cmd.trim();
  if (cmd.length() == 0) return;
  executarComando(traduzirComando(cmd));
}

void lerComandos() {
  while (bt.available()) {
    char c = bt.read();
    if (c == '\r' || c == '\n') processarComando();
    else if (bufferCmd.length() < 20) bufferCmd += c;
    ultimoCaracter = millis();
  }
  // se a app nao mandar "Enter", processa 150 ms depois da ultima letra
  if (bufferCmd.length() > 0 && millis() - ultimoCaracter > 150) processarComando();
}

void setup() {
  Serial.begin(9600);
  bt.begin(9600);
  dht.begin();
  pinMode(PIR_PIN, INPUT);
  pinMode(LED_PIN, OUTPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  analogWrite(LED_PIN, 0);

  lcd.begin(16, 2);
  escreverLinhas("SmartLamp", "Starting...");

  mensagem("SmartLamp Ready. Send H for help");
}

void loop() {
  lerComandos();

  int luz = analogRead(LDR_PIN);
  bool presenca = digitalRead(PIR_PIN);

  if (modoAuto) {
    if (presenca) {
      ultimaPresenca = millis();
      if (!lampadaLigada) {
        lampadaLigada = true;
        mensagem("Presence Detection - LED ON");
      }
    } else if (lampadaLigada && millis() - ultimaPresenca > TEMPO_SEM_PRESENCA) {
      lampadaLigada = false;
      mensagem("No Presence Detection - LED OFF");
    }
    brilho = lampadaLigada ? constrain(map(luz, LUZ_MINIMA, LUZ_MAXIMA, 255, 0), 0, 255) : 0;
  } else {
    brilho = lampadaLigada ? brilhoManual : 0;
  }
  analogWrite(LED_PIN, brilho);

  lerAmbiente();
  atualizarBuzzer();

  if (millis() - ultimoLCD >= 500) {
    ultimoLCD = millis();
    atualizarLCD(luz, presenca);
  }

  // estado repetido (comando P / REPEAT)
  if (estadoRepetido && millis() - ultimoEstadoRepetido >= INTERVALO_ESTADO) {
    ultimoEstadoRepetido = millis();
    enviarEstado();
  }

  delay(20);
}