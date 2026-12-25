package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.paixent.gymtracker.core.model.AppColors
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.colors

/** [AppColors] als Farben für Compose. */
@Immutable
data class GymColors(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val line: Color,
    val lineStrong: Color,
    val steel: Color,
    val muted: Color,
    val text: Color,
    val accent: Color,
    val onAccent: Color,
    val accentEdge: Color,
    val accentLine: Color,
    val accentText: Color,
    val accentDim: Color,
    val level1: Color,
    val level2: Color,
    val level3: Color,
    val danger: Color,
)

private fun rgb(color: Int) = Color(color or 0xFF000000.toInt())

fun AppColors.toCompose() = GymColors(
    bg = rgb(bg),
    surface = rgb(surface),
    surfaceHigh = rgb(surfaceHigh),
    line = rgb(line),
    lineStrong = rgb(lineStrong),
    steel = rgb(steel),
    muted = rgb(muted),
    text = rgb(text),
    accent = rgb(accent),
    onAccent = rgb(onAccent),
    accentEdge = rgb(accentEdge),
    accentLine = rgb(accentLine),
    accentText = rgb(accentText),
    accentDim = rgb(accentDim),
    level1 = rgb(level1),
    level2 = rgb(level2),
    level3 = rgb(level3),
    danger = rgb(danger),
)

private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

/** Schmale Schrift für große Zahlen. */
private val BarlowCondensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = Barlow, spacing: TextUnit = TextUnit.Unspecified) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing,
    // Gleich breite Ziffern, damit Uhren und Zähler nicht zappeln.
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    // Lange Wörter trennt Android nach deutschen Regeln, egal in welcher Sprache das Handy läuft.
    hyphens = Hyphens.Auto,
    localeList = LocaleList("de"),
)

private fun TextStyle.breaking() = copy(lineBreak = LineBreak.Heading)

@Immutable
object GymType {
    /** Titel eines Bildschirms. */
    val title = style(28, 34, FontWeight.SemiBold, spacing = (-0.005).em).breaking()
    val sheetTitle = style(22, 28, FontWeight.SemiBold).breaking()

    /** Größte Zeile auf einer Karte. */
    val hero = style(26, 32, FontWeight.SemiBold).breaking()

    /** Überschrift eines Abschnitts. */
    val section = style(17, 24, FontWeight.SemiBold)

    /** Titel einer Zeile. */
    val item = style(16, 22, FontWeight.SemiBold).breaking()
    val body = style(16, 22)
    val small = style(14, 20)
    val smallStrong = style(14, 20, FontWeight.Medium)
    val tiny = style(13, 18)
    val tinyStrong = style(13, 18, FontWeight.Medium)
    val nav = style(12, 16, FontWeight.Medium)
    val label = style(15, 20, FontWeight.Medium)
    val button = style(16, 22, FontWeight.SemiBold)
    val buttonLarge = style(17, 22, FontWeight.SemiBold)

    /** Zahlen in der schmalen Schrift. */
    val number = style(25, 30, FontWeight.SemiBold, BarlowCondensed)

    fun number(size: Int, line: Int = size + 8) = style(size, line, FontWeight.SemiBold, BarlowCondensed)
}

private val LocalColors = compositionLocalOf<GymColors> { error("GymTheme fehlt") }

/** Farbe von Text und Symbolen, die keine eigene angeben. */
val LocalInk = compositionLocalOf<Color> { error("GymTheme fehlt") }

internal val LocalFocusColor = compositionLocalOf<Color> { error("GymTheme fehlt") }

private val LocalCompact = staticCompositionLocalOf { false }

object Gym {
    val colors: GymColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: GymType get() = GymType

    /** Handys mit wenig Höhe bekommen etwas kleinere Tasten und Abstände. */
    val compact: Boolean @Composable @ReadOnlyComposable get() = LocalCompact.current

    /** Abstand zum linken und rechten Rand. */
    val side: Dp @Composable @ReadOnlyComposable get() = if (LocalCompact.current) 18.dp else 20.dp
}

private val COMPACT_HEIGHT = 800.dp

@Composable
fun GymTheme(design: AppDesign = AppDesign(), content: @Composable () -> Unit) {
    val colors = remember(design) { design.colors().toCompose() }
    GymTheme(colors, content)
}

@Composable
fun GymTheme(colors: GymColors, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalInk provides colors.text,
        LocalFocusColor provides colors.accentLine,
        LocalCompact provides (LocalWindowInfo.current.containerDpSize.height <= COMPACT_HEIGHT),
        LocalTextSelectionColors provides remember(colors) { TextSelectionColors(colors.accentLine, colors.accentLine.copy(alpha = 0.4f)) },
        content = content,
    )
}
