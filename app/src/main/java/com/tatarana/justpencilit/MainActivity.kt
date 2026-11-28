package com.tatarana.justpencilit

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tatarana.justpencilit.ui.fitoteca.FitotecaScreen
import com.tatarana.justpencilit.ui.memo.MemoDetailScreen
import com.tatarana.justpencilit.ui.memo.MemoDetailViewModel
import com.tatarana.justpencilit.ui.about.AboutScreen
import com.tatarana.justpencilit.ui.pairing.PairingScreen
import com.tatarana.justpencilit.ui.shelf.NotebookScreen
import com.tatarana.justpencilit.ui.shelf.NotebookViewModel
import com.tatarana.justpencilit.ui.shelf.PageViewerScreen
import com.tatarana.justpencilit.ui.shelf.ShelfGate
import com.tatarana.justpencilit.ui.shelf.ShelfScreen
import com.tatarana.justpencilit.ui.theme.JustPencilItTheme

// FragmentActivity (e não ComponentActivity) porque o BiometricPrompt da
// trava da estante precisa dela. Para o Compose, dá no mesmo.
class MainActivity : FragmentActivity() {

    /** Um pedido de "gravar agora" vindo do bloco rápido ou do atalho, ainda não atendido. */
    private var recordRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Barras do sistema sempre com ícones escuros: o fundo é papel creme
        // mesmo com o celular em modo escuro.
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)

        // Ao recriar (ex: girar a tela) o intent original continua aqui —
        // sem esse cuidado, cada rotação começaria uma gravação nova.
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            JustPencilItTheme {
                AppNavHost(
                    recordRequested = recordRequested,
                    onRecordRequestConsumed = { recordRequested = false },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Saiu da tela: a estante tranca de novo (se a trava estiver ligada).
        // Girar a tela também passa por aqui, e aí não é pra trancar.
        if (!isChangingConfigurations) appContainer.shelfLock.lock()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_RECORD) recordRequested = true
    }

    companion object {
        const val ACTION_RECORD = "com.tatarana.justpencilit.action.RECORD"
    }
}

private object Routes {
    const val FITOTECA = "fitoteca"
    const val MEMO = "memo/{${MemoDetailViewModel.ARG_MEMO_ID}}"
    const val PAIRING = "pareamento"
    const val ABOUT = "sobre"
    const val SHELF = "estante"
    const val NOTEBOOK = "estante/{${NotebookViewModel.ARG_NOTEBOOK_ID}}"
    const val PAGE = "estante/{${NotebookViewModel.ARG_NOTEBOOK_ID}}/{${NotebookViewModel.ARG_PAGE_ID}}"
    fun notebook(id: String) = "estante/$id"
    fun page(notebookId: String, pageId: String) = "estante/$notebookId/$pageId"
    fun memo(id: String) = "memo/$id"
}

@Composable
private fun AppNavHost(recordRequested: Boolean, onRecordRequestConsumed: () -> Unit) {
    val nav = rememberNavController()

    // Pedido de gravar com outra tela aberta: volta pra fitoteca, que atende.
    LaunchedEffect(recordRequested) {
        if (recordRequested) nav.popBackStack(Routes.FITOTECA, inclusive = false)
    }

    NavHost(navController = nav, startDestination = Routes.FITOTECA) {
        composable(Routes.FITOTECA) {
            FitotecaScreen(
                onOpenMemo = { nav.navigate(Routes.memo(it)) },
                onOpenPairing = { nav.navigate(Routes.PAIRING) },
                onOpenShelf = { nav.navigate(Routes.SHELF) },
                recordRequested = recordRequested,
                onRecordRequestConsumed = onRecordRequestConsumed,
            )
        }
        composable(
            Routes.MEMO,
            arguments = listOf(navArgument(MemoDetailViewModel.ARG_MEMO_ID) { type = NavType.StringType }),
        ) {
            MemoDetailScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.PAIRING) {
            PairingScreen(onBack = { nav.popBackStack() }, onOpenAbout = { nav.navigate(Routes.ABOUT) })
        }
        composable(Routes.ABOUT) {
            AboutScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.SHELF) {
            ShelfGate {
                ShelfScreen(
                onBack = { nav.popBackStack() },
                onOpenNotebook = { nav.navigate(Routes.notebook(it)) },
                onOpenPage = { notebookId, pageId -> nav.navigate(Routes.page(notebookId, pageId)) },
                )
            }
        }
        composable(
            Routes.NOTEBOOK,
            arguments = listOf(navArgument(NotebookViewModel.ARG_NOTEBOOK_ID) { type = NavType.StringType }),
        ) { entry ->
            val notebookId = entry.arguments?.getString(NotebookViewModel.ARG_NOTEBOOK_ID).orEmpty()
            ShelfGate {
                NotebookScreen(
                    onBack = { nav.popBackStack() },
                    onOpenPage = { nav.navigate(Routes.page(notebookId, it)) },
                )
            }
        }
        composable(
            Routes.PAGE,
            arguments = listOf(
                navArgument(NotebookViewModel.ARG_NOTEBOOK_ID) { type = NavType.StringType },
                navArgument(NotebookViewModel.ARG_PAGE_ID) { type = NavType.StringType },
            ),
        ) { entry ->
            ShelfGate {
                PageViewerScreen(
                    startPageId = entry.arguments?.getString(NotebookViewModel.ARG_PAGE_ID).orEmpty(),
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
