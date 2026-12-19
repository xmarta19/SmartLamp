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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ControloScreen(vm: AppViewModel) {
    val estado = vm.estado
    val ultima = vm.ultima
    val online = estado?.online == true

    Cabecalho("Painel", estado?.online, null)

    if (estado != null && !online) {
        val hora = ultima?.hora?.let { DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(it) }
        Faixa(Icones.semRede, Color(0xFF26292F), Cores.textoMedio) {
            Text(
                "Sem ligação à lâmpada." + (hora?.let { " Últimas leituras às $it." } ?: ""),
                color = Cores.textoMedio, fontSize = 13.sp,
            )
        }
    }

    // Tudo o que esta abaixo fica desativado quando a lampada esta offline
    Column(
        Modifier.alpha(if (online) 1f else 0.35f),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val acesa = estado?.ligada == true
        val modo = when {
            estado == null -> null
            estado.modoAuto -> "auto"
            acesa -> "on"
            else -> "off"
        }

        // Lampada + Ligar / Desligar / Auto
        Cartao(raio = 20) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val brilho = estado?.brilho ?: 0
                Box(
                    Modifier
                        .size(120.dp)
                        .shadow(if (acesa) (8 + brilho / 12).dp else 0.dp, CircleShape, ambientColor = Cores.ambar, spotColor = Cores.ambar)
                        .background(if (acesa) Cores.ambar else Cores.cinzaBotao, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icones.lampada, null, tint = if (acesa) Cores.ambarEscuro else Color(0xFF6B7280), modifier = Modifier.size(56.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text(if (acesa) "Ligada" else "Desligada", color = Cores.texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (estado?.modoAuto == true) "Modo Auto (PIR + LDR)" else "Modo Manual",
                    color = Cores.textoFraco, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotaoModo("Ligar", modo == "on", online, Modifier.weight(1f)) { vm.ligar() }
                    BotaoModo("Desligar", modo == "off", online, Modifier.weight(1f)) { vm.desligar() }
                    BotaoModo("Auto", modo == "auto", online, Modifier.weight(1f)) { vm.auto() }
                }
            }
        }

        // Brilho: muda a lampada enquanto se arrasta (o ViewModel so manda o valor mais recente)
        Cartao {
            Column(Modifier.padding(16.dp)) {
                var valor by remember { mutableFloatStateOf(percentagem(estado?.brilho ?: 0).toFloat()) }
                var aArrastar by remember { mutableStateOf(false) }
                // So acompanha o valor da lampada quando nao se esta a arrastar (senao o slider "salta")
                LaunchedEffect(estado?.brilho) { if (!aArrastar) valor = percentagem(estado?.brilho ?: 0).toFloat() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Brilho", color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${valor.toInt()}%", color = Cores.ambar, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = valor,
                    onValueChange = {
                        aArrastar = true
                        if (it.toInt() != valor.toInt()) vm.brilho(it.toInt())
                        valor = it
                    },
                    onValueChangeFinished = {
                        aArrastar = false
                        vm.brilho(valor.toInt())
                    },
                    valueRange = 0f..100f,
                    enabled = online,
                    colors = SliderDefaults.colors(
                        thumbColor = Cores.ambar,
                        activeTrackColor = Cores.ambar,
                        inactiveTrackColor = Cores.cinzaBotao,
                    ),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        // Som dos alertas
        Cartao {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icones.som, null, tint = Cores.textoFraco, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text("Som dos alertas", color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Switch(
                    checked = estado?.som ?: true,
                    onCheckedChange = { vm.som(it) },
                    enabled = online,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Cores.verdeForte,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = Color(0xFF3A3F4A),
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }
        }

        // Pagina do LCD
        Cartao {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text("Ecrã LCD", color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
                Segmentos(
                    opcoes = listOf("lampada" to "Lâmpada", "ambiente" to "Ambiente", "alterna" to "Alternar"),
                    selecionado = estado?.ecra,
                    ativo = online,
                ) { vm.ecraLcd(it) }
            }
        }
    }
}

@Composable
private fun BotaoModo(texto: String, selecionado: Boolean, ativo: Boolean, modifier: Modifier, acao: () -> Unit) {
    Box(
        modifier
            .height(48.dp)
            .background(if (selecionado) Cores.ambar else Cores.cinzaBotao, RoundedCornerShape(12.dp))
            .clicavel(ativo, acao),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = if (selecionado) Cores.ambarEscuro else Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

// Controlo segmentado (usado no LCD e nos periodos das estatisticas)
@Composable
fun Segmentos(
    opcoes: List<Pair<String, String>>,
    selecionado: String?,
    fundo: Color = Cores.fundo,
    ativo: Boolean = true,
    escolher: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(fundo, RoundedCornerShape(12.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        opcoes.forEach { (id, nome) ->
            val sel = id == selecionado
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .background(if (sel) Cores.ambar else Color.Transparent, RoundedCornerShape(9.dp))
                    .clicavel(ativo) { escolher(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    nome, color = if (sel) Cores.ambarEscuro else Cores.textoFraco, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
