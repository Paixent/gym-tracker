package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import kotlin.math.abs

/** Membran eines Lautsprechers. [isTweeter] zittert auf die Achtel statt auf den Schlag. */
internal class Cone(val center: Vec3, val normal: Vec3, val radius: Double, val isTweeter: Boolean = false)

/** Lämpchen mit halber Breite und Höhe. */
internal class Led(
    val center: Vec3,
    val halfWidth: Double,
    val halfHeight: Double,
    val index: Int,
    /** Leuchtet ab diesem Pegel, 0 heißt: läuft im Takt durch. */
    val level: Double = 0.0,
    val material: Material = SCREEN,
)

/** Alles, was sich bei Musik bewegt. Dieselbe Tabelle malt das ruhende Gerät. */
internal class SoundLayout(
    val cones: List<Cone>,
    val leds: List<Led>,
    /** Wo Noten aufsteigen. */
    val noteOrigins: List<Vec3>,
    /** Noten je Sekunde und Quelle. */
    val noteRate: Double,
    val noteSize: Double,
    val hasStageLight: Boolean = false,
)

/** Aufbau je Stufe, die Vorderseite zeigt zu +y. */
internal val SOUND_LAYOUTS: List<SoundLayout> = listOf(boombox(), partyBox(), stereoTowers(), stageRig())

private fun cone(x: Double, y: Double, z: Double, radius: Double, isTweeter: Boolean = false) = Cone(Vec3(x, y, z), Vec3.Y, radius, isTweeter)

private fun boombox() = SoundLayout(
    cones = listOf(Cone(Vec3(1.345, 0.52, 0.58), Vec3.X, 0.125), Cone(Vec3(0.655, 0.52, 0.58), -Vec3.X, 0.125)),
    leds = List(4) { Led(Vec3(0.86 + it * 0.09, 0.684, 0.58), 0.022, 0.022, it) },
    noteOrigins = listOf(Vec3(1.0, 0.5, 0.75)),
    noteRate = 0.5,
    noteSize = 0.3,
)

private fun partyBox() = SoundLayout(
    cones = listOf(cone(0.86, 0.742, 0.36, 0.2), cone(0.86, 0.742, 0.82, 0.2), cone(0.86, 0.742, 1.1, 0.055, isTweeter = true)),
    leds = List(5) { Led(Vec3(0.68 + it * 0.09, 0.743, 1.205), 0.028, 0.018, it) } +
        List(2) { Led(Vec3(0.6 + it * 0.52, 0.743, 0.59), 0.014, 0.42, it * 2) },
    noteOrigins = listOf(Vec3(0.7, 0.5, 1.35), Vec3(1.05, 0.5, 1.35)),
    noteRate = 0.75,
    noteSize = 0.32,
)

private fun stereoTowers() = SoundLayout(
    cones = listOf(0.28, 1.72).flatMap { x ->
        listOf(
            cone(x, 0.622, 0.3, 0.14),
            cone(x, 0.622, 0.66, 0.14),
            cone(x, 0.622, 0.99, 0.095, isTweeter = true),
            cone(x, 0.622, 1.22, 0.045, isTweeter = true),
        )
    } + cone(1.0, 0.742, 0.35, 0.235),
    leds = List(6) { Led(Vec3(0.83 + it * 0.05, 0.642, 0.79), 0.018, 0.03, it, 0.25 + it * 0.13, if (it > 4) RED else SCREEN) } +
        Led(Vec3(1.27, 0.743, 0.6), 0.018, 0.018, 0),
    noteOrigins = listOf(Vec3(0.28, 0.4, 1.5), Vec3(1.72, 0.4, 1.5)),
    noteRate = 1.0,
    noteSize = 0.34,
)

private fun stageRig() = SoundLayout(
    cones = listOf(0.32, 1.68).flatMap { x ->
        listOf(
            cone(x, 0.782, 0.36, 0.25),
            cone(x, 0.642, 0.9, 0.15, isTweeter = true),
            cone(x, 0.642, 1.29, 0.15, isTweeter = true),
            cone(x, 0.642, 1.68, 0.15, isTweeter = true),
        )
    },
    leds = List(3) { row ->
        List(7) {
            val material = if (it > 5) RED else if (it > 4) YELLOW else SCREEN
            Led(Vec3(0.79 + it * 0.07, 0.722, 0.24 + row * 0.24), 0.025, 0.04, row * 2 + it, 0.15 + it * 0.12, material)
        }
    }.flatten() +
        List(3) { Led(Vec3(0.66 + it * 0.34, 0.592, 1.98), 0.075, 0.06, it) } +
        listOf(0.32, 1.68).flatMap { x -> List(2) { Led(Vec3(x - 0.24 + it * 0.48, 0.783, 0.62), 0.022, 0.022, it) } },
    noteOrigins = listOf(Vec3(0.32, 0.4, 2.05), Vec3(1.68, 0.4, 2.05), Vec3(1.0, 0.45, 1.3)),
    noteRate = 1.5,
    noteSize = 0.36,
    hasStageLight = true,
)

/** 2 x 1, Vorderseite zu +y. */
internal fun ItemBuilder.soundSystem() {
    val layout = SOUND_LAYOUTS[level - 1]
    val black = if (isKeller) POST else FRAME
    val main = when (level) {
        1 -> boomboxBody()
        2 -> partyBoxBody(black)
        3 -> stereoTowerBody(black)
        else -> stageRigBody(black)
    }
    for (c in layout.cones) paintCone(frontAt(c.center, c.normal, main), c)
    for (led in layout.leds) {
        val s = frontAt(led.center, Vec3.Y, main)
        rectangle(s, led.center, Vec3(led.halfWidth, 0.0, 0.0), Vec3(0.0, 0.0, led.halfHeight), Vec3.Y, ACCENT.tone(2))
    }
    wear(47, 0.7, if (isKeller) setOf(WOOD, POST) else emptySet())
}

/** Das Gehäuse, auf dessen Vorderseite [point] liegt, sonst [main]. */
private fun ItemBuilder.frontAt(point: Vec3, normal: Vec3, main: Solid): Solid {
    if (normal.y == 0.0) return main
    return solids.lastOrNull { s ->
        val b = s.bounds
        b != null && abs(b.y1 - point.y) < 0.006 && point.x > b.x0 && point.x < b.x1 && point.z > b.z0 && point.z < b.z1
    } ?: main
}

private fun ItemBuilder.paintCone(s: Solid, c: Cone) {
    val isAccented = level == 2 && c.radius > 0.1
    val rings = listOf(
        if (isAccented) 1.13 to ACCENT.lit else 1.1 to STACK.tone(2),
        1.0 to RUBBER.tone(2),
        0.8 to STACK.tone(2),
        0.62 to STACK.tone(1),
        0.27 to STACK.tone(0),
    )
    for ((r, paint) in rings) s.paint(build.ring(c.center, c.normal, c.radius * r, 20), c.normal, paint)
}

/** Gehäuse mit schwarzer Front und Anschlussplatte auf der Rückseite. */
private fun ItemBuilder.cabinet(x0: Double, y0: Double, z0: Double, x1: Double, y1: Double, z1: Double, material: Material): Solid {
    val s = build.box(x0, y0, z0, x1, y1, z1, material)
    onFront(s, x0 + 0.025, z0 + 0.025, x1 - 0.025, z1 - 0.025, y1 + 0.001, RUBBER.tone(2))
    val cx = (x0 + x1) / 2
    val cz = z0 + (z1 - z0) * 0.55
    onFront(s, cx - 0.12, cz - 0.1, cx + 0.12, cz + 0.1, y0 - 0.001, STACK.tone(2), -Vec3.Y)
    for (x in listOf(cx - 0.06, cx + 0.05)) onFront(s, x - 0.02, cz - 0.03, x + 0.02, cz + 0.02, y0 - 0.002, RUBBER.tone(2), -Vec3.Y)
    return s
}

private fun ItemBuilder.crate(x0: Double, y0: Double, x1: Double, y1: Double, h: Double) {
    val s = build.box(x0, y0, 0.0, x1, y1, h, WOOD)
    val gap = WOOD.tone(2)
    for (part in listOf(0.33, 0.66)) {
        val from = h * part - 0.012
        val to = h * part + 0.012
        onFront(s, x0, from, x1, to, y1 + 0.001, gap)
        onSide(s, y0, from, y1, to, x1 + 0.001, gap)
        onFront(s, x0, from, x1, to, y0 - 0.001, gap, -Vec3.Y)
        onSide(s, y0, from, y1, to, x0 - 0.001, gap, -Vec3.X)
    }
    for (part in listOf(0.33, 0.66)) {
        val y = y0 + (y1 - y0) * part
        onTop(s, x0, y - 0.01, x1, y + 0.01, h + 0.001, gap)
    }
}

private fun ItemBuilder.boomboxBody(): Solid {
    crate(0.52, 0.2, 1.48, 0.84, 0.42)
    val body = build.rod(Vec3(0.66, 0.52, 0.58), Vec3(1.34, 0.52, 0.58), 0.16, ACCENT, corners = 22)
    build.caps(body, listOf(Disc(0.155, RUBBER.tone(1)), Disc(0.135, RUBBER.tone(2))))
    build.box(0.94, 0.5, 0.735, 1.06, 0.55, 0.755, RUBBER)
    return body
}

private fun ItemBuilder.partyBoxBody(black: Material): Solid {
    val body = cabinet(0.54, 0.22, 0.05, 1.18, 0.74, 1.26, black)
    for (x in listOf(0.62, 1.1)) build.box(x - 0.05, 0.28, 0.0, x + 0.05, 0.68, 0.05, RUBBER)
    build.box(0.66, 0.42, 1.26, 0.7, 0.54, 1.34, STEEL)
    build.box(1.02, 0.42, 1.26, 1.06, 0.54, 1.34, STEEL)
    build.box(0.66, 0.44, 1.34, 1.06, 0.52, 1.38, STEEL)
    crate(1.36, 0.3, 1.84, 0.72, 0.4)
    build.box(1.46, 0.42, 0.4, 1.58, 0.6, 0.415, RUBBER)
    return body
}

private fun ItemBuilder.stereoTowerBody(black: Material): Solid {
    for (x in listOf(0.28, 1.72)) {
        build.box(x - 0.22, 0.14, 0.0, x + 0.22, 0.66, 0.04, black)
        cabinet(x - 0.185, 0.18, 0.04, x + 0.185, 0.62, 1.4, WOOD)
    }
    for (x in listOf(0.72, 1.28)) build.box(x - 0.04, 0.2, 0.0, x + 0.04, 0.7, 0.04, RUBBER)
    cabinet(0.66, 0.16, 0.04, 1.34, 0.74, 0.68, black)
    val amplifier = build.box(0.74, 0.22, 0.68, 1.26, 0.64, 0.88, STACK)
    rectangle(amplifier, Vec3(0.95, 0.641, 0.79), Vec3(0.16, 0.0, 0.0), Vec3(0.0, 0.0, 0.055), Vec3.Y, RUBBER.tone(2))
    rectangle(amplifier, Vec3(1.18, 0.641, 0.78), Vec3(0.035, 0.0, 0.0), Vec3(0.0, 0.0, 0.035), Vec3.Y, STEEL.tone(0))
    return amplifier
}

private fun ItemBuilder.stageRigBody(black: Material): Solid {
    for (x in listOf(0.32, 1.68)) {
        cabinet(x - 0.29, 0.12, 0.03, x + 0.29, 0.78, 0.7, black)
        for (i in 0 until 3) cabinet(x - 0.23, 0.18, 0.72 + i * 0.39, x + 0.23, 0.64, 1.09 + i * 0.39, black)
        build.rod(Vec3(x, 0.4, 1.87), Vec3(x, 0.4, 2.12), 0.025, corners = 8)
    }
    val amplifiers = cabinet(0.7, 0.2, 0.02, 1.3, 0.72, 0.9, STACK)
    build.box(0.66, 0.16, 0.9, 1.34, 0.76, 0.98, black)
    val mixer = build.box(0.92, 0.24, 0.98, 1.08, 0.7, 1.01, STACK)
    for (y in listOf(0.34, 0.46, 0.58)) {
        rectangle(mixer, Vec3(1.0, y, 1.011), Vec3(0.045, 0.0, 0.0), Vec3(0.0, 0.02, 0.0), Vec3.Z, SCREEN.lit)
    }
    for (x in listOf(0.79, 1.21)) {
        val turntable = build.rod(Vec3(x, 0.46, 0.98), Vec3(x, 0.46, 1.01), 0.115, RUBBER, corners = 18)
        build.caps(turntable, listOf(Disc(0.1, RUBBER.tone(2)), Disc(0.035, ACCENT.lit)))
    }
    build.rod(Vec3(0.14, 0.4, 2.14), Vec3(1.86, 0.4, 2.14), 0.032, corners = 10)
    for (x in listOf(0.66, 1.0, 1.34)) {
        build.rod(Vec3(x, 0.4, 2.0), Vec3(x, 0.4, 2.11), 0.02, black, corners = 6)
        build.box(x - 0.095, 0.36, 1.9, x + 0.095, 0.59, 2.06, black)
    }
    return amplifiers
}
