package io.github.paixent.gymtracker.core.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Alle Farben der App als 0xRRGGBB, berechnet aus [AppDesign]. Farben für Schrift und Linien sind immer lesbar. */
data class AppColors(
    val bg: Int,
    val surface: Int,
    val surfaceHigh: Int,
    val line: Int,
    val lineStrong: Int,
    val steel: Int,
    val muted: Int,
    val text: Int,
    /** Fläche in der gewählten Farbe, etwa die Haupttaste. */
    val accent: Int,
    /** Schrift auf [accent]. */
    val onAccent: Int,
    /** Feiner Rand der Haupttaste. */
    val accentEdge: Int,
    /** Linien und Symbole, mindestens Kontrast 3. */
    val accentLine: Int,
    /** Kleine Schrift, mindestens Kontrast 4,5. */
    val accentText: Int,
    /** Schiene von Balken, aktiver Bereich unten. */
    val accentDim: Int,
    /** Stufen im Kalender: leicht, mittel, schwer. */
    val level1: Int,
    val level2: Int,
    val level3: Int,
    val danger: Int,
    /** Haupttaste mit ihrer Schrift und ihrem Rand. */
    val button: Int = accent,
    val onButton: Int = onAccent,
    val buttonEdge: Int? = accentEdge,
    /** Das gewählte Feld in einer Reihe von Möglichkeiten und die Schrift darauf. */
    val thumb: Int = accent,
    val onThumb: Int = onAccent,
    /** Fläche hinter so einer Reihe. */
    val track: Int = surface,
    /** Ränder um Karten, Tasten und Felder. Null heißt: kein Rand. */
    val edge: Int? = line,
    val edgeStrong: Int? = lineStrong,
    /** Kleine Felder, die man wählen kann, ohne Füllung im klassischen Stil. */
    val chip: Int? = null,
    /** Hinter kleinen Bildern in einer Liste. */
    val tile: Int = surface,
    /** Grund eines Blattes und die Felder und Bilder darauf. */
    val sheet: Int = surface,
    val onSheet: Int = bg,
    /** Schalter, der aus ist, und sein Knopf, aus und an. */
    val switchOff: Int = surfaceHigh,
    val knob: Int = muted,
    val knobOn: Int = onAccent,
    /** Hinter dem Symbol des offenen Bereichs unten. */
    val tabMark: Int? = accentDim,
    val tabLabel: Int = text,
)

/** Helligkeit und größte Sättigung einer Rolle. */
private class Tone(val lightness: Double, val chroma: Double)

/** Flächen sind fast neutral und nur einen Hauch in der gewählten Farbe getönt. */
private class Base(
    val bg: Tone,
    val surface: Tone,
    val surfaceHigh: Tone,
    val line: Tone,
    val lineStrong: Tone,
    val steel: Tone,
    val muted: Tone,
    val text: Tone,
)

private val DARK = Base(
    bg = Tone(0.168, 0.008),
    surface = Tone(0.200, 0.010),
    surfaceHigh = Tone(0.243, 0.012),
    line = Tone(0.302, 0.014),
    lineStrong = Tone(0.390, 0.016),
    steel = Tone(0.520, 0.018),
    muted = Tone(0.680, 0.016),
    text = Tone(0.935, 0.008),
)
private val BLACK = Base(
    bg = Tone(0.0, 0.0),
    surface = Tone(0.165, 0.008),
    surfaceHigh = Tone(0.215, 0.011),
    line = Tone(0.275, 0.013),
    lineStrong = DARK.lineStrong,
    steel = DARK.steel,
    muted = DARK.muted,
    text = DARK.text,
)
private val LIGHT = Base(
    bg = Tone(0.995, 0.002),
    surface = Tone(0.972, 0.005),
    surfaceHigh = Tone(0.942, 0.008),
    line = Tone(0.880, 0.010),
    lineStrong = Tone(0.780, 0.014),
    steel = Tone(0.600, 0.018),
    muted = Tone(0.470, 0.018),
    text = Tone(0.230, 0.012),
)

/** Neutrale Flächen für den schlichten Stil, hell mit einem Hauch Wärme. Sie hängen nicht von der gewählten Farbe ab. */
private const val PLAIN_HUE = 85.0
private val PLAIN_DARK = Base(
    bg = Tone(0.202, 0.002),
    surface = Tone(0.250, 0.002),
    surfaceHigh = Tone(0.305, 0.003),
    line = Tone(0.325, 0.003),
    lineStrong = Tone(0.430, 0.003),
    steel = Tone(0.570, 0.004),
    muted = Tone(0.730, 0.004),
    text = Tone(0.955, 0.002),
)
private val PLAIN_BLACK = Base(
    bg = Tone(0.0, 0.0),
    surface = Tone(0.222, 0.002),
    surfaceHigh = Tone(0.285, 0.003),
    line = Tone(0.305, 0.003),
    lineStrong = Tone(0.410, 0.003),
    steel = Tone(0.560, 0.004),
    muted = Tone(0.720, 0.004),
    text = PLAIN_DARK.text,
)
private val PLAIN_LIGHT = Base(
    bg = Tone(0.965, 0.003),
    surface = Tone(1.0, 0.0),
    surfaceHigh = Tone(0.932, 0.004),
    line = Tone(0.915, 0.004),
    lineStrong = Tone(0.830, 0.005),
    steel = Tone(0.640, 0.006),
    muted = Tone(0.500, 0.007),
    text = Tone(0.225, 0.006),
)

/** Farben des gewählten Stils. */
fun AppDesign.colors(): AppColors = when (style) {
    AppStyle.KLASSISCH -> classicColors()
    AppStyle.SCHLICHT -> plainColors()
}

private fun AppDesign.plainColors(): AppColors {
    val chosen = color and 0xFFFFFF
    val seed = toLch(chosen)
    val dark = background != AppBackground.HELL
    val base = when (background) {
        AppBackground.DUNKEL -> PLAIN_DARK
        AppBackground.SCHWARZ -> PLAIN_BLACK
        AppBackground.HELL -> PLAIN_LIGHT
    }
    val direction = if (dark) 1 else -1

    fun Tone.color() = toRgb(lightness, chroma, PLAIN_HUE)
    val bg = base.bg.color()
    val surface = base.surface.color()
    val surfaceHigh = base.surfaceHigh.color()
    val text = base.text.color()
    val grounds = intArrayOf(bg, surface, surfaceHigh)

    // Der Akzent steht nur auf kleinen Stellen und hat keinen Rand, deshalb muss er sich allein abheben. Auf Dunkel darf er kräftiger werden.
    // Auf Hell wird die Füllung so tief, dass weiße Haken und Schrift darauf lesbar sind.
    val chroma = if (dark && seed.chroma >= 0.012) min(0.3, seed.chroma * 1.25) else seed.chroma
    val visible = grounds.all { contrast(chosen, it) >= 3.0 }
    val accentLine = if (visible) chosen else push(seed.lightness, chroma, seed.hue, grounds, 3.0, direction).color
    val accentLightness = toLch(accentLine).lightness
    val accent = if (dark || contrast(WHITE, accentLine) >= 4.5) accentLine else push(accentLightness, chroma, seed.hue, intArrayOf(WHITE), 4.5, direction).color
    var onAccent = if (contrast(WHITE, accent) >= 4.5) WHITE else PLAIN_INK_DARK
    if (contrast(onAccent, accent) < 4.5) onAccent = if (contrast(WHITE, accent) >= contrast(0, accent)) WHITE else 0

    val accentText = push(accentLightness, chroma, seed.hue, grounds, 4.5, direction).color
    val lowest = if (dark) 0.37 else 0.86
    val clash = seed.chroma > 0.05 && hueDistance(seed.hue, 28.0) < 38
    val danger = if (clash) {
        push(if (dark) 0.76 else 0.42, if (dark) 0.13 else 0.09, 82.0, grounds, 4.5, direction)
    } else {
        push(if (dark) 0.68 else 0.52, 0.18, 27.0, grounds, 4.5, direction)
    }

    return AppColors(
        bg = bg,
        surface = surface,
        surfaceHigh = surfaceHigh,
        line = base.line.color(),
        lineStrong = base.lineStrong.color(),
        steel = base.steel.color(),
        muted = base.muted.color(),
        text = text,
        accent = accent,
        onAccent = onAccent,
        accentEdge = accentLine,
        accentLine = accentLine,
        accentText = accentText,
        accentDim = toRgb(if (dark) 0.33 else 0.94, min(0.04, seed.chroma * 0.6), seed.hue),
        level1 = toRgb(lowest, min(chroma, 0.11) * 0.75, seed.hue),
        level2 = toRgb(lowest + (accentLightness - lowest) * 0.5, min(chroma, 0.16) * 0.88, seed.hue),
        level3 = accentLine,
        danger = danger.color,
        button = text,
        onButton = if (dark) PLAIN_INK_DARK else PLAIN_INK_LIGHT,
        buttonEdge = null,
        thumb = if (dark) base.lineStrong.color() else WHITE,
        onThumb = text,
        track = surfaceHigh,
        edge = null,
        edgeStrong = null,
        chip = surfaceHigh,
        tile = surfaceHigh,
        // Auf Schwarz sähe man sonst nicht, wo das Blatt anfängt.
        sheet = if (background == AppBackground.SCHWARZ) Tone(0.165, 0.002).color() else bg,
        onSheet = surface,
        switchOff = base.lineStrong.color(),
        knob = if (dark) text else WHITE,
        knobOn = if (contrast(WHITE, accent) >= 2.5) WHITE else onAccent,
        tabMark = null,
        tabLabel = accentText,
    )
}

private const val PLAIN_INK_LIGHT = 0xFAFAF9
private const val PLAIN_INK_DARK = 0x1B1A19

/** Übertragen aus derive() der Simulation (js/theme.js); beide liefern dieselben Farben. */
private fun AppDesign.classicColors(): AppColors {
    val chosen = color and 0xFFFFFF
    val seed = toLch(chosen)
    val dark = background != AppBackground.HELL
    val base = when (background) {
        AppBackground.DUNKEL -> DARK
        AppBackground.SCHWARZ -> BLACK
        AppBackground.HELL -> LIGHT
    }
    val direction = if (dark) 1 else -1
    val grey = seed.chroma < 0.012
    val hue = if (grey) 140.0 else seed.hue
    val tint = if (grey) 0.25 else 1.0

    fun Tone.color() = toRgb(lightness, chroma * tint, hue)
    val bg = base.bg.color()
    val surface = base.surface.color()
    val surfaceHigh = base.surfaceHigh.color()
    val grounds = intArrayOf(bg, surface, surfaceHigh)

    // Genau die gewählte Farbe, solange man sie vom Hintergrund unterscheiden kann.
    val chroma = if (grey) seed.chroma else max(seed.chroma, 0.02)
    val minFill = if (dark) 1.5 else 1.6
    val accent = if (contrast(chosen, bg) >= minFill) chosen else push(seed.lightness, chroma, hue, intArrayOf(bg), minFill, direction).color

    // Fast weiß oder fast schwarz, notfalls ganz. Eines davon schafft immer 4,5.
    val lightInk = toRgb(0.97, 0.006 * tint, hue)
    val darkInk = toRgb(0.17, 0.008 * tint, hue)
    var onAccent = if (contrast(lightInk, accent) >= 4.5) lightInk else darkInk
    if (contrast(onAccent, accent) < 4.5) onAccent = if (contrast(WHITE, accent) >= contrast(0, accent)) WHITE else 0
    val accentEdge = toRgb(toLch(accent).lightness + if (luminance(onAccent) > luminance(accent)) 0.07 else -0.09, chroma, hue)

    val lineChroma = if (dark && !grey) min(0.3, seed.chroma * 1.25) else seed.chroma
    val lineStart = if (dark) max(0.53, seed.lightness) else min(0.46, seed.lightness)
    val accentLine = push(lineStart, lineChroma, hue, grounds, 3.0, direction)
    val accentText = push(accentLine.lightness, lineChroma, hue, grounds, 4.5, direction)
    val dimLightness = when (background) {
        AppBackground.DUNKEL -> 0.265
        AppBackground.SCHWARZ -> 0.235
        AppBackground.HELL -> 0.925
    }

    val highest = toLch(accentLine.color).lightness
    val lowest = if (dark) 0.29 else 0.86

    // Die Warnfarbe weicht aus, wenn die gewählte Farbe selbst rot oder rostig ist.
    val clash = seed.chroma > 0.05 && hueDistance(hue, 28.0) < 38
    val danger = if (clash) {
        push(if (dark) 0.76 else 0.42, if (dark) 0.13 else 0.09, 82.0, grounds, 4.5, direction)
    } else {
        push(if (dark) 0.66 else 0.48, 0.16, 27.0, grounds, 4.5, direction)
    }

    return AppColors(
        bg = bg,
        surface = surface,
        surfaceHigh = surfaceHigh,
        line = base.line.color(),
        lineStrong = base.lineStrong.color(),
        steel = base.steel.color(),
        muted = base.muted.color(),
        text = base.text.color(),
        accent = accent,
        onAccent = onAccent,
        accentEdge = accentEdge,
        accentLine = accentLine.color,
        accentText = accentText.color,
        accentDim = toRgb(dimLightness, min(0.032, seed.chroma * 0.5), hue),
        level1 = toRgb(lowest, chroma * 0.75, hue),
        level2 = toRgb(lowest + (highest - lowest) * 0.45, chroma, hue),
        level3 = accentLine.color,
        danger = danger.color,
    )
}

/** Größte Sättigung, die der Farbmischer anbietet. */
private const val MAX_CHROMA = 0.2

/**
 * Stand des Farbmischers: Farbton 0 bis 360, Kraft und Helligkeit 0 bis 100. Er bleibt neben der Farbe bestehen, weil Grau
 * und Schwarz keinen Farbton haben und der Regler sonst springen würde.
 */
data class ColorMix(val hue: Int, val strength: Int, val lightness: Int) {
    val color: Int get() = toRgb(lightness / 100.0, strength / 100.0 * MAX_CHROMA, hue.toDouble())
}

/** [before] liefert den Farbton, wenn [color] selbst keinen hat. */
fun colorMix(color: Int, before: ColorMix? = null): ColorMix {
    val lch = toLch(color and 0xFFFFFF)
    return ColorMix(
        hue = if (lch.chroma < 0.004) before?.hue ?: 130 else Math.round(lch.hue).toInt(),
        strength = Math.round(lch.chroma / MAX_CHROMA * 100).toInt().coerceIn(0, 100),
        lightness = Math.round(lch.lightness * 100).toInt(),
    )
}

/** Kontrast nach WCAG, von 1 (gleich) bis 21 (Schwarz auf Weiß). */
fun contrast(a: Int, b: Int): Double {
    val x = luminance(a)
    val y = luminance(b)
    return (max(x, y) + 0.05) / (min(x, y) + 0.05)
}

private const val WHITE = 0xFFFFFF

private class Pushed(val color: Int, val lightness: Double)

/** Schiebt die Helligkeit nach oben (+1) oder unten (-1), bis der Kontrast gegen alle Hintergründe reicht. */
private fun push(start: Double, chroma: Double, hue: Double, grounds: IntArray, minContrast: Double, direction: Int): Pushed {
    var lightness = start
    while (true) {
        val color = toRgb(lightness, chroma, hue)
        val atEnd = if (direction < 0) lightness <= 0 else lightness >= 1
        if (atEnd || grounds.all { contrast(color, it) >= minContrast }) return Pushed(color, lightness)
        lightness += direction * 0.005
    }
}

private fun hueDistance(a: Double, b: Double): Double {
    val distance = abs(a - b) % 360
    return min(distance, 360 - distance)
}

// ---------------------------------------------------------------- Farbraum OKLCH, in dem gleiche Schritte gleich aussehen

/** Helligkeit 0 bis 1, Sättigung ab 0, Farbton in Grad. */
private class Lch(val lightness: Double, val chroma: Double, val hue: Double)

private fun channel(color: Int, shift: Int): Double {
    val v = (color shr shift and 0xFF) / 255.0
    return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
}

private fun luminance(color: Int): Double = 0.2126 * channel(color, 16) + 0.7152 * channel(color, 8) + 0.0722 * channel(color, 0)

private fun toLch(color: Int): Lch {
    val r = channel(color, 16)
    val g = channel(color, 8)
    val b = channel(color, 0)
    val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val greenRed = 1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s
    val blueYellow = 0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s
    return Lch(
        lightness = 0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
        chroma = hypot(greenRed, blueYellow),
        hue = (atan2(blueYellow, greenRed) * 180 / PI + 360) % 360,
    )
}

/** Nicht darstellbare Farben verlieren so lange Sättigung, bis sie passen. Helligkeit und Farbton bleiben. */
private fun toRgb(lightness: Double, chroma: Double, hue: Double): Int {
    val light = lightness.coerceIn(0.0, 1.0)
    val rgb = DoubleArray(3)
    lchToLinear(light, chroma, hue, rgb)
    if (!rgb.isDisplayable()) {
        var low = 0.0
        var high = chroma
        repeat(14) {
            val middle = (low + high) / 2
            lchToLinear(light, middle, hue, rgb)
            if (rgb.isDisplayable()) low = middle else high = middle
        }
        lchToLinear(light, low, hue, rgb)
    }
    return rgb.fold(0) { color, v ->
        val linear = v.coerceIn(0.0, 1.0)
        val gamma = if (linear <= 0.0031308) linear * 12.92 else 1.055 * linear.pow(1 / 2.4) - 0.055
        (color shl 8) or Math.round(gamma * 255).toInt()
    }
}

private fun DoubleArray.isDisplayable(): Boolean = all { it in -0.0005..1.0005 }

private fun lchToLinear(lightness: Double, chroma: Double, hue: Double, into: DoubleArray) {
    val a = chroma * cos(hue * PI / 180)
    val b = chroma * sin(hue * PI / 180)
    val l = cube(lightness + 0.3963377774 * a + 0.2158037573 * b)
    val m = cube(lightness - 0.1055613458 * a - 0.0638541728 * b)
    val s = cube(lightness - 0.0894841775 * a - 1.291485548 * b)
    into[0] = 4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s
    into[1] = -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s
    into[2] = -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s
}

private fun cube(v: Double): Double = v * v * v
