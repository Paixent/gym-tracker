package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.geometry.distance
import kotlin.math.max

/** Was die Finger auslösen können. Punkte in dp. */
internal interface FingerTarget {
    /** Ein Finger liegt auf. Wahr, wenn er etwas trifft, das man wegziehen kann. */
    fun grab(x: Double, y: Double): Boolean
    fun startDragging()
    fun dragTo(x: Double, y: Double)

    /** Losgelassen. Mit [isCancelled] geht alles zurück. */
    fun drop(isCancelled: Boolean)
    fun tap(x: Double, y: Double)
}

/** Deutet die Finger: tippen, doppelt tippen, ziehen, schieben mit Schwung und mit zwei Fingern zoomen. Zeiten in Sekunden. */
internal class Fingers(private val camera: Camera, private val target: FingerTarget) {
    private class Finger(val id: Int, var x: Double, var y: Double, time: Double) {
        /** Die letzten Stellen, für den Schwung beim Loslassen. */
        val xs = DoubleArray(6)
        val ys = DoubleArray(6)
        val times = DoubleArray(6)
        var count = 0

        init {
            remember(time)
        }

        fun remember(time: Double) {
            if (count == xs.size) {
                xs.copyInto(xs, 0, 1)
                ys.copyInto(ys, 0, 1)
                times.copyInto(times, 0, 1)
                count--
            }
            xs[count] = x
            ys[count] = y
            times[count++] = time
        }
    }

    private val fingers = ArrayList<Finger>(4)
    private var isTap = false
    private var tapX = 0.0
    private var tapY = 0.0
    private var hasGrabbed = false
    private var isDragging = false

    // Abstand und Mitte der zwei Finger beim letzten Mal
    private var spread = 0.0
    private var middleX = 0.0
    private var middleY = 0.0

    private var lastTapTime = -1.0
    private var lastTapX = 0.0
    private var lastTapY = 0.0

    val areDown: Boolean get() = fingers.isNotEmpty()

    /** Verschieben oder zoomen gerade das Bild. */
    var isGesture = false
        private set

    fun down(id: Int, x: Double, y: Double, time: Double) {
        fingers.removeAll { it.id == id }
        fingers += Finger(id, x, y, time)
        camera.hold()
        when (fingers.size) {
            1 -> {
                isTap = true
                tapX = x
                tapY = y
                isGesture = false
                isDragging = false
                hasGrabbed = target.grab(x, y)
            }
            2 -> {
                letGo()
                isTap = false
                measure()
            }
        }
    }

    fun move(id: Int, x: Double, y: Double, time: Double) {
        val f = fingers.find { it.id == id } ?: return
        val dx = x - f.x
        val dy = y - f.y
        if (dx == 0.0 && dy == 0.0) return
        f.x = x
        f.y = y
        f.remember(time)
        if (fingers.size >= 2) {
            if (f === fingers[0] || f === fingers[1]) pinch()
            return
        }
        if (isTap && distance(x, y, tapX, tapY) > SLOP) {
            isTap = false
            if (hasGrabbed) {
                isDragging = true
                target.startDragging()
            } else {
                isGesture = true
            }
        }
        if (isTap) return
        if (isDragging) target.dragTo(x, y) else camera.drag(dx, dy)
    }

    private fun measure() {
        val a = fingers[0]
        val b = fingers[1]
        spread = distance(a.x, a.y, b.x, b.y)
        middleX = (a.x + b.x) / 2
        middleY = (a.y + b.y) / 2
    }

    private fun pinch() {
        val oldSpread = spread
        val oldX = middleX
        val oldY = middleY
        measure()
        if (oldSpread > 4) {
            camera.shift(middleX - oldX, middleY - oldY)
            camera.zoomAt(middleX, middleY, max(spread, 1.0) / oldSpread)
        }
        isGesture = true
    }

    fun up(id: Int, time: Double) {
        val f = fingers.find { it.id == id } ?: return
        fingers -= f
        if (fingers.isNotEmpty()) {
            if (fingers.size == 1) fingers[0].apply { count = 0 }.remember(time) else measure()
            isGesture = true
            return
        }
        isGesture = false
        if (isDragging) {
            isDragging = false
            hasGrabbed = false
            target.drop(isCancelled = false)
        } else if (isTap) {
            letGo()
            tapped(f, time)
        } else {
            fling(f, time)
        }
        isTap = false
    }

    fun cancel() {
        fingers.clear()
        isTap = false
        isGesture = false
        letGo()
    }

    private fun letGo() {
        if (hasGrabbed) target.drop(isCancelled = true)
        hasGrabbed = false
        isDragging = false
    }

    private fun tapped(f: Finger, time: Double) {
        if (lastTapTime >= 0 && time - lastTapTime < 0.32 && distance(f.x, f.y, lastTapX, lastTapY) < 28) {
            lastTapTime = -1.0
            camera.returnToFit()
            return
        }
        lastTapTime = time
        lastTapX = f.x
        lastTapY = f.y
        target.tap(tapX, tapY)
    }

    private fun fling(f: Finger, time: Double) {
        val last = f.count - 1
        val seconds = f.times[last] - f.times[0]
        if (seconds > 0.01 && time - f.times[last] < 0.06) camera.fling((f.xs[last] - f.xs[0]) / seconds, (f.ys[last] - f.ys[0]) / seconds)
    }

    private companion object {
        /** So weit darf ein Finger beim Tippen verrutschen, in dp. */
        const val SLOP = 9.0
    }
}
