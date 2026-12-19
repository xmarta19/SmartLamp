package pt.umaia.smartlamp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import pt.umaia.smartlamp.data.Api
import pt.umaia.smartlamp.data.Estado
import pt.umaia.smartlamp.data.Painel
import pt.umaia.smartlamp.data.Leitura
import pt.umaia.smartlamp.data.leituraDe
import pt.umaia.smartlamp.BuildConfig
import com.microsoft.signalr.HubConnection
import com.microsoft.signalr.HubConnectionBuilder
import com.microsoft.signalr.HubConnectionState
import kotlinx.coroutines.Dispatchers
import pt.umaia.smartlamp.data.comLeitura
import pt.umaia.smartlamp.data.comResposta
import java.time.Duration
import java.time.Instant

enum class Ecra { INICIO, CONTROLO, ESTATISTICAS, DEFINICOES }

class AppViewModel : ViewModel() {
    var ecra by mutableStateOf(Ecra.INICIO)

    var estado by mutableStateOf<Estado?>(null)
        private set
    var painel by mutableStateOf<Painel?>(null)       // ultimas 24 h (Inicio e Definicoes)
        private set
    var erro by mutableStateOf<String?>(null)
        private set

    // Estatisticas
    var periodoHoras by mutableStateOf(24)
        private set
    var painelPeriodo by mutableStateOf<Painel?>(null)
        private set
    var aCarregarPeriodo by mutableStateOf(false)
        private set

    // Mensagem curta em baixo ("A aplicar…", "Aplicado" ou o erro)
    var toast by mutableStateOf<String?>(null)
        private set
    private var toastJob: Job? = null

    // Ultima leitura que chegou do ESP32 (sensores + estado da lampada)
    var ultima by mutableStateOf<Leitura?>(null)
        private set

    // Hora do ultimo comando enviado: leituras mais antigas do que isto ja nao
    // mostram o estado certo, por isso nao se usam para o estado da lampada
    private var ultimoComando: Instant = Instant.EPOCH

    // ------------------------------------------------------------------
    // SignalR
    // ------------------------------------------------------------------
    private var hub: HubConnection? = null

    private fun ligarTempoReal() {
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                try {
                    val h = HubConnectionBuilder.create(BuildConfig.API_URL.trimEnd('/') + "/api")
                        .withHeader("x-functions-key", BuildConfig.API_KEY)
                        .build()
                    h.on("leitura", { texto: String ->
                        viewModelScope.launch { runCatching { aplicarLeitura(leituraDe(JSONObject(texto))) } }
                    }, String::class.java)
                    h.start().blockingAwait()
                    hub = h
                    // Fica aqui enquanto a ligacao estiver aberta
                    while (isActive && h.connectionState == HubConnectionState.CONNECTED) delay(2_000)
                } catch (e: Exception) {
                    // sem ligacao: tenta outra vez daqui a pouco (o polling continua a funcionar)
                }
                runCatching { hub?.stop()?.blockingAwait() }
                hub = null
                delay(5_000)
            }
        }
    }

    override fun onCleared() {
        runCatching { hub?.stop() }
        super.onCleared()
    }

    // Considera a lampada online se a ultima leitura chegou ha pouco tempo
    private fun estaOnline(l: Leitura?): Boolean {
        if (l == null) return false
        val intervalo = (estado?.config?.intervaloEnvioSeg ?: 30).toLong()
        return Duration.between(l.hora, Instant.now()).seconds <= intervalo * 2 + 10
    }

    private fun aplicarLeitura(l: Leitura?) {
        if (l != null && (ultima == null || l.hora >= ultima!!.hora)) ultima = l
        // Usa sempre a leitura mais recente (uma leitura antiga nao pode "voltar atras" o ecra)
        val u = ultima ?: return
        val e = estado ?: return
        estado = if (u.hora.isAfter(ultimoComando)) e.comLeitura(u, estaOnline(u)) else e.copy(online = estaOnline(u))
    }

    private suspend fun atualizarRapido() {
        try {
            aplicarLeitura(Api.painel(1).ultima)
            erro = null
        } catch (e: Exception) {
            erro = e.message
        }
    }

    suspend fun atualizar() {
        try {
            val doTwin = Api.estado()
            val anterior = estado
            // Nos primeiros segundos depois de um comando o twin ainda pode nao estar atualizado:
            // dele so se usam as definicoes e o firmware, o resto fica como estava
            estado = if (anterior != null && Duration.between(ultimoComando, Instant.now()).seconds < 10)
                doTwin.copy(
                    ligada = anterior.ligada, modoAuto = anterior.modoAuto, brilho = anterior.brilho,
                    som = anterior.som, ecra = anterior.ecra,
                )
            else doTwin
            painel = Api.painel(24)
            if (periodoHoras == 24) painelPeriodo = painel
            aplicarLeitura(painel?.ultima)
            erro = null
        } catch (e: Exception) {
            erro = e.message
        }
    }

    fun escolherPeriodo(horas: Int) {
        periodoHoras = horas
        if (horas == 24) {
            painelPeriodo = painel
            return
        }
        painelPeriodo = null
        aCarregarPeriodo = true
        viewModelScope.launch {
            try {
                painelPeriodo = Api.painel(horas)
            } catch (e: Exception) {
                mostrarToast(e.message ?: "Erro", 2500)
            }
            aCarregarPeriodo = false
        }
    }

    // ------------------------------------------------------------------
    // Comandos (metodos diretos)
    // ------------------------------------------------------------------
    fun ligar() = enviar("ligar")
    fun desligar() = enviar("desligar")
    fun auto() = enviar("auto")
    // Brilho "ao vivo": enquanto se arrasta o slider vai enviando o valor mais recente.
    // Nunca fica uma fila de comandos: so ha um pedido de cada vez e envia-se sempre o ultimo valor.
    private var brilhoPendente: Int? = null
    private var brilhoJob: Job? = null

    fun brilho(percentagem: Int) {
        brilhoPendente = percentagem
        if (brilhoJob?.isActive == true) return
        brilhoJob = viewModelScope.launch {
            toastJob?.cancel()
            toast = "A aplicar…"
            var falha: String? = null
            while (true) {
                val p = brilhoPendente ?: break
                brilhoPendente = null
                ultimoComando = Instant.now()
                try {
                    val r = Api.comando("brilho", JSONObject().put("valor", p * 255 / 100))
                    estado = estado?.comResposta(r)
                } catch (e: Exception) {
                    falha = e.message
                    brilhoPendente = null
                    break
                }
            }
            mostrarToast(falha ?: "Aplicado", if (falha == null) 1200 else 2500)
        }
    }
    fun som(ligado: Boolean) = enviar("som", JSONObject().put("ligado", ligado))
    fun ecraLcd(pagina: String) = enviar("ecra", JSONObject().put("pagina", pagina))

    private fun enviar(metodo: String, payload: JSONObject = JSONObject()) {
        toastJob?.cancel()
        toast = "A aplicar…"
        ultimoComando = Instant.now()
        toastJob = viewModelScope.launch {
            try {
                val resposta = Api.comando(metodo, payload)
                estado = estado?.comResposta(resposta)
                toast = "Aplicado"
                delay(1200)
            } catch (e: Exception) {
                toast = e.message
                delay(2500)
            }
            toast = null
        }
    }

    // ------------------------------------------------------------------
    // Definicoes (Device Twin desired)
    // ------------------------------------------------------------------
    // Valores alterados nas Definicoes e ainda nao aplicados
    val editados = mutableStateMapOf<String, Int>()
    var faseConfig by mutableStateOf<String?>(null) // null, "a_aplicar" ou "feito"
        private set

    fun editar(chave: String, valor: Int, atual: Int?) {
        if (valor == atual) editados.remove(chave) else editados[chave] = valor
        faseConfig = null
    }

    fun aplicarConfig() {
        if (editados.isEmpty() || faseConfig != null) return
        faseConfig = "a_aplicar"
        viewModelScope.launch {
            try {
                Api.guardarConfig(editados.toMap())
                editados.clear()
                faseConfig = "feito"
                atualizar()
                delay(1400)
            } catch (e: Exception) {
                mostrarToast(e.message ?: "Erro", 2500)
            }
            faseConfig = null
        }
    }

    private fun mostrarToast(txt: String, ms: Long) {
        toastJob?.cancel()
        toast = txt
        toastJob = viewModelScope.launch {
            delay(ms)
            toast = null
        }
    }

    // No fim da classe, para todas as propriedades acima ja estarem criadas
    init {
        // Tempo real: a Azure avisa a app (SignalR) no momento em que chega uma leitura
        ligarTempoReal()
        // Seguranca: de 10 em 10 s le a ultima leitura (caso o tempo real falhe) e
        // de 60 em 60 s le tambem o Device Twin (definicoes) e o painel de 24 h (eventos)
        viewModelScope.launch {
            var voltas = 0
            while (isActive) {
                if (voltas % 6 == 0) atualizar() else atualizarRapido()
                voltas++
                delay(10_000)
            }
        }
    }
}
