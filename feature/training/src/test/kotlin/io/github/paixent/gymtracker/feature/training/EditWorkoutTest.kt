package io.github.paixent.gymtracker.feature.training

import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EditWorkoutTest {
    private val start = Instant.parse("2026-12-20T17:00:00Z")
    private fun set(minute: Long) = WorkoutSet(weightKg = 80.0, reps = 8, doneAt = start.plusSeconds(minute * 60))
    private val workout = Workout(
        title = "Torso", startedAt = start, endedAt = start.plusSeconds(3600),
        entries = listOf(WorkoutEntry(exerciseId = "a", sets = listOf(set(1), set(4))), WorkoutEntry(exerciseId = "b", sets = listOf(set(9)))),
    )

    @Test
    fun `ein vergessener Satz zählt als geschafft`() {
        val sets = workout.withForgottenSet(0).entries[0].sets
        assertEquals(3, sets.size)
        assertEquals(set(4), sets.last())
        assertEquals(workout, workout.withForgottenSet(9))
    }

    @Test
    fun `mit dem letzten Satz geht die Übung`() {
        assertEquals(1, workout.withoutSet(0, 0).entries[0].sets.size)
        assertEquals(listOf("a"), workout.withoutSet(1, 0).entries.map { it.exerciseId })
        assertTrue(workout.withoutSet(1, 0).withoutSet(0, 0).withoutSet(0, 0).entries.isEmpty())
    }

    @Test
    fun `Scheiben in Worten`() {
        assertEquals("Je Seite 20 + 10", plateText(80.0, 20.0))
        assertEquals("Nur die Stange", plateText(20.0, 20.0))
        assertEquals("Weniger als die leere Stange", plateText(15.0, 20.0))
        assertEquals("Je Seite 20, geht nicht ganz auf", plateText(61.0, 20.0))
    }
}
