package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Paint
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import kotlin.math.cos
import kotlin.math.sin

/** 1 x 1 */
internal fun ItemBuilder.jumpBox() {
    val h = JUMP_BOX_HEIGHT
    val box = build.box(0.1, 0.1, 0.0, 0.9, 0.9, h, if (level > 2) FRAME else WOOD)
    gripHole(box, Vec3.X, Vec3(0.901, 0.5, 0.4), Vec3.Y)
    gripHole(box, Vec3.Y, Vec3(0.5, 0.901, 0.4), Vec3.X)
    if (level < 3) {
        screws(box, Vec3.X, Vec3.Y, Vec3(0.9012, 0.5, 0.0))
        screws(box, Vec3.Y, Vec3.X, Vec3(0.5, 0.9012, 0.0))
    }
    if (level > 1) {
        // Kantenschutz an den drei sichtbaren senkrechten Kanten
        val edge = accentFrom3(STEEL).lit
        onSide(box, 0.9, 0.0, 0.83, h, 0.9015, edge)
        onFront(box, 0.9, 0.0, 0.83, h, 0.9015, edge)
        onSide(box, 0.1, 0.0, 0.17, h, 0.9015, edge)
        onFront(box, 0.1, 0.0, 0.17, h, 0.9015, edge)
        onTop(box, 0.14, 0.14, 0.86, 0.86, h + 0.001, RUBBER.tone(1))
    }
    if (level > 2) for (y in listOf(0.24, 0.7)) onTop(box, 0.18, y, 0.82, y + 0.05, h + 0.002, ACCENT.tone(1))
    wear(14, 1.2)
}

private fun ItemBuilder.gripHole(box: Solid, normal: Vec3, center: Vec3, along: Vec3) {
    val up = Vec3(0.0, 0.0, 0.035)
    val points = listOf(
        center + along * -0.13 - up, center + along * 0.13 - up, center + along * 0.16,
        center + along * 0.13 + up, center + along * -0.13 + up, center + along * -0.16,
    )
    box.paint(points, normal, if (level > 2) FRAME.tone(2) else WOOD.tone(2))
}

private fun ItemBuilder.screws(box: Solid, normal: Vec3, along: Vec3, base: Vec3) {
    for (z in listOf(0.2, 0.52)) {
        for (side in ItemBuilder.SIDES) {
            val at = base + along * (side * 0.34) + Vec3(0.0, 0.0, z)
            rectangle(box, at, along * 0.012, Vec3(0.0, 0.0, 0.012), normal, WOOD.tone(2))
        }
    }
}

/** 2 x 1 */
internal fun ItemBuilder.mat() {
    val mat = build.box(0.1, 0.1, 0.0, 1.93, 0.9, 0.035, MAT)
    val line = MAT_LINE.tone(if (isKeller) 1 else 0)
    onTop(mat, 0.16, 0.17, 1.88, 0.2, 0.036, line)
    onTop(mat, 0.16, 0.8, 1.88, 0.83, 0.036, line)
    val roll = build.rod(Vec3(0.1, 0.1, 0.055), Vec3(0.1, 0.9, 0.055), 0.055, MAT, corners = 14)
    build.caps(roll, listOf(Disc(0.03, MAT.tone(2))))
}

/** 1 x 1 */
internal fun ItemBuilder.plant() {
    build.rod(Vec3(0.5, 0.5, 0.0), Vec3(0.5, 0.5, 0.4), 0.2, POT, 0.28, 20)
    val rim = build.rod(Vec3(0.5, 0.5, 0.4), Vec3(0.5, 0.5, 0.46), 0.3, POT, corners = 20)
    build.caps(rim, listOf(Disc(0.25, SOIL.tone(1))))
    for (i in 0 until 5) leaf(i * 1.257 + 0.35, -0.15, 0.76 + 0.05 * (i % 2), 0.36, 0.14)
    for (i in 0 until 4) leaf(i * 1.571 + 1.0, 0.3, 1.1 + 0.06 * (i % 2), 0.38, 0.15)
    for (i in 0 until 3) leaf(i * 2.094 + 0.2, 0.85, 1.36 + 0.05 * i, 0.44, 0.13)
}

/** Stiel und zwei Blatthälften in Richtung [azimuth], um [elevation] nach oben geneigt. */
private fun ItemBuilder.leaf(azimuth: Double, elevation: Double, height: Double, length: Double, width: Double) {
    val out = Vec3(cos(azimuth), sin(azimuth), 0.0)
    val side = Vec3(-sin(azimuth), cos(azimuth), 0.0)
    val base = Vec3(0.5, 0.5, 0.0) + out * (0.03 + 0.1 * cos(elevation)) + Vec3(0.0, 0.0, height)
    val along = out * cos(elevation) + Vec3(0.0, 0.0, sin(elevation))
    val up = out * -sin(elevation) + Vec3(0.0, 0.0, cos(elevation))
    build.rod(Vec3(0.5 + 0.05 * cos(azimuth), 0.5 + 0.05 * sin(azimuth), 0.46), base, 0.018, LEAF, 0.014, 6)
    for (g in ItemBuilder.SIDES) {
        val across = side * (g * 0.9) + up * 0.42
        build.leaf(LEAF_SHAPE.map { (t, u) -> base + along * (t * length) + across * (u * width) })
    }
}

private val LEAF_SHAPE = listOf(0.0 to 0.0, 0.18 to 0.75, 0.45 to 1.0, 0.75 to 0.7, 1.0 to 0.0)

/** 1 x 1, Vorderseite zu +y. */
internal fun ItemBuilder.waterCooler() {
    val body = build.box(0.22, 0.16, 0.0, 0.78, 0.72, 1.12, WHITE)
    onFront(body, 0.28, 0.62, 0.72, 1.0, 0.721, FRAME.tone(2))
    onFront(body, 0.28, 0.08, 0.72, 0.54, 0.721, WHITE.tone(2))
    onFront(body, 0.3, 0.1, 0.7, 0.52, 0.721, WHITE.tone(1))
    build.box(0.3, 0.721, 0.6, 0.7, 0.84, 0.65, FRAME)
    build.box(0.36, 0.721, 0.84, 0.44, 0.8, 0.92, RED)
    build.box(0.56, 0.721, 0.84, 0.64, 0.8, 0.92, BLUE)
    fun bottle(z0: Double, z1: Double, radius: Double, endRadius: Double = radius) =
        build.rod(Vec3(0.5, 0.44, z0), Vec3(0.5, 0.44, z1), radius, WATER, endRadius)
    bottle(1.12, 1.17, 0.13)
    bottle(1.17, 1.3, 0.13, 0.235)
    bottle(1.3, 1.46, 0.235)
    bottle(1.46, 1.5, 0.215)
    bottle(1.5, 1.72, 0.235)
    wear(33, 0.7, setOf(WHITE))
}

private const val RING_EDGE = 0.08
private const val RING_BACK_Y = 3.92
private val ROPE_HEIGHTS = listOf(0.42, 0.78, 1.14)

/** 4 x 4, Zugang von +x. */
internal fun ItemBuilder.boxingRing() {
    val z = Ring.FLOOR_Z
    val base = build.box(RING_EDGE, RING_EDGE, 0.0, Ring.FRONT_X, RING_BACK_Y, z - 0.05, FRAME)
    val floor = build.box(RING_EDGE, RING_EDGE, z - 0.05, Ring.FRONT_X, RING_BACK_Y, z, CANVAS)
    paintRingFloor(floor)
    if (level > 1) {
        val stripe = accentFrom3(BONE).lit
        onSide(base, RING_EDGE, 0.09, RING_BACK_Y, 0.19, Ring.FRONT_X + 0.001, stripe)
        onFront(base, RING_EDGE, 0.09, Ring.FRONT_X, 0.19, RING_BACK_Y + 0.001, stripe)
    }
    val near = RING_EDGE + 0.17
    val farX = Ring.FRONT_X - 0.17
    val farY = RING_BACK_Y - 0.17
    val corners = listOf(Vec3(near, near, z), Vec3(farX, near, z), Vec3(farX, farY, z), Vec3(near, farY, z))
    corners.forEachIndexed { i, corner -> ringCorner(corner, CORNER_PADS[level - 1][i]) }
    val gateFrom = Vec3(farX, Ring.GATE_FROM_Y, z)
    val gateTo = Vec3(farX, Ring.GATE_TO_Y, z)
    val ropeMaterials = listOf(ROPE, accentFrom3(PLATE_1), ROPE)
    ROPE_HEIGHTS.forEachIndexed { i, h ->
        fun rope(from: Vec3, to: Vec3) {
            val up = Vec3(0.0, 0.0, h)
            build.rod(from + up, to + up, 0.024, ropeMaterials[i], corners = 8)
        }
        rope(corners[0], corners[1])
        rope(corners[3], corners[0])
        rope(corners[2], corners[3])
        rope(corners[1], gateFrom)
        rope(gateTo, corners[2])
    }
    for (gate in listOf(gateFrom, gateTo)) build.rod(gate, gate + Vec3(0.0, 0.0, 1.22), 0.032, corners = 10)
    build.box(Ring.FRONT_X + 0.02, Ring.GATE_FROM_Y + 0.05, 0.0, Ring.FRONT_X + 0.37, Ring.GATE_TO_Y - 0.05, 0.17, WOOD)
    wear(41, 0.8)
}

private fun ItemBuilder.paintRingFloor(floor: Solid) {
    val z = Ring.FLOOR_Z
    val from = RING_EDGE + 0.3
    onTop(floor, from, from, Ring.FRONT_X - 0.3, RING_BACK_Y - 0.3, z + 0.001, CANVAS.tone(if (isKeller) 2 else 1), 0.35)
    if (level > 1) {
        val cx = (RING_EDGE + Ring.FRONT_X) / 2
        val cy = (RING_EDGE + RING_BACK_Y) / 2
        fun disc(radius: Double, paint: Paint, layer: Int) =
            floor.paint(List(24) { Vec3(cx + radius * cos(it * 0.2618), cy + radius * sin(it * 0.2618), z + 0.002 + layer * 0.0005) }, Vec3.Z, paint)
        disc(0.72, ACCENT.tone(if (level > 2) 1 else 2), 0)
        disc(0.62, CANVAS.tone(1), 1)
        if (level > 2) disc(0.4, ACCENT.tone(1), 2)
    }
    if (!isKeller) return
    val random = SeededRandom(61)
    var i = 0
    while (i++ < 26 * ItemBuilder.WEAR_BY_LEVEL[level - 1]) {
        val x = from + random.next() * 2.8
        val y = from + random.next() * 3.1
        val w = 0.05 + random.next() * 0.16
        val stain = listOf(0.0 to 0.0, 1.0 to 0.2, 0.9 to 0.7, 0.2 to 0.6).map { (a, b) -> Vec3(x + w * a, y + w * b, z + 0.004) }
        floor.paint(stain, Vec3.Z, if (random.next() < 0.3) RUST.tone(1) else CANVAS.tone(2), 0.3)
    }
}

private fun ItemBuilder.ringCorner(corner: Vec3, padMaterial: Material) {
    build.rod(corner, corner + Vec3(0.0, 0.0, 1.32), 0.05, POST, corners = 12)
    val inwards = Vec3(if (corner.x < 2) 1.0 else -1.0, if (corner.y < 2) 1.0 else -1.0, 0.0).normalized()
    val across = Vec3(-inwards.y, inwards.x, 0.0)
    for (h in ROPE_HEIGHTS) {
        val center = corner + inwards * 0.12 + Vec3(0.0, 0.0, h)
        build.pad(center, across * 0.09, Vec3(0.0, 0.0, 0.11), inwards * 0.1, padMaterial, 0.03, 0.02)
    }
}

private val CORNER_PADS = listOf(
    listOf(PLATE_1, BONE, PLATE_2, BONE),
    listOf(PLATE_1, ACCENT, PLATE_2, ACCENT),
    listOf(ACCENT, BONE, ACCENT, BONE),
)
