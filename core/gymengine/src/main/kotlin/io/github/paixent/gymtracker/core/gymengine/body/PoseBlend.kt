package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.mixDegrees
import io.github.paixent.gymtracker.core.gymengine.geometry.smooth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Weicher Übergang durch mehrere Haltungen: Die erste und letzte werden erreicht, die dazwischen ziehen nur in ihre Richtung.
 * Hält eigene Zwischenspeicher, damit in der Bildschleife nichts angelegt wird.
 */
internal class PoseBlend(vararg poses: WorldPose) {
    private val poses = poses.map { it }.toTypedArray()
    private val steps = Array(max(1, poses.size - 1)) { WorldPose() }

    fun reversed() = PoseBlend(*poses.reversedArray())

    /** Haltung an der Stelle [t] von 0 bis 1. */
    fun at(t: Double, out: WorldPose): WorldPose {
        var n = poses.size - 1
        if (n == 0) return out.set(poses[0])
        for (i in 0 until n) steps[i].mix(poses[i], poses[i + 1], t)
        while (n > 1) {
            n--
            for (i in 0 until n) steps[i].mix(steps[i], steps[i + 1], t)
        }
        return out.set(steps[0])
    }

    /** Wie [at], aber die Füße gehen nacheinander in kleinen Schritten. [size] ist die Körpergröße. */
    fun stepping(t: Double, size: Double, out: WorldPose): WorldPose {
        val u = smooth(t)
        at(u, out)
        if (poses.size < 2) return out
        step(1, t, 0.0, u, out)
        step(-1, t, 0.36, u, out)
        // ein Bein wird nie länger, der Fuß kommt mit
        follow(out.left.foot, out.hips, size)
        follow(out.right.foot, out.hips, size)
        return out
    }

    private fun step(side: Int, t: Double, delay: Double, u: Double, out: WorldPose) {
        val a = poses[0].limb(side)
        val b = poses[poses.size - 1].limb(side)
        val limb = out.limb(side)
        val way = distance(a.foot.x, a.foot.y, b.foot.x, b.foot.y)
        if (way < 0.02 && abs(a.foot.z - b.foot.z) < 0.02) {
            limb.foot.mix(a.foot, b.foot, u)
            return
        }
        val k = smooth((t - delay) / 0.64)
        val lift = sin(PI * k)
        val climb = max(0.0, b.foot.z - a.foot.z)
        limb.foot.mix(a.foot, b.foot, k)
        limb.foot.z += lift * (min(0.12, way * 0.22) + climb * 0.25)
        limb.footYaw = mixDegrees(a.footYaw, b.footYaw, k)
        limb.pitch = mix(a.pitch, b.pitch, k) + lift * 14
    }

    private fun follow(foot: Point3, hips: Point3, size: Double) {
        val longest = 0.89 * size
        val x = hips.x - foot.x
        val y = hips.y - foot.y
        val z = hips.z - foot.z - 0.1 * size
        val d = sqrt(x * x + y * y + z * z)
        if (d <= longest) return
        val q = 1 - longest / d
        foot.set(foot.x + x * q, foot.y + y * q, foot.z + z * q)
    }
}
