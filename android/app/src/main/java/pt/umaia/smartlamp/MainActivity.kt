package pt.umaia.smartlamp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import pt.umaia.smartlamp.ui.AppViewModel
import pt.umaia.smartlamp.ui.ControloScreen
import pt.umaia.smartlamp.ui.Cores
import pt.umaia.smartlamp.ui.DefinicoesScreen
import pt.umaia.smartlamp.ui.Ecra
import pt.umaia.smartlamp.ui.EstatisticasScreen
import pt.umaia.smartlamp.ui.Icones
import pt.umaia.smartlamp.ui.InicioScreen
import pt.umaia.smartlamp.ui.clicavel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Cores.ambar,
                    background = Cores.fundo,
                    surface = Cores.cartao,
                    onBackground = Cores.texto,
                    onSurface = Cores.texto,
                ),
            ) {
                App()
            }
        }
    }
}

@Composable
fun App(vm: AppViewModel = viewModel()) {
    Column(Modifier.fillMaxSize().background(Cores.fundo)) {
        Box(Modifier.weight(1f)) {
            // Os 4 ecras lado a lado: da para deslizar para os lados ou carregar nos icones.
            // Cada ecra tem o seu scroll vertical.
            val pager = rememberPagerState(initialPage = vm.ecra.ordinal) { Ecra.entries.size }
            LaunchedEffect(vm.ecra) {
                if (pager.targetPage != vm.ecra.ordinal) pager.animateScrollToPage(vm.ecra.ordinal)
            }
            LaunchedEffect(pager.settledPage) { vm.ecra = Ecra.entries[pager.settledPage] }

            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { pagina ->
                val ecraDaPagina = Ecra.entries[pagina]
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        // As Estatisticas cabem no ecra, os outros tem scroll
                        .then(if (ecraDaPagina == Ecra.ESTATISTICAS) Modifier else Modifier.verticalScroll(rememberScrollState()))
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = if (ecraDaPagina == Ecra.ESTATISTICAS) 12.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (ecraDaPagina) {
                        Ecra.INICIO -> InicioScreen(vm)
                        Ecra.CONTROLO -> ControloScreen(vm)
                        Ecra.ESTATISTICAS -> EstatisticasScreen(vm)
                        Ecra.DEFINICOES -> DefinicoesScreen(vm)
                    }
                }
            }
            // Botao "Aplicar" das Definicoes, fixo em baixo: so aparece quando ha alteracoes
            if (vm.ecra == Ecra.DEFINICOES && (vm.editados.isNotEmpty() || vm.faseConfig != null)) {
                val feito = vm.faseConfig == "feito"
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 16.dp)
                        .height(48.dp)
                        .shadow(12.dp, RoundedCornerShape(10.dp))
                        .background(if (feito) Cores.verdeFundo else Cores.ambar, RoundedCornerShape(10.dp))
                        .clicavel { vm.aplicarConfig() }
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when (vm.faseConfig) { "a_aplicar" -> "A aplicar…"; "feito" -> "Aplicado"; else -> "Aplicar" },
                        color = if (feito) Cores.verde else Cores.ambarEscuro, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            // Mensagem curta por cima da barra ("A aplicar…", "Aplicado", erros)
            vm.toast?.let {
                Text(
                    it,
                    color = Cores.fundo, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 20.dp)
                        .shadow(12.dp, RoundedCornerShape(999.dp))
                        .background(Cores.texto, RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        BarraNavegacao(vm)
    }
}

@Composable
private fun BarraNavegacao(vm: AppViewModel) {
    val itens = listOf(
        Triple(Ecra.INICIO, Icones.inicio, "Início"),
        Triple(Ecra.CONTROLO, Icones.controlo, "Painel"),
        Triple(Ecra.ESTATISTICAS, Icones.estatisticas, "Estatísticas"),
        Triple(Ecra.DEFINICOES, Icones.definicoes, "Definições"),
    )
    Column(Modifier.background(Cores.barra).navigationBarsPadding()) {
        HorizontalDivider(color = Cores.borda)
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)) {
            itens.forEach { (ecra, icone, nome) ->
                Box(
                    Modifier.weight(1f).height(50.dp).clicavel { vm.ecra = ecra },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icone, contentDescription = nome,
                        tint = if (vm.ecra == ecra) Cores.ambar else Cores.textoFraco,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}
