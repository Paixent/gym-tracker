package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.room.WALL_HEIGHT
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Ausschnitt des Raums. Alle Längen in dp, [scale] ist die Größe eines Felds.
 * Verschieben und Zoomen dürfen über den Rand hinaus und federn danach zurück.
 */
internal class Camera {
    @JvmField var scale = 0.0
    @JvmField var x = 0.0
    @JvmField var y = 0.0

    /** Bildpunkte je dp. */
    @JvmField var density = 1.0
    @JvmField var width = 0.0
    @JvmField var height = 0.0

    /** Bewegt sich gerade durch Finger, Schwung oder Zurückfedern. */
    @JvmField var isMoving = false

    /** Derselbe Ausschnitt in Bildpunkten. */
    val view = Projection()

    private var room = RoomSize(1, 1)
    private var speedX = 0.0
    private var speedY = 0.0

    // Rückweg zum ganzen Raum
    private var returning = -1.0
    private var fromScale = 0.0
    private var fromX = 0.0
    private var fromY = 0.0

    val hasSize: Boolean get() = width > 0 && height > 0

    /** Bei dieser Größe passt der ganze Raum ins Bild. */
    val fitScale: Double get() = fitScaleOf(room)

    fun fitScaleOf(size: RoomSize): Double =
        min(width / ((size.width + size.depth) * COS30 + 0.5), height / ((size.width + size.depth) / 2.0 + WALL_HEIGHT + 0.9))

    private val fitX: Double get() = width / 2 - (room.width - room.depth) / 2.0 * COS30 * fitScale
    private val fitY: Double get() = height / 2 - ((room.width + room.depth) / 2.0 - WALL_HEIGHT + 0.1) / 2 * fitScale
    private val largestScale: Double get() = max(fitScale * 2.4, 92.0)

    fun resize(widthPixels: Int, heightPixels: Int, density: Double) {
        val zoom = if (hasSize && scale > 0) scale / fitScale else 0.0
        width = widthPixels / density
        height = heightPixels / density
        this.density = density
        if (zoom > 0) {
            scale = fitScale * zoom
            limit(1.0)
        } else {
            showAll()
        }
        updateView()
    }

    /** Ein größerer Raum wird sofort ganz gezeigt. */
    fun setRoom(size: RoomSize) {
        if (size == room) return
        room = size
        returning = -1.0
        if (hasSize) showAll()
        updateView()
    }

    private fun showAll() {
        scale = fitScale
        x = fitX
        y = fitY
    }

    /** Zeigt mit einer kurzen Fahrt wieder den ganzen Raum. */
    fun returnToFit() {
        fromScale = scale
        fromX = x
        fromY = y
        returning = 0.0
        stop()
    }

    /** Hält Schwung und Rückweg an, zum Beispiel weil ein Finger das Bild festhält. */
    fun hold() {
        returning = -1.0
        stop()
    }

    private fun stop() {
        speedX = 0.0
        speedY = 0.0
    }

    fun fling(speedX: Double, speedY: Double) {
        this.speedX = speedX.coerceIn(-FASTEST, FASTEST)
        this.speedY = speedY.coerceIn(-FASTEST, FASTEST)
    }

    /** Verschiebt den Ausschnitt mit dem Finger, am Rand mit Widerstand. */
    fun drag(dx: Double, dy: Double) {
        val left = x - room.depth * COS30 * scale
        val right = x + room.width * COS30 * scale
        val top = y - WALL_HEIGHT * scale
        val bottom = y + ((room.width + room.depth) / 2.0 + 0.4) * scale
        x += dx * if (left > SLACK || right < width - SLACK) 0.45 else 1.0
        y += dy * if (top > SLACK || bottom < height - SLACK) 0.45 else 1.0
    }

    fun shift(dx: Double, dy: Double) {
        x += dx
        y += dy
    }

    /** Vergrößert um [factor], der Punkt ([px], [py]) bleibt stehen. Mit den Fingern geht es etwas über die Grenzen. */
    fun zoomAt(px: Double, py: Double, factor: Double) {
        val to = (scale * factor).coerceIn(fitScale * 0.78, largestScale * 1.18)
        x = px + (x - px) * to / scale
        y = py + (y - py) * to / scale
        scale = to
        returning = -1.0
    }

    /** [isHeld]: Finger liegen auf dem Bild, [isGesture]: und sie bewegen es. */
    fun advance(seconds: Double, isHeld: Boolean, isGesture: Boolean) {
        var isBusy = false
        if (returning >= 0) {
            returning = min(1.0, returning + seconds / 0.32 + 0.001)
            val left = 1 - returning
            val u = 1 - left * left * left
            scale = fromScale + (fitScale - fromScale) * u
            x = fromX + (fitX - fromX) * u
            y = fromY + (fitY - fromY) * u
            if (returning >= 1) returning = -1.0
            isBusy = true
        } else if (!isHeld) {
            if (sqrt(speedX * speedX + speedY * speedY) > 12) {
                x += speedX * seconds
                y += speedY * seconds
                val friction = exp(-seconds * 5.2)
                speedX *= friction
                speedY *= friction
                isBusy = true
            } else {
                stop()
            }
            if (seconds > 0 && limit(1 - exp(-seconds * 13))) isBusy = true
        } else {
            isBusy = isGesture
        }
        isMoving = isBusy
        if (!isBusy) {
            if (abs(scale - fitScale) < 0.02) scale = fitScale
            // auf ganze Bildpunkte, damit die fertigen Bilder scharf bleiben
            x = floor(x * density + 0.5) / density
            y = floor(y * density + 0.5) / density
        }
        updateView()
    }

    private fun updateView() {
        view.scale = scale * density
        view.originX = x * density
        view.originY = y * density
    }

    /** Holt den Raum um den Anteil [share] ins Bild zurück. Wahr, solange etwas nicht passt. */
    private fun limit(share: Double): Boolean {
        val fit = fitScale
        val zoom = scale / fit
        val to = scale.coerceIn(fit, largestScale)
        var isOutside = false
        if (abs(to - scale) > 0.01) {
            val n = scale + (to - scale) * share
            x = width / 2 + (x - width / 2) * n / scale
            y = height / 2 + (y - height / 2) * n / scale
            scale = n
            isOutside = true
        }
        val toX = allowed(-room.depth * COS30 * scale, room.width * COS30 * scale, width, x, zoom)
        val toY = allowed(-WALL_HEIGHT * scale, ((room.width + room.depth) / 2.0 + 0.4) * scale, height, y, zoom)
        if (abs(toX - x) > 0.3 || abs(toY - y) > 0.3) {
            x += (toX - x) * share
            y += (toY - y) * share
            isOutside = true
        } else {
            x = toX
            y = toY
        }
        return isOutside
    }

    /** Nächste erlaubte Lage eines Raums, der von [low] bis [high] reicht. Passt er ganz ins Bild, kommt er in die Mitte. */
    private fun allowed(low: Double, high: Double, size: Double, at: Double, zoom: Double): Double {
        val margin = min(28.0, size * 0.08)
        if (high - low <= size - 2 * margin || zoom <= 1.001) return size / 2 - (low + high) / 2
        return at.coerceIn(size - margin - high, margin - low)
    }

    /** Stelle am Boden unter dem Punkt ([px], [py]), hier die x-Koordinate. */
    fun floorX(px: Double, py: Double): Double = ((px - x) / (COS30 * scale) + (py - y) / scale * 2) / 2
    fun floorY(px: Double, py: Double): Double = ((py - y) / scale * 2 - (px - x) / (COS30 * scale)) / 2

    private companion object {
        /** Schnellster Schwung in dp je Sekunde. */
        const val FASTEST = 2600.0

        /** So weit darf der Rand ins Bild ragen, bevor der Finger Widerstand spürt. */
        const val SLACK = 24.0
    }
}
