package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.model.MissedRule
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.PlanTemplate
import io.github.paixent.gymtracker.core.model.dueOn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlanRepositoryTest : DatabaseTest() {
    private val plans by lazy { RoomPlanRepository(db) }
    private val today = LocalDate.of(2026, 12, 24)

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
        anchorDate = today,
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
        val ids = listOf("A", "B", "C").map { plans.save(plan(it)).id }

        plans.reorder(listOf(ids[2], ids[0]))

        assertEquals("nicht genannte Pläne bleiben hinten", listOf("C", "A", "B"), plans.observeAll().first().map { it.name })
    }

    @Test
    fun `neue Plaene kommen ans Ende, Speichern aendert die Reihenfolge nicht`() = runTest {
        val a = plans.save(plan("A"))
        plans.save(plan("B"))
        plans.save(a.copy(name = "A2"))
        plans.save(plan("C"))
        assertEquals(listOf("A2", "B", "C"), plans.observeAll().first().map { it.name })
    }

    @Test
    fun `geplante Zeit und Strecke lassen sich speichern, aendern und entfernen`() = runTest {
        val saved = plans.save(plan("P", listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = "plank", seconds = 45, meters = 40))))))
        assertEquals(45 to 40, plans.observe(saved.id).first()!!.days[0].exercises[0].let { it.seconds to it.meters })

        val day = saved.days[0]
        val changed = saved.copy(days = listOf(day.copy(exercises = listOf(day.exercises[0].copy(seconds = 60, meters = null)))))
        plans.save(changed)
        assertEquals(changed, plans.observe(saved.id).first())
    }

    // Rhythmus

    @Test
    fun `neue Tage bekommen echte Ids, auch im Rhythmus`() = runTest {
        val saved = plans.save(PlanTemplate.TORSO.create(today).copy(missed = MissedRule.WEITER, anchorIndex = 1))

        assertEquals(saved, plans.observe(saved.id).first())
        val (torso, limbs) = saved.days.map { it.id }
        assertTrue(torso > 0 && limbs > 0)
        assertEquals(listOf(torso, limbs, null), saved.cycle)
        assertEquals(listOf(torso, null, limbs, null, torso, null, null), saved.week)
        assertEquals(PlanTemplate.TORSO.create(today).days.map { it.name }, saved.days.map { it.name })
        assertEquals(Triple(MissedRule.WEITER, today, 1), Triple(saved.missed, saved.anchorDate, saved.anchorIndex))

        val other = plans.save(PlanTemplate.TORSO.create(today))
        assertTrue("Dieselben negativen Ids in einem anderen Plan", other.days.map { it.id }.none { it in listOf(torso, limbs) })
        assertEquals(saved, plans.observe(saved.id).first())
    }

    @Test
    fun `ein Tag kommt in den laufenden Plan dazu`() = runTest {
        val saved = plans.save(PlanTemplate.UPPER.create(today))

        val changed = plans.save(saved.copy(days = saved.days + PlanDay(-1, "Arme"), week = saved.week.dropLast(1) + -1L))

        assertEquals(changed, plans.observe(saved.id).first())
        assertEquals(saved.days, changed.days.dropLast(1))
        assertEquals(changed.days.last().id, changed.week.last())
        assertEquals(saved.cycle, changed.cycle)
    }

    @Test
    fun `Verweise auf geloeschte Tage verschwinden, heute bleibt dasselbe dran`() = runTest {
        val saved = plans.save(PlanTemplate.PPL.create(today).copy(anchorIndex = 2))
        val (_, pull, legs) = saved.days

        val changed = plans.save(saved.copy(days = listOf(pull, legs)))

        assertEquals(changed, plans.observe(saved.id).first())
        assertEquals(listOf(pull.id, legs.id, null), changed.cycle)
        assertEquals(listOf(null, null, pull.id, null, legs.id, null, null), changed.week)
        assertEquals("Beine", changed.dueOn(today, today)?.day?.name)

        val empty = plans.save(changed.copy(days = emptyList(), cycle = changed.cycle.filterNotNull()))
        assertEquals(emptyList<Long?>(), empty.cycle)
        assertEquals(0, empty.anchorIndex)
    }

    @Test
    fun `eine Kopie verweist auf ihre eigenen Tage`() = runTest {
        val original = plans.save(PlanTemplate.TORSO.create(today))

        val copy = plans.save(original.copy(id = 0, active = false))

        assertEquals(copy, plans.observe(copy.id).first())
        assertEquals(copy.days.map { it.id } + null, copy.cycle)
        assertEquals(original, plans.observe(original.id).first())
    }

    @Test
    fun `gleichzeitige Aenderungen ueberschreiben sich nicht`() = runTest {
        val saved = plans.save(twoDayPlan())
        val day = saved.days[1]

        List(20) { i -> async { plans.update(saved.id) { plan -> plan.copy(days = plan.days.map { if (it.id == day.id) it.copy(exercises = it.exercises + PlanExercise(exerciseId = "neu-$i")) else it }) } } }.awaitAll()

        val exercises = plans.observe(saved.id).first()!!.days[1].exercises.map { it.exerciseId }
        assertEquals(21, exercises.size)
        assertEquals(List(20) { "neu-$it" }.toSet() + "squat", exercises.toSet())
    }

    @Test
    fun `ein geloeschter Plan laesst sich nicht mehr aendern`() = runTest {
        val saved = plans.save(twoDayPlan())
        plans.delete(saved.id)
        assertNull(plans.update(saved.id) { it.copy(name = "Neu") })
        assertEquals(emptyList<Plan>(), plans.observeAll().first())
    }
}
