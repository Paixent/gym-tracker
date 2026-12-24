package io.github.paixent.gymtracker.core.gymengine.actor

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.body.Passage
import io.github.paixent.gymtracker.core.gymengine.body.PoseBlend
import io.github.paixent.gymtracker.core.gymengine.body.Posing
import io.github.paixent.gymtracker.core.gymengine.body.WorldPose
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseFrame
import io.github.paixent.gymtracker.core.gymengine.exercise.PoseValues
import io.github.paixent.gymtracker.core.gymengine.floorplan.FloorPoint
import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom

/** Wo und wie das Männchen am Ende eines Stücks steht. */
internal class Stance(
    val at: FloorPoint, val yaw: Double, val pose: WorldPose, val height: Double = 0.0,
    /** Neben dem Laufband, von hier ging es hinauf. */
    val steppedFrom: FloorPoint? = null,
)

/** Das Gym, in dem gespielt wird. */
internal class Stage(val plan: Floorplan, private val machines: Map<Long, Machine>) {
    fun machine(item: PlacedItem): Machine = machines.getValue(item.id)

    /** Geräte dieser Art, die man erreicht. */
    fun usable(item: Equipment): List<PlacedItem> = plan.items.filter { it.item == item && plan.canUse(it) }
}

/**
 * Schreibt die Stücke für das nächste Vorhaben auf. Klappt etwas davon nicht, wird das ganze Drehbuch verworfen,
 * am Männchen selbst hat sich dann nichts geändert.
 */
internal class Script(
    val stage: Stage, val posing: Posing, val random: SeededRandom, val bounce: Bounce, var stance: Stance, var load: Load? = null,
) {
    val segments = ArrayList<Segment>()
    val plan get() = stage.plan

    fun stand(values: PoseValues, at: FloorPoint, yaw: Double, height: Double = 0.0): WorldPose =
        posing.pose(values, PoseFrame(at.x, at.y, yaw, height), null, WorldPose())

    fun standing(at: FloorPoint, yaw: Double) = Stance(at, yaw, stand(WeightShelf.RELAXED, at, yaw))

    /** Haltung im Stehen, passend zu dem, was getragen wird. */
    fun standWithLoad(at: FloorPoint, yaw: Double, hold: Hold?): WorldPose {
        val pose = stand(if (hold == Hold.DUMBBELLS) WeightShelf.WITH_DUMBBELLS else WeightShelf.RELAXED, at, yaw)
        if (hold != null && hold != Hold.DUMBBELLS) posing.holdInFront(pose, hold == Hold.KETTLEBELL)
        return pose
    }

    /** Geht die [points] ab und endet in [end] oder steht dort ruhig. */
    fun walk(points: List<FloorPoint>, yaw: Double, end: WorldPose? = null, ground: Ground? = null) {
        val to = points.last()
        val height = ground?.heightAt(to.x, to.y) ?: 0.0
        val hold = load?.hold
        val target = end ?: stand(if (hold == Hold.DUMBBELLS) WeightShelf.WIDE_WITH_DUMBBELLS else WeightShelf.RELAXED, to, yaw, height).also {
            if (hold != null && hold != Hold.DUMBBELLS) posing.holdInFront(it, hold == Hold.KETTLEBELL)
        }
        val path = points.filterIndexed { i, p -> i == 0 || p.distanceTo(points[i - 1]) > 0.02 }
        segments += if (path.size < 2 || (path.size == 2 && path[0].distanceTo(path[1]) < 0.12)) {
            StepSegment(PoseBlend(stance.pose, target), posing.shape.size, 0.5, load)
        } else {
            val walk = WalkPlan(path, stance.pose, stance.yaw, target, yaw, posing.shape, ground, stance.height)
            WalkSegment(walk, stance.pose, target, load, posing)
        }
        stance = Stance(to, yaw, target, height)
    }

    /** Sucht einen Weg nach [to] und geht danach noch [then] ab. Falsch, wenn es keinen Weg gibt. */
    fun walkTo(
        to: FloorPoint, yaw: Double, end: WorldPose? = null, ground: Ground? = null, walkable: PlacedItem? = null, then: List<FloorPoint> = emptyList(),
    ): Boolean {
        val route = plan.route(stance.at, to, walkable) ?: return false
        walk(listOf(stance.at) + route.drop(1) + then, yaw, end, ground)
        return true
    }

    fun idle(seconds: Double) {
        segments += IdleSegment(stance.pose, seconds, load, bounce)
    }

    /** Holt ein passendes Gewicht aus einem der Regale [sources]. */
    fun take(sources: List<Equipment>, hold: Hold): Boolean {
        val racks = plan.items.filter { it.item in sources && plan.canUse(it) }.sortedByDescending { sources.indexOf(it.item) }
        if (racks.isEmpty()) return false
        val rack = racks[random.nextInt(racks.size)]
        val taken = WeightShelf(stage.machine(rack), plan, random, posing).choose(hold)
        val at = FloorPoint(taken.pickup.x, taken.pickup.y)
        if (!walkTo(at, taken.pickup.yaw, taken.pickup.standing)) return false
        segments += TakeSegment(taken)
        load = taken
        stance = Stance(at, taken.pickup.yaw, taken.pickup.carrying)
        return true
    }

    /** Bringt das Gewicht zurück. Ist der Weg versperrt, verschwindet es einfach. */
    fun putBack() {
        val carried = load ?: return
        val pickup = carried.pickup
        val at = FloorPoint(pickup.x, pickup.y)
        if (walkTo(at, pickup.yaw, pickup.carrying)) {
            segments += PutBackSegment(carried)
            stance = Stance(at, pickup.yaw, pickup.standing)
        }
        load = null
    }

    /** Kommt durch die Tür. */
    fun enter() {
        val y = plan.doorY
        val outside = FloorPoint(OUTSIDE_X, y)
        stance = standing(outside, 0.0)
        segments += HiddenSegment(stance.pose, 0.38)
        walk(listOf(outside, FloorPoint(0.62, y)), 0.0)
        segments.last().passage = Passage.ENTERING
    }

    /** Geht nach Hause. */
    fun leave(): Boolean {
        val y = plan.doorY
        if (!walkTo(FloorPoint(plan.doorX, y), 180.0, then = listOf(FloorPoint(OUTSIDE_X, y)))) return false
        segments.last().passage = Passage.LEAVING
        segments += HiddenSegment(stance.pose, 0.25)
        return true
    }

    private companion object {
        /** So weit hinter der Tür fängt das Männchen an. */
        const val OUTSIDE_X = -1.05
    }
}
