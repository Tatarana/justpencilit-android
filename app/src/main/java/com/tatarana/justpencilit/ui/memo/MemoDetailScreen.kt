package com.tatarana.justpencilit.ui.memo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tatarana.justpencilit.audio.MemoPlayer
import com.tatarana.justpencilit.data.AudioMemo
import com.tatarana.justpencilit.data.SnapshotSection
import com.tatarana.justpencilit.data.SyncState
import com.tatarana.justpencilit.data.TranscriptionStatus
import com.tatarana.justpencilit.ui.components.CassetteCover
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.components.formatDuration
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import kotlinx.coroutines.delay

/** Uma fita: ouvir, ler a transcrição (quando o iPad devolver), renomear, etiquetar, apagar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoDetailScreen(
    onBack: () -> Unit,
    viewModel: MemoDetailViewModel = viewModel(factory = MemoDetailViewModel.Factory),
) {
    val memo by viewModel.memo.collectAsStateWithLifecycle()
    val sections by viewModel.sections.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Paper,
        topBar = {
            TopAppBar(
                title = { Text("Fita", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    IconButton(onClick = { renaming = true }, enabled = memo != null) {
                        Icon(Icons.Default.Edit, contentDescription = "Renomear")
                    }
                    IconButton(onClick = { confirmDelete = true }, enabled = memo != null) {
                        Icon(Icons.Default.Delete, contentDescription = "Apagar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
    ) { padding ->
        val current = memo
        if (current == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding), contentAlignment = Alignment.Center
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CassetteCover(current, Modifier.fillMaxWidth())
            PlayerCard(current, viewModel)
            SectionCard(current, sections, onTag = viewModel::tag)
            TranscriptCard(current)
        }
    }

    val current = memo
    if (renaming && current != null) {
        RenameDialog(
            initial = current.title,
            onDismiss = { renaming = false },
            onConfirm = { viewModel.rename(it); renaming = false },
        )
    }
    if (confirmDelete && current != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Apagar esta fita?") },
            text = {
                Text(
                    if (current.syncState == SyncState.LOCAL_ONLY)
                        "Ela ainda não foi pro iPad — o áudio some de vez."
                    else
                        "Apaga só do celular. A cópia que já está no iPad continua lá."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete(onBack) }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun PlayerCard(memo: AudioMemo, viewModel: MemoDetailViewModel) {
    val player = remember(memo.audioFileName) { MemoPlayer(viewModel.audioFile(memo)) }
    var isPlaying by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    DisposableEffect(player) { onDispose { player.release() } }
    SideEffect { player.onCompletion = { isPlaying = false; progress = 0f } }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            val d = player.durationMs
            progress = if (d > 0) player.positionMs / d.toFloat() else 0f
            delay(100)
        }
    }

    MangaPanel(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(
                onClick = {
                    if (isPlaying) {
                        player.pause(); isPlaying = false
                    } else {
                        isPlaying = player.play()
                    }
                },
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ink, contentColor = Paper),
            ) {
                if (isPlaying) PauseGlyph() else Icon(Icons.Default.PlayArrow, contentDescription = "Tocar")
            }
            Spacer(Modifier.width(8.dp))
            Slider(
                value = progress,
                onValueChange = { progress = it; player.seekTo(it) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(formatDuration(memo.durationMs), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** O ícone de pausa não vem no pacote básico de ícones — duas barrinhas resolvem. */
@Composable
private fun PauseGlyph() {
    Canvas(Modifier.size(18.dp)) {
        val bar = size.width * 0.3f
        drawRect(Paper, topLeft = Offset(size.width * 0.12f, 0f), size = Size(bar, size.height))
        drawRect(Paper, topLeft = Offset(size.width * 0.58f, 0f), size = Size(bar, size.height))
    }
}

@Composable
private fun SectionCard(memo: AudioMemo, sections: List<SnapshotSection>, onTag: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = sections.firstOrNull { it.id == memo.sectionId }?.displayName
        ?: if (memo.sectionId != null) "Seção do iPad" else "Sem etiqueta"

    MangaPanel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text("Etiqueta", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            if (sections.isEmpty()) {
                Text(
                    "Os cadernos do iPad aparecem aqui depois da primeira sincronização. " +
                        "Aí dá pra etiquetar a fita com uma seção, como no iPad.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Box {
                    OutlinedButton(onClick = { open = true }) { Text(label) }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(text = { Text("Sem etiqueta") }, onClick = { onTag(null); open = false })
                        sections.forEach { section ->
                            DropdownMenuItem(
                                text = { Text(section.displayName) },
                                onClick = { onTag(section.id); open = false },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranscriptCard(memo: AudioMemo) {
    MangaPanel(Modifier.fillMaxWidth(), halftone = memo.transcriptionStatus != TranscriptionStatus.DONE) {
        Column(Modifier.padding(14.dp)) {
            Text("Transcrição", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            val body = when (memo.transcriptionStatus) {
                TranscriptionStatus.DONE -> memo.transcript.orEmpty()
                TranscriptionStatus.FAILED ->
                    "O iPad tentou transcrever e não conseguiu. Dá pra tentar de novo por lá."
                TranscriptionStatus.TRANSCRIBING -> "O iPad está transcrevendo esta fita…"
                TranscriptionStatus.PENDING ->
                    if (memo.syncState == SyncState.LOCAL_ONLY)
                        "Quem transcreve é o iPad, no próprio aparelho. Assim que esta fita chegar lá, " +
                            "o texto volta pra cá na sincronização seguinte."
                    else
                        "Já está no iPad, na fila pra transcrever."
            }
            Text(body, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renomear fita") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
