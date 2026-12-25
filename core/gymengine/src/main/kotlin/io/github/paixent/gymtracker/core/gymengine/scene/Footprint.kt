package io.github.paixent.gymtracker.core.gymengine.scene

/** Rechteck am Boden. */
internal class Footprint(@JvmField var x: Double = 0.0, @JvmField var y: Double = 0.0, @JvmField var width: Double = 0.0, @JvmField var depth: Double = 0.0) {
    fun set(x: Double, y: Double, width: Double, depth: Double) {
        this.x = x
        this.y = y
        this.width = width
        this.depth = depth
    }

    fun touches(o: Footprint): Boolean = o.x < x + width && x < o.x + o.width && o.y < y + depth && y < o.y + o.depth

    /** 1: liegt vor [o], -1: dahinter, 0: auf dem Bildschirm nebeneinander oder ineinander. */
    fun comparedTo(o: Footprint): Int {
        val isInFront = x >= o.x + o.width - 1e-6 || y >= o.y + o.depth - 1e-6
        val isBehind = o.x >= x + width - 1e-6 || o.y >= y + depth - 1e-6
        return if (isInFront == isBehind) 0 else if (isInFront) 1 else -1
    }
}

/** Rechteck auf dem Bildschirm in Feldern, gemessen vom Nullpunkt des Raums. */
internal class ScreenArea {
    @JvmField var left = 0.0
    @JvmField var top = 0.0
    @JvmField var right = 0.0
    @JvmField var bottom = 0.0

    fun clear() {
        left = 1e9
        top = 1e9
        right = -1e9
        bottom = -1e9
    }

    fun include(x: Double, y: Double) = include(x, y, x, y)

    fun include(left: Double, top: Double, right: Double, bottom: Double) {
        if (left < this.left) this.left = left
        if (top < this.top) this.top = top
        if (right > this.right) this.right = right
        if (bottom > this.bottom) this.bottom = bottom
    }

    fun touches(o: ScreenArea): Boolean = left < o.right && o.left < right && top < o.bottom && o.top < bottom
}
