package pt.umaia.smartlamp.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

// Estado da lampada, lido do Device Twin (GET /api/estado)
data class Estado(
    val online: Boolean,
    val ligada: Boolean,
    val modoAuto: Boolean,
    val brilho: Int,          // 0-255, como no ESP32
    val som: Boolean,
    val ecra: String,         // "lampada", "ambiente" ou "alterna"
    val alertaFrio: Boolean,
    val alertaAr: Boolean,
    val firmware: String,
    val config: Config,
)

// Definicoes remotas (desired/reported "config" do twin)
data class Config(
    val tempFrio: Int = 15,
    val arMau: Int = 3000,
    val ldrEscuro: Int = 1200,
    val ldrClaro: Int = 3200,
    val semPresencaSeg: Int = 5,
    val intervaloEnvioSeg: Int = 30,
)

// Uma leitura de telemetria
data class Leitura(
    val hora: Instant,
    val temperatura: Double?,
    val humidade: Double?,
    val ar: Int?,
    val arPronto: Boolean,
    val luz: Int?,
    val presenca: Boolean,
    val wifiRssi: Int?,
    // estado da lampada no momento da leitura
    val ligada: Boolean?,
    val modoAuto: Boolean?,
    val brilho: Int?,
    val som: Boolean?,
    val ecra: String?,
    val alertaFrio: Boolean?,
    val alertaAr: Boolean?,
)

data class Evento(val hora: Instant, val tipo: String, val txt: String)

data class Resumo(val ligadaSeg: Long, val presencas: Int, val alertas: Int, val mediaTemp: Double?)

data class Ponto(val hora: Instant, val temperatura: Double?, val ar: Int?)

// Resposta de GET /api/painel
data class Painel(
    val ultima: Leitura?,
    val eventos: List<Evento>,
    val resumo: Resumo,
    val serie: List<Ponto>,
    val presencasPorHora: List<Int>,
)

// ---------------------------------------------------------------------
// Conversao do JSON da API para os modelos
// ---------------------------------------------------------------------
private fun JSONObject.intOuNull(k: String): Int? = if (has(k) && !isNull(k)) optInt(k) else null
private fun JSONObject.doubleOuNull(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k) else null

private fun presencaDe(o: JSONObject): Boolean = when (val v = o.opt("presenca")) {
    is Boolean -> v
    is Number -> v.toInt() != 0
    else -> false
}

fun configDe(o: JSONObject?): Config {
    if (o == null) return Config()
    val d = Config()
    return Config(
        tempFrio = o.optInt("tempFrio", d.tempFrio),
        arMau = o.optInt("arMau", d.arMau),
        ldrEscuro = o.optInt("ldrEscuro", d.ldrEscuro),
        ldrClaro = o.optInt("ldrClaro", d.ldrClaro),
        semPresencaSeg = o.optInt("semPresencaSeg", d.semPresencaSeg),
        intervaloEnvioSeg = o.optInt("intervaloEnvioSeg", d.intervaloEnvioSeg),
    )
}

fun estadoDe(o: JSONObject): Estado {
    val r = o.optJSONObject("reportado") ?: JSONObject()
    // As definicoes que a lampada reportou, por cima delas as que foram pedidas (desired)
    // e que ela ainda pode nao ter recebido (por estar offline, por exemplo)
    val cfg = JSONObject((r.optJSONObject("config") ?: JSONObject()).toString())
    o.optJSONObject("desejado")?.let { d -> d.keys().forEach { k -> cfg.put(k, d.get(k)) } }
    return Estado(
        online = o.optBoolean("online"),
        ligada = r.optString("estado") == "ON",
        modoAuto = r.optString("modo") == "AUTO",
        brilho = r.optInt("brilho"),
        som = r.optBoolean("som", true),
        ecra = r.optString("ecra", "alterna"),
        alertaFrio = r.optBoolean("alertaFrio"),
        alertaAr = r.optBoolean("alertaAr"),
        firmware = r.optString("firmware", "-"),
        config = configDe(cfg),
    )
}

// A resposta de um metodo direto traz o estado atual da lampada:
// usamos isso para atualizar logo o ecra, sem esperar pela proxima leitura
fun Estado.comResposta(resp: JSONObject?): Estado {
    if (resp == null) return this
    return copy(
        ligada = if (resp.has("estado")) resp.optString("estado") == "ON" else ligada,
        modoAuto = if (resp.has("modo")) resp.optString("modo") == "AUTO" else modoAuto,
        brilho = resp.optInt("brilho", brilho),
        som = resp.optBoolean("som", som),
        ecra = resp.optString("ecra", ecra),
        alertaFrio = resp.optBoolean("alertaFrio", alertaFrio),
        alertaAr = resp.optBoolean("alertaAr", alertaAr),
    )
}

fun leituraDe(o: JSONObject): Leitura = Leitura(
    hora = Instant.parse(o.getString("hora")),
    temperatura = o.doubleOuNull("temperatura"),
    humidade = o.doubleOuNull("humidade"),
    ar = o.intOuNull("ar"),
    arPronto = o.optBoolean("arPronto", true),
    luz = o.intOuNull("luz"),
    presenca = presencaDe(o),
    wifiRssi = o.intOuNull("wifiRssi"),
    ligada = if (o.has("estado")) o.optString("estado") == "ON" else null,
    modoAuto = if (o.has("modo")) o.optString("modo") == "AUTO" else null,
    brilho = o.intOuNull("brilho"),
    som = if (o.has("som")) o.optBoolean("som") else null,
    ecra = if (o.has("ecra")) o.optString("ecra") else null,
    alertaFrio = if (o.has("alertaFrio")) o.optBoolean("alertaFrio") else null,
    alertaAr = if (o.has("alertaAr")) o.optBoolean("alertaAr") else null,
)

// Atualiza o estado com uma leitura mais recente (o que vier vazio fica como estava)
fun Estado.comLeitura(l: Leitura, online: Boolean): Estado = copy(
    online = online,
    ligada = l.ligada ?: ligada,
    modoAuto = l.modoAuto ?: modoAuto,
    brilho = l.brilho ?: brilho,
    som = l.som ?: som,
    ecra = l.ecra ?: ecra,
    alertaFrio = l.alertaFrio ?: alertaFrio,
    alertaAr = l.alertaAr ?: alertaAr,
)

private inline fun <T> JSONArray?.mapear(f: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return (0 until length()).map { f(getJSONObject(it)) }
}

fun painelDe(o: JSONObject): Painel {
    val r = o.optJSONObject("resumo") ?: JSONObject()
    val porHora = o.optJSONArray("presencasPorHora")
    return Painel(
        ultima = o.optJSONObject("ultima")?.let { leituraDe(it) },
        eventos = o.optJSONArray("eventos").mapear {
            Evento(Instant.parse(it.getString("hora")), it.optString("tipo"), it.optString("txt"))
        },
        resumo = Resumo(
            ligadaSeg = r.optLong("ligadaSeg"),
            presencas = r.optInt("presencas"),
            alertas = r.optInt("alertas"),
            mediaTemp = r.doubleOuNull("mediaTemp"),
        ),
        serie = o.optJSONArray("serie").mapear {
            Ponto(Instant.parse(it.getString("hora")), it.doubleOuNull("temperatura"), it.intOuNull("ar"))
        },
        presencasPorHora = if (porHora == null) List(24) { 0 } else (0 until porHora.length()).map { porHora.optInt(it) },
    )
}
