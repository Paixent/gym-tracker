package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.actor.Actor
import io.github.paixent.gymtracker.core.gymengine.actor.Stage
import io.github.paixent.gymtracker.core.gymengine.actor.wantedExercises
import io.github.paixent.gymtracker.core.gymengine.body.BodyShape
import io.github.paixent.gymtracker.core.gymengine.body.FigureState
import io.github.paixent.gymtracker.core.gymengine.body.LimbTarget
import io.github.paixent.gymtracker.core.gymengine.body.Passage
import io.github.paixent.gymtracker.core.gymengine.compare.Reference
import io.github.paixent.gymtracker.core.gymengine.equipment.ItemModel
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.solidsOf
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercises
import io.github.paixent.gymtracker.core.gymengine.exercise.Hold
import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.geometry.Point3
import io.github.paixent.gymtracker.core.gymengine.solid.Tag
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActorTest {
    private val events = ArrayList<SceneEvent.StationChanged>()

    private fun stageOf(layout: GymLayout): Stage {
        val placed = placeAll(layout)
        val hasBar = placed.items.any { it.cell != null && (it.item == Equipment.LANGHANTEL || it.item == Equipment.POWER_RACK) }
        val machines = placed.items.filter { it.cell != null }.associate {
            it.id to Machine(it.id, ItemModel(it.item, it.level, solidsOf(it.item, RoomStyle.KELLER, it.level, hasBar)), it.cell!!, it.rotation)
        }
        return Stage(Floorplan(roomSize(placed.floorLevel), placed.items), machines)
    }

    private fun layoutOf(floorLevel: Int, ids: List<String>) =
        GymLayout(ids.mapIndexed { i, id -> PlacedItem(i + 1L, Equipment.byId(id)!!, 1 + i % 3) }, floorLevel)

    private fun shapeOf(body: String) = BodyShape.of(Body.valueOf(body.uppercase()))

    private fun actor(body: String, onlyExercise: String? = null): Actor {
        events.clear()
        val note: (SceneEvent) -> Unit = { events += it as SceneEvent.StationChanged }
        return if (onlyExercise == null) Actor(shapeOf(body), note) else Actor(shapeOf(body), note) { _, _, _, _ -> listOf(Exercises.byId(onlyExercise)) }
    }

    /** Jede Übung mit Weg, Greifen, Sätzen und Aufräumen und lange freie Läufe: Bild für Bild dieselbe Haltung wie in der Simulation. */
    @Test
    fun everyMoveMatchesTheSimulation() {
        val reference = Reference.load("actor")
        var compared = 0
        for ((title, rows) in reference.cases) {
            val words = title.split(' ')
            val isFree = words[0] == "frei"
            val actor = actor(words[2], words[1].takeUnless { isFree })
            actor.setStage(stageOf(if (isFree) layoutOf(words[3].toInt(), words.drop(4)) else layoutOf(5, Equipment.entries.map { it.id })))
            val n = if (isFree) words[1].toInt() else 0
            actor.setTraining(if (isFree) TRAININGS[n % 4] else Training(words[1]))
            var next = 1
            for (i in 1..if (isFree) 15000 else 2000) {
                if (isFree) {
                    if (i % 3700 == 0) actor.setTraining(TRAININGS[(n + i / 3700) % 5] ?: if (i > 12000) null else TRAININGS[1])
                    actor.bounce.amount = if (i in 6001 until 15000) 0.5 else 0.0
                }
                actor.advance(0.02)
                val row = rows.getOrNull(next) ?: break
                if (!row.startsWith("$i ")) continue
                next++
                compared++
                checkState("$title: $row", row.substringAfter(' ').split(' '), if (actor.isPresent) actor.state else null)
            }
            assertEquals(title, rows.size, next)
            assertEquals(title, rows[0], events.joinToString("|") { "${it.itemId ?: ""}/${it.stationName}/${it.exerciseId}/${it.exerciseName}" })
        }
        println("Bewegungen: $compared Vergleiche")
    }

    private fun checkState(message: String, expected: List<String>, s: FigureState?) {
        if (expected[0] == "-") return assertEquals(message, null, s)
        val words = listOf(
            if (s!!.isHidden) "hidden" else "da",
            when (s.passage) {
                Passage.NONE -> ""
                Passage.ENTERING -> "herein"
                Passage.LEAVING -> "hinaus"
            },
            s.exercise?.id.orEmpty(),
            s.hold?.let(HOLDS::get).orEmpty(),
            s.held?.let { h -> "${h.source.id}:" + h.tags.joinToString("+") { if (it == Tag.KETTLEBELL) "kb" else "db${it.ordinal - Tag.DUMBBELL_0.ordinal}" } }.orEmpty(),
            s.machine?.id?.toString().orEmpty(),
        )
        assertEquals(message, expected.take(words.size), words)
        val p = s.pose
        val numbers = listOf(
            s.turnFromShelf, s.phase, s.grab, s.turn, s.press, if (s.holdsCup) 1.0 else 0.0, p.hips.x, p.hips.y, p.hips.z,
            p.yaw / 50, p.lean / 50, p.bend / 50, p.twist / 50, p.head / 50,
        ) + sums(p.right) + sums(p.left)
        expected.drop(words.size).zip(numbers).forEachIndexed { i, (e, a) ->
            assertTrue("$message\nWert $i ist $a statt $e", abs(e.toDouble() - a) < 0.002)
        }
    }

    private fun sums(l: LimbTarget): List<Double> {
        fun sum(p: Point3) = p.x + 2 * p.y + 3 * p.z
        return listOf(sum(l.foot), l.footYaw / 50, l.pitch / 50, sum(l.knee), sum(l.hand), sum(l.elbow), if (l.hasGrip) sum(l.grip) else 0.0)
    }

    @Test
    fun loggedExercisesChooseTheFittingStation() {
        fun first(id: String?, name: String?) = wantedExercises(Training(id, name)).firstOrNull()
        assertEquals("bankdruecken", first("barbell-bench-press", "Bankdrücken"))
        assertEquals("kniebeuge", first("barbell-full-squat", "Kniebeuge"))
        assertEquals("latzug", first("wide-grip-lat-pulldown", "Latzug"))
        assertEquals("laufband", first("treadmill-running", null))
        assertEquals("farmers", first("farmers-walk", null))
        assertEquals("rdl", first("lying-leg-curl", "Beinbeuger"))
        assertEquals(null, first("xyz", null))
    }

    @Test
    fun figureLeavesWhenTheTrainingEndsAndComesBackForTheNext() {
        val actor = actor("mann")
        actor.setStage(stageOf(layoutOf(1, listOf("kurzhanteln", "matte"))))
        fun run(seconds: Int) = repeat(seconds * 60) { actor.advance(1 / 60.0) }
        assertFalse(actor.isPresent)
        actor.setTraining(Training("dumbbell-curl"))
        run(20)
        assertTrue(actor.isPresent)
        assertEquals(Hold.DUMBBELLS, actor.state.hold)
        actor.setTraining(null)
        run(30)
        assertFalse(actor.isPresent)
        assertFalse(actor.isActive)
        actor.setTraining(null)
        run(1)
        // wer beim Hinausgehen das nächste Training beginnt, kommt wieder herein
        actor.setTraining(Training("dumbbell-curl"))
        run(12)
        actor.setTraining(null)
        run(6)
        actor.setTraining(Training("plank"))
        run(20)
        assertTrue(actor.isPresent)
    }

    private companion object {
        val TRAININGS = listOf(
            Training("dumbbell-curl", "Bizepscurl", "KURZHANTEL"),
            Training("barbell-bench-press", "Bankdrücken", "LANGHANTEL"),
            Training("treadmill", "Laufband", "CARDIO"),
            Training("xyz", "Etwas anderes", "MASCHINE"),
            null,
        )
        val HOLDS = mapOf(
            Hold.DUMBBELLS to "db", Hold.GOBLET to "goblet", Hold.ONE_DUMBBELL to "one", Hold.KETTLEBELL to "kb", Hold.KETTLEBELL_GOBLET to "kbg",
            Hold.KETTLEBELL_ONE_HAND to "kb1", Hold.BAR to "bar", Hold.BAR_ON_BACK to "back", Hold.ROPE to "rope", Hold.HANDLES to "handles",
            Hold.GLOVES to "gloves", Hold.JUMP_ROPE to "skip", Hold.CUP to "cup",
        )
    }
}
