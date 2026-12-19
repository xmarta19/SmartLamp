package pt.umaia.smartlamp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import pt.umaia.smartlamp.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Erro com uma mensagem ja pronta para mostrar ao utilizador
class ErroApi(mensagem: String) : Exception(mensagem)

// Cliente da API SmartLamp (Azure Functions).
// O endereco e a chave vem do local.properties (ver build.gradle.kts),
// por isso nao ficam no codigo nem no GitHub.
object Api {
    private val base = BuildConfig.API_URL.trimEnd('/')
    private val chave = BuildConfig.API_KEY

    suspend fun estado(): Estado = estadoDe(pedido("GET", "estado"))

    suspend fun painel(horas: Int): Painel = painelDe(pedido("GET", "painel", "horas=$horas"))

    // Invoca um metodo direto no ESP32 e devolve a resposta dele (o estado atual)
    suspend fun comando(metodo: String, payload: JSONObject = JSONObject()): JSONObject? {
        val corpo = JSONObject().put("metodo", metodo).put("payload", payload)
        val r = pedido("POST", "comando", corpo = corpo)
        val status = r.optInt("status", 200)
        if (status != 200) throw ErroApi("A lâmpada recusou o comando ($status)")
        return r.optJSONObject("resposta")
    }

    // So envia as definicoes que mudaram
    suspend fun guardarConfig(alteracoes: Map<String, Int>) {
        val corpo = JSONObject()
        alteracoes.forEach { (k, v) -> corpo.put(k, v) }
        pedido("POST", "config", corpo = corpo)
    }

    private suspend fun pedido(
        metodo: String,
        caminho: String,
        query: String = "",
        corpo: JSONObject? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        if (base.isEmpty() || chave.isEmpty()) throw ErroApi("Falta configurar a API no local.properties")
        val url = buildString {
            append("$base/api/$caminho?code=").append(URLEncoder.encode(chave, "UTF-8"))
            if (query.isNotEmpty()) append("&").append(query)
        }
        val ligacao = URL(url).openConnection() as HttpURLConnection
        try {
            ligacao.requestMethod = metodo
            ligacao.connectTimeout = 15_000
            ligacao.readTimeout = 40_000 // a Function pode demorar a "acordar" no primeiro pedido
            ligacao.setRequestProperty("Accept", "application/json")
            if (corpo != null) {
                ligacao.doOutput = true
                ligacao.setRequestProperty("Content-Type", "application/json")
                ligacao.outputStream.use { it.write(corpo.toString().toByteArray()) }
            }
            val codigo = ligacao.responseCode
            val texto = (if (codigo in 200..299) ligacao.inputStream else ligacao.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(texto) }.getOrNull() ?: JSONObject()
            when {
                codigo in 200..299 -> json
                codigo == 503 -> throw ErroApi("A lâmpada está offline")
                codigo == 401 -> throw ErroApi("Chave da API inválida")
                else -> throw ErroApi(json.optString("erro").ifEmpty { "Erro do servidor ($codigo)" })
            }
        } catch (e: IOException) {
            throw ErroApi("Sem ligação à internet")
        } finally {
            ligacao.disconnect()
        }
    }
}
