package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Group
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import io.github.paixent.gymtracker.core.gymengine.solid.Tag
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** 2 x 2, Kopf bei kleinem x. [withBar] stellt Ständer mit einer kurzen Stange dazu, sobald eine Langhantel gekauft ist. */
internal fun ItemBuilder.flatBench(withBar: Boolean) {
    val metal = if (level > 1) STEEL else POST
    for (x in listOf(0.42, 1.65)) {
        build.box(x - 0.06, 0.7, 0.0, x + 0.06, 1.3, 0.1, POST)
        build.box(x - 0.05, 0.95, 0.1, x + 0.05, 1.05, 0.44, metal)
    }
    build.box(0.48, 0.95, 0.0, 1.59, 1.05, 0.09, POST)
    build.box(0.36, 0.9, 0.44, 1.75, 1.1, 0.5, accentFrom3(FRAME))
    val halfWidth = if (level > 1) 0.26 else 0.24
    cushion(Vec3(1.06, 1.0, 0.58), Vec3(0.8, 0.0, 0.0), Vec3(0.0, halfWidth, 0.0), Vec3(0.0, 0.0, 0.15), seed = 4)
    if (level > 1) for (y in listOf(0.72, 1.28)) build.rod(Vec3(1.78, y - 0.02, 0.07), Vec3(1.78, y + 0.02, 0.07), 0.07, RUBBER, corners = 14)
    if (withBar) {
        for (y in listOf(0.46, 1.54)) {
            build.box(0.43, y - 0.04, 0.0, 0.51, y + 0.04, 1.5, metal)
            build.box(0.511, y - 0.045, 1.26, 0.69, y + 0.045, 1.345, FRAME)
            build.box(0.651, y - 0.045, 1.346, 0.69, y + 0.045, 1.43, FRAME)
            build.box(0.2, y - 0.045, 0.0, 0.429, y + 0.045, 0.08, POST)
            build.box(0.511, y - 0.045, 0.0, 0.86, y + 0.045, 0.08, POST)
        }
        build.box(0.43, 0.501, 0.16, 0.51, 1.499, 0.24, POST)
    }
    wear(21)
    if (withBar) build.moving(Group.BAR) { barbell(Bench.BAR, Vec3.Y, SHORT_BAR_HALF, SHORT_BAR_END, SHORT_BAR_LOAD[level - 1]) }
}

/** 3 x 1, man steht bei kleinem y mit Blick zu +y. Ab Stufe 2 liegt eine Plattform darunter. */
internal fun ItemBuilder.floorBarbell() {
    if (level > 1) {
        val platform = build.box(0.03, 0.03, 0.0, 2.97, 0.97, 0.03, RUBBER)
        onTop(platform, 0.78, 0.06, 2.22, 0.94, 0.031, WOOD.tone(if (isKeller && level < 3) 1 else 0))
        for (i in 1..3) onTop(platform, 0.78, 0.06 + i * 0.22, 2.22, 0.07 + i * 0.22, 0.032, WOOD.tone(2))
        if (level > 2) {
            onTop(platform, 0.74, 0.06, 0.78, 0.94, 0.032, ACCENT.tone(1))
            onTop(platform, 2.22, 0.06, 2.26, 0.94, 0.032, ACCENT.tone(1))
        }
    }
    build.moving(Group.BAR) { barbell(FloorBar.CENTER, Vec3.X, LONG_BAR_HALF, LONG_BAR_END, LONG_BAR_LOAD[level - 1]) }
}

private fun ItemBuilder.rackFrame(x0: Double, x1: Double, tiers: Int) {
    for (x in listOf(x0, x1)) {
        build.box(x - 0.05, 0.08, 0.0, x + 0.05, 0.95, 0.1, POST)
        build.box(x - 0.05, 0.1, 0.1, x + 0.05, 0.22, if (tiers > 2) 1.58 else 1.04, POST)
        build.tube(Vec3(x, 0.9, 0.1), Vec3(x, 0.62, 0.9), 0.1, POST)
        build.box(x - 0.05, 0.22, 0.8, x + 0.05, 0.62, 0.9, POST)
    }
    for (tier in RACK_TIERS.take(tiers)) {
        build.box(x0 + 0.051, max(0.0, tier.y), tier.z - 0.1, x1 - 0.051, tier.y + 0.5, tier.z - 0.04, FRAME)
        build.box(x0 + 0.051, tier.y + 0.501, tier.z - 0.1, x1 - 0.051, tier.y + 0.55, tier.z + 0.02, accentFrom3(STEEL))
    }
}

private fun ItemBuilder.putDumbbell(place: DumbbellPlace, index: Int) {
    val before = solids.size
    build.dumbbell(place.center, Vec3.Y, place.radius)
    for (i in before until solids.size) solids[i].tag = Tag.dumbbell(index)
}

/** 3 x 1, Rückseite bei y = 0. */
internal fun ItemBuilder.dumbbellRack() {
    rackFrame(0.1, 2.9, if (level > 2) 3 else 2)
    wear(8, 0.6)
    val places = when (level) {
        1 -> WIDE_RACK_START
        2 -> (0 until 12).toList()
        else -> (0 until 18).toList()
    }
    for (i in places) putDumbbell(rackPlace(i, WIDE_RACK_COLUMNS), i)
}

/** 1 x 1, auf Stufe 1 liegen die Hanteln am Boden. */
internal fun ItemBuilder.dumbbells() {
    if (level == 1) {
        FLOOR_DUMBBELLS.forEachIndexed { i, place -> putDumbbell(place, i) }
        return
    }
    rackFrame(0.06, 0.94, level)
    wear(9, 0.6)
    for (i in 0 until level * 2) putDumbbell(rackPlace(i, SMALL_RACK_COLUMNS, SMALL_RACK_FIRST_X), i)
}

/** 1 x 1, die vordere wird zum Trainieren genommen. */
internal fun ItemBuilder.kettlebells() {
    build.kettlebell(BigKettlebell.CENTER, BigKettlebell.RADIUS, isKeller, accentFrom3(PLATE_1))
    for (s in solids) s.tag = Tag.KETTLEBELL
    if (level == 1) {
        build.kettlebell(Vec3(0.25, 0.27, 0.0), 0.17, isKeller, PLATE_2)
        build.kettlebell(Vec3(0.73, 0.27, 0.0), 0.15, isKeller, PLATE_3)
        return
    }
    for (x in listOf(0.08, 0.92)) {
        build.box(x - 0.04, 0.08, 0.0, x + 0.04, 0.5, 0.08, POST)
        build.box(x - 0.04, 0.1, 0.08, x + 0.04, 0.2, if (level > 2) 1.02 else 0.5, POST)
    }
    val shelves = if (level > 2) listOf(0.3, 0.8) else listOf(0.3)
    for (z in shelves) {
        build.box(0.121, 0.08, z, 0.879, 0.46, z + 0.05, FRAME)
        build.box(0.121, 0.461, z, 0.879, 0.5, z + 0.09, accentFrom3(STEEL))
    }
    wear(12, 0.7)
    val bands = listOf(PLATE_3, PLATE_1, PLATE_2, ACCENT, ACCENT)
    shelves.forEachIndexed { shelf, z ->
        listOf(0.27, 0.52, 0.76).forEachIndexed { i, x ->
            val radius = if (shelf > 0) 0.095 else 0.112 + i * 0.008
            build.kettlebell(Vec3(x, 0.27, z + 0.051), radius, isKeller, bands[(i + shelf * 2) % 5])
        }
    }
}

// Was man in die Hand nimmt. Dieselben Körper liegen im Regal, darum springt beim Greifen nichts.

/** Kurzhantel, der Griff kommt als letzter Körper. */
internal fun SolidBuilder.dumbbell(center: Vec3, axis: Vec3, radius: Double) {
    for (side in ItemBuilder.SIDES) {
        val head = rod(center + axis * (side * 0.09), center + axis * (side * (0.09 + 0.128)), radius, DUMBBELL, corners = 8)
        caps(head, listOf(Disc(radius * 0.64, DUMBBELL_CAP.tone(1)), Disc(radius * 0.46, DUMBBELL.tone(2))), corners = 14)
    }
    rod(center + axis * -0.09, center + axis * 0.09, 0.034, corners = 10)
}

/** Kettlebell, die mit der Unterseite auf [base] steht. Der Griff zeigt entlang x. */
internal fun SolidBuilder.kettlebell(base: Vec3, radius: Double, isKeller: Boolean, band: Material) {
    fun ring(z: Double, width: Double) = List(14) { i ->
        val t = (i + 0.5) / 14 * 6.2832
        Vec3(base.x + width * radius * cos(t), base.y + width * radius * sin(t), base.z + z * radius)
    }
    val rings = listOf(ring(0.0, 0.6), ring(0.2, 0.84), ring(0.62, 0.99), ring(1.02, 0.99), ring(1.42, 0.82), ring(1.66, 0.54))
    loft(rings, IRON, listOf(Vec3.Z), smooth = true)
    fun at(x: Double, z: Double) = Vec3(base.x + x * radius, base.y, base.z + z * radius)
    val w = 0.2 * radius
    rod(at(0.0, 1.6), at(0.0, 1.74), 0.5 * radius, band, 0.46 * radius, 14)
    rod(at(-0.46, 1.62), at(-0.6, 2.2), w, IRON, w * 0.9, 8)
    rod(at(0.46, 1.62), at(0.6, 2.2), w, IRON, w * 0.9, 8)
    rod(at(-0.62, 2.28), at(0.62, 2.28), w * 0.92, if (isKeller) RAW else IRON, corners = 10)
}
