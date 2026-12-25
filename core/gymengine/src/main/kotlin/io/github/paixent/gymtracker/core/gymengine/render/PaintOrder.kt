package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Role
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Reihenfolge beim Zeichnen: Was weiter vorne liegt, kommt später. Entschieden wird nur zwischen Teilen, deren Umrisse sich auf dem
 * Bildschirm überdecken, erst nach den Regeln für Gelenke, sonst nach der Ebene mit dem größten Abstand zwischen beiden Körpern.
 */
internal class PaintOrder {
    /** Ergebnis von [sort], gültig bis [count]. */
    var sorted = arrayOfNulls<Part>(64)
        private set
    var count = 0
        private set
    var density = 1.0

    private val rules = JointRules()
    private val nearest = NearestPoints()
    private val memo = OrderMemo()

    // Graph "liegt vor": Nachfolger als verkettete Listen in Feldern
    private var firstAfter = IntArray(64)
    private var blockers = IntArray(64)
    private var edgeTo = IntArray(256)
    private var edgeNext = IntArray(256)
    private var edgeCount = 0

    // Ergebnis der laufenden Suche nach der besten Trennebene
    private var bestGap = 0.0
    private var bestSide = 0

    fun forget() = memo.clear()

    fun sort(parts: List<Part>): Array<Part?> {
        val n = parts.size
        reserve(n)
        for (i in 0 until n) {
            firstAfter[i] = -1
            blockers[i] = 0
        }
        edgeCount = 0
        for (i in 0 until n) {
            val a = parts[i]
            for (j in i + 1 until n) {
                val b = parts[j]
                if (!boxesTouch(a, b)) continue
                val f = if (a.isFigure || b.isFigure) decide(a, b) else decideOnce(a, b)
                if (f > 0) addEdge(j, i) else if (f < 0) addEdge(i, j)
            }
        }
        for (s in 0 until n) {
            val pick = nextToPaint(parts, n)
            blockers[pick] = DONE
            sorted[s] = parts[pick]
            var e = firstAfter[pick]
            while (e >= 0) {
                val k = edgeTo[e]
                if (blockers[k] > 0) blockers[k]--
                e = edgeNext[e]
            }
        }
        count = n
        return sorted
    }

    private fun reserve(n: Int) {
        if (n <= sorted.size) return
        sorted = arrayOfNulls(n * 2)
        firstAfter = IntArray(n * 2)
        blockers = IntArray(n * 2)
    }

    private fun addEdge(from: Int, to: Int) {
        if (edgeCount == edgeTo.size) {
            edgeTo = edgeTo.copyOf(edgeCount * 2)
            edgeNext = edgeNext.copyOf(edgeCount * 2)
        }
        edgeTo[edgeCount] = to
        edgeNext[edgeCount] = firstAfter[from]
        firstAfter[from] = edgeCount++
        blockers[to]++
    }

    /** Das hinterste Teil, vor dem nichts mehr kommen muss. Beißt sich die Reihenfolge im Kreis, das hinterste überhaupt. */
    private fun nextToPaint(parts: List<Part>, n: Int): Int {
        var pick = -1
        var depth = 1e9
        var isFree = false
        for (i in 0 until n) {
            val b = blockers[i]
            if (b < 0) continue
            val c = parts[i].center
            val z = c.x + c.y + c.z
            if (b == 0) {
                if (!isFree || z < depth) {
                    pick = i
                    depth = z
                    isFree = true
                }
            } else if (!isFree && z < depth) {
                pick = i
                depth = z
            }
        }
        return pick
    }

    private fun decide(a: Part, b: Part): Int = if (outlinesTouch(a, b)) compare(a, b) else 0

    /** Zwei Geräteteile tauschen die Reihenfolge nur, wenn sie sich gegeneinander bewegen. Darum wird sie gemerkt. */
    private fun decideOnce(a: Part, b: Part): Int {
        val slot = memo.find(a, b)
        if (memo.isFresh) return memo.value(slot)
        val f = decide(a, b)
        memo.store(slot, f)
        return f
    }

    private fun compare(a: Part, b: Part): Int {
        var r = rules.compare(a, b)
        if (r == 0) r = -rules.compare(b, a)
        return if (r != 0) r else compareByPlane(a, b)
    }

    fun overlaps(a: Part, b: Part): Boolean = boxesTouch(a, b) && outlinesTouch(a, b)

    /** Wie [sort] entscheidet: 1 heißt [a] liegt vor [b], 0 heißt sie überdecken sich nicht. */
    fun compareTouching(a: Part, b: Part): Int = if (boxesTouch(a, b)) decide(a, b) else 0

    private fun boxesTouch(a: Part, b: Part): Boolean =
        !(a.left > b.right || b.left > a.right || a.top > b.bottom || b.top > a.bottom)

    private fun outlinesTouch(a: Part, b: Part): Boolean = !isSeparatedBy(a, b) && !isSeparatedBy(b, a)

    /** Liegt [b] ganz auf der Außenseite einer Kante von [a]? Zwei Umrisse, die sich nur streifen, gelten als getrennt. */
    private fun isSeparatedBy(a: Part, b: Part): Boolean {
        val s = a.outline
        val n = a.outlineSize
        val t = b.outline
        val m = 2 * b.outlineSize
        for (i in 0 until n) {
            val j = if (i + 1 < n) i + 1 else 0
            val nx = s[2 * j + 1].toDouble() - s[2 * i + 1]
            val ny = s[2 * i].toDouble() - s[2 * j]
            val l = sqrt(nx * nx + ny * ny)
            if (l < 0.02) continue
            val limit = nx * s[2 * i] + ny * s[2 * i + 1] - 0.15 * l * density
            var isOutside = true
            var q = 0
            while (q < m) {
                if (nx * t[q] + ny * t[q + 1] < limit) {
                    isOutside = false
                    break
                }
                q += 2
            }
            if (isOutside) return true
        }
        return false
    }

    /** Über 0: [a] liegt vor [b]. */
    private fun compareByPlane(a: Part, b: Part): Int {
        bestGap = -1e9
        bestSide = 0
        val da = a.directions
        val db = b.directions
        for (d in da) tryPlane(a, b, d.x, d.y, d.z)
        for (d in db) tryPlane(a, b, d.x, d.y, d.z)
        for (d in da) for (e in db) tryPlane(a, b, d.y * e.z - d.z * e.y, d.z * e.x - d.x * e.z, d.x * e.y - d.y * e.x)
        val aStart = a.axisStart
        val bStart = b.axisStart
        if (aStart != null || bStart != null) {
            if (aStart != null && bStart != null) {
                nearest.find(aStart, a.axisEnd!!, bStart, b.axisEnd!!)
            } else if (aStart != null) {
                nearest.find(aStart, a.axisEnd!!, b.center, b.center)
            } else {
                nearest.find(bStart!!, b.axisEnd!!, a.center, a.center)
            }
            val p = nearest.first
            val q = nearest.second
            tryPlane(a, b, p.x - q.x, p.y - q.y, p.z - q.z)
        }
        return bestSide
    }

    private fun tryPlane(a: Part, b: Part, nx: Double, ny: Double, nz: Double) {
        val l = sqrt(nx * nx + ny * ny + nz * nz)
        if (l < 0.05) return
        val towardsViewer = (nx + ny + nz) * VIEWER_PART / l
        if (towardsViewer > -0.02 && towardsViewer < 0.02) return
        val s = (if (towardsViewer < 0) -1 else 1) / l
        val x = nx * s
        val y = ny * s
        val z = nz * s
        val p = a.world
        var aMin = 1e9
        var aMax = -1e9
        var i = 0
        while (i < p.size) {
            val d = p[i] * x + p[i + 1] * y + p[i + 2] * z
            if (d < aMin) aMin = d
            if (d > aMax) aMax = d
            i += 3
        }
        val q = b.world
        var bMin = 1e9
        var bMax = -1e9
        i = 0
        while (i < q.size) {
            val d = q[i] * x + q[i + 1] * y + q[i + 2] * z
            if (d < bMin) bMin = d
            if (d > bMax) bMax = d
            i += 3
        }
        if (aMin - bMax > bestGap) {
            bestGap = aMin - bMax
            bestSide = 1
        }
        if (bMin - aMax > bestGap) {
            bestGap = bMin - aMax
            bestSide = -1
        }
    }

    private companion object {
        const val DONE = -1
        const val VIEWER_PART = 0.5773502691896258
    }
}

/** Nächste Punkte zweier Strecken. */
internal class NearestPoints {
    @JvmField val first = Point3()
    @JvmField val second = Point3()

    fun find(aStart: Point3, aEnd: Point3, bStart: Point3, bEnd: Point3) {
        val ax = aEnd.x - aStart.x
        val ay = aEnd.y - aStart.y
        val az = aEnd.z - aStart.z
        val bx = bEnd.x - bStart.x
        val by = bEnd.y - bStart.y
        val bz = bEnd.z - bStart.z
        val rx = aStart.x - bStart.x
        val ry = aStart.y - bStart.y
        val rz = aStart.z - bStart.z
        val a = (ax * ax + ay * ay + az * az).let { if (it == 0.0) 1e-9 else it }
        val e = (bx * bx + by * by + bz * bz).let { if (it == 0.0) 1e-9 else it }
        val f = bx * rx + by * ry + bz * rz
        val c = ax * rx + ay * ry + az * rz
        val b = ax * bx + ay * by + az * bz
        val det = a * e - b * b
        var u = if (det > 1e-9) clamp((b * f - c * e) / det) else 0.5
        var t = (b * u + f) / e
        if (t < 0) {
            t = 0.0
            u = clamp(-c / a)
        } else if (t > 1) {
            t = 1.0
            u = clamp((b - c) / a)
        }
        first.set(aStart.x + ax * u, aStart.y + ay * u, aStart.z + az * u)
        second.set(bStart.x + bx * t, bStart.y + by * t, bStart.z + bz * t)
    }

    private fun clamp(v: Double) = if (v < 0) 0.0 else if (v > 1) 1.0 else v
}

/** Feste Regeln für Gelenke und Griffe. Dort durchdringen sich die Körper, eine Trennebene gibt es nicht. */
private class JointRules {
    private val nearest = NearestPoints()

    /** Über 0: [a] liegt vor [b]. Null, wenn keine Regel passt. */
    fun compare(a: Part, b: Part): Int {
        val i = a.role
        val k = b.role
        if (i == Role.NONE || k == Role.NONE) return 0
        if (a.side == b.side) {
            val r = compareOnSameSide(a, b, i, k)
            if (r != 0) return r
        }
        if (i == Role.PELVIS && k == Role.THIGH) return if (towardsViewer(b.axisEnd!!, b.axisStart!!) > 0.035) -1 else 1
        if (i == Role.BELLY && (k == Role.PELVIS || k == Role.THIGH)) return byCenter(a, b)
        if (i == Role.CHEST && (k == Role.BELLY || k == Role.PELVIS)) return byCenter(a, b)
        if (i == Role.CHEST && k == Role.NECK) return if (pointsAtViewer(b)) -1 else 1
        if ((i == Role.HEAD || i == Role.HAIR) && k == Role.NECK) return 1
        if (i == Role.HAIR && k == Role.HEAD) return byCenter(a, b)
        if (i == Role.PONYTAIL && k == Role.PONYTAIL) return byCenter(a, b)
        if (i == Role.STACK_GAP && k == Role.STACK) return -1
        if (i == Role.GLOVE) {
            if (k == Role.HAND) return 1
            if (k == Role.FOREARM && a.side == b.side) return byCenter(a, b)
        }
        if (k == Role.GRIP && (b.side == a.side || b.side == 0)) {
            if (i == Role.HAND) return 1
            if (i == Role.FOREARM && b.axisStart != null && isHolding(a, b)) return if (pointsAtViewer(a)) -1 else 1
        }
        return if (a.isLimb && b.isLimb) byAxes(a, b) else 0
    }

    private fun compareOnSameSide(a: Part, b: Part, i: Role, k: Role): Int {
        if ((i == Role.SLEEVE && k == Role.UPPER_ARM) || (i == Role.THIGH && k == Role.BARE_THIGH)) return if (pointsAtViewer(b)) -1 else 1
        if ((i == Role.UPPER_ARM && k == Role.FOREARM) || (i == Role.FOREARM && k == Role.HAND) ||
            (k == Role.SHIN && (i == Role.BARE_THIGH || i == Role.THIGH))
        ) {
            val joint = b.axisStart!!
            return if (towardsViewer(a.center, joint) - towardsViewer(b.center, joint) >= 0) 1 else -1
        }
        if (i == Role.SHIN && (k == Role.FOOT || k == Role.SOLE)) return 1
        if (i == Role.FOOT && k == Role.SOLE) return if (towardsViewer(a.center, b.center) > 0) 1 else -1
        return 0
    }

    private fun isHolding(forearm: Part, grip: Part): Boolean {
        nearest.find(forearm.axisStart!!, forearm.axisEnd!!, grip.axisStart!!, grip.axisEnd!!)
        val wrist = forearm.axisEnd
        val dx = wrist.x - nearest.second.x
        val dy = wrist.y - nearest.second.y
        val dz = wrist.z - nearest.second.z
        return sqrt(dx * dx + dy * dy + dz * dz) < 0.12
    }

    private fun byAxes(a: Part, b: Part): Int {
        nearest.find(a.axisStart!!, a.axisEnd!!, b.axisStart!!, b.axisEnd!!)
        val p = nearest.first
        val q = nearest.second
        val d = p.x - q.x + p.y - q.y + p.z - q.z
        return if (abs(d) <= 0.007) 0 else if (d > 0) 1 else -1
    }

    private fun byCenter(a: Part, b: Part): Int = if (towardsViewer(a.center, b.center) >= 0) 1 else -1

    private fun pointsAtViewer(p: Part): Boolean = towardsViewer(p.axisEnd!!, p.axisStart!!) > 0

    /** Wie weit [a] näher beim Betrachter liegt als [b]. */
    private fun towardsViewer(a: Point3, b: Point3): Double = a.x - b.x + a.y - b.y + a.z - b.z
}

/** Merkt sich die Reihenfolge von Paaren, solange beide gleich zueinander stehen. Offene Hashtabelle ohne Objekte. */
private class OrderMemo {
    private val keys = LongArray(CAPACITY)
    private val values = IntArray(CAPACITY)
    private val poses = arrayOfNulls<DoubleArray>(CAPACITY)
    private var size = 0

    /** Ergebnis des letzten [find]: Der gemerkte Wert gilt noch. */
    var isFresh = false
        private set

    fun clear() {
        keys.fill(0)
        size = 0
    }

    fun value(slot: Int): Int = values[slot]

    fun find(a: Part, b: Part): Int {
        val key = a.uid.toLong() shl 32 or b.uid.toLong()
        var slot = slotOf(key)
        if (keys[slot] == 0L) {
            if (size > MAX_SIZE) {
                clear()
                slot = slotOf(key)
            }
            size++
            keys[slot] = key
            if (poses[slot] == null) poses[slot] = DoubleArray(21)
            isFresh = false
        } else {
            isFresh = isSame(poses[slot]!!, a.matrix, b.matrix)
        }
        if (!isFresh) keep(poses[slot]!!, a.matrix, b.matrix)
        return slot
    }

    fun store(slot: Int, value: Int) {
        values[slot] = value
    }

    private fun slotOf(key: Long): Int {
        var slot = (key * -7046029254386353131L ushr 50).toInt()
        while (keys[slot] != 0L && keys[slot] != key) slot = slot + 1 and CAPACITY - 1
        return slot
    }

    private fun isSame(q: DoubleArray, a: DoubleArray, b: DoubleArray): Boolean {
        for (i in 0 until 9) if (abs(a[i] - q[i]) >= 1e-4 || abs(b[i] - q[i + 9]) >= 1e-4) return false
        for (i in 9 until 12) if (abs(a[i] - b[i] - q[i + 9]) >= 1e-4) return false
        return true
    }

    private fun keep(q: DoubleArray, a: DoubleArray, b: DoubleArray) {
        for (i in 0 until 9) {
            q[i] = a[i]
            q[i + 9] = b[i]
        }
        for (i in 9 until 12) q[i + 9] = a[i] - b[i]
    }

    private companion object {
        /** 2 hoch 14, passend zur Verschiebung in [slotOf]. */
        const val CAPACITY = 16384
        const val MAX_SIZE = 6000
    }
}
