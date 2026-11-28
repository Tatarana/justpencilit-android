package com.tatarana.justpencilit.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tatarana.justpencilit.ui.theme.Ink
import kotlinx.coroutines.delay
import kotlin.random.Random

/** O humor do lápis — o mesmo conjunto do mascote do iPad. */
enum class BuddyMood { IDLE, GREETING, CELEBRATING, SAD, CURIOUS, LISTENING }

private val Eraser = Color(0xFFFF6FA5)
private val BodyTop = Color(0xFFFFD60A)
private val BodyBottom = Color(0xFFFF9500)
private val Arm = Color(0xFFFF9500)
private val Wood = Color(0xFFF0CC9E)

/**
 * O lapizinho do JustPencilIt: o mesmo mascote do iPad (corpo amarelo e
 * laranja, borracha rosa, ponta de grafite, bracinhos e carinha), desenhado
 * aqui no Canvas. Pisca, olha em volta, balança devagar e muda de expressão
 * com o [mood]. Puramente decorativo para leitores de tela.
 */
@Composable
fun PencilBuddy(mood: BuddyMood, modifier: Modifier = Modifier, height: Dp = 104.dp) {
    var blinking by remember { mutableStateOf(false) }
    var look by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2400, 5000))
            blinking = true
            delay(120)
            blinking = false
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            look = Offset(Random.nextFloat() * 7f - 3.5f, Random.nextFloat() * 4f - 2f)
            delay(Random.nextLong(1600, 3200))
        }
    }

    val bob by rememberInfiniteTransition(label = "bob").animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val bouncy = spring<Float>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)
    val armAngle by animateFloatAsState(
        when (mood) {
            BuddyMood.IDLE -> 18f
            BuddyMood.GREETING -> -120f
            BuddyMood.CELEBRATING -> -150f
            BuddyMood.SAD -> 34f
            BuddyMood.CURIOUS -> -60f
            BuddyMood.LISTENING -> -100f // mão em concha perto da "orelha"
        },
        bouncy,
        label = "arm",
    )
    val mouth by animateFloatAsState(
        when (mood) {
            BuddyMood.IDLE -> 3f
            BuddyMood.GREETING -> 6f
            BuddyMood.CELEBRATING -> 9f
            BuddyMood.SAD -> -6f
            BuddyMood.CURIOUS -> 2f
            BuddyMood.LISTENING -> 5f
        },
        bouncy,
        label = "mouth",
    )
    val bounce by animateFloatAsState(
        when (mood) {
            BuddyMood.CELEBRATING -> -14f
            BuddyMood.GREETING -> -8f
            BuddyMood.SAD -> 3f
            BuddyMood.LISTENING -> -4f
            else -> 0f
        },
        bouncy,
        label = "bounce",
    )
    val tilt by animateFloatAsState(
        if (mood == BuddyMood.CURIOUS || mood == BuddyMood.LISTENING) -8f else 0f,
        bouncy,
        label = "tilt",
    )
    val mouthWidth = when (mood) {
        BuddyMood.CELEBRATING -> 20f
        BuddyMood.SAD -> 12f
        else -> 15f
    }

    Canvas(
        modifier
            .size(width = height * (DESIGN_W / DESIGN_H), height = height)
            .clearAndSetSemantics { },
    ) {
        // Desenho num espaço de 60×130 (as medidas do iPad), escalado para o tamanho pedido.
        val s = size.height / DESIGN_H
        val idleBob = if (mood == BuddyMood.IDLE) bob else 0f
        translate(top = (bounce + idleBob) * s) {
            rotate(tilt, pivot = Offset(size.width / 2, size.height / 2)) {
                drawBuddy(s, armAngle, mouth, mouthWidth, blinking, look)
            }
        }
    }
}

private const val DESIGN_W = 60f
private const val DESIGN_H = 130f
private const val BODY_W = 42f
private const val BODY_H = 84f

private fun DrawScope.drawBuddy(s: Float, armAngle: Float, mouth: Float, mouthWidth: Float, blinking: Boolean, look: Offset) {
    val cx = size.width / 2
    val cy = size.height / 2
    fun p(x: Float, y: Float) = Offset(cx + x * s, cy + y * s)

    // Sombra dura de gibi, deslocada como as capas dos cadernos.
    translate(3 * s, 3 * s) { silhouette(s, cx, cy, Ink) }

    arm(-1f, armAngle, s, cx, cy)
    arm(1f, armAngle, s, cx, cy)

    // Borracha.
    val eraserTopLeft = p(-16f, -(BODY_H / 2 + 16f))
    drawRoundRect(Eraser, eraserTopLeft, Size(32 * s, 16 * s), CornerRadius(8 * s))
    drawRoundRect(Ink, eraserTopLeft, Size(32 * s, 16 * s), CornerRadius(8 * s), style = Stroke(2 * s))

    // Corpo.
    val bodyTopLeft = p(-BODY_W / 2, -BODY_H / 2)
    val bodySize = Size(BODY_W * s, BODY_H * s)
    drawRoundRect(
        Brush.verticalGradient(listOf(BodyTop, BodyBottom), startY = bodyTopLeft.y, endY = bodyTopLeft.y + bodySize.height),
        bodyTopLeft, bodySize, CornerRadius(13 * s),
    )
    drawRoundRect(Ink, bodyTopLeft, bodySize, CornerRadius(13 * s), style = Stroke(2.5f * s))

    // Ponta de madeira e grafite.
    val tip = Path().apply {
        moveTo(cx - 10 * s, cy + BODY_H / 2 * s)
        lineTo(cx + 10 * s, cy + BODY_H / 2 * s)
        lineTo(cx, cy + (BODY_H / 2 + 20) * s)
        close()
    }
    drawPath(tip, Wood)
    drawPath(tip, Ink, style = Stroke(2 * s))
    drawCircle(Ink, 2.5f * s, p(0f, BODY_H / 2 + 21))

    // Olhos.
    val eyeY = -BODY_H * 0.22f - 6f
    for (ex in listOf(-10.5f, 10.5f)) {
        val center = p(ex, eyeY)
        drawCircle(Color.White, 6.5f * s, center)
        drawCircle(Ink, 6.5f * s, center, style = Stroke(1.5f * s))
        if (blinking) {
            drawLine(Ink, Offset(center.x - 4 * s, center.y), Offset(center.x + 4 * s, center.y), 1.6f * s)
        } else {
            drawCircle(Ink, 2.75f * s, Offset(center.x + look.x * s, center.y + look.y * s))
        }
    }

    // Boca: curva para cima é sorriso, para baixo é tristeza.
    val mouthY = eyeY + 13f
    val mouthPath = Path().apply {
        moveTo(cx - mouthWidth / 2 * s, cy + mouthY * s)
        quadraticTo(cx, cy + (mouthY + mouth) * s, cx + mouthWidth / 2 * s, cy + mouthY * s)
    }
    drawPath(mouthPath, Ink, style = Stroke(2.2f * s, cap = StrokeCap.Round))
}

private fun DrawScope.arm(side: Float, angle: Float, s: Float, cx: Float, cy: Float) {
    // Ombro na lateral do corpo; o braço gira em torno dele.
    val shoulder = Offset(cx + side * 21 * s, cy - BODY_H * 0.1f * s)
    rotate(side * angle, pivot = shoulder) {
        val topLeft = Offset(shoulder.x - 4.5f * s, shoulder.y)
        drawRoundRect(Arm, topLeft, Size(9 * s, 30 * s), CornerRadius(4.5f * s))
        drawRoundRect(Ink, topLeft, Size(9 * s, 30 * s), CornerRadius(4.5f * s), style = Stroke(2 * s))
    }
}

private fun DrawScope.silhouette(s: Float, cx: Float, cy: Float, color: Color) {
    drawRoundRect(color, Offset(cx - 16 * s, cy - (BODY_H / 2 + 16) * s), Size(32 * s, 16 * s), CornerRadius(8 * s))
    drawRoundRect(color, Offset(cx - BODY_W / 2 * s, cy - BODY_H / 2 * s), Size(BODY_W * s, BODY_H * s), CornerRadius(13 * s))
    val tip = Path().apply {
        moveTo(cx - 10 * s, cy + BODY_H / 2 * s)
        lineTo(cx + 10 * s, cy + BODY_H / 2 * s)
        lineTo(cx, cy + (BODY_H / 2 + 20) * s)
        close()
    }
    drawPath(tip, color)
}

private val PHRASES = listOf(
    "Teve uma ideia? Aperta o vermelho!",
    "Fala que eu guardo!",
    "Eu levo pro iPad!",
    "Uma ideia por vez!",
    "Bolso cheio de ideias",
    "Psst... grava aí!",
    "O iPad transcreve, eu carrego",
    "Sem medo do microfone!",
)

/**
 * O mascote num canto da tela, com um balão de fala: cumprimenta ao abrir,
 * escuta enquanto você grava ([listening]), comemora a cada fita salva
 * ([celebrateTrigger] muda) e solta uma frase quando é tocado.
 */
@Composable
fun BuddyCorner(
    listening: Boolean,
    celebrateTrigger: Int,
    modifier: Modifier = Modifier,
    height: Dp = 96.dp,
) {
    var mood by remember { mutableStateOf(BuddyMood.IDLE) }
    var phrase by remember { mutableStateOf<String?>(null) }
    var tapCount by remember { mutableIntStateOf(0) }

    // Humor passageiro: volta ao normal depois de um pouco.
    LaunchedEffect(Unit) {
        delay(500)
        mood = BuddyMood.GREETING
        delay(1100)
        mood = BuddyMood.IDLE
    }
    LaunchedEffect(celebrateTrigger) {
        if (celebrateTrigger == 0) return@LaunchedEffect
        mood = BuddyMood.CELEBRATING
        phrase = "Guardei! ✨"
        delay(1400)
        mood = BuddyMood.IDLE
        delay(1600)
        phrase = null
    }
    LaunchedEffect(tapCount) {
        if (tapCount == 0) return@LaunchedEffect
        mood = BuddyMood.GREETING
        phrase = PHRASES.random()
        delay(1100)
        mood = BuddyMood.IDLE
        delay(2900)
        phrase = null
    }

    Column(modifier, horizontalAlignment = Alignment.Start) {
        AnimatedVisibility(visible = phrase != null, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
            MangaPanel(Modifier.widthIn(max = 180.dp).padding(bottom = 4.dp), shadow = 2.dp, borderWidth = 2.dp) {
                Text(
                    phrase.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        PencilBuddy(
            mood = if (listening) BuddyMood.LISTENING else mood,
            height = height,
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { tapCount++ },
        )
    }
}
