package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsTest {
    private val today = date("2026-12-24")

    // Trainingsmenge

    @Test
    fun `volume per workout is sorted by time`() {
        val late = workout("2026-12-24T19:00", entry(BENCH, set(80.0, 10)), id = 2)
        val early = workout("2026-12-24T08:00", entry(BENCH, set(60.0, 10)), entry(PULL_UP, set(null, 10)), bodyWeight = 80.0, id = 1)
        assertEquals(
            listOf(WorkoutVolume(1, today, 1400.0), WorkoutVolume(2, today, 800.0)),
            volumePerWorkout(listOf(late, early), EXERCISES, BERLIN),
        )
    }

    @Test
    fun `volume per week has no gaps up to today`() {
        val workouts = listOf(
            workout("2026-12-13", entry(BENCH, set(80.0, 10))),
            workout("2026-12-01", entry(BENCH, set(60.0, 10))),
            workout("2026-12-08", entry(BENCH, set(60.0, 10))),
        )
        assertEquals(
            listOf(
                WeekVolume(date("2026-11-30"), 600.0),
                WeekVolume(date("2026-12-07"), 1400.0),
                WeekVolume(date("2026-12-14"), 0.0),
                WeekVolume(date("2026-12-21"), 0.0),
            ),
            volumePerWeek(workouts, EXERCISES, today, BERLIN),
        )
        assertTrue(volumePerWeek(emptyList(), EXERCISES, today, BERLIN).isEmpty())
    }

    @Test
    fun `a week across the year is one week`() {
        val workouts = listOf(
            workout("2026-12-31T23:30", entry(BENCH, set(60.0, 10))),
            workout("2027-01-02", entry(BENCH, set(60.0, 10))),
        )
        assertEquals(listOf(WeekVolume(date("2026-12-28"), 1200.0)), volumePerWeek(workouts, EXERCISES, date("2027-01-03"), BERLIN))
    }

    // Sätze pro Muskelgruppe

    private fun sets(vararg entries: WorkoutEntry, from: String = "2026-12-01", to: String = "2026-12-31") =
        setsPerMuscleGroup(listOf(workout("2026-12-24", *entries)), EXERCISES, date(from), date(to), BERLIN)

    @Test
    fun `primary muscles count one, secondary muscles one half`() {
        val sets = sets(entry(BENCH, set(80.0, 8), set(80.0, 8), set(80.0, 8)), entry(PULL_UP, set(null, 8)))
        assertEquals(3.0, sets[MuscleGroup.BRUST]!!, 0.0)
        assertEquals(1.0, sets[MuscleGroup.RUECKEN]!!, 0.0)
        assertEquals(2.0, sets[MuscleGroup.ARME]!!, 0.0)
    }

    @Test
    fun `a group counts once per set with the higher value`() {
        // Kniebeuge: Beine vorne ist Hauptmuskel, das Gesäß Hilfsmuskel, beide gehören zu den Beinen.
        assertEquals(2.0, sets(entry(SQUAT, set(100.0, 5), set(100.0, 5)))[MuscleGroup.BEINE]!!, 0.0)
        val row = exercise("row", "Rudern", primary = listOf(Muscle.RUECKEN_LAT, Muscle.RUECKEN_OBERER), secondary = listOf(Muscle.BIZEPS, Muscle.UNTERARME))
        val sets = setsPerMuscleGroup(listOf(workout("2026-12-24", entry(row, set(60.0, 8)))), mapOf(row.id to row), today, today, BERLIN)
        assertEquals(1.0, sets[MuscleGroup.RUECKEN]!!, 0.0)
        assertEquals(0.5, sets[MuscleGroup.ARME]!!, 0.0)
    }

    @Test
    fun `untrained groups are listed with zero`() {
        assertEquals(MuscleGroup.entries.associateWith { 0.0 }, sets())
    }

    @Test
    fun `warm-ups, open sets and deleted exercises are left out`() {
        val gone = exercise("eigene-weg", "Weg")
        val sets = sets(entry(BENCH, warmUp(40.0, 10), set(80.0, 8, done = false)), entry(gone, set(80.0, 8)))
        assertEquals(0.0, sets.values.sum(), 0.0)
    }

    @Test
    fun `first and last day of the period count`() {
        val bench = entry(BENCH, set(80.0, 8))
        assertEquals(1.0, sets(bench, from = "2026-12-24", to = "2026-12-24")[MuscleGroup.BRUST]!!, 0.0)
        assertEquals(0.0, sets(bench, from = "2026-12-25")[MuscleGroup.BRUST]!!, 0.0)
        assertEquals(0.0, sets(bench, to = "2026-12-23")[MuscleGroup.BRUST]!!, 0.0)
    }

    // Kranktage

    @Test
    fun `sick days are split by month and year`() {
        val sick = listOf(SickPeriod(from = date("2026-11-29"), to = date("2027-01-02")), SickPeriod(from = date("2027-02-05"), to = date("2027-02-05")))
        assertEquals(
            mapOf(YearMonth.of(2026, 11) to 2, YearMonth.of(2026, 12) to 31, YearMonth.of(2027, 1) to 2, YearMonth.of(2027, 2) to 1),
            sickDaysPerMonth(sick),
        )
        assertEquals(mapOf(2026 to 33, 2027 to 3), sickDaysPerYear(sick))
    }

    @Test
    fun `overlapping sick periods count each day once`() {
        val sick = listOf(
            SickPeriod(from = date("2026-12-10"), to = date("2026-12-14")),
            SickPeriod(from = date("2026-12-01"), to = date("2026-12-12")),
            SickPeriod(from = date("2026-12-03"), to = date("2026-12-04")),
        )
        assertEquals(mapOf(YearMonth.of(2026, 12) to 14), sickDaysPerMonth(sick))
    }

    @Test
    fun `periods with swapped dates count nothing`() {
        assertTrue(sickDaysPerMonth(listOf(SickPeriod(from = date("2026-12-10"), to = date("2026-12-09")))).isEmpty())
    }

    // Dauer

    @Test
    fun `duration is the time between start and end`() {
        assertEquals(Duration.ofMinutes(75), workoutWithSets("2026-12-24T23:30", 8, minutes = 75).duration)
        assertNull(workoutWithSets("2026-12-24", 8, minutes = null).duration)
    }

    @Test
    fun `duration is real time when the clocks change`() {
        val workout = workoutWithSets("2026-10-25T01:30", 8).copy(endedAt = at("2026-10-25T03:30"))
        assertEquals(Duration.ofHours(3), workout.duration)
    }

    @Test
    fun `average duration ignores running and empty workouts`() {
        val workouts = listOf(
            workoutWithSets("2026-12-20", 8, minutes = 60),
            workoutWithSets("2026-12-22", 8, minutes = 90),
            workoutWithSets("2026-12-23", 0, minutes = 1),
            workoutWithSets("2026-12-24", 8, minutes = null),
        )
        assertEquals(Duration.ofMinutes(75), averageDuration(workouts))
        assertNull(averageDuration(emptyList()))
    }
}
