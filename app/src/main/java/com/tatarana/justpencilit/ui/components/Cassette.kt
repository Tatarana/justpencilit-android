package com.tatarana.justpencilit.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tatarana.justpencilit.data.AudioMemo
import com.tatarana.justpencilit.data.SyncState
import com.tatarana.justpencilit.data.TranscriptionStatus
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import kotlin.math.cos
import kotlin.math.sin

/**
 * Uma fita na fitoteca — mesma linguagem da AudioMemoCoverView do iPad:
 * corpo colorido com meio-tom, etiqueta creme com o nome, janela com os
 * dois carretéis, e um selo dizendo onde a fita está (no bolso ou no iPad).
 */
@Composable
fun CassetteCover(memo: AudioMemo, modifier: Modifier = Modifier) {
    MangaPanel(
        modifier = modifier.aspectRatio(1.55f),
        color = memo.coverColor.color,
        halftone = true,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            val labelShape = RoundedCornerShape(6.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(labelShape)
                    .background(Paper)
                    .border(2.dp, Ink, labelShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    memo.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CassetteReels(
                Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    formatDuration(memo.durationMs),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                )
                StatusStamp(memo)
            }
        }
    }
}

/** Selinho de status — o que mais importa pro usuário numa caderneta. */
@Composable
private fun StatusStamp(memo: AudioMemo) {
    val text = when {
        memo.transcriptionStatus == TranscriptionStatus.DONE -> "✓ transcrita"
        memo.syncState == SyncState.SYNCED -> "✓ no iPad"
        else -> "⏳ no bolso"
    }
    val shape = RoundedCornerShape(50)
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(shape)
            .background(Paper)
            .border(1.5.dp, Ink, shape)
            .padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

/**
 * A janela da fita com os dois carretéis. [rotation] em graus — a tela de
 * gravação anima isso pra fita "rodar" enquanto grava.
 */
@Composable
fun CassetteReels(modifier: Modifier = Modifier, rotation: Float = 0f) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color = Ink.copy(alpha = 0.85f),
            topLeft = Offset(w * 0.18f, 0f),
            size = Size(w * 0.64f, h),
            cornerRadius = CornerRadius(h / 2),
        )
        val r = h * 0.38f
        for (cx in listOf(w * 0.33f, w * 0.67f)) {
            val c = Offset(cx, h / 2)
            drawCircle(Paper, r, c)
            drawCircle(Ink, r, c, style = Stroke(stroke))
            rotate(rotation, pivot = c) {
                repeat(6) { i ->
                    val a = Math.toRadians(i * 60.0)
                    val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
                    drawLine(Ink, c + dir * (r * 0.35f), c + dir * (r * 0.75f), strokeWidth = stroke)
                }
            }
            drawCircle(Ink, r * 0.22f, c)
        }
    }
}
