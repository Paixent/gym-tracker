package io.github.paixent.gymtracker.core.model

import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisitsTest {
    private val rules = GameRules()

    @Test
    fun `eight done sets make a visit`() {
        assertTrue(workoutWithSets("2026-12-24", 8).isVisit(rules))
        assertFalse(workoutWithSets("2026-12-24", 7).isVisit(rules))
    }

    @Test
    fun `warm-up sets count as done sets, open sets do not`() {
        val sets = Array(7) { set(60.0, 10) }
        assertTrue(workout("2026-12-24", entry(BENCH, *sets, warmUp(20.0, 10))).isVisit(rules))
        assertFalse(workout("2026-12-24", entry(BENCH, *sets, set(60.0, 10, done = false))).isVisit(rules))
    }

    @Test
    fun `a running workout is no visit yet`() {
        assertFalse(workoutWithSets("2026-12-24", 20, minutes = null).isVisit(rules))
    }

    @Test
    fun `the number of sets comes from the rules`() {
        assertTrue(workoutWithSets("2026-12-24", 3).isVisit(GameRules(minSetsForVisit = 3)))
    }

    @Test
    fun `a day counts once and days are sorted`() {
        val workouts = listOf(
            workoutWithSets("2026-12-24T19:00", 8),
            workoutWithSets("2026-12-22", 8),
            workoutWithSets("2026-12-24T07:00", 8),
            workoutWithSets("2026-12-23", 3),
        )
        assertEquals(listOf(date("2026-12-22"), date("2026-12-24")), visitDays(workouts, BERLIN, rules))
    }

    @Test
    fun `two short workouts on one day do not add up to a visit`() {
        val workouts = listOf(workoutWithSets("2026-12-24T07:00", 5), workoutWithSets("2026-12-24T19:00", 5))
        assertTrue(visitDays(workouts, BERLIN, rules).isEmpty())
    }

    @Test
    fun `the day is the local day of the start`() {
        val acrossMidnight = workoutWithSets("2026-12-24T23:30", 8, minutes = 90)
        assertEquals(listOf(date("2026-12-24")), visitDays(listOf(acrossMidnight), BERLIN, rules))
        assertEquals(listOf(date("2026-12-25")), visitDays(listOf(acrossMidnight), ZoneId.of("Asia/Tokyo"), rules))
    }

    @Test
    fun `weeks start on Monday, also across the year`() {
        assertEquals(date("2026-12-28"), date("2026-12-28").weekStart())
        assertEquals(date("2026-12-28"), date("2027-01-03").weekStart())
        assertEquals(date("2027-01-04"), date("2027-01-04").weekStart())
    }

    @Test
    fun `visits per week, month and year`() {
        // 28. Dezember 2026 bis 3. Januar 2027 ist eine Woche, aber zwei Monate und zwei Jahre.
        val days = listOf("2026-12-24", "2026-12-28", "2026-12-31", "2027-01-02", "2027-01-04").map(::date)
        assertEquals(
            mapOf(date("2026-12-21") to 1, date("2026-12-28") to 3, date("2027-01-04") to 1),
            visitsPerWeek(days),
        )
        assertEquals(mapOf(YearMonth.of(2026, 12) to 3, YearMonth.of(2027, 1) to 2), visitsPerMonth(days))
        assertEquals(mapOf(2026 to 3, 2027 to 2), visitsPerYear(days))
    }

    @Test
    fun `no workouts give no visits`() {
        assertTrue(visitDays(emptyList(), BERLIN, rules).isEmpty())
        assertTrue(visitsPerWeek(emptyList()).isEmpty())
    }
}
