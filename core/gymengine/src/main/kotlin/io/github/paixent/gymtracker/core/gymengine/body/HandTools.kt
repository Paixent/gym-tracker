package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.equipment.BigKettlebell
import io.github.paixent.gymtracker.core.gymengine.equipment.dumbbell
import io.github.paixent.gymtracker.core.gymengine.equipment.kettlebell
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.solid.Disc
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Role
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import io.github.paixent.gymtracker.core.gymengine.solid.toMesh
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Ein Ding in der Hand, seine Teile bewegen sich gemeinsam. Die lange Achse ist z. */
internal class HandTool(@JvmField val parts: Array<Part>) {
    fun placeAlong(from: Point3, to: Point3) {
        for (p in parts) p.placeAlong(from, to)
    }
}

/** Baut die Dinge in den Händen beim ersten Gebrauch und hebt sie auf. */
internal class HandTools(private val isKeller: Boolean) {
    private class Dumbbell(val radius: Double, val side: Int, val tool: HandTool)

    private val dumbbells = ArrayList<Dumbbell>()
    private val kettlebells = arrayOfNulls<HandTool>(2)

    fun dumbbell(radius: Double, side: Int): HandTool {
        for (i in dumbbells.indices) {
            val d = dumbbells[i]
            if (d.radius == radius && d.side == side) return d.tool
        }
        val made = make(side = side, hasHandle = true) { dumbbell(Vec3.ZERO, Vec3.Z, radius) }
        dumbbells += Dumbbell(radius, side, made)
        return made
    }

    /** Der Ursprung liegt im Griff, die Kugel darunter. */
    fun kettlebell(level: Int): HandTool {
        val isAccented = level > 2
        val index = if (isAccented) 1 else 0
        return kettlebells[index] ?: make {
            val base = Vec3(0.0, 0.0, -2.28 * BigKettlebell.RADIUS)
            kettlebell(base, BigKettlebell.RADIUS, isKeller, if (isAccented) Material.ACCENT else Material.PLATE_1)
        }.also { kettlebells[index] = it }
    }

    val rightGlove by lazy(LazyThreadSafetyMode.NONE) { glove(-1) }
    val leftGlove by lazy(LazyThreadSafetyMode.NONE) { glove(1) }

    /** Springseil aus kurzen Stücken der Länge 1. */
    val jumpRope by lazy(LazyThreadSafetyMode.NONE) {
        make { repeat(ROPE_PIECES) { rod(Vec3.ZERO, Vec3.Z, 0.013, Material.ACCENT, 0.013, 6) } }
    }
    val cup by lazy(LazyThreadSafetyMode.NONE) {
        make {
            val cup = rod(Vec3(0.0, 0.0, -0.07), Vec3(0.0, 0.0, 0.07), 0.04, Material.WHITE, 0.052, 12)
            caps(cup, listOf(Disc(0.044, Material.WATER.tone(1))))
        }
    }

    /** Die zwei Enden des Seils am Kabelzug, Länge 1. */
    val leftRope by lazy(LazyThreadSafetyMode.NONE) { ropeEnd() }
    val rightRope by lazy(LazyThreadSafetyMode.NONE) { ropeEnd() }

    private fun ropeEnd() = make { rod(Vec3.ZERO, Vec3.Z, 0.02, Material.ROPE, 0.02, 8) }

    private fun glove(side: Int) = make(Role.GLOVE, side) {
        fun ring(z: Double, radius: Double) = List(12) { i ->
            val t = (i + 0.5) / 12 * 6.2832
            Vec3(radius * cos(t), radius * sin(t), z)
        }
        val rings = listOf(ring(-0.11, 0.058), ring(-0.06, 0.062), ring(-0.02, 0.092), ring(0.05, 0.104), ring(0.11, 0.088), ring(0.15, 0.045))
        loft(rings, if (isKeller) Material.PLATE_1 else Material.RED, listOf(Vec3.Z), smooth = true)
    }

    private fun make(role: Role = Role.NONE, side: Int = 0, hasHandle: Boolean = false, build: SolidBuilder.() -> Unit): HandTool {
        val solids = SolidBuilder().apply(build).solids
        return HandTool(
            Array(solids.size) { i -> Part(solids[i].toMesh(), if (hasHandle && i == solids.lastIndex) Role.GRIP else role, side) },
        )
    }

    companion object {
        const val ROPE_PIECES = 9

        /** Bauch des Springseils an jeder Stelle, 0 an den Händen, 1 in der Mitte. */
        val ROPE_SAG = DoubleArray(ROPE_PIECES + 1) { Math.pow(sin(PI * it / ROPE_PIECES), 0.55) }
    }
}
