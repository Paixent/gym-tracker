package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanRepositoryTest : DatabaseTest() {
    private val plans by lazy { RoomPlanRepository(db) }

    private fun twoDayPlan(name: String = "Oberkörper/Unterkörper") = Plan(
        name = name,
        days = listOf(
            PlanDay(
                name = "Tag A",
                exercises = listOf(
                    PlanExercise(exerciseId = "bench-press", sets = 4, repsMin = 5, repsMax = 8, restSeconds = 180, note = "Pause unten"),
                    PlanExercise(exerciseId = "barbell-row", supersetGroup = 1),
                    PlanExercise(exerciseId = "face-pull", supersetGroup = 1),
                ),
            ),
            PlanDay(name = "Tag B", exercises = listOf(PlanExercise(exerciseId = "squat"))),
        ),
    )

    @Test
    fun `gespeicherter Plan kommt mit allen Angaben und in der Reihenfolge zurueck`() = runTest {
        val saved = plans.save(twoDayPlan())

        val loaded = plans.observeAll().first().single()

        assertEquals(saved, loaded)
        assertEquals(listOf("Tag A", "Tag B"), loaded.days.map { it.name })
        assertEquals(listOf("bench-press", "barbell-row", "face-pull"), loaded.days[0].exercises.map { it.exerciseId })
        val bench = loaded.days[0].exercises[0]
        assertEquals(
            PlanExercise(bench.id, "bench-press", sets = 4, repsMin = 5, repsMax = 8, restSeconds = 180, note = "Pause unten"),
            bench,
        )
        assertTrue(loaded.days.flatMap { it.exercises }.map { it.id }.toSet().size == 4)
    }

    @Test
    fun `Umsortieren und Aendern behaelt die Ids unveraenderter Zeilen`() = runTest {
        val saved = plans.save(twoDayPlan())
        val (a, b) = saved.days

        val changed = plans.save(
            saved.copy(
                days = listOf(
                    b,
                    a.copy(exercises = listOf(a.exercises[2], PlanExercise(exerciseId = "dip"), a.exercises[0])),
                ),
            ),
        )

        assertEquals(changed, plans.observe(saved.id).first())
        assertEquals(listOf(b.id, a.id), changed.days.map { it.id })
        assertEquals(b.exercises, changed.days[0].exercises)
        assertEquals(a.exercises[2], changed.days[1].exercises[0])
        assertEquals(a.exercises[0], changed.days[1].exercises[2])
        assertTrue(changed.days[1].exercises[1].id !in a.exercises.map { it.id })
    }

    @Test
    fun `Uebung wandert in einen anderen Tag, auch wenn der alte Tag geloescht wird`() = runTest {
        val saved = plans.save(twoDayPlan())
        val (a, b) = saved.days

        val changed = plans.save(saved.copy(days = listOf(b.copy(exercises = b.exercises + a.exercises[0]))))

        assertEquals(changed, plans.observe(saved.id).first())
        assertEquals(listOf(b.exercises[0], a.exercises[0]), changed.days.single().exercises)
    }

    @Test
    fun `Kopie eines Plans bekommt eigene Ids und laesst das Original in Ruhe`() = runTest {
        val original = plans.save(twoDayPlan())

        val copy = plans.save(original.copy(id = 0, name = "Kopie", active = false))

        assertEquals(original, plans.observe(original.id).first())
        assertEquals(copy, plans.observe(copy.id).first())
        assertNotEquals(original.days[0].id, copy.days[0].id)
        assertEquals(original.days.map { it.name }, copy.days.map { it.name })
    }

    @Test
    fun `doppelt uebergebene Zeile wird als neue Zeile gespeichert`() = runTest {
        val saved = plans.save(twoDayPlan())
        val b = saved.days[1]

        val changed = plans.save(saved.copy(days = listOf(b.copy(exercises = b.exercises + b.exercises))))

        assertEquals(changed, plans.observe(saved.id).first())
        assertEquals(listOf("squat", "squat"), changed.days.single().exercises.map { it.exerciseId })
    }

    @Test
    fun `genau ein Plan ist aktiv`() = runTest {
        val first = plans.save(twoDayPlan("Erster"))
        val second = plans.save(twoDayPlan("Zweiter"))
        assertTrue("Der erste Plan wird von selbst aktiv", first.active)
        assertEquals("Erster", plans.observeActive().first()?.name)

        plans.setActive(second.id)
        assertEquals(listOf("Zweiter"), plans.observeAll().first().filter { it.active }.map { it.name })

        plans.save(first.copy(active = true))
        assertEquals(listOf("Erster"), plans.observeAll().first().filter { it.active }.map { it.name })

        val stillActive = plans.save(first.copy(active = false, name = "Umbenannt"))
        assertTrue("Ausschalten geht nur, indem ein anderer aktiv wird", stillActive.active)

        plans.delete(first.id)
        assertEquals(listOf("Zweiter"), plans.observeAll().first().filter { it.active }.map { it.name })

        plans.delete(second.id)
        assertNull(plans.observeActive().first())
    }

    @Test
    fun `setActive mit unbekannter Id aendert nichts`() = runTest {
        val plan = plans.save(twoDayPlan())
        plans.setActive(plan.id + 100)
        assertEquals(plan.id, plans.observeActive().first()?.id)
    }

    @Test
    fun `Loeschen entfernt Tage und Uebungen mit`() = runTest {
        val gone = plans.save(twoDayPlan("Weg"))
        val stays = plans.save(twoDayPlan("Bleibt"))

        plans.delete(gone.id)

        assertEquals(2, db.count("plan_days"))
        assertEquals(4, db.count("plan_exercises"))
        assertEquals(stays.days, plans.observeAll().first().single().days)
    }

    @Test
    fun `geloeschter Plan laesst sich mit denselben Ids zurueckholen`() = runTest {
        val plan = plans.save(twoDayPlan())
        plans.delete(plan.id)

        assertEquals(plan, plans.save(plan))
        assertEquals(plan, plans.observe(plan.id).first())
    }

    @Test
    fun `Plaene lassen sich umsortieren`() = runTest {
        val ids = listOf("A", "B", "C").map { plans.save(Plan(name = it)).id }

        plans.reorder(listOf(ids[2], ids[0]))

        assertEquals("nicht genannte Pläne bleiben hinten", listOf("C", "A", "B"), plans.observeAll().first().map { it.name })
    }

    @Test
    fun `neue Plaene kommen ans Ende, Speichern aendert die Reihenfolge nicht`() = runTest {
        val a = plans.save(Plan(name = "A"))
        plans.save(Plan(name = "B"))
        plans.save(a.copy(name = "A2"))
        plans.save(Plan(name = "C"))
        assertEquals(listOf("A2", "B", "C"), plans.observeAll().first().map { it.name })
    }

    @Test
    fun `geplante Zeit und Strecke lassen sich speichern, aendern und entfernen`() = runTest {
        val saved = plans.save(Plan(name = "P", days = listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = "plank", seconds = 45, meters = 40))))))
        assertEquals(45 to 40, plans.observe(saved.id).first()!!.days[0].exercises[0].let { it.seconds to it.meters })

        val day = saved.days[0]
        val changed = saved.copy(days = listOf(day.copy(exercises = listOf(day.exercises[0].copy(seconds = 60, meters = null)))))
        plans.save(changed)
        assertEquals(changed, plans.observe(saved.id).first())
    }
}
