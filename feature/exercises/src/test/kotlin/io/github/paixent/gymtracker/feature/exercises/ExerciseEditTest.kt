package io.github.paixent.gymtracker.feature.exercises

import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.MuscleGroup
import io.github.paixent.gymtracker.core.model.PlanTemplate
import io.github.paixent.gymtracker.core.model.Tracking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ExerciseEditTest {
    private val plan = PlanTemplate.TORSO.create(LocalDate.of(2026, 12, 24))
    private val torso = plan.days[0].id

    @Test
    fun `ein Tipp legt die Übung in den Tag, der nächste nimmt sie heraus`() {
        val with = plan.toggleExercise(torso, "bench")
        assertEquals(listOf("bench"), with.days[0].exercises.map { it.exerciseId })
        assertEquals(0, with.days[1].exercises.size)
        assertEquals(plan, with.toggleExercise(torso, "bench"))
        assertEquals(plan, plan.toggleExercise(99, "bench"))
    }

    @Test
    fun `eigene Übungen messen, was zum Gerät passt`() {
        fun tracking(equipment: Equipment) = customExercise(" Neu ", MuscleGroup.BRUST, equipment).tracking
        assertEquals(Tracking.GEWICHT_WDH, tracking(Equipment.LANGHANTEL))
        assertEquals(Tracking.KOERPERGEWICHT_WDH, tracking(Equipment.KOERPERGEWICHT))
        assertEquals(Tracking.STRECKE, tracking(Equipment.CARDIO))
        assertEquals("Neu", customExercise(" Neu ", MuscleGroup.BRUST, Equipment.KABEL).nameDe)
        for (group in MuscleGroup.entries) assertEquals(group, customExercise("Neu", group, Equipment.KABEL).primary.single().group)
    }
}
