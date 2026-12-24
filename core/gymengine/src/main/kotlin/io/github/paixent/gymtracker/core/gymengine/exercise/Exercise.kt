package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.body.Joints
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.fraction
import io.github.paixent.gymtracker.core.gymengine.geometry.mix
import io.github.paixent.gymtracker.core.gymengine.geometry.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor

/** Was die Hände halten. */
internal enum class Hold {
    DUMBBELLS, GOBLET,

    /** Eine Kurzhantel in beiden Händen. */
    ONE_DUMBBELL,
    KETTLEBELL, KETTLEBELL_GOBLET, KETTLEBELL_ONE_HAND, BAR, BAR_ON_BACK, ROPE, HANDLES, GLOVES, JUMP_ROPE, CUP,
    ;

    val isDumbbell: Boolean get() = this == DUMBBELLS || this == GOBLET || this == ONE_DUMBBELL
    val isKettlebell: Boolean get() = this == KETTLEBELL || this == KETTLEBELL_GOBLET || this == KETTLEBELL_ONE_HAND
}

/** Haltung als Funktion der Zeit, für Übungen, die sich nicht durch wenige Haltungen beschreiben lassen. */
internal fun interface Motion {
    /** [phase] läuft von 0 bis 1 durch eine Wiederholung. */
    fun PosePair.move(phase: Double)
}

/** Bezugspunkt einer Haltung, im Gerät oder ohne Gerät im Raum. */
internal class PoseFrame(
    @JvmField val x: Double,
    @JvmField val y: Double,
    @JvmField val yaw: Double,
    /** Höhe des Bodens. */
    @JvmField val z: Double = 0.0,
    /** Höhe des Sitzes oder der Stange. Von hier aus wird die Haltung auf die Körpergröße gebracht. */
    @JvmField val support: Double = 0.0,
    /** Auch die Füße hängen an [support]. */
    @JvmField val isHanging: Boolean = false,
    /** Ziele der Hände hängen an der Brust. */
    @JvmField val isHandOnChest: Boolean = false,
) {
    fun movedTo(x: Double, y: Double, yaw: Double = this.yaw) = PoseFrame(x, y, yaw, z, support, isHanging, isHandOnChest)
}

/** Stelle auf dem Boden mit Blickrichtung. */
internal class Stand(val x: Double, val y: Double, val yaw: Double)

/** Legt fest, wohin Hände an festen Griffen gehören, in Gerätekoordinaten. */
internal fun interface HandRail {
    fun at(pose: PoseValues, side: Int, out: Point3)
}

/** Richtung, die sich aus den Gelenken ergibt. */
internal fun interface JointDirection {
    fun of(joints: Joints, out: Point3)
}

/** Eine Übung mit ihrer Bewegung. Wird beim Anlegen einmal gefüllt und danach nicht mehr geändert. */
internal class Exercise(val id: String, val nameDe: String, fill: Exercise.() -> Unit) {
    /** Dauer einer Wiederholung in Sekunden. */
    var seconds = 2.0

    /** Gerät, an dem sie stattfindet. Null heißt frei im Raum. */
    var item: Equipment? = null

    /** Eines davon muss im Gym stehen, dort kommen die Gewichte her. */
    var needs: List<Equipment> = emptyList()

    /** Braucht die Bank mit Langhantel. */
    var needsBar = false
    var hold: Hold? = null
        set(value) {
            field = value
            if (value?.isDumbbell == true && needs.isEmpty()) needs = DUMBBELL_SOURCES
            if (value?.isKettlebell == true) needs = listOf(Equipment.KETTLEBELLS)
        }
    var frame = PoseFrame(0.0, 0.0, 0.0)

    /** Hier steht das Männchen, bevor es anfängt, und bei [otherEntry] auf der anderen Seite des Geräts. */
    var entry = Stand(0.0, 0.0, 0.0)
    var otherEntry: Stand? = null

    /** Zahl der Wiederholungen, 0 richtet sich nach der Dauer. */
    var repetitions = 0

    /** Dauer am Stück ohne Sätze, 0 für Übungen mit Sätzen. */
    var stretchSeconds = 0.0

    /** Um diesen Anteil einer Wiederholung läuft die rechte Seite versetzt. */
    var rightOffset = 0.0

    /** Läuft ohne Halt durch die Haltungen, etwa beim Laufen. */
    var isFlowing = false

    /** Wie die Stange aus der Halterung kommt: null gar nicht, sonst die Stelle, an der das Männchen sie nimmt. */
    var unrackAt: PoseFrame? = null

    /** Die Stange liegt am Boden. */
    var isFromFloor = false

    /** Geschwindigkeit des Laufbands in Feldern je Wiederholung. */
    var belt = 0.0

    /** Darf von allen vier Seiten gemacht werden. */
    var isFromAnySide = false

    /** Höhe der beiden Rollen am Kabelzug und welche davon benutzt werden. */
    var pulleyHeights = doubleArrayOf(1.4, 1.4)
    var usesLeftPulley = true
    var usesRightPulley = true

    /** Die Hand zieht den Griff der anderen Seite. */
    var isCrossed = false

    /** Zahl der Wege, die mit den Gewichten gegangen werden. */
    var walks = 0
    var isWarmUp = false
    var isBreak = false

    var handRail: HandRail? = null

    /** Wie die einzelne Hantel liegt. Null heißt senkrecht. */
    var weightAxis: JointDirection? = null

    /** So weit hängt die Mitte der Hantel an [weightAxis] über den Händen. */
    var weightDrop = 0.0

    /** Richtung von der Kugel zum Griff der Kettlebell. Null heißt, sie hängt an den Armen. */
    var kettlebellAxis: JointDirection? = null

    private val base = PoseValues()
    private val keyTimes = ArrayList<Double>()
    private val keyPoses = ArrayList<PoseValues>()
    private var motion: Motion? = null

    /** Haltungen auf dem Weg vom Stehen zur ersten Haltung. */
    val mounts = ArrayList<PoseValues>()

    init {
        fill()
    }

    fun station(item: Equipment, x: Double, y: Double, yaw: Double = 0.0, z: Double = 0.0, support: Double = 0.0) {
        this.item = item
        frame = PoseFrame(x, y, yaw, z, support)
    }

    /** Frei im Raum, 45 Grad schaut zum Betrachter. */
    fun facing(yaw: Double) {
        frame = PoseFrame(0.0, 0.0, yaw)
    }

    fun handsOnChest() {
        frame = with(frame) { PoseFrame(x, y, yaw, z, support, isHanging, isHandOnChest = true) }
    }

    fun hanging() {
        frame = with(frame) { PoseFrame(x, y, yaw, z, support, isHanging = true, isHandOnChest) }
    }

    fun base(vararg shared: PosePair.() -> Unit, pose: PosePair.() -> Unit = {}) {
        base.set(poseOf(*shared, pose = pose))
    }

    /** Haltung zum Zeitpunkt [time], ergänzt [base]. Mit [until] bleibt sie so lange stehen. */
    fun key(time: Double, vararg shared: PosePair.() -> Unit, until: Double = time, pose: PosePair.() -> Unit = {}) {
        val values = poseOf(*shared, base = base, pose = pose)
        keyTimes += time
        keyPoses += values
        if (until != time) {
            keyTimes += until
            keyPoses += values
        }
    }

    /** Ab [time] wieder wie am Anfang. */
    fun backToStart(time: Double) {
        keyTimes += time
        keyPoses += keyPoses[0]
    }

    fun mount(vararg shared: PosePair.() -> Unit, pose: PosePair.() -> Unit = {}) {
        mounts += poseOf(*shared, base = base, pose = pose)
    }

    fun move(motion: Motion) {
        this.motion = motion
    }

    fun keyPose(index: Int): PoseValues = keyPoses[index]

    val repetitionCount: Int
        get() = when {
            stretchSeconds > 0 -> Math.round(stretchSeconds / seconds).toInt()
            repetitions > 0 -> repetitions
            else -> if (seconds > 2.6) 5 else 6
        }

    /** Haltung beider Seiten zum Zeitpunkt [phase], gezählt in Wiederholungen. */
    fun sample(phase: Double, out: PosePair) {
        val hasOffset = rightOffset != 0.0
        out.writeTo(left = true, right = !hasOffset)
        sampleSide(phase, out)
        if (hasOffset) {
            out.writeTo(left = false, right = true)
            sampleSide(phase + rightOffset, out)
        }
        out.writeTo(left = true, right = true)
    }

    private fun sampleSide(phase: Double, out: PosePair) {
        val t = fraction(phase)
        val m = motion
        if (m != null) {
            out.set(base)
            with(m) { out.move(t) }
            return
        }
        val target = if (out.writesToLeft) out.left else out.right
        sampleKeys(t, target)
        if (out.writesToBoth) out.right.set(out.left)
    }

    private fun sampleKeys(phase: Double, out: PoseValues) {
        val n = keyTimes.size
        var i = if (phase < keyTimes[0]) -1 else n - 1
        if (i >= 0) for (k in 0 until n) if (keyTimes[k] <= phase + 1e-9) i = k
        val from = time(i)
        val to = time(i + 1)
        val t = (phase - from) / (to - from)
        if (isFlowing) {
            out.spline(pose(i - 1), pose(i), pose(i + 1), pose(i + 2), time(i - 1), from, to, time(i + 2), t)
        } else {
            val soft = t * t * t * (t * (6 * t - 15) + 10) * 0.5 + (0.5 - 0.5 * cos(PI * t)) * 0.5
            out.mix(pose(i), pose(i + 1), soft)
        }
    }

    private fun pose(i: Int): PoseValues = keyPoses[Math.floorMod(i, keyPoses.size)]
    private fun time(i: Int): Double = keyTimes[Math.floorMod(i, keyTimes.size)] + floor(i / keyTimes.size.toDouble())

    companion object {
        val DUMBBELL_SOURCES = listOf(Equipment.KURZHANTELN, Equipment.HANTELREGAL)

        fun poseOf(vararg shared: PosePair.() -> Unit, base: PoseValues = PoseValues(), pose: PosePair.() -> Unit = {}): PoseValues {
            val pair = PosePair()
            pair.set(base)
            for (s in shared) pair.s()
            pair.pose()
            return pair.left
        }
    }
}

/** Werte zu festen Zeiten mit weichen Übergängen dazwischen. Je Zeile eine Zeit und dann [width] Werte. */
internal class Track(private val width: Int, private vararg val rows: Double) {
    /** Wert Nummer [component] zum Zeitpunkt [phase] von 0 bis 1. */
    fun at(phase: Double, component: Int = 0): Double {
        val step = width + 1
        val last = rows.size / step - 1
        var i = 0
        while (i < last && rows[(i + 1) * step] <= phase) i++
        val j = minOf(last, i + 1)
        val from = rows[i * step]
        val to = rows[j * step]
        val t = if (to > from) smooth((phase - from) / (to - from)) else 0.0
        return mix(rows[i * step + 1 + component], rows[j * step + 1 + component], t)
    }
}
