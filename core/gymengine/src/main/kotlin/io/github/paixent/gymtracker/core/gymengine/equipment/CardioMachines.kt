package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val SCREEN_OFF = Paint.fixed(0x0B0E0C)

internal const val BELT_SLATS = 6

/** 3 x 1, die Konsole steht bei kleinem x. */
internal fun ItemBuilder.treadmill() {
    build.box(0.78, 0.1, 0.02, 2.86, 0.9, 0.2, FRAME)
    for (y in listOf(0.1, 0.77)) build.box(0.78, y, 0.2, 2.86, y + 0.13, 0.27, accentFrom3(POST))
    val hood = listOf(0.2 to 0.0, 0.78 to 0.0, 0.78 to 0.3, 0.62 to 0.42, 0.3 to 0.42, 0.2 to 0.3)
    build.extrude(hood.map { (x, z) -> Vec3(x, 0.1, z) }, Vec3(0.0, 0.8, 0.0), COVER)
    for (y in listOf(0.06, 0.94)) {
        build.tube(Vec3(0.5, y, 0.0), Vec3(0.7, y, 1.43), 0.09, POST, 0.13)
        build.rod(Vec3(0.74, y, 1.16), Vec3(1.3, y, 1.08), 0.04, RUBBER, corners = 10)
        build.tube(Vec3(1.28, y, 1.06), Vec3(1.02, y, 0.27), 0.05, POST)
    }
    treadmillConsole()
    if (level > 1) {
        for (y in listOf(0.165, 0.835)) build.rod(Vec3(0.6, y, 1.6), Vec3(0.6, y, 1.76), 0.045, accentFrom3(BLUE), corners = 10)
    }
    wear(5, 0.8)
    build.moving(Group.BELT) { repeat(BELT_SLATS) { build.box(0.0, 0.32, 0.0, 0.05, 0.68, 0.004, FRAME) } }
    build.box(0.78, 0.235, 0.2, 2.84, 0.765, 0.232, RUBBER)
}

private fun ItemBuilder.treadmillConsole() {
    val normal = Vec3(0.62, 0.0, 0.78).normalized()
    val up = Vec3(-normal.z, 0.0, normal.x)
    val center = Vec3(0.74, 0.5, 1.5)
    val console = build.pad(center, up * 0.3, Vec3(0.0, 0.5, 0.0), normal * 0.12, FRAME, 0.07, 0.02)
    fun at(a: Double, b: Double) = center + normal * 0.061 + (up * a + Vec3(0.0, b, 0.0))
    fun area(a0: Double, a1: Double, b0: Double, b1: Double, paint: Paint) =
        console.paint(listOf(at(a0, b0), at(a1, b0), at(a1, b1), at(a0, b1)), normal, paint)
    if (level == 1) {
        area(-0.02, 0.2, -0.22, 0.22, SCREEN_OFF)
        area(0.05, 0.13, -0.15, 0.15, SCREEN.tone(2))
    } else {
        area(-0.08, 0.22, -0.4, 0.4, SCREEN_OFF)
        listOf(0.08, 0.13, 0.2, 0.16, 0.24, 0.18, 0.22).take(if (level == 3) 7 else 6)
            .forEachIndexed { i, h -> area(-0.05, -0.05 + h, -0.34 + i * 0.1, -0.27 + i * 0.1, SCREEN.tone(1)) }
    }
    area(-0.21, -0.13, -0.09, 0.09, RED.tone(1))
}

/** 2 x 1, Blick zu +x. */
internal fun ItemBuilder.spinningBike() {
    for (x in listOf(0.24, 1.74)) {
        build.box(x - 0.055, 0.16, 0.02, x + 0.055, 0.84, 0.1, POST)
        for (y in listOf(0.14, 0.8)) build.box(x - 0.07, y, 0.0, x + 0.07, y + 0.06, 0.12, RUBBER)
    }
    build.tube(Vec3(0.28, 0.5, 0.12), Vec3(0.86, 0.5, 0.4), 0.1, POST)
    build.tube(Vec3(0.94, 0.5, 0.46), Vec3(1.34, 0.5, 0.78), 0.1, POST)
    build.tube(Vec3(0.86, 0.5, 0.5), Vec3(0.62, 0.5, 0.9), 0.075, POST)
    build.rod(Vec3(0.64, 0.5, 0.84), Vec3(0.585, 0.5, 0.955), 0.035, corners = 10)
    for (y in listOf(0.4, 0.6)) build.tube(Vec3(1.36, y, 0.84), Vec3(1.7, y, 0.12), 0.045, accentFrom3(POST), 0.05)
    build.box(1.3, 0.37, 0.8, 1.42, 0.63, 0.9, accentFrom3(POST))
    build.rod(Vec3(1.36, 0.5, 0.9), Vec3(1.4, 0.5, 1.26), 0.035, corners = 10)
    build.rod(Vec3(1.4, 0.22, 1.29), Vec3(1.4, 0.78, 1.29), 0.036, RUBBER, corners = 10)
    for (y in listOf(0.24, 0.76)) build.rod(Vec3(1.42, y, 1.3), Vec3(1.64, y, 1.38), 0.036, RUBBER, corners = 10)
    val saddle = Vec3(0.56, 0.5, 0.99)
    cushion(saddle, Vec3(0.17, 0.0, 0.0), Vec3(0.0, 0.11, 0.0), Vec3(0.0, 0.0, 0.07), seed = 3, corner = 0.07, level = max(2, level))
    if (level > 1) {
        val normal = Vec3(-0.7, 0.0, 0.7).normalized()
        display(Vec3(1.52, 0.5, 1.44), normal, Vec3(normal.z, 0.0, -normal.x), 0.11, 0.16, 0.08, 0.13, if (level > 2) 1 else 2)
        build.rod(Vec3(1.12, 0.5, 0.68), Vec3(1.02, 0.5, 0.86), 0.05, accentFrom3(BLUE), corners = 10)
    }
    wear(27)
    build.moving(Group.WHEEL) { flywheel() }
    build.moving(Group.CRANK) {
        build.rod(Vec3(Bike.CRANK_X, 0.42, Bike.CRANK_Z), Vec3(Bike.CRANK_X, 0.58, Bike.CRANK_Z), 0.06, corners = 12)
        for (side in ItemBuilder.SIDES) {
            val y = 0.5 + side * 0.1
            build.tube(Vec3(Bike.CRANK_X, y, Bike.CRANK_Z), Vec3(Bike.CRANK_X + side * Bike.CRANK_RADIUS, y, Bike.CRANK_Z), 0.035)
        }
    }
    build.moving(Group.PEDAL_RIGHT) { build.box(-0.075, -0.13, -0.018, 0.075, -0.02, 0.018, RUBBER) }
    build.moving(Group.PEDAL_LEFT) { build.box(-0.075, 0.02, -0.018, 0.075, 0.13, 0.018, RUBBER) }
}

/** Kleine Anzeige mit den halben Kantenlängen [height] und [width], die leuchtende Fläche ist etwas kleiner. */
private fun ItemBuilder.display(
    center: Vec3, normal: Vec3, up: Vec3, height: Double, width: Double, screenHeight: Double, screenWidth: Double, tone: Int,
) {
    val s = build.pad(center, up * height, Vec3(0.0, width, 0.0), normal * 0.05, FRAME, 0.03, 0.01)
    rectangle(s, center + normal * 0.027, up * screenHeight, Vec3(0.0, screenWidth, 0.0), normal, SCREEN.tone(tone))
}

private fun ItemBuilder.flywheel() {
    val x = Bike.WHEEL_X
    val z = Bike.WHEEL_Z
    val wheel: Solid = build.rod(Vec3(x, 0.465, z), Vec3(x, 0.535, z), 0.335, IRON, corners = 28)
    val discs = listOf(Disc(0.325, RAW.tone(1)), Disc(0.27, IRON.tone(1)), Disc(0.1, RAW.tone(2)), Disc(0.05, RAW.tone(0)))
    build.caps(wheel, discs, corners = 24)
    val opening = listOf(-0.09 to 0.13, 0.09 to 0.13, 0.13 to 0.23, -0.13 to 0.23)
    for (a in listOf(0.0, 2.094, 4.189)) {
        for (y in listOf(0.536, 0.464)) {
            val points = opening.map { (u, v) -> Vec3(x + u * cos(a) - v * sin(a), y, z + u * sin(a) + v * cos(a)) }
            wheel.paint(points, if (y > 0.5) Vec3.Y else -Vec3.Y, if (level > 2) ACCENT.tone(1) else IRON.tone(2))
        }
    }
}

/** 3 x 1, Blick zu -x. */
internal fun ItemBuilder.rower() {
    build.box(0.2, 0.18, 0.0, 0.32, 0.82, 0.08, POST)
    build.box(2.72, 0.25, 0.0, 2.82, 0.75, 0.07, POST)
    build.tube(Vec3(0.26, 0.5, 0.06), Vec3(0.52, 0.5, 0.3), 0.09, POST)
    build.box(2.72, 0.45, 0.07, 2.82, 0.55, 0.36, POST)
    build.box(0.78, 0.45, 0.36, 2.88, 0.55, 0.45, accentFrom3(STEEL))
    val fan = build.rod(Vec3(0.44, 0.39, 0.56), Vec3(0.44, 0.61, 0.56), 0.33, COVER, corners = 24)
    val discs = listOf(
        Disc(0.27, IRON.tone(2)),
        Disc(0.22, IRON.tone(1)),
        Disc(0.17, IRON.tone(2)),
        Disc(0.12, IRON.tone(1)),
        Disc(0.07, if (level > 2) ACCENT.tone(1) else RAW.tone(1)),
    )
    build.caps(fan, discs, corners = 22)
    build.box(0.6, 0.42, 0.3, 0.779, 0.58, 0.5, POST)
    for (y in listOf(0.33, 0.67)) {
        val foot = build.pad(Vec3(0.93, y, 0.555), Vec3(0.115, 0.0, -0.115), Vec3(0.0, 0.075, 0.0), Vec3(0.03, 0.0, 0.03), FRAME, 0.03, 0.008)
        val strap = Vec3(0.947, y, 0.572)
        rectangle(foot, strap, Vec3(0.012, 0.0, -0.012), Vec3(0.0, 0.07, 0.0), Vec3(1.0, 0.0, 1.0).normalized(), TAPE.tone(1))
    }
    build.box(0.9, 0.25, 0.4, 0.97, 0.449, 0.45, POST)
    build.box(0.9, 0.551, 0.4, 0.97, 0.75, 0.45, POST)
    build.tube(Vec3(0.52, 0.5, 0.86), Vec3(0.6, 0.5, 1.22), 0.04, POST)
    val normal = Vec3(0.86, 0.0, 0.5).normalized()
    val up = Vec3(-normal.z, 0.0, normal.x)
    if (level > 1) {
        display(Vec3(0.64, 0.5, 1.3), normal, up, 0.13, 0.16, 0.09, 0.12, 1)
    } else {
        display(Vec3(0.64, 0.5, 1.3), normal, up, 0.09, 0.12, 0.06, 0.08, 2)
    }
    wear(29)
    cable(Group.CABLE)
    build.moving(Group.BAR) {
        build.rod(Vec3(0.0, -0.27, 0.0), Vec3(0.0, 0.27, 0.0), 0.034, accentFrom3(RUBBER), corners = 10)
        build.box(-0.1, -0.03, -0.03, -0.03, 0.03, 0.03, STEEL)
    }
    build.moving(Group.SEAT) {
        val seat = Vec3(Rower.SEAT_X, 0.5, 0.535)
        cushion(seat, Vec3(0.14, 0.0, 0.0), Vec3(0.0, 0.17, 0.0), Vec3(0.0, 0.0, 0.07), seed = 4, corner = 0.06, level = max(2, level))
        build.box(Rower.SEAT_X - 0.09, 0.43, 0.452, Rower.SEAT_X + 0.09, 0.57, 0.498, POST)
    }
}
