package io.github.paixent.gymtracker.core.gymengine.solid

import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt

/** Welche Rolle ein Teil in den Reihenfolgeregeln für Gelenke und Griffe spielt. */
internal enum class Role {
    NONE, PELVIS, BELLY, CHEST, NECK, HEAD, HAIR, PONYTAIL, UPPER_ARM, SLEEVE, FOREARM, HAND,

    /** Oberschenkel ab der Hüfte, bei kurzer Hose nur das Hosenbein. */
    THIGH,

    /** Nackter Oberschenkel unter der kurzen Hose. */
    BARE_THIGH,
    SHIN, SOLE, FOOT, STACK, STACK_GAP, GRIP, GLOVE,
}

/** Teile einer Kette teilen sich einen Umriss, damit Gelenke keine Naht zeigen. */
internal object Chain {
    const val NONE = 0
    const val TORSO = 1
    const val PONYTAIL = 2
    fun arm(side: Int): Int = if (side < 0) 3 else 4
    fun leg(side: Int): Int = if (side < 0) 5 else 6
}

/** Ein starrer Körper im Raum: [mesh] und wohin er gerade gedreht und verschoben ist. Alles wird je Bild überschrieben. */
internal class Part(
    @JvmField val mesh: Mesh,
    @JvmField val role: Role = Role.NONE,
    /** -1 rechts, 1 links, 0 keine Seite. */
    @JvmField val side: Int = 0,
    @JvmField val chain: Int = Chain.NONE,
    @JvmField val isFigure: Boolean = false,
    @JvmField val isLimb: Boolean = false,
    @JvmField val tag: Tag? = null,
) {
    @JvmField val uid = nextUid.incrementAndGet()

    /** Drei Spalten für die eigenen Achsen (die dritte evtl. gestreckt), dann der Ursprung. */
    @JvmField val matrix = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0)

    /** Dieselben Achsen ohne Streckung. */
    @JvmField val rotation = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    // ab hier von PartRenderer.update gefüllt
    @JvmField val world = FloatArray(3 * mesh.vertexCount)
    @JvmField val screenX = FloatArray(mesh.vertexCount)
    @JvmField val screenY = FloatArray(mesh.vertexCount)

    /** Lichtwert je Ecke. */
    @JvmField val light = FloatArray(mesh.vertexCount)
    @JvmField val isVisible = BooleanArray(mesh.faceCount)

    /** Umriss auf dem Bildschirm, x und y abwechselnd. */
    @JvmField val outline = FloatArray(2 * (mesh.vertexCount + mesh.edgeCount))
    @JvmField var outlineSize = 0
    @JvmField var left = 0f
    @JvmField var top = 0f
    @JvmField var right = 0f
    @JvmField var bottom = 0f
    @JvmField val center = Point3()
    @JvmField val axisStart: Point3? = mesh.axis?.let { Point3() }
    @JvmField val axisEnd: Point3? = mesh.axis?.let { Point3() }
    @JvmField val directions = Array(mesh.directions.size / 3) { Point3() }

    /** Steht gerade hinter der Wand und ist nur durch die offene Tür zu sehen. */
    @JvmField var isBehindDoor = false

    /** Zeile der Palette, siehe [brightness]. */
    @JvmField var shadeRow = Palette.row(1.0)

    var brightness: Double = 1.0
        set(value) {
            field = value
            shadeRow = Palette.row(value)
        }

    /** Eigene Achsen [u], [w], [d] mit Länge 1 und Ursprung [origin]. Entlang [d] um [stretch] gestreckt. */
    fun place(u: Point3, w: Point3, d: Point3, origin: Point3, stretch: Double = 1.0) {
        val m = matrix
        val r = rotation
        r[0] = u.x; r[1] = u.y; r[2] = u.z
        r[3] = w.x; r[4] = w.y; r[5] = w.z
        r[6] = d.x; r[7] = d.y; r[8] = d.z
        for (i in 0 until 6) m[i] = r[i]
        m[6] = d.x * stretch
        m[7] = d.y * stretch
        m[8] = d.z * stretch
        m[9] = origin.x
        m[10] = origin.y
        m[11] = origin.z
    }

    /** Legt die eigene z-Achse von [a] nach [b]. Mit [length] wird das Teil auf diese Strecke gezogen. */
    fun placeAlong(a: Point3, b: Point3, length: Double = 0.0) {
        var x = b.x - a.x
        var y = b.y - a.y
        var z = b.z - a.z
        val l = sqrt(x * x + y * y + z * z).let { if (it == 0.0) 1e-6 else it }
        x /= l
        y /= l
        z /= l
        // quer zur Blickrichtung, damit die Ecken am Umriss liegen bleiben und beim Drehen nichts flimmert
        var ux = y - z
        var uy = z - x
        var uz = x - y
        var s = sqrt(ux * ux + uy * uy + uz * uz)
        if (s < 1e-3) {
            ux = 0.7071
            uy = -0.7071
            uz = 0.0
            s = 1.0
        }
        ux /= s
        uy /= s
        uz /= s
        val m = matrix
        val r = rotation
        r[0] = ux; r[1] = uy; r[2] = uz
        r[3] = y * uz - z * uy
        r[4] = z * ux - x * uz
        r[5] = x * uy - y * ux
        r[6] = x; r[7] = y; r[8] = z
        for (i in 0 until 6) m[i] = r[i]
        val stretch = if (length != 0.0) l / length else 1.0
        m[6] = x * stretch
        m[7] = y * stretch
        m[8] = z * stretch
        m[9] = a.x
        m[10] = a.y
        m[11] = a.z
    }

    fun transform(x: Double, y: Double, z: Double, out: Point3): Point3 {
        val m = matrix
        return out.set(
            m[0] * x + m[3] * y + m[6] * z + m[9],
            m[1] * x + m[4] * y + m[7] * z + m[10],
            m[2] * x + m[5] * y + m[8] * z + m[11],
        )
    }

    private companion object {
        val nextUid = AtomicInteger()
    }
}
