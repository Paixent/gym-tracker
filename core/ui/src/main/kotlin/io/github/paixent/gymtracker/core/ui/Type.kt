package io.github.paixent.gymtracker.core.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
)

/** Schmale Schrift für große Zahlen. */
private val BarlowCondensed = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** Derselbe Schnitt für große Grade: enger und mit feineren Kanten. */
private val InterDisplay = FontFamily(Font(R.font.inter_display_semibold, FontWeight.SemiBold))

private fun style(size: Float, line: Float, weight: FontWeight, family: FontFamily, spacing: TextUnit = TextUnit.Unspecified) = TextStyle(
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

private fun barlow(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = Barlow, spacing: TextUnit = TextUnit.Unspecified) =
    style(size.toFloat(), line.toFloat(), weight, family, spacing)

/** Inter läuft breiter als Barlow und wird deshalb etwas enger gesetzt. */
private fun inter(size: Float, line: Int, weight: FontWeight = FontWeight.Normal, family: FontFamily = Inter, spacing: Double = -0.011) =
    style(size, line.toFloat(), weight, family, spacing.em)

private fun TextStyle.breaking() = copy(lineBreak = LineBreak.Heading)

@Immutable
class GymType internal constructor(
    /** Titel eines Bildschirms. */
    val title: TextStyle,
    val sheetTitle: TextStyle,
    /** Größte Zeile auf einer Karte. */
    val hero: TextStyle,
    /** Überschrift eines Abschnitts. */
    val section: TextStyle,
    /** Titel einer Zeile. */
    val item: TextStyle,
    val body: TextStyle,
    val small: TextStyle,
    val smallStrong: TextStyle,
    val tiny: TextStyle,
    val tinyStrong: TextStyle,
    val nav: TextStyle,
    val label: TextStyle,
    val button: TextStyle,
    val buttonLarge: TextStyle,
    private val numbers: (size: Int, line: Int) -> TextStyle,
) {
    /** Das gewählte Feld neben anderen. */
    val labelStrong: TextStyle = label.copy(fontWeight = FontWeight.SemiBold)

    /** Zahlen, klassisch in der schmalen Schrift. */
    val number: TextStyle = numbers(25, 30)

    /** [size] ist die Größe in der schmalen Schrift. Im schlichten Stil fällt sie kleiner aus, damit alles gleich viel Platz braucht. */
    fun number(size: Int, line: Int = size + 8): TextStyle = numbers(size, line)
}

internal val ClassicType = GymType(
    title = barlow(28, 34, FontWeight.SemiBold, spacing = (-0.005).em).breaking(),
    sheetTitle = barlow(22, 28, FontWeight.SemiBold).breaking(),
    hero = barlow(26, 32, FontWeight.SemiBold).breaking(),
    section = barlow(17, 24, FontWeight.SemiBold),
    item = barlow(16, 22, FontWeight.SemiBold).breaking(),
    body = barlow(16, 22),
    small = barlow(14, 20),
    smallStrong = barlow(14, 20, FontWeight.Medium),
    tiny = barlow(13, 18),
    tinyStrong = barlow(13, 18, FontWeight.Medium),
    nav = barlow(12, 16, FontWeight.Medium),
    label = barlow(15, 20, FontWeight.Medium),
    button = barlow(16, 22, FontWeight.SemiBold),
    buttonLarge = barlow(17, 22, FontWeight.SemiBold),
    numbers = { size, line -> barlow(size, line, FontWeight.SemiBold, BarlowCondensed) },
)

/** [scale] verkleinert alles ein wenig, damit auf schmalen Handys mit großer Schrift so viel in eine Zeile passt wie im klassischen Stil. */
private fun plainType(scale: Float) = GymType(
    title = inter(30f * scale, 38, FontWeight.SemiBold, InterDisplay, -0.012).breaking(),
    sheetTitle = inter(22f * scale, 28, FontWeight.SemiBold, InterDisplay, -0.006).breaking(),
    hero = inter(27f * scale, 34, FontWeight.SemiBold, InterDisplay, -0.01).breaking(),
    section = inter(18f * scale, 24, FontWeight.SemiBold, spacing = -0.018),
    item = inter(15.5f * scale, 22, FontWeight.Medium).breaking(),
    body = inter(15.5f * scale, 22),
    small = inter(13.5f * scale, 19, spacing = -0.006),
    smallStrong = inter(13.5f * scale, 19, FontWeight.Medium, spacing = -0.006),
    tiny = inter(12f * scale, 17, spacing = 0.0),
    tinyStrong = inter(12f * scale, 17, FontWeight.SemiBold, spacing = 0.0),
    nav = inter(11f * scale, 15, FontWeight.Medium, spacing = 0.0),
    label = inter(14.5f * scale, 20, FontWeight.Medium),
    button = inter(15.5f * scale, 22, FontWeight.SemiBold),
    buttonLarge = inter(16.5f * scale, 22, FontWeight.SemiBold),
    numbers = { size, line -> inter(size * 0.76f * scale, line, FontWeight.SemiBold, if (size >= 28) InterDisplay else Inter, -0.015) },
)

internal val PlainType = plainType(1f)
internal val PlainTypeNarrow = plainType(0.89f)
