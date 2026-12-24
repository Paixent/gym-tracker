package io.github.paixent.gymtracker.core.gymengine.body

import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.solid.Axis
import io.github.paixent.gymtracker.core.gymengine.solid.Chain
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Role
import io.github.paixent.gymtracker.core.gymengine.solid.Solid
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder
import io.github.paixent.gymtracker.core.gymengine.solid.toMesh

/** Das Männchen als starre Teile, einmal gebaut und danach nur noch bewegt. */
internal class Figure(shape: BodyShape, private val hasLongTrousers: Boolean) {
    private val size = shape.size
    private val build = SolidBuilder()

    val parts = ArrayList<Part>()

    /** Reichen für einen Schatten ohne Löcher. */
    val shadowParts = ArrayList<Part>()

    private val pelvis = put(build.torsoPart(shape.pelvis.map { it.scaled(size) }, PANTS), Role.PELVIS)
    private val belly = put(build.torsoPart(shape.belly.map { it.scaled(size) }, SHIRT).shadedLikeTube { 0.92 }, Role.BELLY, chain = Chain.TORSO)
    private val chest =
        put(build.torsoPart(shape.chest.map { it.scaled(size) }, SHIRT).shadedLikeTube { if (it < 0) 0.75 else 0.0 }, Role.CHEST, chain = Chain.TORSO)
    private val neck = limb(0.12 * size, shape.neck, SKIN, Role.NECK, corners = 10)
    private val head: Part
    private val hair: Part
    private val hairTie: Part?
    private val ponytailTop: Part?
    private val ponytailEnd: Part?
    private val right: Side
    private val left: Side

    private val a = Point3()
    private val b = Point3()
    private val c = Point3()
    private val d = Point3()

    /** Arm und Bein einer Seite. */
    private class Side(
        val upperArm: Part, val sleeve: Part, val forearm: Part, val hand: Part,
        val bareThigh: Part?, val thigh: Part, val shin: Part, val sole: Part, val foot: Part,
    )

    init {
        val headSlices = HEAD_SLICES.map { it.scaled(shape.headSize * size) }
        val cutAt = Vec3(0.0, 0.0, 0.035 * shape.headSize * size)
        val cutNormal = Vec3(-0.62, 0.0, shape.hair.cutTilt).normalized()
        head = put(build.torsoPart(headSlices, SKIN).cutOff(cutAt, cutNormal), Role.HEAD)
        val h = shape.hair
        val hairSlices = headSlices.map { Slice(it.z * h.height + 0.004, it.halfDepth * h.width, it.halfWidth * h.width, it.forward + h.forward) }
        hair = put(build.torsoPart(hairSlices, HAIR).cutOff(cutAt + cutNormal * 0.001, -cutNormal), Role.HAIR)
        if (shape.hasPonytail) {
            hairTie = put(build.capsule(0.085 * size, Radii(0.032, 0.04), size, TIE, 8), Role.PONYTAIL)
            ponytailTop = put(build.capsule(0.13 * size, Radii(0.056, 0.052), size, HAIR, 10), Role.PONYTAIL, 1, Chain.PONYTAIL)
            ponytailEnd = put(build.capsule(0.13 * size, Radii(0.052, 0.022), size, HAIR, 10), Role.PONYTAIL, 2, Chain.PONYTAIL)
        } else {
            hairTie = null
            ponytailTop = null
            ponytailEnd = null
        }
        right = side(shape, -1)
        left = side(shape, 1)
        shadowParts += listOf(chest, belly, hair)
    }

    private fun put(
        solid: Solid, role: Role, side: Int = 0, chain: Int = Chain.NONE, isLimb: Boolean = false, axis: Axis? = solid.axis,
    ): Part = Part(solid.toMesh(axis), role, side, chain, isFigure = true, isLimb = isLimb).also { parts += it }

    private fun limb(
        length: Double, radii: Radii, material: Material, role: Role, side: Int = 0, chain: Int = Chain.NONE,
        corners: Int = 12, flatStart: Boolean = false, flatEnd: Boolean = false,
    ) = put(build.capsule(length, radii, size, material, corners, flatStart, flatEnd), role, side, chain, isLimb = true)

    private fun side(shape: BodyShape, g: Int): Side {
        val bones = shape.bones
        val arm = Chain.arm(g)
        val leg = Chain.leg(g)
        val upperArm = limb(bones.upperArm * size * (1 - SLEEVE_END), shape.upperArm, SKIN, Role.UPPER_ARM, g, arm, flatStart = true)
        val sleeve = limb(bones.upperArm * size * SLEEVE_END, shape.sleeve, SHIRT, Role.SLEEVE, g, flatEnd = true)
        val forearm = limb(bones.forearm * size * 0.84, shape.forearm, SKIN, Role.FOREARM, g, arm)
        val hand = limb(0.06 * size, Radii(shape.hand, shape.hand), SKIN, Role.HAND, g, corners = 10)
        val thighLength = bones.thigh * size
        val shinLength = bones.shin * size
        val bareThigh: Part?
        val thigh: Part
        val shin: Part
        if (hasLongTrousers) {
            bareThigh = null
            thigh = limb(thighLength, shape.longThigh, PANTS, Role.THIGH, g, leg)
            shin = limb(shinLength * 0.93, shape.longShin, PANTS, Role.SHIN, g, leg, flatEnd = true)
        } else {
            bareThigh = limb(thighLength * (1 - BARE_FROM), shape.bareThigh, SKIN, Role.BARE_THIGH, g, leg, flatStart = true)
            thigh = limb(thighLength * 0.66, shape.shortsLeg, PANTS, Role.THIGH, g, flatEnd = true)
            shin = limb(shinLength, shape.bareShin, SKIN, Role.SHIN, g, leg)
        }
        val k = shape.footSize * size
        fun ring(outline: List<Pair<Double, Double>>, scale: Double, z: Double) = outline.map { (x, y) -> Vec3(x * k * scale, y * k * scale, z * size) }
        val sole = put(
            build.loft(listOf(ring(SOLE_OUTLINE, 1.0, -0.1), ring(SOLE_OUTLINE, 1.03, -0.066)), SOLE, listOf(Vec3.Z)), Role.SOLE, g,
            axis = Axis(Vec3(-0.06 * k, 0.0, -0.08 * size), Vec3(0.17 * k, 0.0, -0.08 * size)),
        )
        val instep = SOLE_OUTLINE.map { (x, y) -> (if (x > 0.1) x * 0.9 else x) to y * 0.93 }
        val foot = put(
            build.loft(
                listOf(ring(SOLE_OUTLINE, 0.985, -0.066), ring(instep, 0.985, -0.03), ring(ANKLE_OUTLINE, 1.0, 0.04)), SHOE, listOf(Vec3.Z), smooth = true,
            ),
            Role.FOOT, g,
            axis = Axis(Vec3(-0.05 * k, 0.0, -0.03 * size), Vec3(0.15 * k, 0.0, -0.05 * size)),
        )
        shadowParts += listOf(forearm, shin, thigh, sole, sleeve)
        return Side(upperArm, sleeve, forearm, hand, bareThigh, thigh, shin, sole, foot)
    }

    /** Stellt alle Teile auf die Gelenke [j]. [drag] zieht am Zopf: wo der Kopf eben noch war, gemessen von jetzt. */
    fun pose(j: Joints, drag: Point3) {
        val t = j.torso
        pelvis.place(t.lowerForward, t.hipSide, t.lowerUp, t.hips)
        belly.place(t.lowerForward, t.hipSide, t.lowerUp, t.hips)
        chest.place(t.chestForward, t.chestSide, t.upperUp, t.waist)
        neck.placeAlong(j.neck, a.along(j.neck, j.headUp, 0.12 * size))
        head.place(j.headForward, t.hipSide, j.headUp, j.head)
        hair.place(j.headForward, t.hipSide, j.headUp, j.head)
        if (hairTie != null) posePonytail(j, drag)
        pose(right, j.right)
        pose(left, j.left)
    }

    private fun posePonytail(j: Joints, drag: Point3) {
        val start = a.along(j.head, j.headUp, 0.045 * size)
        start.along(start, j.headForward, -0.15 * size)
        val f = j.headForward
        val top = b.along(start, f, -0.085 * size)
        top.along(top, j.headUp, -0.005 * size)
        hairTie!!.placeAlong(start, top)
        val hanging = c.set(-0.16 * f.x + 2.4 * drag.x, -0.16 * f.y + 2.4 * drag.y, -1 - 0.16 * f.z + 1.4 * drag.z).normalize()
        val middle = a.along(top, hanging, 0.13 * size)
        ponytailTop!!.placeAlong(top, middle)
        val end = d.set(hanging.x + 1.6 * drag.x, hanging.y + 1.6 * drag.y, hanging.z).normalize()
        ponytailEnd!!.placeAlong(middle, d.along(middle, end, 0.13 * size))
    }

    private fun pose(s: Side, j: SideJoints) {
        val sleeveEnd = a.mix(j.shoulder, j.elbow, SLEEVE_END)
        s.upperArm.placeAlong(sleeveEnd, j.elbow)
        s.sleeve.placeAlong(j.shoulder, sleeveEnd)
        s.forearm.placeAlong(j.elbow, j.wrist)
        s.hand.placeAlong(a.along(j.wrist, j.grip, -0.03 * size), b.along(j.wrist, j.grip, 0.03 * size))
        s.bareThigh?.placeAlong(a.mix(j.hip, j.knee, BARE_FROM), j.knee)
        s.thigh.placeAlong(j.hip, j.knee)
        s.shin.placeAlong(j.knee, j.ankle)
        s.sole.place(j.footForward, j.footSide, j.footUp, j.ankle)
        s.foot.place(j.footForward, j.footSide, j.footUp, j.ankle)
    }

    private companion object {
        /** Hier endet der Ärmel, gemessen von der Schulter zum Ellbogen. */
        const val SLEEVE_END = 0.56

        /** Ab hier ist das Bein unter der kurzen Hose nackt. */
        const val BARE_FROM = 0.62
    }
}
