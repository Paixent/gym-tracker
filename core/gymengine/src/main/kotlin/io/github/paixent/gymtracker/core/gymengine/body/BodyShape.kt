package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.Body

/** Länge der Knochen in Feldern bei Größe 1. Übungen sind für diese Größe geschrieben. */
internal class Bones(
    /** Hüfte von der Mitte zur Seite. */
    @JvmField val hip: Double,
    @JvmField val lowerSpine: Double,
    @JvmField val upperSpine: Double,
    /** Schulter von der Mitte zur Seite. */
    @JvmField val shoulder: Double,
    @JvmField val upperArm: Double,
    @JvmField val forearm: Double,
    @JvmField val thigh: Double,
    @JvmField val shin: Double,
    /** Höhe des Knöchels über der Sohle. */
    @JvmField val ankle: Double,
)

/** Querschnitt des Rumpfs oder Kopfs auf der Höhe [z], um [forward] nach vorne versetzt. */
internal class Slice(val z: Double, val halfDepth: Double, val halfWidth: Double, val forward: Double = 0.0) {
    fun scaled(s: Double) = Slice(z * s, halfDepth * s, halfWidth * s, forward * s)
}

/** Radien am Anfang und Ende eines Glieds. */
internal class Radii(val start: Double, val end: Double)

/** Maße eines Körpers. Alles außer [size] gilt für Größe 1. */
internal class BodyShape(
    @JvmField val size: Double,
    @JvmField val bones: Bones,
    val pelvis: List<Slice>,
    val belly: List<Slice>,
    val chest: List<Slice>,
    val neck: Radii,
    val headSize: Double,
    val hair: HairShape,
    val hasPonytail: Boolean,
    val sleeve: Radii,
    val upperArm: Radii,
    val forearm: Radii,
    val hand: Double,
    val longThigh: Radii,
    val longShin: Radii,
    val shortsLeg: Radii,
    val bareThigh: Radii,
    val bareShin: Radii,
    @JvmField val footSize: Double,
) {
    /** Haare sind ein vergrößerter Kopf, schräg abgeschnitten. */
    class HairShape(val height: Double, val width: Double, val forward: Double, val cutTilt: Double)

    companion object {
        private val MAN = BodyShape(
            size = 1.0,
            bones = Bones(0.114, 0.26, 0.34, 0.28, 0.36, 0.38, 0.44, 0.44, 0.1),
            pelvis = listOf(
                Slice(-0.13, 0.09, 0.14), Slice(-0.09, 0.12, 0.178), Slice(0.0, 0.134, 0.192), Slice(0.07, 0.128, 0.182), Slice(0.09, 0.115, 0.165),
            ),
            belly = listOf(
                Slice(-0.05, 0.128, 0.186), Slice(0.05, 0.134, 0.191), Slice(0.16, 0.14, 0.197), Slice(0.27, 0.144, 0.202), Slice(0.32, 0.125, 0.18),
            ),
            chest = listOf(
                Slice(-0.06, 0.125, 0.176), Slice(0.02, 0.145, 0.208, 0.004), Slice(0.15, 0.172, 0.262, 0.014), Slice(0.25, 0.168, 0.274, 0.012),
                Slice(0.33, 0.135, 0.245), Slice(0.385, 0.098, 0.17, -0.012), Slice(0.425, 0.062, 0.105, -0.018),
            ),
            neck = Radii(0.082, 0.076),
            headSize = 0.95,
            hair = HairShape(1.09, 1.085, -0.004, 0.86),
            hasPonytail = false,
            sleeve = Radii(0.112, 0.101),
            upperArm = Radii(0.088, 0.077),
            forearm = Radii(0.082, 0.052),
            hand = 0.069,
            longThigh = Radii(0.13, 0.098),
            longShin = Radii(0.094, 0.074),
            shortsLeg = Radii(0.134, 0.126),
            bareThigh = Radii(0.108, 0.086),
            bareShin = Radii(0.088, 0.054),
            footSize = 1.04,
        )

        private val WOMAN = BodyShape(
            size = 0.95,
            bones = Bones(0.112, 0.26, 0.34, 0.236, 0.36, 0.38, 0.44, 0.44, 0.1),
            pelvis = listOf(
                Slice(-0.13, 0.09, 0.145), Slice(-0.09, 0.12, 0.182), Slice(0.0, 0.132, 0.192), Slice(0.07, 0.12, 0.172), Slice(0.1, 0.104, 0.148),
            ),
            belly = listOf(
                Slice(-0.05, 0.134, 0.196), Slice(0.04, 0.126, 0.182), Slice(0.15, 0.115, 0.158), Slice(0.25, 0.112, 0.156), Slice(0.31, 0.098, 0.14),
            ),
            chest = listOf(
                Slice(-0.07, 0.1, 0.138), Slice(0.02, 0.12, 0.166, 0.004), Slice(0.13, 0.142, 0.196, 0.016), Slice(0.22, 0.14, 0.206, 0.014),
                Slice(0.32, 0.108, 0.194), Slice(0.375, 0.075, 0.135, -0.008), Slice(0.41, 0.05, 0.085, -0.012),
            ),
            neck = Radii(0.06, 0.056),
            headSize = 0.95,
            hair = HairShape(1.1, 1.1, -0.01, 0.9),
            hasPonytail = true,
            sleeve = Radii(0.09, 0.08),
            upperArm = Radii(0.069, 0.06),
            forearm = Radii(0.063, 0.042),
            hand = 0.06,
            longThigh = Radii(0.124, 0.086),
            longShin = Radii(0.083, 0.062),
            shortsLeg = Radii(0.128, 0.117),
            bareThigh = Radii(0.1, 0.076),
            bareShin = Radii(0.079, 0.046),
            footSize = 0.92,
        )

        fun of(body: Body): BodyShape = if (body == Body.FRAU) WOMAN else MAN
    }
}
