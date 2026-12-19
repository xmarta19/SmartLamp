package pt.umaia.smartlamp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pt.umaia.smartlamp.data.Config
import pt.umaia.smartlamp.data.Painel
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Este ecra nao tem scroll: os graficos dividem entre si a altura que sobra no telemovel
@Composable
fun ColumnScope.EstatisticasScreen(vm: AppViewModel) {
    Titulo("Estatísticas", Modifier.padding(bottom = 10.dp))

    Segmentos(
        opcoes = listOf("24" to "24 horas", "168" to "7 dias", "720" to "30 dias"),
        selecionado = vm.periodoHoras.toString(),
        fundo = Cores.cartao,
    ) { vm.escolherPeriodo(it.toInt()) }

    val p = vm.painelPeriodo
    if (p == null) {
        Text(
            if (vm.aCarregarPeriodo) "A calcular…" else "Sem dados.",
            color = Cores.textoFraco, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp),
        )
        return
    }
    val cfg = vm.estado?.config ?: Config()

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Numero(duracao(p.resumo.ligadaSeg), "Ligada", Cores.ambar, Modifier.weight(1f))
        Numero(p.resumo.presencas.toString(), "Presenças", Cores.texto, Modifier.weight(1f))
        Numero(p.resumo.alertas.toString(), "Alertas", Cores.vermelho, Modifier.weight(1f))
    }

    // Temperatura
    GraficoCartao(
        modifier = Modifier.weight(1f),
        titulo = "Temperatura",
        direita = p.resumo.mediaTemp?.let { "média" to "${decimal(it)} °C" },
        corDireita = Cores.texto,
        legendas = legendasEixo(p, vm.periodoHoras),
    ) {
        GraficoLinha(p.serie.map { it.temperatura?.toFloat() }, Cores.azul, null)
    }

    // Qualidade do ar com a linha do limite
    GraficoCartao(
        modifier = Modifier.weight(1f),
        titulo = "Qualidade do ar",
        direita = "limite" to cfg.arMau.toString(),
        corDireita = Cores.vermelho,
        legendas = legendasEixo(p, vm.periodoHoras),
    ) {
        GraficoLinha(p.serie.map { it.ar?.toFloat() }, Cores.verde, cfg.arMau.toFloat())
    }

    // Presencas por hora do dia
    GraficoCartao(
        modifier = Modifier.weight(1f),
        titulo = "Presenças por hora",
        direita = null,
        corDireita = Cores.texto,
        legendas = listOf("00h", "06h", "12h", "18h", "24h"),
    ) {
        GraficoBarras(p.presencasPorHora)
    }
}

@Composable
private fun Numero(valor: String, legenda: String, cor: Color, modifier: Modifier) {
    Column(modifier.background(Cores.cartao, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(valor, color = cor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(legenda, color = Cores.textoFraco, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun GraficoCartao(
    modifier: Modifier,
    titulo: String,
    direita: Pair<String, String>?,
    corDireita: Color,
    legendas: List<String>,
    grafico: @Composable () -> Unit,
) {
    Cartao(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text(titulo, color = Cores.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (direita != null) {
                    Text(
                        buildAnnotatedString {
                            append(direita.first + " ")
                            withStyle(SpanStyle(color = corDireita, fontWeight = FontWeight.Bold)) { append(direita.second) }
                        },
                        color = Cores.textoFraco, fontSize = 12.sp,
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { grafico() }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                legendas.forEach { Text(it, color = Cores.textoFraco, fontSize = 11.sp) }
            }
        }
    }
}

// Legendas do eixo X: horas (24 h) ou dias (7 e 30 dias)
private fun legendasEixo(p: Painel, horas: Int): List<String> {
    if (p.serie.isEmpty()) return emptyList()
    val zona = ZoneId.systemDefault()
    val fmt = if (horas <= 24) DateTimeFormatter.ofPattern("HH'h'") else DateTimeFormatter.ofPattern("d/M", Locale.forLanguageTag("pt-PT"))
    val n = p.serie.size
    return listOf(0, n / 4, n / 2, 3 * n / 4, n - 1).map { fmt.withZone(zona).format(p.serie[it].hora) }
}

// Linha com area por baixo; os buracos (sem dados) partem a linha
@Composable
private fun GraficoLinha(valores: List<Float?>, cor: Color, limite: Float?) {
    val existentes = valores.filterNotNull() + listOfNotNull(limite)
    if (valores.filterNotNull().isEmpty()) {
        Text("Ainda sem leituras neste período.", color = Cores.textoFraco, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        return
    }
    val min = existentes.min()
    val max = existentes.max()
    val folga = ((max - min) * 0.15f).coerceAtLeast(0.5f)
    val lo = min - folga
    val hi = max + folga

    Canvas(Modifier.fillMaxSize()) {
        val passo = if (valores.size > 1) size.width / (valores.size - 1) else size.width
        fun y(v: Float) = size.height - (v - lo) / (hi - lo) * size.height

        // Divide em troços continuos
        val trocos = mutableListOf<MutableList<Offset>>()
        valores.forEachIndexed { i, v ->
            if (v == null) {
                if (trocos.lastOrNull()?.isNotEmpty() == true) trocos.add(mutableListOf())
            } else {
                if (trocos.isEmpty()) trocos.add(mutableListOf())
                trocos.last().add(Offset(i * passo, y(v)))
            }
        }
        trocos.filter { it.isNotEmpty() }.forEach { pts ->
            val area = Path().apply {
                moveTo(pts.first().x, size.height)
                pts.forEach { lineTo(it.x, it.y) }
                lineTo(pts.last().x, size.height)
                close()
            }
            drawPath(area, cor.copy(alpha = 0.14f))
            val linha = Path().apply {
                moveTo(pts.first().x, pts.first().y)
                pts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            if (pts.size == 1) drawCircle(cor, 3.dp.toPx(), pts.first())
            else drawPath(linha, cor, style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round))
        }
        if (limite != null) {
            drawLine(
                Cores.vermelho, Offset(0f, y(limite)), Offset(size.width, y(limite)),
                strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
            )
        }
    }
}

@Composable
private fun GraficoBarras(valores: List<Int>) {
    val max = (valores.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(Modifier.fillMaxSize()) {
        val largura = size.width / valores.size
        valores.forEachIndexed { i, v ->
            val h = v.toFloat() / max * (size.height - 4.dp.toPx())
            if (h > 0f) {
                drawRoundRect(
                    Cores.ambar,
                    topLeft = Offset(i * largura + largura * 0.15f, size.height - h),
                    size = Size(largura * 0.7f, h),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
    }
}
