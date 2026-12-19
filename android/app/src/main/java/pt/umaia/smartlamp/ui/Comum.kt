package pt.umaia.smartlamp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.Instant

// ---------------------------------------------------------------------
// Cores das maquetes
// ---------------------------------------------------------------------
object Cores {
    val fundo = Color(0xFF121418)
    val cartao = Color(0xFF1D2027)
    val barra = Color(0xFF181B21)
    val borda = Color(0xFF262A32)
    val texto = Color(0xFFF2F3F5)
    val textoFraco = Color(0xFFA3A9B4)
    val textoMedio = Color(0xFFC9CDD4)
    val ambar = Color(0xFFF5B841)
    val ambarEscuro = Color(0xFF2A1E05)
    val ambarFundo = Color(0xFF3A2E14)
    val ambarClaro = Color(0xFFF5C76B)
    val cinzaBotao = Color(0xFF2A2E37)
    val verde = Color(0xFF7EE2A8)
    val verdeForte = Color(0xFF3DD68C)
    val verdeFundo = Color(0xFF1C2A22)
    val vermelho = Color(0xFFFF9B9B)
    val vermelhoForte = Color(0xFFFF6B6B)
    val vermelhoFundo = Color(0xFF3A1D1F)
    val vermelhoTexto = Color(0xFFFFB4B4)
    val azul = Color(0xFF7CC4FF)
    val azulFundo = Color(0xFF1B2A3A)
    val roxo = Color(0xFFC4B5FD)
    val roxoFundo = Color(0xFF2A2440)
}

// ---------------------------------------------------------------------
// Icones: os mesmos desenhos SVG das maquetes (traco, sem preenchimento)
// ---------------------------------------------------------------------
fun circulo(cx: Float, cy: Float, r: Float) =
    "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

fun icone(nome: String, vararg caminhos: String): ImageVector {
    val b = ImageVector.Builder(nome, 24.dp, 24.dp, 24f, 24f)
    caminhos.forEach { d ->
        b.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return b.build()
}

object Icones {
    val inicio = icone("inicio", "M3 11 12 4l9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val controlo = icone("controlo", "M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6")
    val estatisticas = icone("estatisticas", "M3 3v18h18M8 17v-5M13 17V8M18 17v-9")
    val definicoes = icone(
        "definicoes", circulo(12f, 12f, 3f),
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )
    val lampada = icone("lampada", "M9 18h6M10 21h4M12 3a6 6 0 0 0-4 10.5c.6.6 1 1.4 1 2.5h6c0-1.1.4-1.9 1-2.5A6 6 0 0 0 12 3z")
    val aviso = icone("aviso", "M12 9v4M12 17h.01M10.3 3.9 2.4 18a2 2 0 0 0 1.7 3h15.8a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z")
    val pessoa = icone("pessoa", circulo(12f, 5f, 2f), "m9 20 3-6 3 6M6 10l6-2 6 2M12 8v6")
    val som = icone("som", "M11 5 6 9H2v6h4l5 4zM15.5 8.5a5 5 0 0 1 0 7M19 5a10 10 0 0 1 0 14")
    val semRede = icone("semRede", "M2 2l20 20M8.5 16.5a5 5 0 0 1 7 0M2 8.8a15 15 0 0 1 4.2-2.7M10.7 5.1A15 15 0 0 1 22 8.8M5 12.6a10 10 0 0 1 5.2-2.5M12 20h.01")
    val termometro = icone("termometro", "M14 14.8V4a2 2 0 0 0-4 0v10.8a4 4 0 1 0 4 0z")
    val vento = icone("vento", "M3 8h11a3 3 0 1 0-3-3M3 12h15a3 3 0 1 1-3 3M3 16h7")
    val lua = icone("lua", "M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z")
    val sol = icone("sol", circulo(12f, 12f, 4f), "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4")
    val relogio = icone("relogio", circulo(12f, 13f, 8f), "M12 9v4l2 2M9 2h6")
    val nuvem = icone("nuvem", "M17.5 19H8a6 6 0 1 1 5.7-7.9A4.5 4.5 0 1 1 17.5 19z")
}

// ---------------------------------------------------------------------
// Pecas que se repetem
// ---------------------------------------------------------------------
@Composable
fun Titulo(texto: String, modifier: Modifier = Modifier) {
    Text(texto, modifier = modifier, color = Cores.texto, fontSize = 28.sp, fontWeight = FontWeight.Bold)
}

// Pilula "Online · ha 5 s" / "Offline"
@Composable
fun PilulaLigacao(online: Boolean, ultima: Instant?) {
    val (fundo, texto, ponto) = if (online)
        Triple(Cores.verdeFundo, Cores.verde, Cores.verdeForte)
    else
        Triple(Cores.vermelhoFundo, Cores.vermelhoTexto, Cores.vermelhoForte)
    val legenda = (if (online) "Online" else "Offline") + (ultima?.let { " · ${haQuanto(it)}" } ?: "")
    Row(
        Modifier.background(fundo, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(ponto, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(legenda, color = texto, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Cabecalho(titulo: String, online: Boolean?, ultima: Instant?) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Titulo(titulo)
        if (online != null) PilulaLigacao(online, ultima)
    }
}

@Composable
fun Cartao(modifier: Modifier = Modifier, raio: Int = 16, conteudo: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().background(Cores.cartao, RoundedCornerShape(raio.dp))) { conteudo() }
}

@Composable
fun Faixa(icone: ImageVector, fundo: Color, cor: Color, conteudo: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(fundo, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column { conteudo() }
    }
}

// ---------------------------------------------------------------------
// Formatacao
// ---------------------------------------------------------------------
fun haQuanto(t: Instant): String {
    val s = Duration.between(t, Instant.now()).seconds.coerceAtLeast(0)
    return when {
        s < 60 -> "há $s s"
        s < 3600 -> "há ${s / 60} min"
        s < 86400 -> "há ${s / 3600} h"
        else -> "há ${s / 86400} d"
    }
}

fun duracao(seg: Long): String {
    val h = seg / 3600
    val m = (seg % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

fun decimal(v: Double, casas: Int = 1): String = String.format(java.util.Locale.forLanguageTag("pt-PT"), "%.${casas}f", v)

fun percentagem(brilho255: Int): Int = (brilho255 * 100 + 127) / 255

fun Modifier.clicavel(ativo: Boolean = true, acao: () -> Unit): Modifier = this.clickable(enabled = ativo, onClick = acao)
