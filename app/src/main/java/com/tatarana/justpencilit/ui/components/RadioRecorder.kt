package com.tatarana.justpencilit.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tatarana.justpencilit.data.NotebookColor
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import com.tatarana.justpencilit.ui.theme.RecRed

/**
 * O gatilho de gravar, desenhado como rádio-gravador retrô — o mesmo
 * conceito do RadioRecorderButton do iPad (contorno grosso, sombra dura,
 * luzinha vermelha piscando devagar), redesenhado pra ficar no alcance do
 * polegar, embaixo da tela.
 */
@Composable
fun RadioRecorderButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val blink = rememberInfiniteTransition(label = "blink")
    val ledAlpha by blink.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "led",
    )
    val body = NotebookColor.BLUE.color

    Column(
        modifier.clickable(onClickLabel = "Gravar ideia", role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(width = 172.dp, height = 112.dp)) {
            val stroke = 3.dp.toPx()
            val shadow = 5.dp.toPx()
            val w = size.width - shadow
            val top = size.height * 0.18f
            val h = size.height - top - shadow
            val corner = CornerRadius(14.dp.toPx())

            // alça
            drawRoundRect(
                Ink,
                topLeft = Offset(w * 0.28f, stroke),
                size = Size(w * 0.44f, top * 1.6f),
                cornerRadius = CornerRadius(top),
                style = Stroke(stroke * 1.4f),
            )
            // sombra dura + corpo + contorno
            drawRoundRect(Ink, topLeft = Offset(shadow, top + shadow), size = Size(w, h), cornerRadius = corner)
            drawRoundRect(body, topLeft = Offset(0f, top), size = Size(w, h), cornerRadius = corner)
            drawRoundRect(Ink, topLeft = Offset(0f, top), size = Size(w, h), cornerRadius = corner, style = Stroke(stroke))

            // alto-falantes
            val speakerR = h * 0.32f
            val cy = top + h * 0.56f
            for (cx in listOf(w * 0.22f, w * 0.78f)) {
                val c = Offset(cx, cy)
                drawCircle(Ink, speakerR, c)
                drawCircle(Paper, speakerR * 0.62f, c, style = Stroke(stroke * 0.8f))
                drawCircle(Paper, speakerR * 0.18f, c)
            }
            // janelinha da fita no meio
            drawRoundRect(
                Paper,
                topLeft = Offset(w * 0.39f, cy - h * 0.16f),
                size = Size(w * 0.22f, h * 0.32f),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawRoundRect(
                Ink,
                topLeft = Offset(w * 0.39f, cy - h * 0.16f),
                size = Size(w * 0.22f, h * 0.32f),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(stroke * 0.8f),
            )
            // luz de REC
            val led = Offset(w * 0.5f, top + h * 0.16f)
            drawCircle(RecRed.copy(alpha = ledAlpha), 5.dp.toPx(), led)
            drawCircle(Ink, 5.dp.toPx(), led, style = Stroke(stroke * 0.6f))
        }
        Text("Gravar ideia", style = MaterialTheme.typography.titleMedium)
    }
}
