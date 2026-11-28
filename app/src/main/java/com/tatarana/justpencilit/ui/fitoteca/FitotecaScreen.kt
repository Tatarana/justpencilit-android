package com.tatarana.justpencilit.ui.fitoteca

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import com.tatarana.justpencilit.ui.components.BuddyCorner
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tatarana.justpencilit.data.NotebookColor
import com.tatarana.justpencilit.ui.components.CassetteCover
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.components.RadioRecorderButton
import com.tatarana.justpencilit.ui.components.halftone
import com.tatarana.justpencilit.ui.recording.RecordingSheet
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import kotlinx.coroutines.launch

/**
 * Tela inicial da caderneta: a fitoteca de bolso. O rádio-gravador fica
 * embaixo, no alcance do polegar — gravar é a ação nº 1 do celular.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FitotecaScreen(
    onOpenMemo: (String) -> Unit,
    onOpenPairing: () -> Unit,
    onOpenShelf: () -> Unit,
    recordRequested: Boolean,
    onRecordRequestConsumed: () -> Unit,
    viewModel: FitotecaViewModel = viewModel(factory = FitotecaViewModel.Factory),
) {
    val memos by viewModel.memos.collectAsStateWithLifecycle()
    val pendingMemos by viewModel.pendingCount.collectAsStateWithLifecycle()
    val pendingShares by viewModel.pendingShares.collectAsStateWithLifecycle()
    val pending = pendingMemos + pendingShares
    val recording by viewModel.recording.collectAsStateWithLifecycle()
    val isPaired by viewModel.isPaired.collectAsStateWithLifecycle()
    var savedCount by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun startNow() {
        if (!viewModel.startRecording()) {
            scope.launch { snackbar.showSnackbar("Não consegui abrir o microfone.") }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            startNow()
        } else {
            scope.launch {
                snackbar.showSnackbar("Sem o microfone não dá pra gravar — libere nas configurações do Android.")
            }
        }
    }

    fun record() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            startNow()
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(perms.toTypedArray())
        }
    }

    // Pedido vindo do bloco de Configurações rápidas ou do atalho do ícone.
    LaunchedEffect(recordRequested) {
        if (recordRequested) {
            onRecordRequestConsumed()
            record()
        }
    }

    LaunchedEffect(Unit) { viewModel.syncInBackground() }

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Fitoteca", style = MaterialTheme.typography.headlineLarge)
                        Text(
                            "JustPencilIt · caderneta de bolso",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.copy(alpha = 0.6f),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenShelf) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Estante de cadernos")
                    }
                    IconButton(onClick = onOpenPairing) {
                        Icon(Icons.Default.Settings, contentDescription = "Pareamento com o iPad")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .halftone(Ink.copy(alpha = 0.035f), spacing = 14.dp)
        ) {
            Column(Modifier.fillMaxSize()) {
                SyncBanner(
                    isPaired = isPaired,
                    pending = pending,
                    onClick = onOpenPairing,
                )
                if (memos.isEmpty()) {
                    EmptyShelf(Modifier.weight(1f))
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 170.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(memos, key = { it.id }) { memo ->
                            CassetteCover(
                                memo,
                                Modifier
                                    .padding(6.dp)
                                    .clickable { onOpenMemo(memo.id) }
                            )
                        }
                    }
                }
            }
            RadioRecorderButton(
                onClick = ::record,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            )
            // O lapizinho do iPad, espiando do canto: escuta enquanto você
            // grava e comemora cada fita guardada.
            BuddyCorner(
                listening = recording.isRecording,
                celebrateTrigger = savedCount,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 16.dp),
            )
        }
    }

    if (recording.isRecording) {
        RecordingSheet(
            state = recording,
            onSave = {
                viewModel.stopAndSave { memo ->
                    if (memo != null) savedCount++
                    scope.launch {
                        snackbar.showSnackbar(
                            if (memo != null) "Fita guardada. Vai pro iPad na próxima sincronização."
                            else "A gravação ficou vazia e foi descartada."
                        )
                    }
                }
            },
            onDiscard = viewModel::discardRecording,
        )
    }
}

@Composable
private fun SyncBanner(isPaired: Boolean, pending: Int, onClick: () -> Unit) {
    val text = when {
        !isPaired && pending > 0 ->
            "Caderneta ainda não pareada com o iPad. ${plural(pending)} guardado(s) aqui até lá."
        !isPaired -> "Caderneta ainda não pareada com o iPad. Toque pra parear."
        pending > 0 -> "${plural(pending)} esperando pra subir pro iPad. Vai assim que houver internet."
        else -> return
    }
    MangaPanel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
        // Mistura com o papel em vez de translucidez: a sombra dura apareceria por baixo.
        color = NotebookColor.YELLOW.color.copy(alpha = 0.35f).compositeOver(Paper),
        shadow = 3.dp,
    ) {
        Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun plural(n: Int) = if (n == 1) "1 envio" else "$n envios"

@Composable
private fun EmptyShelf(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        MangaPanel(Modifier.padding(32.dp)) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Nenhuma fita ainda", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Teve uma ideia longe do iPad? Toque no rádio aqui embaixo e fale. " +
                        "A fita espera no bolso e vai pro iPad, que transcreve.",
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
