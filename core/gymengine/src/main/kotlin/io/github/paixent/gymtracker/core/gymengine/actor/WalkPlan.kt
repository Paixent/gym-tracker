package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.body.BodyShape
import io.github.paixent.gymtracker.core.gymengine.body.LimbTarget
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.body.Torso
import io.github.paixent.gymtracker.core.gymengine.body.WorldPose
import io.github.paixent.gymtracker.core.gymengine.floorplan.FloorPoint
import io.github.paixent.gymtracker.core.gymengine.floorplan.PathCurve
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.radians
import io.github.paixent.gymtracker.core.gymengine.geometry.smooth
import io.github.paixent.gymtracker.core.gymengine.geometry.wrapDegrees
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Höhe des Bodens an einer Stelle, etwa auf dem Laufband. */
internal fun interface Ground {
    fun heightAt(x: Double, y: Double): Double
}

/**
 * Gehen mit festen Fußabdrücken: Die Abdrücke stehen vorher fest, die Hüfte gleitet darüber, die Beine folgen. So kann kein Fuß rutschen.
 * Die Zeit läuft in Schritten: Abdruck m ist zur Zeit m erreicht, davor schwingt sein Fuß.
 */
internal class WalkPlan(
    points: List<FloorPoint>, start: WorldPose, private val startYaw: Double, end: WorldPose, private val endYaw: Double,
    private val shape: BodyShape, private val ground: Ground?, private val startHeight: Double,
) {
    private class Footprint(val side: Int, val x: Double, val y: Double, val z: Double, val yaw: Double)

    private val curve = PathCurve(points)
    private val pathSteps = max(1, (curve.length / (STRIDE * shape.size)).roundToInt())
    private val stride = curve.length / pathSteps
    private val pathStartYaw = curve.yaw(0.0)
    private val pathEndYaw = curve.yaw(curve.length)
    private val startTurn = wrapDegrees(pathStartYaw - startYaw)
    private val endTurn = wrapDegrees(endYaw - pathEndYaw)

    // Schritte, um sich vorher und nachher auf der Stelle zu drehen
    private val turnsBefore = stepsToTurn(startTurn)
    private val turnsAfter = stepsToTurn(endTurn)

    /** Dauer in Schritten. */
    val steps = turnsBefore + pathSteps + 1 + turnsAfter

    /** Bei nur einem Schritt schwingen Arme und Hüfte weniger. */
    private val swing = if (pathSteps > 1) 1.0 else 0.6

    // Ergebnis von moveBody
    private var bodyX = 0.0
    private var bodyY = 0.0
    private var bodyYaw = 0.0

    /** Blickrichtung alle Viertelschritte, ohne Sprung bei 180 Grad. So dreht sich ein Fuß immer so herum wie der Körper. */
    private val yaws = DoubleArray(steps * 4 + 1)

    private val footprints: Array<Footprint>
    private val firstRight: Footprint
    private val firstLeft: Footprint

    private val torso = Torso()
    private val from = Point3()
    private val to = Point3()
    private val shift = Point3()

    init {
        moveBody(0.0)
        yaws[0] = bodyYaw
        for (i in 1..steps * 4) {
            moveBody(i / 4.0)
            yaws[i] = yaws[i - 1] + wrapDegrees(bodyYaw - yaws[i - 1])
        }
        firstRight = footprint(-1, start.right, 0.0)
        firstLeft = footprint(1, start.left, 0.0)
        var side = if ((if (turnsBefore > 0) startTurn else if (turnsAfter > 0) endTurn else 1.0) > 0) 1 else -1
        footprints = Array(steps) {
            val step = it + 1
            val print = if (step > steps - 2) footprint(side, end.limb(side), step.toDouble()) else footprintUnderBody(side, step)
            side = -side
            print
        }
    }

    private fun stepsToTurn(turn: Double): Int = if (abs(turn) > 50) ceil(abs(turn) / 62).toInt() else 0

    private fun footprint(side: Int, limb: LimbTarget, time: Double) =
        Footprint(side, limb.foot.x, limb.foot.y, limb.foot.z, unwound(limb.footYaw, time))

    private fun footprintUnderBody(side: Int, step: Int): Footprint {
        val yaw: Double
        val x: Double
        val y: Double
        if (step <= turnsBefore) {
            yaw = startYaw + startTurn * step / turnsBefore
            x = curve.x(0.0)
            y = curve.y(0.0)
        } else if (step <= turnsBefore + pathSteps + 1) {
            val way = min(curve.length, (step - turnsBefore) * stride)
            yaw = headingAt(way)
            x = curve.x(way)
            y = curve.y(way)
        } else {
            yaw = pathEndYaw + endTurn * (step - turnsBefore - pathSteps - 1) / turnsAfter
            x = curve.x(curve.length)
            y = curve.y(curve.length)
        }
        val away = shift.setTurned(yaw, 0.0, side * STANCE * shape.size, 0.0)
        val footX = x + away.x
        val footY = y + away.y
        return Footprint(side, footX, footY, ground?.heightAt(footX, footY) ?: 0.0, unwound(yaw, step.toDouble()))
    }

    private fun unwound(yaw: Double, time: Double): Double {
        val body = turnedYaw(time)
        return body + wrapDegrees(yaw - body)
    }

    private fun turnedYaw(time: Double): Double {
        val u = yaws[floor(time * 4).toInt().coerceIn(0, steps * 4)]
        moveBody(time)
        return u + wrapDegrees(bodyYaw - u)
    }

    /** Gelaufene Strecke, am Anfang und Ende sanft. */
    private fun wayAt(t: Double): Double = when {
        t <= 0 -> 0.0
        t < 1 -> stride * t * t / 2
        t <= pathSteps -> (t - 0.5) * stride
        t < pathSteps + 1 -> curve.length - stride * (pathSteps + 1 - t) * (pathSteps + 1 - t) / 2
        else -> curve.length
    }

    private fun headingAt(way: Double): Double {
        var yaw = curve.yaw(way)
        if (turnsBefore == 0) yaw += wrapDegrees(startYaw - yaw) * (1 - smooth(way / 0.7))
        if (turnsAfter == 0) yaw += wrapDegrees(endYaw - yaw) * smooth((way - curve.length + 0.7) / 0.7)
        return yaw
    }

    /** Beim Drehen auf der Stelle dürfen die Füße nicht um eine halbe Drehung zurückbleiben, darum kaum gebremst. */
    private fun turnEase(t: Double): Double = 0.45 * smooth(t) + 0.55 * t.coerceIn(0.0, 1.0)

    private fun moveBody(time: Double) {
        val way: Double
        if (time < turnsBefore) {
            way = 0.0
            bodyYaw = startYaw + startTurn * turnEase(time / turnsBefore)
        } else if (time <= turnsBefore + pathSteps + 1) {
            way = wayAt(time - turnsBefore)
            bodyYaw = headingAt(way)
        } else {
            way = curve.length
            bodyYaw = pathEndYaw + endTurn * turnEase((time - turnsBefore - pathSteps - 1) / max(1, turnsAfter))
        }
        bodyX = curve.x(way)
        bodyY = curve.y(way)
    }

    /** Haltung zur Zeit [time], in Schritten. Mit [carriesDumbbells] hängen die Arme neben dem Körper. */
    fun pose(time: Double, carriesDumbbells: Boolean, posing: Posing, out: WorldPose) {
        val t = time.coerceIn(0.0, steps.toDouble())
        val z = shape.size
        val yaw = turnedYaw(t)
        val x = bodyX
        val y = bodyY
        val strength = smooth(min(t, steps - t) / 0.9) * swing
        out.yaw = yaw
        out.lean = 4 * strength
        out.bend = 3 * strength
        out.head = 1.0
        out.ground = 0.0
        moveFoot(-1, t, yaw, out.right)
        moveFoot(1, t, yaw, out.left)

        val done = floor(t).toInt()
        val inStep = t - done
        val swingingSide = if (done < steps) footprints[done].side else 0
        val sway = -swingingSide * sin(PI * inStep) * 0.022 * z * strength
        val bob = (-0.016 - 0.016 * cos(2 * PI * (t - 0.1))) * strength
        shift.setTurned(yaw, 0.0, sway, 0.0)
        out.hips.set(x + shift.x, y + shift.y, groundUnderHips(t) + (0.965 + bob) * z)

        // die Arme schwingen gegen die Beine, 1 heißt linker Fuß vorne
        val frontSide = if (done > 0) footprints[min(steps, done) - 1].side else -footprints[0].side
        val front = cos(PI * inStep) * frontSide
        out.twist = -7 * front * strength
        torso.set(out, shape)
        moveArm(-1, front * strength, strength, yaw, carriesDumbbells, posing, out.right)
        moveArm(1, -front * strength, strength, yaw, carriesDumbbells, posing, out.left)
    }

    private fun moveArm(side: Int, forward: Double, strength: Double, yaw: Double, isCarrying: Boolean, posing: Posing, out: LimbTarget) {
        if (isCarrying) {
            posing.hangArm(torso, yaw, side, 2 + 5 * forward, 13.0, 12.0, out)
            out.grip.setTurned(yaw, 1.0, -0.1 * side, 0.0).normalize()
        } else {
            posing.hangArm(torso, yaw, side, 3 + 21 * forward, 9.0, 14 + 12 * strength + 10 * max(0.0, forward), out)
        }
        out.hasGrip = isCarrying
    }

    /** Der Boden unter der Hüfte folgt dem Gewicht von einem Abdruck zum nächsten. */
    private fun groundUnderHips(t: Double): Double {
        var height = startHeight
        var before = startHeight
        for (step in 1..steps) {
            val h = footprints[step - 1].z
            val isUp = h > before
            val from = if (isUp) step - 0.12 else step - 0.55
            if (t > from && h != before) height = mix(height, h, smooth((t - from) / (if (isUp) 0.85 else 0.95)))
            before = h
        }
        return height
    }

    private fun moveFoot(side: Int, t: Double, yaw: Double, out: LimbTarget) {
        // letzter Abdruck dieses Fußes und der nächste, gezählt ab 1
        var last = -1
        for (step in 1..steps) if (footprints[step - 1].side == side && step <= t) last = step
        var next = 0
        for (step in max(1, last + 1)..steps) {
            if (footprints[step - 1].side == side) {
                next = step
                break
            }
        }
        val first = if (side < 0) firstRight else firstLeft
        val a = if (last > 0) footprints[last - 1] else first
        val b = if (next > 0) footprints[next - 1] else null
        val heelUp = if (b != null) 34 * reach(a, b) + (if (abs(b.z - a.z) > 0.1) 14 else 0) else 0.0
        val liftOff = if (next > 0) next - 1 + BOTH_FEET else 1e9
        if (b == null || t < liftOff) {
            val landing = if (last > 0) -15 * reach(if (last > 2) footprints[last - 3] else first, a) else 0.0
            var pitch = if (last > 0) landing * (1 - smooth((t - last) / 0.16)) else 0.0
            if (b != null) pitch += heelUp * smooth((t - liftOff + 0.42) / 0.42).pow(1.4)
            rolled(a, pitch, out.foot)
            out.pitch = pitch
            out.footYaw = a.yaw
            out.ground = a.z
        } else {
            swingFoot(a, b, heelUp, (t - liftOff) / (1 - BOTH_FEET), out)
        }
        out.hasGround = true
        out.knee.setTurned(yaw + (out.footYaw - yaw) * 0.5, 1.0, 0.06 * side, 0.1)
    }

    private fun swingFoot(a: Footprint, b: Footprint, heelUp: Double, u: Double, out: LimbTarget) {
        val way = 0.5 * smooth(u) + 0.5 * min(u, 1.0)
        val landing = -15 * reach(a, b)
        rolled(a, heelUp, from)
        rolled(b, landing, to)
        val climb = b.z - a.z
        val lift = (0.055 + 0.045 * reach(a, b) + abs(climb) * 0.32) * shape.size * sin(PI * min(1.0, u * 1.05)).pow(0.9)
        val climbed = if (climb > 0) smooth(u * 1.7) else smooth(u * 1.7 - 0.7)
        out.foot.set(mix(from.x, to.x, way), mix(from.y, to.y, way), mix(from.z - a.z, to.z - b.z, way) + a.z + climb * climbed + lift)
        out.pitch = if (u < 0.28) mix(heelUp, heelUp * 1.35, smooth(u / 0.28)) else mix(heelUp * 1.35, landing, smooth((u - 0.28) / 0.62))
        out.footYaw = mix(a.yaw, b.yaw, smooth(u))
        out.ground = min(a.z, b.z) - 1
    }

    /** Länge des Schritts im Verhältnis zum größten. */
    private fun reach(a: Footprint, b: Footprint): Double = (distance(a.x, a.y, b.x, b.y) / (1.2 * shape.size)).coerceIn(0.0, 1.0)

    /** Rollt den Fuß um [pitch] Grad über Ballen oder Ferse, die dabei liegen bleiben. */
    private fun rolled(f: Footprint, pitch: Double, out: Point3) {
        val pivot = if (pitch > 0) 0.17 else -0.1
        val c = cos(radians(pitch))
        val s = sin(radians(pitch))
        val forward = (pivot - (pivot * c - 0.1 * s)) * shape.size
        val up = (pivot * s + 0.1 * c - 0.1) * shape.size
        out.setTurned(f.yaw, forward, 0.0, 0.0)
        out.set(f.x + out.x, f.y + out.y, f.z + max(0.0, up))
    }

    companion object {
        /** Sekunden je Schritt. */
        const val STEP_SECONDS = 0.43
        private const val STRIDE = 0.74
        private const val STANCE = 0.095

        /** Anteil des Schritts, in dem beide Füße am Boden sind. */
        private const val BOTH_FEET = 0.2
    }
}
