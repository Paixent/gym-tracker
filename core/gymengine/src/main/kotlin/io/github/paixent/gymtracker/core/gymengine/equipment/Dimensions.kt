package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import kotlin.math.sqrt

// Maße, an denen auch die Übungen und die beweglichen Teile hängen. Koordinaten im Gerät.

internal object Rack {
    const val BACK_X = 0.4
    const val FRONT_X = 1.5
    val SIDES_Y = listOf(0.44, 2.56)
    const val HALF_POST = 0.052
    const val HOOK_Z = 1.53
    val BAR = Vec3(FRONT_X - 0.215, 1.5, HOOK_Z - 0.03)
}

internal object ChestPress {
    const val PIVOT_X = 0.93
    const val PIVOT_Z = 1.98
    val ARM_LENGTH = sqrt(0.71 * 0.71 + 0.73 * 0.73)

    /** Winkel des Arms in Ruhe und ganz vorne, in Grad. */
    const val REST_ANGLE = -59.0
    const val PRESSED_ANGLE = -29.0
}

internal object Pulldown {
    const val PULLEY_X = 1.1
    val PULLEY = Vec3(PULLEY_X, 1.0, 2.55)
    val HANDLE = Vec3(1.12, 1.0, 2.07)
}

internal object LegPress {
    /** Neigung der Schiene. */
    val ANGLE = radians(43.0)
    const val SLED_X = 1.72
    const val SLED_Z = 1.3
}

internal object Bike {
    const val SEAT_X = 0.56
    const val CRANK_X = 0.9
    const val CRANK_Z = 0.44
    const val CRANK_RADIUS = 0.155
    const val WHEEL_X = 1.5
    const val WHEEL_Z = 0.46
}

internal object Rower {
    const val SEAT_X = 1.9
    val CABLE = Vec3(0.66, 0.5, 0.74)
    val HANDLE = Vec3(0.8, 0.5, 0.74)
}

internal object CableStation {
    const val LEFT_X = 0.3
    const val RIGHT_X = 2.7
    const val Y = 0.74
    fun x(tower: Int): Double = if (tower == 0) LEFT_X else RIGHT_X
}

internal object Bench {
    val BAR = Vec3(0.6, 1.0, 1.385)
}

internal object FloorBar {
    val CENTER = Vec3(1.5, 0.5, 0.42)
}

internal object BigKettlebell {
    val CENTER = Vec3(0.5, 0.72, 0.0)
    const val RADIUS = 0.195
}

internal object Ring {
    const val FLOOR_Z = 0.32
    const val FRONT_X = 3.55
    const val GATE_FROM_Y = 1.35
    const val GATE_TO_Y = 2.35
}

internal object WaterCooler {
    val TAP = Vec3(0.4, 0.84, 0.8)
}

internal const val JUMP_BOX_HEIGHT = 0.6

/** Was je Stufe auf einer langen Stange liegt. */
internal val LONG_BAR_LOAD = listOf(
    listOf(PlateSpec(0.42, 0.11, PLATE_1)),
    listOf(PlateSpec(0.42, 0.11, PLATE_1), PlateSpec(0.42, 0.1, PLATE_2)),
    listOf(PlateSpec(0.42, 0.1, PLATE_1), PlateSpec(0.42, 0.09, PLATE_2), PlateSpec(0.32, 0.07, ACCENT)),
)
internal const val LONG_BAR_HALF = 1.12
internal const val LONG_BAR_END = 1.48

/** Kurze Stange auf der Flachbank. */
internal val SHORT_BAR_LOAD = listOf(
    listOf(PlateSpec(0.33, 0.09, PLATE_1)),
    listOf(PlateSpec(0.33, 0.09, PLATE_1), PlateSpec(0.33, 0.08, PLATE_2)),
    listOf(PlateSpec(0.33, 0.08, PLATE_1), PlateSpec(0.33, 0.08, PLATE_2), PlateSpec(0.26, 0.06, ACCENT)),
)
internal const val SHORT_BAR_HALF = 0.64
internal const val SHORT_BAR_END = 0.98

/** Platz einer Kurzhantel: Mitte und Radius der Köpfe. */
internal class DumbbellPlace(val center: Vec3, val radius: Double)

/** Eine Ablage im Hantelregal. */
internal class RackTier(val z: Double, val y: Double, val radius: Double)

internal val RACK_TIERS = listOf(RackTier(0.42, 0.36, 0.146), RackTier(0.98, 0.13, 0.118), RackTier(1.5, -0.02, 0.1))

/** Platz [index] im Regal, die vordere Ablage zuerst. */
internal fun rackPlace(index: Int, columns: Int, firstX: Double = 0.41): DumbbellPlace {
    val tier = RACK_TIERS[index / columns]
    val column = index % columns
    val radius = tier.radius + column * 0.005
    return DumbbellPlace(Vec3(firstX + column * 0.437, tier.y + 0.232, tier.z - 0.04 + radius), radius)
}

internal const val WIDE_RACK_COLUMNS = 6
internal const val SMALL_RACK_COLUMNS = 2
internal const val SMALL_RACK_FIRST_X = 0.28

/** Welche Plätze im großen Regal auf Stufe 1 belegt sind. */
internal val WIDE_RACK_START = listOf(0, 1, 2, 3, 6, 7, 8, 9)

/** Kurzhanteln auf Stufe 1 liegen am Boden, erst das vordere Paar, dann das hintere. */
internal val FLOOR_DUMBBELLS = listOf(
    DumbbellPlace(Vec3(0.3, 0.66, 0.122), 0.122),
    DumbbellPlace(Vec3(0.7, 0.66, 0.122), 0.122),
    DumbbellPlace(Vec3(0.3, 0.3, 0.098), 0.098),
    DumbbellPlace(Vec3(0.66, 0.28, 0.098), 0.098),
)
