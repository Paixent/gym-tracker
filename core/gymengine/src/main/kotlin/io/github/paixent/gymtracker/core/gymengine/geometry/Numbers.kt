package io.github.paixent.gymtracker.core.gymengine.geometry

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/** Breite eines Feldes auf dem Bildschirm: waagrechter Anteil der x- und y-Achse. */
internal const val COS30 = 0.8660254037844386

internal fun radians(degrees: Double): Double = degrees * Math.PI / 180

internal fun mix(a: Double, b: Double, t: Double): Double = a + (b - a) * t

/** Weicher Übergang von 0 nach 1, außerhalb begrenzt. */
internal fun smooth(t: Double): Double {
    val u = if (t < 0) 0.0 else if (t > 1) 1.0 else t
    return u * u * (3 - 2 * u)
}

/** Bringt einen Winkelunterschied nach -180 bis unter 180 Grad. */
internal fun wrapDegrees(d: Double): Double = (d % 360 + 540) % 360 - 180

/** Winkel auf dem kürzeren Weg von [a] nach [b]. */
internal fun mixDegrees(a: Double, b: Double, t: Double): Double = a + wrapDegrees(b - a) * t

internal fun distance(ax: Double, ay: Double, bx: Double, by: Double): Double {
    val dx = ax - bx
    val dy = ay - by
    return sqrt(dx * dx + dy * dy)
}

/**
 * Länge, gerundet wie im Browser. Nur dort nötig, wo bei genau gleichen Längen die letzte Stelle entscheidet:
 * an Fasen mit 45 Grad über den Ton, auf dem Raster der Laufwege über den Weg.
 */
internal fun browserLength(x: Double, y: Double, z: Double = 0.0): Double {
    val largest = max(max(abs(x), abs(y)), abs(z))
    if (largest == 0.0) return 0.0
    val a = x / largest
    val b = y / largest
    val c = z / largest
    var part = a * a
    var sum = part
    var lost = sum - part
    part = b * b - lost
    var next = sum + part
    lost = next - sum - part
    sum = next
    part = c * c - lost
    next = sum + part
    return sqrt(next) * largest
}

internal fun fraction(t: Double): Double = t - floor(t)
