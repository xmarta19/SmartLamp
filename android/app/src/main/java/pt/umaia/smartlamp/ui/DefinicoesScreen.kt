package pt.umaia.smartlamp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.umaia.smartlamp.data.Config

// Uma definicao do Device Twin: chave, nome, icone, unidade e limites (passo, min, max)
private data class Def(
    val chave: String, val nome: String, val icone: ImageVector, val cor: Color, val fundo: Color,
    val unidade: String, val passo: Int, val min: Int, val max: Int,
)

private val ALERTAS = listOf(
    Def("tempFrio", "Temperatura mínima", Icones.termometro, Cores.azul, Cores.azulFundo, "°C", 1, 0, 40),
    Def("arMau", "Limite de ar poluído", Icones.vento, Cores.vermelho, Cores.vermelhoFundo, "", 100, 0, 4095),
)
private val AUTOMATICO = listOf(
    Def("ldrEscuro", "Limite de escuridão", Icones.lua, Cores.roxo, Cores.roxoFundo, "", 100, 0, 4095),
    Def("ldrClaro", "Limite de claridade", Icones.sol, Cores.ambar, Cores.ambarFundo, "", 100, 0, 4095),
    Def("semPresencaSeg", "Apagar sem presença após", Icones.relogio, Cores.verde, Cores.verdeFundo, "s", 1, 1, 600),
)
private val CLOUD = listOf(
    Def("intervaloEnvioSeg", "Enviar leituras a cada", Icones.nuvem, Cores.azul, Cores.azulFundo, "s", 5, 10, 3600),
)

private fun Config.valores() = mapOf(
    "tempFrio" to tempFrio, "arMau" to arMau, "ldrEscuro" to ldrEscuro,
    "ldrClaro" to ldrClaro, "semPresencaSeg" to semPresencaSeg, "intervaloEnvioSeg" to intervaloEnvioSeg,
)

@Composable
fun DefinicoesScreen(vm: AppViewModel) {
    val atuais = (vm.estado?.config ?: Config()).valores()

    fun valor(k: String) = vm.editados[k] ?: atuais[k] ?: 0
    fun mudar(d: Def, delta: Int) = vm.editar(d.chave, (valor(d.chave) + delta).coerceIn(d.min, d.max), atuais[d.chave])

    Titulo("Definições", Modifier.padding(bottom = 10.dp))

    Seccao("ALERTAS")
    Grupo(ALERTAS, ::valor, ::mudar)
    Seccao("MODO AUTOMÁTICO")
    Grupo(AUTOMATICO, ::valor, ::mudar)
    Seccao("CLOUD")
    Grupo(CLOUD, ::valor, ::mudar)

    Seccao("DISPOSITIVO")
    val estado = vm.estado
    val ultima = vm.ultima
    Cartao(raio = 18) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
            val linhas = listOf(
                "Dispositivo" to "smartlamp",
                "IoT Hub" to "smartlamp-hub",
                "Região" to "France Central",
                "Firmware" to (estado?.firmware ?: "-"),
                "Sinal Wi-Fi" to (ultima?.wifiRssi?.let { "$it dBm" } ?: "-"),
                "Última mensagem" to (ultima?.hora?.let { haQuanto(it) } ?: "-"),
            )
            linhas.forEachIndexed { i, (a, b) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(a, color = Cores.textoFraco, fontSize = 14.sp)
                    Text(b, color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                if (i < linhas.lastIndex) HorizontalDivider(color = Color(0xFF23262D))
            }
        }
    }

    // Espaco para o botao "Aplicar" nao tapar a ultima linha
    if (vm.editados.isNotEmpty() || vm.faseConfig != null) Spacer(Modifier.height(64.dp))
}

@Composable
private fun Seccao(nome: String) {
    Text(
        nome, color = Cores.ambar, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.7.sp,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 0.dp),
    )
}

@Composable
private fun Grupo(defs: List<Def>, valor: (String) -> Int, mudar: (Def, Int) -> Unit) {
    Cartao(raio = 18) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
            defs.forEachIndexed { i, d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).background(d.fundo, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Icon(d.icone, null, tint = d.cor, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(d.nome, color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 18.sp, modifier = Modifier.weight(1f))
                    BotaoRedondo("−") { mudar(d, -d.passo) }
                    Text(
                        buildAnnotatedString {
                            append(valor(d.chave).toString())
                            if (d.unidade.isNotEmpty()) withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Cores.textoFraco)) {
                                append(" " + d.unidade)
                            }
                        },
                        color = Cores.texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 56.dp),
                    )
                    BotaoRedondo("+") { mudar(d, d.passo) }
                }
                if (i < defs.lastIndex) HorizontalDivider(color = Color(0xFF23262D))
            }
        }
    }
}

@Composable
private fun BotaoRedondo(txt: String, acao: () -> Unit) {
    Box(
        Modifier.size(36.dp).background(Cores.cinzaBotao, CircleShape).clicavel(acao = acao),
        contentAlignment = Alignment.Center,
    ) {
        Text(txt, color = Cores.texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}
