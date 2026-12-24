package io.github.paixent.gymtracker.core.gymengine.render

import kotlin.math.floor

// Farben sind überall 0xRRGGBB. Die Deckkraft wird getrennt übergeben.

internal const val PURE_BLACK = 0x000000
internal const val PURE_WHITE = 0xFFFFFF

internal fun red(c: Int): Int = c shr 16 and 255
internal fun green(c: Int): Int = c shr 8 and 255
internal fun blue(c: Int): Int = c and 255

private fun channel(v: Double): Int = floor(v + 0.5).toInt().coerceIn(0, 255)

internal fun rgb(r: Double, g: Double, b: Double): Int = channel(r) shl 16 or (channel(g) shl 8) or channel(b)

internal fun mixColors(a: Int, b: Int, t: Double): Int = rgb(
    red(a) + (red(b) - red(a)) * t,
    green(a) + (green(b) - green(a)) * t,
    blue(a) + (blue(b) - blue(a)) * t,
)

/** Farbe bei Helligkeit [f]. Blau wird etwas weniger dunkel, dadurch wirken die Ecken des Kellers kühl. */
internal fun dimmed(c: Int, f: Double): Int =
    if (f == 1.0) c else rgb(red(c) * f, green(c) * f, blue(c) * (f + 0.02 * (1 - f)))

/** Helligkeit für das Auge, 0 bis 1. */
internal fun luminance(c: Int): Double = (red(c) * 0.3 + green(c) * 0.59 + blue(c) * 0.11) / 255
