package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HelpersTest {
    private val now = at("2026-12-24T18:00")
    private val barbell = BENCH.copy(equipment = Equipment.LANGHANTEL)

    @Test
    fun `plates per side from the inside out`() {
        assertEquals(listOf(20.0, 1.25), plateLoad(62.5, 20.0)!!.perSide)
        assertEquals("20 + 1,25", plateLoad(62.5, 20.0)!!.textDe)
        assertEquals("2 × 25 + 10", plateLoad(140.0, 20.0)!!.textDe)
        assertEquals("nur die Stange", plateLoad(20.0, 20.0)!!.textDe)
        assertEquals(PlateLoad(listOf(20.0), 1.0), plateLoad(61.0, 20.0))
        assertNull(plateLoad(15.0, 20.0))
        assertEquals("15 + 2,5", plateLoad(45.0, 10.0)!!.textDe)
    }

    @Test
    fun `warm-ups get heavier and stay below the working weight`() {
        assertEquals(listOf(40.0 to 10, 60.0 to 6, 80.0 to 3), warmUpSets(100.0, barbell).map { it.weightKg to it.reps })
        assertEquals(listOf(20.0, 22.5, 30.0), warmUpSets(40.0, barbell).map { it.weightKg })
        assertEquals(emptyList<WorkoutSet>(), warmUpSets(20.0, barbell))
        assertEquals(emptyList<WorkoutSet>(), warmUpSets(0.0, barbell))
        assertEquals(emptyList<WorkoutSet>(), warmUpSets(20.0, PULL_UP))
    }

    @Test
    fun `warm-ups come first and only once`() {
        val workout = Workout(title = "", startedAt = now, entries = listOf(WorkoutEntry(exerciseId = barbell.id, sets = List(3) { WorkoutSet(weightKg = 100.0, reps = 8) })))
        val warm = workout.addWarmUp(0, barbell)
        assertEquals(6, warm.entries[0].sets.size)
        assertEquals(SetKind.AUFWAERMEN, warm.entries[0].sets[2].kind)
        assertEquals(warm, warm.addWarmUp(0, barbell))
        val begun = workout.tickSet(0, 0, now)
        assertEquals(begun, begun.addWarmUp(0, barbell))
        assertEquals(workout, workout.addWarmUp(4, barbell))
    }

    private val planned = PlanExercise(exerciseId = "bench", sets = 3, repsMin = 8, repsMax = 12)
    private fun sets(vararg reps: Int, kg: Double = 60.0) = reps.map { WorkoutSet(weightKg = kg, reps = it) }
    private val entry = WorkoutEntry(exerciseId = "bench", sets = sets(12, 12, 12))

    @Test
    fun `all sets at the upper goal suggest more weight`() {
        assertEquals(Raise(60.0, 62.5, 8), suggestedRaise(entry, planned, sets(12, 13, 12), barbell))
        assertNull(suggestedRaise(entry, planned, sets(12, 11, 12), barbell))
        assertNull(suggestedRaise(entry, planned, sets(12, 12), barbell))
        assertNull(suggestedRaise(entry, null, sets(12, 12, 12), barbell))
        assertNull(suggestedRaise(entry, planned, emptyList(), barbell))
        assertNull(suggestedRaise(entry, planned, sets(12, 12, 12, kg = 0.0), barbell))
        assertNull(suggestedRaise(entry.copy(sets = sets(8, 8, 8, kg = 62.5)), planned, sets(12, 12, 12), barbell))
        assertNull(suggestedRaise(entry.copy(sets = entry.sets.map { it.copy(doneAt = now) }), planned, sets(12, 12, 12), barbell))
    }

    @Test
    fun `raising changes the open working sets`() {
        val warm = WorkoutSet(kind = SetKind.AUFWAERMEN, weightKg = 40.0, reps = 10)
        val workout = Workout(title = "", startedAt = now, entries = listOf(entry.copy(sets = listOf(warm) + entry.sets)))
        val raised = workout.raise(0, Raise(60.0, 62.5, 8)).entries[0].sets
        assertEquals(listOf(40.0 to 10, 62.5 to 8, 62.5 to 8, 62.5 to 8), raised.map { it.weightKg to it.reps })
    }
}
