package io.github.paixent.gymtracker.feature.plan

import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.PlanMode
import io.github.paixent.gymtracker.core.model.PlanTemplate
import io.github.paixent.gymtracker.core.model.day
import io.github.paixent.gymtracker.core.model.dueOn
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PlanEditTest {
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun `ein neuer Tag kommt im Wechsel vor die Pause`() {
        val plan = PlanTemplate.TORSO.create(today).withNewDay(today)
        assertEquals(listOf("Torso", "Limbs", "Tag 3"), plan.days.map { it.name })
        assertEquals(listOf("Torso", "Limbs", "Tag 3", null), plan.cycle.map { plan.day(it)?.name })
        assertEquals("Torso", plan.dueOn(today, today)?.day?.name)
    }

    @Test
    fun `jeder neue Tag hat eine eigene Id`() {
        val plan = PlanTemplate.TORSO.create(today).withNewDay(today).withNewDay(today)
        assertEquals(plan.days.size, plan.days.map { it.id }.toSet().size)
    }

    @Test
    fun `feste Wochentage ändern sich durch einen neuen Tag nicht`() {
        val plan = PlanTemplate.UPPER.create(today)
        assertEquals(PlanMode.WOCHE, plan.mode)
        assertEquals(plan.week, plan.withNewDay(today).week)
    }

    @Test
    fun `Plus und Minus halten die Grenzen ein`() {
        val exercise = PlanExercise(exerciseId = "bench", sets = 1, repsMin = 8, repsMax = 8, restSeconds = 15)
        assertEquals(1, exercise.stepSets(-1).sets)
        assertEquals(15, exercise.stepRest(-1).restSeconds)
        exercise.stepRepsMin(1).let { assertEquals(9 to 9, it.repsMin to it.repsMax) }
        exercise.stepRepsMax(-1).let { assertEquals(7 to 7, it.repsMin to it.repsMax) }
        assertEquals(100, exercise.copy(meters = 100).stepMeters(-1).meters)
        assertEquals(5, exercise.copy(seconds = 5).stepSeconds(-1).seconds)
    }

    @Test
    fun tauschen() = assertEquals(listOf(3, 2, 1), listOf(1, 2, 3).swapped(0, 2))
}
