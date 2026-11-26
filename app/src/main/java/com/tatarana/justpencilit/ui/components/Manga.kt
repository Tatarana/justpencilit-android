package com.tatarana.justpencilit.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tatarana.justpencilit.ui.theme.Ink
import com.tatarana.justpencilit.ui.theme.Paper
import java.util.concurrent.TimeUnit

/**
 * Trama de meio-tom (pontinhos alternados, como impressão de gibi) — a
 * mesma textura das capas de caderno e fitas do iPad.
 */
fun Modifier.halftone(
    dotColor: Color = Ink.copy(alpha = 0.10f),
    spacing: Dp = 7.dp,
    radius: Dp = 1.2.dp,
): Modifier = drawBehind {
    val step = spacing.toPx()
    val r = radius.toPx()
    var y = step / 2
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) step / 2 else step
        while (x < size.width) {
            drawCircle(dotColor, r, Offset(x, y))
            x += step
        }
        y += step * 0.87f
        row++
    }
}

/**
 * O "painel" básico do estilo mangá: contorno grosso, sombra dura (sem
 * blur, só deslocada) e, opcionalmente, meio-tom. Toda superfície de
 * destaque do app é um destes.
 */
@Composable
fun MangaPanel(
    modifier: Modifier = Modifier,
    color: Color = Paper,
    cornerRadius: Dp = 12.dp,
    shadow: Dp = 4.dp,
    borderWidth: Dp = 2.5.dp,
    halftone: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier
            .padding(end = shadow, bottom = shadow)
            .drawBehind {
                drawRoundRect(
                    color = Ink,
                    topLeft = Offset(shadow.toPx(), shadow.toPx()),
                    size = size,
                    cornerRadius = CornerRadius(cornerRadius.toPx()),
                )
            }
            .clip(shape)
            .background(color)
            .then(if (halftone) Modifier.halftone() else Modifier)
            .border(borderWidth, Ink, shape),
        content = content,
    )
}

/** "1:07" — duração de fita. */
fun formatDuration(ms: Long): String {
    val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(ms)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
