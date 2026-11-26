package com.tatarana.justpencilit.ui.recording

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.tatarana.justpencilit.audio.MemoRecorder
import com.tatarana.justpencilit.data.NotebookColor
import com.tatarana.justpencilit.ui.components.CassetteReels
import com.tatarana.justpencilit.ui.components.MangaPanel
import com.tatarana.justpencilit.ui.components.formatDuration
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import com.tatarana.justpencilit.ui.theme.RecRed

private const val METER_BARS = 36

/**
 * Tela de gravação, como a AudioRecordingSheet do iPad: abre JÁ gravando
 * (a ideia escapa rápido), fita rodando, VU-meter reagindo à voz, e dois
 * botões grandes. Não fecha arrastando — só por "Guardar" ou "Descartar",
 * pra ninguém perder uma ideia com um gesto acidental.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordingSheet(
    state: MemoRecorder.State,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden },
    )
    var confirmDiscard by remember { mutableStateOf(false) }

    val levels = remember { mutableStateListOf<Float>().apply { repeat(METER_BARS) { add(0f) } } }
    LaunchedEffect(state.elapsedMs) {
        levels.removeAt(0)
        levels.add(state.level)
    }

    val transition = rememberInfiniteTransition(label = "tape")
    val reelRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "reels",
    )
    val recAlpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "rec",
    )

    ModalBottomSheet(
        onDismissRequest = { /* de propósito: só fecha pelos botões */ },
        sheetState = sheetState,
        containerColor = Paper,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(12.dp)) { drawCircle(RecRed.copy(alpha = recAlpha)) }
                Spacer(Modifier.width(8.dp))
                Text("Gravando…", style = MaterialTheme.typography.titleLarge)
            }
            Text(formatDuration(state.elapsedMs), style = MaterialTheme.typography.displayMedium)
            Spacer(Modifier.height(12.dp))

            MangaPanel(
                modifier = Modifier.fillMaxWidth(0.8f),
                color = NotebookColor.RED.color,
                halftone = true,
            ) {
                CassetteReels(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(vertical = 10.dp),
                    rotation = reelRotation,
                )
            }
            Spacer(Modifier.height(16.dp))

            MangaPanel(Modifier.fillMaxWidth(), shadow = 3.dp) {
                VuMeter(
                    levels,
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(12.dp)
                )
            }
            Spacer(Modifier.height(24.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { if (state.elapsedMs > 3_000) confirmDiscard = true else onDiscard() },
                    modifier = Modifier.weight(1f),
                ) { Text("Descartar") }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Paper),
                ) { Text("Guardar fita") }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Descartar esta gravação?") },
            text = { Text("O áudio é apagado e não dá pra recuperar.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onDiscard() }) { Text("Descartar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Continuar gravando") }
            },
        )
    }
}

/** Barras de volume rolando da direita pra esquerda, centradas na linha do meio. */
@Composable
private fun VuMeter(levels: List<Float>, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val slot = size.width / levels.size
            val barWidth = slot * 0.6f
            levels.forEachIndexed { i, level ->
                val h = size.height * level.coerceAtLeast(0.06f)
                drawRoundRect(
                    Ink,
                    topLeft = Offset(i * slot + (slot - barWidth) / 2, (size.height - h) / 2),
                    size = Size(barWidth, h),
                    cornerRadius = CornerRadius(barWidth / 2),
                )
            }
        }
    }
}
