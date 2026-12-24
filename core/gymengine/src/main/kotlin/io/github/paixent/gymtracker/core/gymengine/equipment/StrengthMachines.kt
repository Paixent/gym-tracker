package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** 2 x 3, offene Seite zu +x. */
internal fun ItemBuilder.powerRack() {
    val back = Rack.BACK_X
    val front = Rack.FRONT_X
    val h = Rack.HALF_POST
    val top = 2.62
    for (y in Rack.SIDES_Y) {
        for (x in listOf(back, front)) {
            val post = build.box(x - h, y - h, 0.0, x + h, y + h, top, POST)
            var z = 0.5
            while (z < 2.45) {
                onSide(post, y - 0.02, z, y + 0.02, z + 0.05, x + h + 0.001, FRAME.tone(2))
                onFront(post, x - 0.02, z, x + 0.02, z + 0.05, y + h + 0.001, FRAME.tone(2))
                z += 0.2
            }
        }
        build.box(back + h, y - 0.05, 0.02, front - h, y + 0.05, 0.12, POST)
        build.box(back + h, y - 0.05, top - 0.12, front - h, y + 0.05, top - 0.01, accentFrom3(POST))
        build.box(front + h, y - 0.05, 0.02, front + 0.4, y + 0.05, 0.11, POST)
        build.box(back + h, y - 0.04, 0.8, front - h, y + 0.04, 0.9, SAFETY)
        // Haken für die Stange
        build.box(front - h - 0.05, y - 0.05, 1.39, front - h - 0.001, y + 0.05, 1.65, FRAME)
        build.box(front - 0.27, y - 0.05, 1.39, front - h - 0.051, y + 0.05, 1.465, FRAME)
        build.box(front - 0.31, y - 0.05, 1.39, front - 0.271, y + 0.05, 1.56, FRAME)
        if (level > 1) storedPlates(y)
    }
    for (z in listOf(0.02, top - 0.12)) {
        build.box(back - 0.05, Rack.SIDES_Y[0] + h, z, back + 0.05, Rack.SIDES_Y[1] - h, z + 0.11, if (z > 1) accentFrom3(POST) else POST)
    }
    build.rod(Vec3(front, Rack.SIDES_Y[0] + h, top - 0.07), Vec3(front, Rack.SIDES_Y[1] - h, top - 0.07), 0.04, corners = 12)
    wear(3)
    build.moving(Group.BAR) { barbell(Rack.BAR, Vec3.Y, LONG_BAR_HALF, LONG_BAR_END, LONG_BAR_LOAD[level - 1]) }
}

/** Scheiben, die hinten am Rack stecken. */
private fun ItemBuilder.storedPlates(y: Double) {
    val seed = if (y < 1.5) 1 else -1
    for (z in if (level > 2) listOf(0.55, 1.35) else listOf(0.55)) {
        val isUpper = z > 1
        build.rod(Vec3(Rack.BACK_X - Rack.HALF_POST, y, z), Vec3(0.03, y, z), 0.035, corners = 10)
        plate(Vec3(0.27, y, z), Vec3.X, 0.33, 0.09, if (isUpper) PLATE_2 else PLATE_1, 3 + seed)
        plate(Vec3(0.16, y, z), Vec3.X, if (isUpper) 0.24 else 0.33, 0.08, if (isUpper) ACCENT else PLATE_3, 6 + seed)
    }
}

/** 2 x 2, man sitzt mit Blick zu +x. */
internal fun ItemBuilder.chestPress() {
    build.box(0.08, 0.92, 0.0, 1.22, 1.08, 0.12, POST)
    build.box(0.1, 0.35, 0.0, 0.24, 0.919, 0.1, POST)
    build.box(0.1, 1.081, 0.0, 0.24, 1.65, 0.1, POST)
    build.box(1.221, 0.62, 0.0, 1.34, 1.38, 0.1, POST)
    for (x in listOf(0.14, 0.78)) build.box(x - 0.055, 0.94, 0.12, x + 0.055, 1.06, 2.1, POST)
    build.box(0.06, 0.88, 2.1, 0.86, 1.12, 2.22, accentFrom3(COVER))
    build.box(1.1, 0.95, 0.12, 1.2, 1.05, 0.5, POST)
    cushion(Vec3(1.22, 1.0, 0.58), Vec3(0.3, 0.0, 0.0), Vec3(0.0, 0.27, 0.0), Vec3(0.0, 0.0, 0.14), seed = 2)
    cushion(Vec3(0.985, 1.0, 1.14), Vec3(0.09, 0.0, -0.5), Vec3(0.0, 0.25, 0.0), Vec3(0.135, 0.0, 0.025), seed = 8)
    build.tube(Vec3(0.84, 1.0, 1.2), Vec3(0.91, 1.0, 1.2), 0.1, POST)
    build.rod(Vec3(ChestPress.PIVOT_X, 0.3, ChestPress.PIVOT_Z), Vec3(ChestPress.PIVOT_X, 1.7, ChestPress.PIVOT_Z), 0.05, corners = 12)
    build.box(0.836, 0.95, 1.93, 0.88, 1.05, 2.03, STEEL)
    wear(11)
    val count = listOf(9, 11, 14)[level - 1]
    val stackTop = weightStack(0.215, 0.78, 0.705, 1.22, 0.16, count, 5, Group.STACK, facesFront = true)
    for (x in listOf(0.34, 0.58)) guideRod(x, 1.0, stackTop, 2.1, 0.022, Group.STACK_GAP, gapFrom = 0.59)
    build.moving(Group.ARM) { chestPressArms() }
}

/** Führungsstange über dem Gewichtsblock und das Stück, das beim Anheben in der Lücke sichtbar wird. */
private fun ItemBuilder.guideRod(x: Double, y: Double, from: Double, to: Double, radius: Double, gap: Group, gapFrom: Double) {
    build.rod(Vec3(x, y, from), Vec3(x, y, to), radius, corners = 8)
    build.moving(gap) { build.rod(Vec3(x, y, gapFrom), Vec3(x, y, gapFrom + 0.02), radius, corners = 8) }
}

private fun ItemBuilder.chestPressArms() {
    val a = radians(ChestPress.REST_ANGLE)
    fun along(l: Double, y: Double) = Vec3(ChestPress.PIVOT_X + cos(a) * l, y, ChestPress.PIVOT_Z + sin(a) * l)
    for (side in ItemBuilder.SIDES) {
        val y = 1 + side * 0.64
        build.tube(along(0.0, y), along(ChestPress.ARM_LENGTH - 0.04, y), 0.085, ARM)
        fun atHandle(y: Double) = along(ChestPress.ARM_LENGTH, y)
        build.grip(atHandle(y + side * 0.05), atHandle(y - side * 0.36), 0.05, RUBBER, corners = 12)
        build.rod(atHandle(y - side * 0.361), atHandle(y - side * 0.4), 0.062, accentFrom3(KNOB), corners = 12)
    }
}

/** 2 x 2, man sitzt mit Blick zu -x. */
internal fun ItemBuilder.pulldown() {
    build.box(0.1, 0.94, 0.0, 1.62, 1.06, 0.1, POST)
    build.box(0.1, 0.45, 0.0, 0.24, 0.939, 0.1, POST)
    build.box(0.1, 1.061, 0.0, 0.24, 1.55, 0.1, POST)
    build.box(1.621, 0.66, 0.0, 1.74, 1.34, 0.1, POST)
    for (y in listOf(0.72, 1.28)) build.box(0.2, y - 0.05, 0.1, 0.3, y + 0.05, 2.62, POST)
    build.box(0.18, 0.67, 2.62, 0.32, 1.33, 2.75, accentFrom3(COVER))
    build.box(0.321, 0.94, 2.64, 1.2, 1.06, 2.75, POST)
    build.rod(Vec3(Pulldown.PULLEY_X, 0.955, 2.6), Vec3(Pulldown.PULLEY_X, 1.045, 2.6), 0.075)
    build.box(0.7, 0.95, 0.1, 0.8, 1.05, 0.66, POST)
    build.box(0.801, 0.955, 0.56, 0.96, 1.045, 0.66, POST)
    build.rod(Vec3(0.9, 0.64, 0.855), Vec3(0.9, 1.36, 0.855), 0.085, PAD)
    build.box(0.86, 0.96, 0.661, 0.94, 1.04, 0.8, POST)
    build.box(1.22, 0.95, 0.1, 1.32, 1.05, 0.5, POST)
    cushion(Vec3(1.27, 1.0, 0.58), Vec3(0.21, 0.0, 0.0), Vec3(0.0, 0.23, 0.0), Vec3(0.0, 0.0, 0.14), seed = 5)
    wear(17)
    val count = listOf(9, 12, 15)[level - 1]
    val stackTop = weightStack(0.13, 0.8, 0.37, 1.2, 0.16, count, 5, Group.STACK, facesFront = false)
    for (y in listOf(0.88, 1.12)) guideRod(0.25, y, stackTop, 2.62, 0.02, Group.STACK_GAP, gapFrom = 0.59)
    cable(Group.CABLE)
    build.moving(Group.BAR) {
        build.rod(Vec3(0.0, -0.36, 0.0), Vec3(0.0, 0.36, 0.0), 0.032, corners = 10)
        for (side in ItemBuilder.SIDES) {
            build.rod(Vec3(0.0, side * 0.36, 0.0), Vec3(0.0, side * 0.66, -0.1), 0.042, accentFrom3(RUBBER), corners = 10)
        }
        build.box(-0.02, -0.03, 0.02, 0.02, 0.03, 0.12, STEEL)
    }
}

/** Seil mit Länge 1, es wird zwischen seine beiden Enden gespannt. */
internal fun ItemBuilder.cable(group: Group) = build.moving(group) { build.rod(Vec3.ZERO, Vec3.Z, 0.012, CABLE, corners = 6) }

/** 3 x 2, man liegt mit Blick zu +x. */
internal fun ItemBuilder.legPress() {
    val c = cos(LegPress.ANGLE)
    val s = sin(LegPress.ANGLE)
    val along = Vec3(c, 0.0, s)
    val across = Vec3(-s, 0.0, c)
    for (y in listOf(0.5, 1.5)) {
        fun rail(t: Double) = Vec3(1.12 + c * t, y, 0.42 + s * t)
        build.box(0.18, y - 0.055, 0.0, 2.86, y + 0.055, 0.1, POST)
        build.tube(rail(0.0), rail(2.06), 0.085)
        build.box(2.56, y - 0.05, 0.1, 2.66, y + 0.05, 1.7, POST)
        build.box(1.08, y - 0.05, 0.1, 1.17, y + 0.05, 0.37, POST)
    }
    build.box(0.18, 0.556, 0.0, 0.3, 1.444, 0.1, POST)
    build.box(2.74, 0.556, 0.0, 2.86, 1.444, 0.1, POST)
    build.box(2.57, 0.551, 1.58, 2.65, 1.449, 1.68, accentFrom3(COVER))
    build.box(0.62, 0.93, 0.0, 0.74, 1.07, 0.5, POST)
    build.box(0.3, 0.94, 0.02, 0.619, 1.06, 0.1, POST)
    cushion(Vec3(0.9, 1.0, 0.47), Vec3(0.23, 0.0, 0.08), Vec3(0.0, 0.28, 0.0), Vec3(-0.045, 0.0, 0.13), seed = 6)
    cushion(Vec3(0.475, 1.0, 0.87), Vec3(0.31, 0.0, -0.36), Vec3(0.0, 0.28, 0.0), Vec3(0.1, 0.0, 0.088), seed = 9)
    for (y in listOf(0.66, 1.34)) build.rod(Vec3(0.86, y, 0.42), Vec3(0.86, y, 0.62), 0.035, RUBBER, corners = 10)
    build.box(0.8, 0.62, 0.38, 0.92, 1.38, 0.42, POST)
    wear(23)
    build.moving(Group.SLED) {
        val center = Vec3(LegPress.SLED_X, 1.0, LegPress.SLED_Z)
        val axle = center + (along * 0.52 + across * 0.06)
        build.pad(center, across * 0.25, Vec3(0.0, 0.34, 0.0), along * 0.06, FRAME, 0.05, 0.015)
        for (y in listOf(0.8, 1.2)) {
            val from = center + along * 0.035
            val to = axle + along * -0.055
            build.tube(Vec3(from.x, y, from.z), Vec3(to.x, y, to.z), 0.07, POST)
        }
        build.tube(Vec3(axle.x, 0.34, axle.z), Vec3(axle.x, 1.66, axle.z), 0.1, accentFrom3(POST))
        LONG_BAR_LOAD[level - 1].forEachIndexed { i, p ->
            for (side in ItemBuilder.SIDES) {
                val at = Vec3(axle.x, 1 + side * (0.7 + i * 0.1), axle.z)
                plate(at, Vec3(0.0, side, 0.0), min(p.radius, 0.3), 0.09, p.material, i + 3 * side.toInt() + 4)
            }
        }
    }
}

/** 3 x 2, offen zu +y. Zwei Türme mit Rollen, deren Höhe sich zur Übung verstellt. */
internal fun ItemBuilder.cableStation() {
    val stacks = listOf(Group.LEFT_STACK, Group.RIGHT_STACK)
    val gaps = listOf(Group.LEFT_GAP, Group.RIGHT_GAP)
    for (tower in 0..1) {
        val x = CableStation.x(tower)
        build.box(x - 0.22, 0.08, 0.0, x + 0.22, 0.86, 0.09, POST)
        for (y in listOf(0.14, 0.56)) build.box(x - 0.05, y - 0.05, 0.09, x + 0.05, y + 0.05, 2.5, POST)
        build.box(x - 0.035, 0.66, 0.09, x + 0.035, 0.7, 2.5, STEEL)
        build.box(x - 0.1, 0.06, 2.5, x + 0.1, 0.76, 2.62, accentFrom3(COVER))
        val count = listOf(9, 12, 15)[level - 1]
        val stackTop = weightStack(x - 0.15, 0.2, x + 0.15, 0.5, 0.13, count, 5, stacks[tower], facesFront = false)
        guideRod(x, 0.35, stackTop, 2.5, 0.02, gaps[tower], gapFrom = 0.56)
    }
    build.box(CableStation.LEFT_X + 0.101, 0.1, 2.52, CableStation.RIGHT_X - 0.101, 0.2, 2.62, POST)
    build.box(CableStation.LEFT_X + 0.101, 0.5, 2.52, CableStation.RIGHT_X - 0.101, 0.6, 2.62, POST)
    if (level > 1) for (x in listOf(1.1, 1.9)) build.rod(Vec3(x, 0.61, 2.57), Vec3(x, 0.92, 2.62), 0.035, RUBBER, corners = 10)
    wear(31)
    pulleyAndHandle(Group.LEFT_PULLEY, Group.LEFT_CABLE, Group.LEFT_HANDLE)
    pulleyAndHandle(Group.RIGHT_PULLEY, Group.RIGHT_CABLE, Group.RIGHT_HANDLE)
}

private fun ItemBuilder.pulleyAndHandle(pulley: Group, cable: Group, handle: Group) {
    build.moving(pulley) {
        build.box(-0.065, -0.1, -0.09, 0.065, -0.03, 0.09, FRAME)
        build.rod(Vec3(-0.03, 0.02, 0.0), Vec3(0.03, 0.02, 0.0), 0.06, accentFrom3(STEEL), corners = 14)
    }
    cable(cable)
    build.moving(handle) { build.rod(Vec3(-0.09, 0.0, 0.0), Vec3(0.09, 0.0, 0.0), 0.032, RUBBER, corners = 10) }
}
