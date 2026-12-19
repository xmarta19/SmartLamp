package pt.umaia.smartlamp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.umaia.smartlamp.data.Config
import pt.umaia.smartlamp.data.Evento
import pt.umaia.smartlamp.data.Leitura
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val formatoHora = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

@Composable
fun InicioScreen(vm: AppViewModel) {
    val estado = vm.estado
    val ultima = vm.ultima
    val cfg = estado?.config ?: Config()

    Cabecalho("SmartLamp", estado?.online, ultima?.hora)

    vm.erro?.let { Faixa(Icones.semRede, Cores.cinzaBotao, Cores.textoMedio) { Text(it, color = Cores.textoMedio, fontSize = 13.sp) } }

    if (estado?.alertaAr == true) {
        Faixa(Icones.aviso, Cores.vermelhoFundo, Cores.vermelhoTexto) {
            Text("Ar poluído - Areja a sala", color = Cores.vermelhoTexto, fontSize = 13.sp)
        }
    }
    if (estado?.alertaFrio == true) {
        Faixa(Icones.aviso, Cores.azulFundo, Cores.azul) {
            Text("Está frio - abaixo de ${cfg.tempFrio} °C", color = Cores.azul, fontSize = 13.sp)
        }
    }

    // Cartao da lampada
    Cartao(raio = 20) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            val acesa = estado?.ligada == true
            Box(
                Modifier
                    .size(68.dp)
                    .shadow(if (acesa) 24.dp else 0.dp, CircleShape, ambientColor = Cores.ambar, spotColor = Cores.ambar)
                    .background(if (acesa) Cores.ambar else Cores.cinzaBotao, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icones.lampada, null, tint = if (acesa) Cores.ambarEscuro else Color(0xFF6B7280), modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        estado == null -> "A carregar…"
                        acesa -> "Ligada"
                        else -> "Desligada"
                    },
                    color = Cores.texto, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                )
                if (estado != null) {
                    Text(
                        "Modo ${if (estado.modoAuto) "Auto" else "Manual"} · Brilho ${percentagem(estado.brilho)}%",
                        color = Cores.textoFraco, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (ultima != null) {
                    val p = ultima.presenca
                    Row(
                        Modifier
                            .padding(top = 8.dp)
                            .background(if (p) Cores.ambarFundo else Cores.cinzaBotao, RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val cor = if (p) Cores.ambarClaro else Cores.textoMedio
                        Icon(Icones.pessoa, null, tint = cor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (p) "Presença detetada" else "Sem presença", color = cor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    Sensores(ultima, cfg)
    Eventos(vm.painel?.eventos.orEmpty())
}

// ---------------------------------------------------------------------
// Grelha 2x2 com as leituras
// ---------------------------------------------------------------------
private data class Mosaico(val titulo: String, val valor: String, val estado: String, val cor: Color, val alerta: Boolean = false)

@Composable
private fun Sensores(l: Leitura?, cfg: Config) {
    val t = l?.temperatura
    val h = l?.humidade
    val ar = l?.ar
    val luz = l?.luz
    val pronto = l?.arPronto ?: true
    val arMau = ar != null && pronto && ar > cfg.arMau
    val mosaicos = listOf(
        Mosaico(
            "Temperatura", t?.let { "${decimal(it)} °C" } ?: "--",
            when { t == null -> ""; t < cfg.tempFrio -> "Frio"; t > 26 -> "Quente"; else -> "Confortável" },
            when { t == null -> Cores.textoFraco; t < cfg.tempFrio -> Cores.azul; t > 26 -> Cores.ambarClaro; else -> Cores.verde },
        ),
        Mosaico(
            "Humidade", h?.let { "${it.toInt()} %" } ?: "--",
            when { h == null -> ""; h < 30 -> "Seco"; h > 70 -> "Húmido"; else -> "Normal" },
            if (h != null && (h < 30 || h > 70)) Cores.ambarClaro else Cores.verde,
        ),
        Mosaico(
            "Qualidade do ar", ar?.toString() ?: "--",
            when { ar == null -> ""; !pronto -> "A aquecer"; arMau -> "Mau"; else -> "Bom" },
            when { arMau -> Cores.vermelho; !pronto -> Cores.textoFraco; else -> Cores.verde },
            alerta = arMau,
        ),
        Mosaico(
            "Luz ambiente", luz?.toString() ?: "--",
            when { luz == null -> ""; luz < cfg.ldrEscuro -> "Escuro"; luz > cfg.ldrClaro -> "Claro"; else -> "Penumbra" },
            Cores.ambarClaro,
        ),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        mosaicos.chunked(2).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                linha.forEach { m ->
                    Column(
                        Modifier
                            .weight(1f)
                            .background(Cores.cartao, RoundedCornerShape(16.dp))
                            .then(if (m.alerta) Modifier.border(1.dp, Color(0xFF6B2B2E), RoundedCornerShape(16.dp)) else Modifier)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Text(m.titulo, color = Cores.textoFraco, fontSize = 12.sp)
                        Text(m.valor, color = Cores.texto, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                        Text(m.estado, color = m.cor, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
// Eventos recentes, com filtro e eventos repetidos agrupados (×N)
// ---------------------------------------------------------------------
// evento = o mais recente do grupo; ultimaHora = o mais antigo ja juntado
private data class Grupo(val evento: Evento, val n: Int, val ultimaHora: java.time.Instant = evento.hora)

private fun agrupar(lista: List<Evento>): List<Grupo> {
    val out = mutableListOf<Grupo>()
    for (e in lista) {
        val ult = out.lastOrNull()
        // So junta o mesmo evento se aconteceu pouco tempo depois (ate 10 min do anterior do grupo)
        val perto = ult != null && java.time.Duration.between(e.hora, ult.ultimaHora).abs().toMinutes() <= 10
        if (ult != null && ult.evento.txt == e.txt && perto) out[out.size - 1] = ult.copy(n = ult.n + 1, ultimaHora = e.hora)
        else out.add(Grupo(e, 1))
    }
    return out
}

@Composable
private fun Eventos(eventos: List<Evento>) {
    var filtro by rememberSaveable { mutableStateOf("todos") }
    var todos by rememberSaveable { mutableStateOf(false) }
    val opcoes = listOf("todos" to "Todos", "alerta" to "Alertas", "presenca" to "Presença", "comando" to "Lâmpada")
    val cores = mapOf("alerta" to Cores.vermelho, "presenca" to Cores.ambar, "comando" to Cores.azul)

    val grupos = agrupar(eventos.filter { filtro == "todos" || it.tipo == filtro })
    val mostrar = if (todos) grupos else grupos.take(5)

    Column {
        Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Eventos recentes", color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (grupos.size > 5) {
                TextButton(onClick = { todos = !todos }) {
                    Text(if (todos) "Ver menos" else "Ver todos", color = Cores.ambar, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            opcoes.forEach { (id, nome) ->
                val sel = filtro == id
                Box(
                    Modifier
                        .height(34.dp)
                        .background(if (sel) Cores.ambar else Color.Transparent, RoundedCornerShape(999.dp))
                        .border(1.dp, if (sel) Cores.ambar else Color(0xFF343944), RoundedCornerShape(999.dp))
                        .clicavel { filtro = id }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(nome, color = if (sel) Cores.ambarEscuro else Cores.textoMedio, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (mostrar.isEmpty()) {
            Text("Sem eventos deste tipo.", color = Cores.textoFraco, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        }
        mostrar.forEach { g ->
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(cores[g.evento.tipo] ?: Cores.textoFraco, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(formatoHora.format(g.evento.hora), color = Cores.textoFraco, fontSize = 13.sp, modifier = Modifier.width(44.dp))
                Text(g.evento.txt, color = Cores.texto, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (g.n > 1) {
                    Text(
                        "×${g.n}", color = Cores.textoMedio, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(Cores.cinzaBotao, RoundedCornerShape(999.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
