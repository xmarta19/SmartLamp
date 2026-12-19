// =====================================================================
// SmartLamp Cloud - Projeto 2
// ESP32 DevKit V1 + Azure IoT Hub (sem Arduino Uno e sem Bluetooth)
//
// O que faz:
//   - Modo automatico: liga com presenca (PIR) e ajusta o brilho a luz (LDR)
//   - Alertas de frio (DHT22) e de ar mau (MQ), com buzzer e LCD
//   - Envia as leituras para a Azure a cada 30 s (JSON)
//   - Recebe comandos do portal da Azure:
//       * Metodos diretos: ligar, desligar, auto, brilho, mais, menos,
//                          som, ecra, estado
//       * Mensagem para dispositivo: A, 1, 0, +, -, M, L, T, R, S, E
//         (os mesmos comandos do trabalho 1, que antes iam por Bluetooth)
//   - Device Twin:
//       * propriedades pretendidas (desired): limites e tempos, mudados no
//         portal sem reprogramar
//       * propriedades reportadas (reported): estado atual da lampada
//
// Placa: DOIT ESP32 DEVKIT V1
// Bibliotecas a instalar no Library Manager:
//   - PubSubClient (Nick O'Leary)
//   - ArduinoJson (Benoit Blanchon), versao 7
//   - DHT sensor library (Adafruit)
// =====================================================================

#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>
#include <LiquidCrystal.h>
#include <DHT.h>
#include <time.h>
#include "secrets.h"
#include "azure_ca.h"

// ---------------------------------------------------------------------
// Pinos
// ---------------------------------------------------------------------
const int PIN_LDR    = 34;  // ADC1, so entrada
const int PIN_MQ     = 35;  // ADC1, so entrada (com divisor 10k + 20k)
const int PIN_DHT    = 4;
const int PIN_PIR    = 27;
const int PIN_BUZZER = 26;
const int PIN_LED    = 25;
// LCD: RS, E, D4, D5, D6, D7
LiquidCrystal lcd(22, 21, 19, 18, 17, 16);
DHT dht(PIN_DHT, DHT22);

// ---------------------------------------------------------------------
// Configuracao (pode ser mudada no portal pelo Device Twin)
// Os valores do LDR e do MQ estao na escala do ESP32 (0 a 4095)
// e devem ser calibrados com o hardware montado.
// ---------------------------------------------------------------------
struct Config {
  float tempFrio = 15.0;        // alerta de frio abaixo disto (graus C)
  int arMau = 3000;             // alerta de ar mau acima disto
  int ldrEscuro = 1200;         // abaixo disto: brilho maximo
  int ldrClaro = 3200;          // acima disto: brilho 0
  unsigned long semPresencaMs = 5000;    // apaga apos este tempo sem movimento
  unsigned long intervaloEnvioMs = 30000; // envio de dados para a Azure
} cfg;

const float HISTERESE_FRIO = 0.5;
const int HISTERESE_AR = 40;
const unsigned long AQUECIMENTO_MQ_MS = 60000;
const unsigned long TEMPO_PAGINA_MS = 5000;

// ---------------------------------------------------------------------
// Estado
// ---------------------------------------------------------------------
bool lampadaLigada = false;
bool modoAuto = true;
int brilho = 0;
bool somLigado = true;
int modoEcra = 0;  // 0 = alterna, 1 = lampada, 2 = ambiente

int luz = 0, ar = 0, pir = 0;
float temperatura = NAN, humidade = NAN;
bool alertaFrio = false, alertaAr = false;
unsigned long ultimaPresenca = 0;

bool estadoMudou = true;       // envia as propriedades reportadas
bool presencaMudou = false;    // alguem chegou ou saiu
bool alertasMudaram = false;   // envia logo uma mensagem de alerta

// ---------------------------------------------------------------------
// Azure IoT Hub (MQTT)
// ---------------------------------------------------------------------
String topicoTelemetria = String("devices/") + DEVICE_ID +
                          "/messages/events/$.ct=application%2Fjson&$.ce=utf-8";
String topicoC2D        = String("devices/") + DEVICE_ID + "/messages/devicebound/";
String utilizador       = String(IOT_HUB_HOST) + "/" + DEVICE_ID + "/?api-version=2021-04-12";

WiFiClientSecure clienteTLS;
PubSubClient mqtt(clienteTLS);
unsigned long pedidoTwin = 0;

// ---------------------------------------------------------------------
// Utilitarios
// ---------------------------------------------------------------------
const char* textoModo() { return modoAuto ? "AUTO" : "MANUAL"; }
const char* textoEcra() { return modoEcra == 1 ? "lampada" : (modoEcra == 2 ? "ambiente" : "alterna"); }

void lcdLinha(int linha, String texto) {
  while (texto.length() < 16) texto += ' ';
  lcd.setCursor(0, linha);
  lcd.print(texto.substring(0, 16));
}

// ---------------------------------------------------------------------
// Comandos 
// ---------------------------------------------------------------------
String executarComando(String c) {
  c.trim();
  c.toUpperCase();

  if (c == "A" || c == "AUTO") {
    modoAuto = true;
  } else if (c == "1" || c == "ON") {
    modoAuto = false;
    lampadaLigada = true;
    if (brilho == 0) brilho = 255;
  } else if (c == "0" || c == "OFF") {
    modoAuto = false;
    lampadaLigada = false;
  } else if (c == "+" || c == "UP") {
    modoAuto = false;
    brilho = min(255, brilho + 50);
    lampadaLigada = true;
  } else if (c == "-" || c == "DOWN") {
    modoAuto = false;
    brilho = max(0, brilho - 50);
    lampadaLigada = brilho > 0;
  } else if (c == "M" || c == "MUTE") {
    somLigado = !somLigado;
  } else if (c == "L" || c == "LAMP") {
    modoEcra = 1;
  } else if (c == "T" || c == "TEMP") {
    modoEcra = 2;
  } else if (c == "R" || c == "ROTATE") {
    modoEcra = 0;
  } else if (c == "S" || c == "STATUS" || c == "E" || c == "ENV") {
    // so devolve o estado
  } else {
    return "Comando invalido";
  }
  estadoMudou = true;
  return "OK";
}

void estadoJson(JsonDocument& doc) {
  doc["estado"] = lampadaLigada ? "ON" : "OFF";
  doc["modo"] = textoModo();
  doc["brilho"] = brilho;
  doc["som"] = somLigado;
  doc["ecra"] = textoEcra();
  doc["alertaFrio"] = alertaFrio;
  doc["alertaAr"] = alertaAr;
}

// ---------------------------------------------------------------------
// Metodos diretos (portal: Dispositivos > smartlamp > Metodo direto)
// ---------------------------------------------------------------------
void responderMetodo(const String& rid, int codigo, JsonDocument& resposta) {
  String corpo;
  serializeJson(resposta, corpo);
  String topico = "$iothub/methods/res/" + String(codigo) + "/?$rid=" + rid;
  mqtt.publish(topico.c_str(), corpo.c_str());
}

void tratarMetodo(const String& nome, const String& rid, const char* dados, unsigned int tamanho) {
  JsonDocument entrada;
  deserializeJson(entrada, dados, tamanho);  // pode vir vazio, nao faz mal
  int codigo = 200;
  Serial.printf("Metodo direto: %s\n", nome.c_str());

  if (nome == "ligar") executarComando("ON");
  else if (nome == "desligar") executarComando("OFF");
  else if (nome == "auto") executarComando("AUTO");
  else if (nome == "mais") executarComando("UP");
  else if (nome == "menos") executarComando("DOWN");
  else if (nome == "brilho") {
    int valor = entrada.is<int>() ? entrada.as<int>() : (entrada["valor"] | -1);
    if (valor < 0 || valor > 255) codigo = 400;
    else {
      modoAuto = false;
      brilho = valor;
      lampadaLigada = valor > 0;
      estadoMudou = true;
    }
  } else if (nome == "som") {
    if (entrada["ligado"].is<bool>()) somLigado = entrada["ligado"].as<bool>();
    else somLigado = !somLigado;
    estadoMudou = true;
  } else if (nome == "ecra") {
    String p = entrada["pagina"] | "";
    if (p == "lampada") modoEcra = 1;
    else if (p == "ambiente") modoEcra = 2;
    else if (p == "alterna" || p == "auto") modoEcra = 0;
    else codigo = 400;
    estadoMudou = true;
  } else if (nome != "estado") {
    codigo = 404;
  }

  JsonDocument resposta;
  if (codigo == 200) {
    estadoJson(resposta);
    resposta["temperatura"] = temperatura;
    resposta["humidade"] = humidade;
    resposta["ar"] = ar;
    resposta["luz"] = luz;
    resposta["presenca"] = pir;
  } else if (codigo == 400) {
    resposta["erro"] = "parametros invalidos";
  } else {
    resposta["erro"] = "metodo desconhecido";
    resposta["metodos"] = "ligar, desligar, auto, brilho, mais, menos, som, ecra, estado";
  }
  responderMetodo(rid, codigo, resposta);
}

// ---------------------------------------------------------------------
// Device Twin
// ---------------------------------------------------------------------
void aplicarConfig(JsonVariantConst d) {
  bool mudou = false;
  if (!d["tempFrio"].isNull())          { cfg.tempFrio = d["tempFrio"].as<float>(); mudou = true; }
  if (!d["arMau"].isNull())             { cfg.arMau = d["arMau"].as<int>(); mudou = true; }
  if (!d["ldrEscuro"].isNull())         { cfg.ldrEscuro = d["ldrEscuro"].as<int>(); mudou = true; }
  if (!d["ldrClaro"].isNull())          { cfg.ldrClaro = d["ldrClaro"].as<int>(); mudou = true; }
  if (!d["semPresencaSeg"].isNull())    { cfg.semPresencaMs = d["semPresencaSeg"].as<unsigned long>() * 1000UL; mudou = true; }
  if (!d["intervaloEnvioSeg"].isNull()) {
    unsigned long s = d["intervaloEnvioSeg"].as<unsigned long>();
    cfg.intervaloEnvioMs = max(10UL, s) * 1000UL;  // minimo 10 s, para nao gastar a quota
    mudou = true;
  }
  if (mudou) {
    Serial.println("Configuracao atualizada pelo Device Twin");
    estadoMudou = true;
  }
}

void enviarReportadas() {
  JsonDocument doc;
  estadoJson(doc);
  JsonObject c = doc["config"].to<JsonObject>();
  c["tempFrio"] = cfg.tempFrio;
  c["arMau"] = cfg.arMau;
  c["ldrEscuro"] = cfg.ldrEscuro;
  c["ldrClaro"] = cfg.ldrClaro;
  c["semPresencaSeg"] = cfg.semPresencaMs / 1000;
  c["intervaloEnvioSeg"] = cfg.intervaloEnvioMs / 1000;
  doc["firmware"] = "2.0-esp32";

  String corpo;
  serializeJson(doc, corpo);
  String topico = "$iothub/twin/PATCH/properties/reported/?$rid=r" + String(millis());
  mqtt.publish(topico.c_str(), corpo.c_str());
}

// ---------------------------------------------------------------------
// Mensagens recebidas da Azure
// ---------------------------------------------------------------------
String extrairRid(const String& topico) {
  int i = topico.indexOf("$rid=");
  if (i < 0) return "";
  int f = topico.indexOf('&', i);
  return topico.substring(i + 5, f < 0 ? topico.length() : f);
}

void aoReceber(char* topicoC, byte* dados, unsigned int tamanho) {
  String topico(topicoC);

  if (topico.startsWith("$iothub/methods/POST/")) {
    int ini = String("$iothub/methods/POST/").length();
    String nome = topico.substring(ini, topico.indexOf('/', ini));
    tratarMetodo(nome, extrairRid(topico), (const char*)dados, tamanho);

  } else if (topico.startsWith("$iothub/twin/PATCH/properties/desired/")) {
    JsonDocument doc;
    if (!deserializeJson(doc, (const char*)dados, tamanho)) aplicarConfig(doc.as<JsonVariantConst>());

  } else if (topico.startsWith("$iothub/twin/res/200/") && extrairRid(topico) == "get") {
    JsonDocument doc;
    if (!deserializeJson(doc, (const char*)dados, tamanho)) aplicarConfig(doc["desired"].as<JsonVariantConst>());

  } else if (topico.startsWith(topicoC2D)) {
    String msg;
    for (unsigned int i = 0; i < tamanho; i++) msg += (char)dados[i];
    Serial.print("Mensagem da cloud: ");
    Serial.print(msg);
    Serial.print(" -> ");
    Serial.println(executarComando(msg));
  }
}

// ---------------------------------------------------------------------
// Envio de dados
// ---------------------------------------------------------------------
void enviarTelemetria(const char* tipo) {
  JsonDocument doc;
  doc["tipo"] = tipo;  // "leitura", "alerta" ou "evento" (algo mudou)
  if (!isnan(temperatura)) doc["temperatura"] = round(temperatura * 10) / 10.0;
  if (!isnan(humidade)) doc["humidade"] = round(humidade);
  doc["ar"] = ar;
  doc["arPronto"] = millis() > AQUECIMENTO_MQ_MS;
  doc["luz"] = luz;
  doc["presenca"] = pir;
  estadoJson(doc);
  doc["wifiRssi"] = WiFi.RSSI();

  String corpo;
  serializeJson(doc, corpo);
  if (mqtt.publish(topicoTelemetria.c_str(), corpo.c_str())) {
    Serial.print("Enviado: ");
    Serial.println(corpo);
  }
}

// ---------------------------------------------------------------------
// Ligacoes
// ---------------------------------------------------------------------
void ligarWiFi() {
  lcdLinha(0, "A ligar Wi-Fi");
  lcdLinha(1, WIFI_SSID);
  WiFi.mode(WIFI_STA);
  while (WiFi.status() != WL_CONNECTED) {
    Serial.print("A ligar ao Wi-Fi");
    WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
    for (int i = 0; i < 40 && WiFi.status() != WL_CONNECTED; i++) {
      delay(500);
      Serial.print(".");
    }
    if (WiFi.status() != WL_CONNECTED) {
      Serial.printf("\nNao ligou (estado %d). Nova tentativa...\n", WiFi.status());
      WiFi.disconnect();
      delay(1000);
    }
  }
  Serial.print("\nWi-Fi ligado. IP: ");
  Serial.println(WiFi.localIP());
}

void acertarHora() {
  configTime(0, 0, "pool.ntp.org", "time.nist.gov");
  while (time(nullptr) < 1700000000) delay(300);
}

void ligarAzure() {
  lcdLinha(0, "A ligar Azure");
  lcdLinha(1, "");
  while (!mqtt.connected()) {
    Serial.print("A ligar ao Azure IoT Hub... ");
    if (mqtt.connect(DEVICE_ID, utilizador.c_str(), SAS_TOKEN)) {
      Serial.println("ligado");
      mqtt.subscribe((topicoC2D + "#").c_str());
      mqtt.subscribe("$iothub/methods/POST/#");
      mqtt.subscribe("$iothub/twin/res/#");
      mqtt.subscribe("$iothub/twin/PATCH/properties/desired/#");
      mqtt.publish("$iothub/twin/GET/?$rid=get", "");  // pede a configuracao guardada
      estadoMudou = true;
    } else {
      Serial.printf("falhou, estado %d. Nova tentativa em 5 s\n", mqtt.state());
      delay(5000);
    }
  }
}

// ---------------------------------------------------------------------
// Sensores, lampada, alertas, buzzer e LCD
// ---------------------------------------------------------------------
void lerSensores() {
  static unsigned long ultimoDHT = 0;
  luz = analogRead(PIN_LDR);
  ar = analogRead(PIN_MQ);
  pir = digitalRead(PIN_PIR);
  if (pir) ultimaPresenca = millis();

  if (millis() - ultimoDHT >= 2000) {  // o DHT22 so le de 2 em 2 s
    ultimoDHT = millis();
    float t = dht.readTemperature();
    float h = dht.readHumidity();
    if (!isnan(t)) temperatura = t;
    if (!isnan(h)) humidade = h;
  }
}

void atualizarLampada() {
  if (modoAuto) {
    bool presente = ultimaPresenca != 0 && millis() - ultimaPresenca < cfg.semPresencaMs;
    int novoBrilho = 0;
    if (presente) {
      long b = map(constrain(luz, cfg.ldrEscuro, cfg.ldrClaro), cfg.ldrEscuro, cfg.ldrClaro, 255, 0);
      novoBrilho = (int)b;
    }
    if (presente != lampadaLigada) {
      lampadaLigada = presente;
      estadoMudou = true;
      Serial.println(presente ? "Presenca detetada - LED ON" : "Sem presenca - LED OFF");
    }
    brilho = novoBrilho;
  }
  analogWrite(PIN_LED, lampadaLigada ? brilho : 0);
}

void atualizarAlertas() {
  bool frio = alertaFrio, arMau = alertaAr;
  if (!isnan(temperatura)) {
    if (temperatura < cfg.tempFrio) frio = true;
    else if (temperatura > cfg.tempFrio + HISTERESE_FRIO) frio = false;
  }
  if (millis() > AQUECIMENTO_MQ_MS) {
    if (ar > cfg.arMau) arMau = true;
    else if (ar < cfg.arMau - HISTERESE_AR) arMau = false;
  }
  if (frio != alertaFrio || arMau != alertaAr) {
    alertaFrio = frio;
    alertaAr = arMau;
    alertasMudaram = true;
    estadoMudou = true;
    Serial.printf("Alertas: frio=%d ar=%d\n", alertaFrio, alertaAr);
  }
}

void atualizarBuzzer() {
  static unsigned long inicioCiclo = 0;
  int alertas = alertaFrio + alertaAr;
  if (!somLigado || alertas == 0) {
    noTone(PIN_BUZZER);
    return;
  }
  unsigned long periodo = alertas == 2 ? 300 : 1000;
  unsigned long duracao = alertas == 2 ? 150 : 200;
  unsigned long t = (millis() - inicioCiclo) % periodo;
  if (t < duracao) tone(PIN_BUZZER, 2000);
  else noTone(PIN_BUZZER);
}

void atualizarLCD() {
  static unsigned long ultimo = 0, trocaPagina = 0;
  static int pagina = 0;
  if (millis() - ultimo < 500) return;
  ultimo = millis();

  bool haAlerta = alertaFrio || alertaAr;
  int total = haAlerta ? 3 : 2;
  if (modoEcra == 0 && millis() - trocaPagina >= TEMPO_PAGINA_MS) {
    trocaPagina = millis();
    pagina = (pagina + 1) % total;
  }
  int mostrar = modoEcra == 1 ? 0 : (modoEcra == 2 ? 1 : pagina);

  if (mostrar == 0) {
    lcdLinha(0, String(lampadaLigada ? "ON  " : "OFF ") + textoModo() + " B:" + brilho);
    lcdLinha(1, "Luz:" + String(luz) + " PIR:" + pir);
  } else if (mostrar == 1) {
    if (isnan(temperatura)) lcdLinha(0, "Temp: --");
    else lcdLinha(0, "T:" + String(temperatura, 1) + "C H:" + String((int)humidade) + "%");
    if (millis() < AQUECIMENTO_MQ_MS) lcdLinha(1, "Ar: a aquecer");
    else lcdLinha(1, "Ar:" + String(ar) + (alertaAr ? " MAU" : " OK"));
  } else {
    if (alertaFrio && alertaAr) { lcdLinha(0, "PERIGO!"); lcdLinha(1, "Sai da divisao"); }
    else if (alertaFrio)        { lcdLinha(0, "Muito frio!"); lcdLinha(1, "Liga o aquecedor"); }
    else                        { lcdLinha(0, "Ar poluido!"); lcdLinha(1, "Areja a sala"); }
  }
}

// Comandos tambem pelo Serial Monitor, para testar sem a Azure
void lerSerial() {
  static String linha;
  while (Serial.available()) {
    char ch = Serial.read();
    if (ch == '\n' || ch == '\r') {
      if (linha.length()) {
        Serial.print(linha);
        Serial.print(" -> ");
        Serial.println(executarComando(linha));
        linha = "";
      }
    } else {
      linha += ch;
    }
  }
}

// ---------------------------------------------------------------------
void setup() {
  Serial.begin(115200);
  pinMode(PIN_PIR, INPUT);
  pinMode(PIN_LED, OUTPUT);
  pinMode(PIN_BUZZER, OUTPUT);
  analogWrite(PIN_LED, 0);
  analogSetAttenuation(ADC_11db);  // leitura analogica ate cerca de 3,3 V

  lcd.begin(16, 2);
  lcdLinha(0, "SmartLamp Cloud");
  lcdLinha(1, "A iniciar...");
  dht.begin();

  ligarWiFi();
  acertarHora();

  clienteTLS.setCACert(AZURE_ROOT_CA);
  mqtt.setServer(IOT_HUB_HOST, 8883);
  mqtt.setCallback(aoReceber);
  mqtt.setBufferSize(4096);  // o Device Twin completo pode ser grande
  mqtt.setKeepAlive(60);
  ligarAzure();
}

void loop() {
  static unsigned long ultimoEnvio = 0, ultimoReport = 0;

  if (WiFi.status() != WL_CONNECTED) ligarWiFi();
  if (!mqtt.connected()) ligarAzure();
  mqtt.loop();
  lerSerial();

  lerSensores();
  atualizarLampada();
  atualizarAlertas();
  atualizarBuzzer();
  atualizarLCD();

  if (alertasMudaram) {
    alertasMudaram = false;
    enviarTelemetria("alerta");
  }
  if (millis() - ultimoEnvio >= cfg.intervaloEnvioMs) {
    ultimoEnvio = millis();
    enviarTelemetria("leitura");
  }
  // Presenca: avisa logo quando o PIR deteta ou deixa de detetar movimento
  // (a lampada so apaga semPresencaSeg depois, mas a app ja mostra "Sem presenca")
  static int pirAntes = -1;
  if (pir != pirAntes) {
    pirAntes = pir;
    presencaMudou = true;
  }

  // Quando algo muda (lampada, modo, brilho, alerta, presenca) envia logo uma leitura,
  // para a app saber em 1-2 s em vez de esperar pela leitura dos 30 s.
  // No maximo uma vez a cada 2 s, para nao gastar a quota diaria do IoT Hub.
  if ((estadoMudou || presencaMudou) && millis() - ultimoReport >= 2000) {
    ultimoReport = millis();
    if (estadoMudou) enviarReportadas();
    estadoMudou = false;
    presencaMudou = false;
    enviarTelemetria("evento");
    ultimoEnvio = millis();  // a proxima leitura periodica conta a partir daqui
  }
  delay(20);
}
