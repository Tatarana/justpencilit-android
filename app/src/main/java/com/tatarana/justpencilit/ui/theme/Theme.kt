package com.tatarana.justpencilit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.tatarana.justpencilit.data.NotebookColor

/** Creme de papel do iPad — sempre claro, como folha de caderno de verdade. */
val Paper = Color(0xFFFAF6EC)
val PaperDeep = Color(0xFFF1EADB)
/** Preto do contorno mangá (não é #000 puro, pra não "vibrar" no creme). */
val Ink = Color(0xFF1A1A1A)
val RecRed = Color(0xFFD93A3A)

/**
 * Fonte "à mão". No iPad é a Noteworthy, que é da Apple e não pode vir pro
 * Android. Provisório: a cursiva do sistema. Trocar por uma fonte livre
 * (OFL), ex: Kalam ou Patrick Hand, colocando o .ttf em res/font.
 */
val HandFont: FontFamily = FontFamily.Cursive

private val base = Typography()

private val AppTypography = Typography(
    displayMedium = base.displayMedium.copy(fontFamily = HandFont, fontWeight = FontWeight.Bold),
    headlineLarge = base.headlineLarge.copy(fontFamily = HandFont, fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontFamily = HandFont, fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontFamily = HandFont, fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontFamily = HandFont, fontWeight = FontWeight.Bold),
    titleSmall = base.titleSmall.copy(fontFamily = HandFont, fontWeight = FontWeight.Bold),
)

private val AppColors = lightColorScheme(
    primary = NotebookColor.BLUE.color,
    onPrimary = Color.White,
    secondary = NotebookColor.YELLOW.color,
    onSecondary = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = PaperDeep,
    onSurfaceVariant = Ink.copy(alpha = 0.7f),
    surfaceContainer = PaperDeep,
    surfaceContainerHigh = PaperDeep,
    outline = Ink,
    error = RecRed,
)

/**
 * Só tema claro, de propósito: o papel do iPad é creme mesmo no modo
 * escuro do sistema, e o visual mangá depende do contraste tinta/papel.
 */
@Composable
fun JustPencilItTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppColors, typography = AppTypography, content = content)
}
