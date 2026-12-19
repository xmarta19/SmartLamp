// SmartLamp API - Azure Functions (Node.js, modelo v4)
// A app Android fala com estas funcoes. Sao elas que falam com o IoT Hub,
// por isso as chaves do hub nunca ficam dentro da app.

const { app, input, output } = require('@azure/functions');
const { Client, Registry } = require('azure-iothub');
const { TableClient } = require('@azure/data-tables');

const DEVICE_ID = process.env.DEVICE_ID || 'smartlamp';
const TABELA = 'leituras';

const METODOS = ['ligar', 'desligar', 'auto', 'brilho', 'mais', 'menos', 'som', 'ecra', 'estado'];
const CONFIG_NUMEROS = ['tempFrio', 'arMau', 'ldrEscuro', 'ldrClaro', 'semPresencaSeg', 'intervaloEnvioSeg'];
const CAMPOS_LEITURA = ['tipo', 'temperatura', 'humidade', 'ar', 'arPronto', 'luz', 'presenca', 'estado',
  'modo', 'brilho', 'som', 'ecra', 'alertaFrio', 'alertaAr', 'wifiRssi'];

// Os clientes so sao criados quando sao precisos (se faltar uma definicao,
// so falha a funcao que precisa dela e nao a app inteira).
let iotClient, registry, tabela, tabelaPronta;

function hub() {
  if (!iotClient) {
    const cs = process.env.IOTHUB_SERVICE_CONNECTION;
    if (!cs) throw new Error('Falta a definicao IOTHUB_SERVICE_CONNECTION');
    iotClient = Client.fromConnectionString(cs);
    registry = Registry.fromConnectionString(cs);
  }
  return { iotClient, registry };
}

async function tabelaLeituras() {
  if (!tabela) tabela = TableClient.fromConnectionString(process.env.AzureWebJobsStorage, TABELA);
  if (!tabelaPronta) {
    try {
      await tabela.createTable();
    } catch (e) {
      if (e.statusCode !== 409) throw e; // 409 = a tabela ja existe
    }
    tabelaPronta = true;
  }
  return tabela;
}

function json(status, corpo) {
  return { status, jsonBody: corpo };
}

// Tira os campos $metadata e $version do twin, que a app nao precisa
function limpar(obj) {
  if (!obj || typeof obj !== 'object') return obj;
  const out = {};
  for (const [k, v] of Object.entries(obj)) {
    if (k.startsWith('$')) continue;
    out[k] = v && typeof v === 'object' && !Array.isArray(v) ? limpar(v) : v;
  }
  return out;
}

async function lerCorpo(request) {
  try {
    return await request.json();
  } catch {
    return null;
  }
}

// ---------------------------------------------------------------------
// GET /api/estado - estado atual da lampada (Device Twin)
// ---------------------------------------------------------------------
app.http('estado', {
  methods: ['GET'],
  authLevel: 'function',
  handler: async (request, context) => {
    try {
      const { responseBody: twin } = await hub().registry.getTwin(DEVICE_ID);
      return json(200, {
        online: twin.connectionState === 'Connected',
        ultimaAtividade: twin.lastActivityTime,
        reportado: limpar(twin.properties.reported),
        desejado: limpar(twin.properties.desired),
      });
    } catch (e) {
      context.error(e);
      return json(500, { erro: 'nao foi possivel ler o estado' });
    }
  },
});

// ---------------------------------------------------------------------
// POST /api/comando - invoca um metodo direto
// corpo: { "metodo": "brilho", "payload": { "valor": 40 } }
// ---------------------------------------------------------------------
app.http('comando', {
  methods: ['POST'],
  authLevel: 'function',
  handler: async (request, context) => {
    const corpo = await lerCorpo(request);
    if (!corpo || !METODOS.includes(corpo.metodo)) {
      return json(400, { erro: 'metodo invalido', metodos: METODOS });
    }
    try {
      const { result } = await hub().iotClient.invokeDeviceMethod(DEVICE_ID, {
        methodName: corpo.metodo,
        payload: corpo.payload || {},
        responseTimeoutInSeconds: 15,
      });
      return json(200, { status: result.status, resposta: result.payload });
    } catch (e) {
      // O IoT Hub responde 404 quando a lampada nao esta ligada
      if (e.response && e.response.statusCode === 404) {
        return json(503, { erro: 'a lampada esta offline' });
      }
      context.error(e);
      return json(502, { erro: 'a lampada nao respondeu' });
    }
  },
});

// ---------------------------------------------------------------------
// PATCH ou POST /api/config - altera as definicoes remotas (desired do twin)
// corpo: { "tempFrio": 18, "arMau": 3000 }
// ---------------------------------------------------------------------
app.http('config', {
  methods: ['PATCH', 'POST'], // POST tambem, porque o HttpURLConnection do Android nao faz PATCH
  authLevel: 'function',
  handler: async (request, context) => {
    const corpo = await lerCorpo(request);
    if (!corpo || typeof corpo !== 'object') return json(400, { erro: 'corpo invalido' });

    const desired = {};
    for (const [k, v] of Object.entries(corpo)) {
      if (!CONFIG_NUMEROS.includes(k)) return json(400, { erro: `definicao desconhecida: ${k}`, aceites: CONFIG_NUMEROS });
      if (typeof v !== 'number' || !Number.isFinite(v) || v < 0) return json(400, { erro: `valor invalido em ${k}` });
      desired[k] = v;
    }
    if (Object.keys(desired).length === 0) return json(400, { erro: 'nada para alterar' });

    try {
      const { responseBody: twin } = await hub().registry.updateTwin(DEVICE_ID, { properties: { desired } }, '*');
      return json(200, { desejado: limpar(twin.properties.desired) });
    } catch (e) {
      context.error(e);
      return json(500, { erro: 'nao foi possivel guardar as definicoes' });
    }
  },
});

// ---------------------------------------------------------------------
// Le as leituras guardadas desde "horas" atras (da mais antiga para a mais recente)
// ---------------------------------------------------------------------
async function lerLeituras(horas, limite) {
  const desde = new Date(Date.now() - horas * 3600 * 1000).toISOString();
  const t = await tabelaLeituras();
  const filtro = `PartitionKey eq '${DEVICE_ID}' and RowKey ge '${desde}'`;
  const leituras = [];
  for await (const e of t.listEntities({ queryOptions: { filter: filtro, select: ['hora', ...CAMPOS_LEITURA] } })) {
    const l = { hora: e.hora };
    for (const c of CAMPOS_LEITURA) if (e[c] !== undefined && e[c] !== null) l[c] = e[c];
    leituras.push(l);
    if (leituras.length >= limite) break;
  }
  return leituras;
}

function lerHoras(request, padrao, maximo) {
  return Math.min(Math.max(Number(request.query.get('horas')) || padrao, 1), maximo);
}

// ---------------------------------------------------------------------
// GET /api/historico?horas=24 - leituras em bruto (para testes)
// ---------------------------------------------------------------------
app.http('historico', {
  methods: ['GET'],
  authLevel: 'function',
  handler: async (request, context) => {
    const horas = lerHoras(request, 24, 24 * 7);
    try {
      const leituras = await lerLeituras(horas, 5000);
      return json(200, { horas, total: leituras.length, leituras });
    } catch (e) {
      context.error(e);
      return json(500, { erro: 'nao foi possivel ler o historico' });
    }
  },
});

// ---------------------------------------------------------------------
// GET /api/painel?horas=24 - tudo o que a app precisa, ja calculado:
// ultima leitura, eventos, resumo, serie para os graficos e presencas por hora
// ---------------------------------------------------------------------
const horaLisboa = new Intl.DateTimeFormat('en-GB', { timeZone: 'Europe/Lisbon', hour: 'numeric', hourCycle: 'h23' });
const NUM_PONTOS = 48;

// Presenca e lampada podem mudar muitas vezes seguidas (o PIR da varios impulsos, o
// brilho passa por 0 ao arrastar o slider...). Na lista de eventos uma mudanca so conta
// se o estado anterior ja durava pelo menos 1 minuto, e o fim so conta se o novo estado
// se mantiver pelo menos 1 minuto. Assim aparece "chegou/saiu" e "ligou/desligou" uma vez.
const PAUSA_MS = 60 * 1000;

function eventosEstaveis(leituras, ativo, txtInicio, txtFim, tipo, eventos) {
  const t = (l) => Date.parse(l.hora);
  let ultimaAtiva = -Infinity;
  for (let i = 1; i < leituras.length; i++) {
    const a = leituras[i - 1], b = leituras[i];
    if (ativo(a)) ultimaAtiva = t(a);
    if (!ativo(a) && ativo(b) && t(b) - ultimaAtiva >= PAUSA_MS) {
      eventos.push({ hora: b.hora, tipo, txt: txtInicio });
    }
    if (ativo(a) && !ativo(b)) {
      let j = i + 1;
      while (j < leituras.length && !ativo(leituras[j])) j++;
      const fim = j < leituras.length ? t(leituras[j]) : Date.now();
      if (fim - t(b) >= PAUSA_MS) eventos.push({ hora: b.hora, tipo, txt: txtFim });
    }
  }
}

function calcularEventos(leituras) {
  const eventos = [];
  for (let i = 1; i < leituras.length; i++) {
    const a = leituras[i - 1], b = leituras[i];
    const ev = (tipo, txt) => eventos.push({ hora: b.hora, tipo, txt });
    if (!a.alertaAr && b.alertaAr) ev('alerta', 'Alerta de ar poluído');
    if (!a.alertaFrio && b.alertaFrio) ev('alerta', 'Alerta de frio');
    if (a.modo !== b.modo && a.modo && b.modo) ev('comando', b.modo === 'AUTO' ? 'Modo Auto ativado' : 'Modo manual ativado');
  }
  eventosEstaveis(leituras, (l) => !!l.presenca, 'Presença detetada', 'Sem presença', 'presenca', eventos);
  eventosEstaveis(leituras, (l) => l.estado === 'ON', 'Lâmpada ligada', 'Lâmpada desligada', 'comando', eventos);
  // Mais recentes primeiro, no maximo 50 de cada tipo
  eventos.sort((x, y) => (x.hora < y.hora ? 1 : x.hora > y.hora ? -1 : 0));
  const porTipo = {};
  return eventos.filter((e) => (porTipo[e.tipo] = (porTipo[e.tipo] || 0) + 1) <= 50);
}

function calcularResumo(leituras) {
  let ligadaSeg = 0, presencas = 0, alertas = 0, somaTemp = 0, nTemp = 0;
  for (let i = 0; i < leituras.length; i++) {
    const l = leituras[i], ant = leituras[i - 1];
    if (typeof l.temperatura === 'number') { somaTemp += l.temperatura; nTemp++; }
    if (!ant) continue;
    const dt = (Date.parse(l.hora) - Date.parse(ant.hora)) / 1000;
    if (ant.estado === 'ON' && dt > 0 && dt < 600) ligadaSeg += dt; // ignora buracos grandes (lampada desligada da corrente)
    if (!ant.presenca && l.presenca) presencas++;
    if ((!ant.alertaAr && l.alertaAr) || (!ant.alertaFrio && l.alertaFrio)) alertas++;
  }
  return { ligadaSeg: Math.round(ligadaSeg), presencas, alertas, mediaTemp: nTemp ? Math.round((somaTemp / nTemp) * 10) / 10 : null };
}

function calcularSerie(leituras, horas) {
  const fim = Date.now(), inicio = fim - horas * 3600 * 1000;
  const passo = (fim - inicio) / NUM_PONTOS;
  const baldes = Array.from({ length: NUM_PONTOS }, () => ({ t: 0, nt: 0, ar: 0, na: 0 }));
  for (const l of leituras) {
    const i = Math.min(NUM_PONTOS - 1, Math.max(0, Math.floor((Date.parse(l.hora) - inicio) / passo)));
    if (typeof l.temperatura === 'number') { baldes[i].t += l.temperatura; baldes[i].nt++; }
    if (typeof l.ar === 'number') { baldes[i].ar += l.ar; baldes[i].na++; }
  }
  return baldes.map((b, i) => ({
    hora: new Date(inicio + (i + 0.5) * passo).toISOString(),
    temperatura: b.nt ? Math.round((b.t / b.nt) * 10) / 10 : null,
    ar: b.na ? Math.round(b.ar / b.na) : null,
  }));
}

function calcularPresencasPorHora(leituras) {
  const porHora = new Array(24).fill(0);
  for (let i = 1; i < leituras.length; i++) {
    if (!leituras[i - 1].presenca && leituras[i].presenca) porHora[Number(horaLisboa.format(new Date(leituras[i].hora)))]++;
  }
  return porHora;
}

app.http('painel', {
  methods: ['GET'],
  authLevel: 'function',
  handler: async (request, context) => {
    const horas = lerHoras(request, 24, 24 * 30);
    try {
      const leituras = await lerLeituras(horas, 100000);
      return json(200, {
        horas,
        total: leituras.length,
        ultima: leituras.length ? leituras[leituras.length - 1] : null,
        eventos: calcularEventos(leituras),
        resumo: calcularResumo(leituras),
        serie: calcularSerie(leituras, horas),
        presencasPorHora: calcularPresencasPorHora(leituras),
      });
    } catch (e) {
      context.error(e);
      return json(500, { erro: 'nao foi possivel calcular o painel' });
    }
  },
});

// ---------------------------------------------------------------------
// SignalR: a app liga-se uma vez e recebe as leituras no momento em que chegam
// (em vez de estar sempre a perguntar). O servico SignalR esta em modo Serverless.
// ---------------------------------------------------------------------
const signalRInfo = input.generic({
  type: 'signalRConnectionInfo',
  name: 'connectionInfo',
  hubName: 'smartlamp',
  connectionStringSetting: 'AzureSignalRConnectionString',
});
const signalRSaida = output.generic({
  type: 'signalR',
  name: 'signalR',
  hubName: 'smartlamp',
  connectionStringSetting: 'AzureSignalRConnectionString',
});

// POST /api/negotiate - o cliente SignalR da app chama isto para obter o endereco e o token
app.http('negotiate', {
  methods: ['POST', 'GET'],
  authLevel: 'function',
  extraInputs: [signalRInfo],
  handler: async (request, context) => ({ jsonBody: context.extraInputs.get(signalRInfo) }),
});

// ---------------------------------------------------------------------
// Recebe a telemetria do IoT Hub e guarda cada mensagem na tabela "leituras"
// ---------------------------------------------------------------------
app.eventHub('guardarTelemetria', {
  connection: 'IOTHUB_EVENTS_CONNECTION',
  eventHubName: '%IOTHUB_EVENTHUB_NAME%',
  consumerGroup: '%IOTHUB_CONSUMER_GROUP%',
  cardinality: 'many',
  extraOutputs: [signalRSaida],
  handler: async (mensagens, context) => {
    const avisos = [];
    const t = await tabelaLeituras();
    const horas = context.triggerMetadata.enqueuedTimeUtcArray || [];
    const sistema = context.triggerMetadata.systemPropertiesArray || [];

    for (let i = 0; i < mensagens.length; i++) {
      let m = mensagens[i];
      if (Buffer.isBuffer(m)) m = m.toString('utf8');
      if (typeof m === 'string') {
        try { m = JSON.parse(m); } catch { continue; }
      }
      if (!m || typeof m !== 'object') continue;

      const dispositivo = (sistema[i] && sistema[i]['iothub-connection-device-id']) || DEVICE_ID;
      const hora = new Date(horas[i] || Date.now()).toISOString();
      const entidade = { partitionKey: dispositivo, rowKey: `${hora}_${i}`, hora };
      for (const c of CAMPOS_LEITURA) if (m[c] !== undefined) entidade[c] = m[c];

      await t.upsertEntity(entidade, 'Replace');
      // Envia a leitura para as apps ligadas (vai como texto JSON)
      const { partitionKey, rowKey, ...leitura } = entidade;
      avisos.push({ target: 'leitura', arguments: [JSON.stringify(leitura)] });
    }
    if (avisos.length) context.extraOutputs.set(signalRSaida, avisos);
    context.log(`Guardadas ${mensagens.length} mensagens`);
  },
});
