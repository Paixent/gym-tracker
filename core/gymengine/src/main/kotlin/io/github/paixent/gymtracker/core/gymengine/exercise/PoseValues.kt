package io.github.paixent.gymtracker.core.gymengine.exercise

import io.github.paixent.gymtracker.core.gymengine.geometry.mix

/**
 * Haltung in Zahlen, wie sie in den Übungen steht: Felder und Grad, [vorne, Seite, oben], für eine Seite des Körpers.
 * Die andere Seite ist gespiegelt oder bekommt eigene Werte.
 */
internal class PoseValues {
    @JvmField val numbers = DoubleArray(SIZE)

    /** Welche der freiwilligen Angaben gesetzt sind. */
    private var given = 0

    init {
        reset()
    }

    val hipsForward: Double get() = numbers[HIPS]
    val hipsUp: Double get() = numbers[HIPS + 1]

    /** Verschiebung der Hüfte nach links. */
    val hipsSide: Double get() = numbers[SIDE]
    val lean: Double get() = numbers[LEAN]
    val bend: Double get() = numbers[BEND]
    val twist: Double get() = numbers[TWIST]

    /** Ohne Angabe geht der Kopf ein Stück mit dem Oberkörper mit. */
    val head: Double get() = if (has(HAS_HEAD)) numbers[HEAD] else lean * 0.4
    val pitch: Double get() = numbers[PITCH]
    val toes: Double get() = numbers[TOES]
    val press: Double get() = numbers[PRESS]
    val turn: Double get() = numbers[TURN]

    /** Hand an einem Ziel statt über die Winkel des Arms. */
    val hasHand: Boolean get() = has(HAS_HAND)
    val hasGrip: Boolean get() = has(HAS_GRIP)

    /** Stange quer zum Unterarm, Daumen oben. */
    val isHammerGrip: Boolean get() = has(IS_HAMMER_GRIP)

    /** Die Füße haben keinen Boden unter sich. */
    val isInTheAir: Boolean get() = has(IS_IN_THE_AIR)
    val holdsCup: Boolean get() = has(HOLDS_CUP)

    private fun has(flag: Int): Boolean = given and flag != 0

    fun flag(flag: Int, isSet: Boolean) {
        given = if (isSet) given or flag else given and flag.inv()
    }

    fun set(slot: Int, a: Double) {
        numbers[slot] = a
    }

    fun set(slot: Int, a: Double, b: Double) {
        numbers[slot] = a
        numbers[slot + 1] = b
    }

    fun set(slot: Int, a: Double, b: Double, c: Double) {
        numbers[slot] = a
        numbers[slot + 1] = b
        numbers[slot + 2] = c
    }

    fun set(o: PoseValues): PoseValues {
        o.numbers.copyInto(numbers)
        given = o.given
        return this
    }

    /** Zurück zum ruhigen Stehen. */
    fun reset() {
        DEFAULTS.copyInto(numbers)
        given = 0
    }

    /** Zwischen [a] und [b]. Was nur eine der beiden angibt, kommt von [a]. */
    fun mix(a: PoseValues, b: PoseValues, t: Double) {
        for (i in 0 until SIZE) numbers[i] = mix(a.numbers[i], b.numbers[i], t)
        given = a.given
        keepSingle(a, b, HAS_HEAD, HEAD, 1)
        keepSingle(a, b, HAS_ARM, ARM, 3)
        keepSingle(a, b, HAS_HAND, HAND, 3)
        keepSingle(a, b, HAS_GRIP, GRIP, 3)
    }

    private fun keepSingle(a: PoseValues, b: PoseValues, flag: Int, slot: Int, count: Int) {
        if (a.has(flag) && !b.has(flag)) for (i in slot until slot + count) numbers[i] = a.numbers[i]
    }

    /** Glatte Kurve durch vier Haltungen zu den Zeiten [t0] bis [t3], bei [t] zwischen [b] und [c]. */
    fun spline(a: PoseValues, b: PoseValues, c: PoseValues, d: PoseValues, t0: Double, t1: Double, t2: Double, t3: Double, t: Double) {
        val h = t2 - t1
        val s2 = t * t
        val s3 = s2 * t
        for (i in 0 until SIZE) {
            val slope1 = (c.numbers[i] - a.numbers[i]) / (t2 - t0)
            val slope2 = (d.numbers[i] - b.numbers[i]) / (t3 - t1)
            numbers[i] = (2 * s3 - 3 * s2 + 1) * b.numbers[i] + (s3 - 2 * s2 + t) * h * slope1 +
                (3 * s2 - 2 * s3) * c.numbers[i] + (s3 - s2) * h * slope2
        }
        given = b.given
    }

    companion object {
        // Plätze in numbers
        const val HIPS = 0
        const val LEAN = 2
        const val BEND = 3
        const val TWIST = 4
        const val HEAD = 5
        const val FOOT = 6
        const val PITCH = 9
        const val TOES = 10
        const val KNEE = 11
        const val ELBOW = 14
        const val ARM = 17
        const val HAND = 20
        const val GRIP = 23
        const val SIDE = 26
        const val PRESS = 27
        const val TURN = 28
        private const val SIZE = 29

        const val HAS_HEAD = 1
        const val HAS_ARM = 2
        const val HAS_HAND = 4
        const val HAS_GRIP = 8
        const val IS_HAMMER_GRIP = 16
        const val IS_IN_THE_AIR = 32
        const val HOLDS_CUP = 64

        private val DEFAULTS = DoubleArray(SIZE).also {
            it[HIPS + 1] = 0.97
            it[FOOT + 1] = 0.15
            it[TOES] = 8.0
            it[KNEE] = 1.0
            it[KNEE + 1] = 0.12
            it[KNEE + 2] = 0.1
            it[ELBOW] = -0.6
            it[ELBOW + 1] = 0.35
            it[ELBOW + 2] = -0.5
        }
    }
}

/**
 * Haltung beider Seiten. Setzer wirken auf beide, in [onLeft] und [onRight] nur auf eine. Rumpf und Kopf kommen immer von links.
 * Nichts hier legt Objekte an, denn die Bewegungen laufen in der Bildschleife.
 */
internal class PosePair {
    @JvmField val left = PoseValues()
    @JvmField val right = PoseValues()
    private var writesLeft = true
    private var writesRight = true
    val writesToLeft: Boolean get() = writesLeft
    val writesToBoth: Boolean get() = writesLeft && writesRight

    fun side(side: Int): PoseValues = if (side < 0) right else left

    fun writeTo(left: Boolean, right: Boolean) {
        writesLeft = left
        writesRight = right
    }

    inline fun onLeft(write: () -> Unit) {
        writeTo(left = true, right = false)
        write()
        writeTo(left = true, right = true)
    }

    inline fun onRight(write: () -> Unit) {
        writeTo(left = false, right = true)
        write()
        writeTo(left = true, right = true)
    }

    fun set(o: PoseValues) {
        if (writesLeft) left.set(o)
        if (writesRight) right.set(o)
    }

    private fun put(slot: Int, a: Double) {
        if (writesLeft) left.set(slot, a)
        if (writesRight) right.set(slot, a)
    }

    private fun put(slot: Int, a: Double, b: Double, c: Double) {
        if (writesLeft) left.set(slot, a, b, c)
        if (writesRight) right.set(slot, a, b, c)
    }

    private fun flag(flag: Int, isSet: Boolean = true) {
        if (writesLeft) left.flag(flag, isSet)
        if (writesRight) right.flag(flag, isSet)
    }

    /** Hüfte vor und über dem Punkt zwischen den Füßen. */
    fun hips(forward: Double, up: Double) {
        put(PoseValues.HIPS, forward)
        put(PoseValues.HIPS + 1, up)
    }

    fun foot(forward: Double, side: Double, up: Double) = put(PoseValues.FOOT, forward, side, up)

    /** Richtung, in die das Knie zeigt. */
    fun knee(forward: Double, side: Double, up: Double) = put(PoseValues.KNEE, forward, side, up)

    /** Richtung, in die der Ellbogen zeigt, wenn die Hand ein Ziel hat. */
    fun elbow(forward: Double, side: Double, up: Double) = put(PoseValues.ELBOW, forward, side, up)

    /** Arm über Winkel: nach vorne, zur Seite, Beugung im Ellbogen. Gilt nur ohne [hand]. */
    fun arm(flexed: Double, abducted: Double, elbow: Double) {
        put(PoseValues.ARM, flexed, abducted, elbow)
        flag(PoseValues.HAS_ARM)
    }

    fun hand(forward: Double, side: Double, up: Double) {
        put(PoseValues.HAND, forward, side, up)
        flag(PoseValues.HAS_HAND)
    }

    /** Richtung der Stange in der Faust. */
    fun grip(forward: Double, side: Double, up: Double) {
        put(PoseValues.GRIP, forward, side, up)
        flag(PoseValues.HAS_GRIP)
    }

    fun hammerGrip() = flag(PoseValues.IS_HAMMER_GRIP)

    fun inTheAir() = flag(PoseValues.IS_IN_THE_AIR)

    /** Neigung des Oberkörpers nach vorne. */
    var lean: Double
        get() = left.lean
        set(v) = put(PoseValues.LEAN, v)

    /** Rundung des Rückens. */
    var bend: Double
        get() = left.bend
        set(v) = put(PoseValues.BEND, v)
    var twist: Double
        get() = left.twist
        set(v) = put(PoseValues.TWIST, v)
    var head: Double
        get() = left.head
        set(v) {
            put(PoseValues.HEAD, v)
            flag(PoseValues.HAS_HEAD)
        }

    /** Neigung des Fußes, über 0 ist die Ferse oben. */
    var pitch: Double
        get() = left.pitch
        set(v) = put(PoseValues.PITCH, v)

    /** Fußspitzen nach außen. */
    var toes: Double
        get() = left.toes
        set(v) = put(PoseValues.TOES, v)
    var hipsSide: Double
        get() = left.hipsSide
        set(v) = put(PoseValues.SIDE, v)

    /** Weg des Arms der Brustpresse, 0 bis 1. */
    var press: Double
        get() = left.press
        set(v) = put(PoseValues.PRESS, v)

    /** Umdrehungen der Kurbel. */
    var turn: Double
        get() = left.turn
        set(v) = put(PoseValues.TURN, v)
    var holdsCup: Boolean
        get() = left.holdsCup
        set(v) = flag(PoseValues.HOLDS_CUP, v)
}
