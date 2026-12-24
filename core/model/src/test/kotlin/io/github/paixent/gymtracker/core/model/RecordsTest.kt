package io.github.paixent.gymtracker.core.model

import io.github.paixent.gymtracker.core.model.RecordKind.BESTES_MAXIMUM
import io.github.paixent.gymtracker.core.model.RecordKind.MEISTE_WDH
import io.github.paixent.gymtracker.core.model.RecordKind.SCHWERSTER_SATZ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordsTest {
    private val before = workout("2026-12-01", entry(BENCH, set(80.0, 8), set(70.0, 12)))

    private fun broken(vararg sets: WorkoutSet, history: List<Workout> = listOf(before)): List<BrokenRecord> =
        brokenRecords(workout("2026-12-08", entry(BENCH, *sets)), history, EXERCISES)

    // Bestwerte

    @Test
    fun `records hold the best sets of the whole history`() {
        val heavy = workout("2026-12-05", entry(BENCH, set(90.0, 2), set(80.0, 10)))

        val records = exerciseRecords(BENCH.id, listOf(heavy, before), EXERCISES)

        assertEquals(90.0, records.heaviest!!.set.weightKg!!, 0.0)
        assertEquals(12, records.mostReps!!.set.reps)
        assertEquals(before, records.mostReps!!.workout)
        assertEquals(106.67, records.bestOneRepMax!!.oneRepMaxKg!!, 0.005)
        assertEquals(heavy, records.bestOneRepMax.workout)
    }

    @Test
    fun `most reps can be asked for a weight or higher`() {
        val records = exerciseRecords(BENCH.id, listOf(before), EXERCISES)
        assertEquals(12, records.mostReps(minWeightKg = 60.0)!!.set.reps)
        assertEquals(12, records.mostReps(minWeightKg = 70.0)!!.set.reps)
        assertEquals(8, records.mostReps(minWeightKg = 72.5)!!.set.reps)
        assertNull(records.mostReps(minWeightKg = 82.5))
    }

    @Test
    fun `an equal later set does not take over the record`() {
        val again = workout("2026-12-05", entry(BENCH, set(80.0, 8)))
        assertEquals(before, exerciseRecords(BENCH.id, listOf(again, before), EXERCISES).heaviest!!.workout)
    }

    @Test
    fun `an exercise without history has no records`() {
        val records = exerciseRecords(SQUAT.id, listOf(before), EXERCISES)
        assertNull(records.heaviest)
        assertNull(records.mostReps)
        assertNull(records.bestOneRepMax)
    }

    // Gebrochene Rekorde

    @Test
    fun `a heavier set breaks the heaviest set only`() {
        // 85 × 1 bleibt unter dem geschätzten Maximum von 101,3 kg.
        val record = broken(set(85.0, 1)).single()
        assertEquals(setOf(SCHWERSTER_SATZ), record.kinds)
    }

    @Test
    fun `more reps with the same weight break reps and maximum`() {
        val record = broken(set(60.0, 8), set(80.0, 9)).single()
        assertEquals(setOf(MEISTE_WDH, BESTES_MAXIMUM), record.kinds)
        assertEquals(BENCH.id, record.exerciseId)
        assertEquals(0, record.entryIndex)
        assertEquals(1, record.setIndex)
    }

    @Test
    fun `ties are not records`() {
        assertTrue(broken(set(80.0, 8), set(70.0, 12)).isEmpty())
    }

    @Test
    fun `an equal maximum from other numbers is a tie as well`() {
        // 100 × 8 und 95 × 10 ergeben beide 126,67 kg.
        val old = listOf(workout("2026-12-01", entry(BENCH, set(100.0, 8), set(95.0, 9))))
        assertEquals(setOf(MEISTE_WDH), broken(set(95.0, 10), history = old).single().kinds)
    }

    @Test
    fun `the first workout of an exercise is no record`() {
        assertTrue(broken(set(200.0, 5), history = emptyList()).isEmpty())
        val otherExercise = listOf(workout("2026-12-01", entry(SQUAT, set(50.0, 5))))
        assertTrue(broken(set(200.0, 5), history = otherExercise).isEmpty())
    }

    @Test
    fun `earlier warm-ups and open sets do not count as history`() {
        val old = listOf(workout("2026-12-01", entry(BENCH, warmUp(40.0, 5), set(40.0, 5, done = false))))
        assertTrue(broken(set(200.0, 5), history = old).isEmpty())
    }

    @Test
    fun `warm-ups and open sets break nothing`() {
        assertTrue(broken(warmUp(200.0, 5), set(200.0, 5, done = false)).isEmpty())
    }

    @Test
    fun `only the best set of a workout holds a record`() {
        val records = broken(set(82.5, 1), set(85.0, 1), set(85.0, 1))
        assertEquals(listOf(1), records.map { it.setIndex })
    }

    @Test
    fun `different sets can break different records`() {
        val records = broken(set(90.0, 1), set(70.0, 14))
        assertEquals(listOf(setOf(SCHWERSTER_SATZ), setOf(MEISTE_WDH)), records.map { it.kinds })
    }

    @Test
    fun `more reps with less weight than ever before in that range is a record`() {
        assertEquals(setOf(MEISTE_WDH), broken(set(60.0, 13)).single().kinds)
        assertTrue(broken(set(60.0, 12)).isEmpty())
    }

    @Test
    fun `only workouts before this one are compared`() {
        val later = workout("2026-12-20", entry(BENCH, set(150.0, 5)))
        assertEquals(setOf(SCHWERSTER_SATZ), broken(set(85.0, 1), history = listOf(later, before)).single().kinds)
    }

    @Test
    fun `an earlier workout on the same day counts`() {
        val morning = workout("2026-12-08T08:00", entry(BENCH, set(85.0, 1)))
        assertTrue(broken(set(85.0, 1), history = listOf(before, morning)).isEmpty())
    }

    @Test
    fun `the workout itself may already be part of the history`() {
        val today = workout("2026-12-08", entry(BENCH, set(85.0, 1)))
        assertEquals(1, brokenRecords(today, listOf(before, today), EXERCISES).size)
    }

    @Test
    fun `the same exercise twice in one workout still gives one record per kind`() {
        val today = workout("2026-12-08", entry(BENCH, set(82.5, 1)), entry(SQUAT, set(100.0, 5)), entry(BENCH, set(85.0, 1)))
        val record = brokenRecords(today, listOf(before), EXERCISES).single()
        assertEquals(2, record.entryIndex)
    }

    @Test
    fun `body weight exercises compare extra weight and reps`() {
        val old = listOf(workout("2026-12-01", entry(PULL_UP, set(null, 8))))
        val more = workout("2026-12-08", entry(PULL_UP, set(null, 9)))
        val heavier = workout("2026-12-08", entry(PULL_UP, set(5.0, 3)))
        val supported = workout("2026-12-08", entry(PULL_UP, set(-20.0, 8)))
        assertEquals(setOf(MEISTE_WDH), brokenRecords(more, old, EXERCISES).single().kinds)
        assertEquals(setOf(SCHWERSTER_SATZ), brokenRecords(heavier, old, EXERCISES).single().kinds)
        assertTrue(brokenRecords(supported, old, EXERCISES).isEmpty())
    }

    @Test
    fun `entering the body weight for the first time is no record`() {
        val old = listOf(workout("2026-12-01", entry(PULL_UP, set(10.0, 8))))
        val today = workout("2026-12-08", entry(PULL_UP, set(10.0, 8)), bodyWeight = 80.0)
        assertTrue(brokenRecords(today, old, EXERCISES).isEmpty())
    }

    @Test
    fun `a deleted exercise keeps its records`() {
        val custom = exercise("eigene-weg", "Weg", tracking = Tracking.KOERPERGEWICHT_WDH)
        val old = listOf(workout("2026-12-01", entry(custom, set(null, 8))))
        val today = workout("2026-12-08", entry(custom, set(null, 9)))
        assertEquals(setOf(MEISTE_WDH), brokenRecords(today, old, exercises = emptyMap()).single().kinds)
    }

    @Test
    fun `time and distance have no records`() {
        val old = listOf(workout("2026-12-01", entry(PLANK, set(seconds = 60, reps = 1))))
        assertTrue(brokenRecords(workout("2026-12-08", entry(PLANK, set(seconds = 90, reps = 2))), old, EXERCISES).isEmpty())
    }
}
