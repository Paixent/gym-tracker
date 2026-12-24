package io.github.paixent.gymtracker.core.model

import io.github.paixent.gymtracker.core.model.DayState.FUTURE
import io.github.paixent.gymtracker.core.model.DayState.HARD
import io.github.paixent.gymtracker.core.model.DayState.LIGHT
import io.github.paixent.gymtracker.core.model.DayState.MEDIUM
import io.github.paixent.gymtracker.core.model.DayState.REST
import io.github.paixent.gymtracker.core.model.DayState.SICK
import java.time.DayOfWeek
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarTest {
    private val today = date("2026-12-24")

    private fun calendar(workouts: List<Workout>, sick: List<SickPeriod> = emptyList()) =
        TrainingCalendar(workouts, sick, EXERCISES, BERLIN, GameRules())

    private fun bench(day: String, sets: Int, weight: Double = 60.0): Workout =
        workout(day, entry(BENCH, *Array(sets) { set(weight, 10) }))

    /** Fünf Trainings mit je 20 Sätzen in den vier Wochen vor dem 24. Dezember. */
    private val usual = listOf("2026-12-01", "2026-12-04", "2026-12-08", "2026-12-15", "2026-12-20").map { bench(it, 20) }

    private fun stateToday(vararg workouts: Workout, before: List<Workout> = usual, sick: List<SickPeriod> = emptyList()): DayState =
        calendar(before + workouts, sick).stateOf(today, today)

    // Monat

    @Test
    fun `a month consists of whole weeks from Monday to Sunday`() {
        val month = calendar(emptyList()).month(YearMonth.of(2026, 12), today)
        assertEquals(5, month.weeks.size)
        assertTrue(month.weeks.all { it.size == 7 && it.first().date.dayOfWeek == DayOfWeek.MONDAY })
        assertEquals(date("2026-11-30"), month.weeks.first().first().date)
        assertEquals(date("2027-01-03"), month.weeks.last().last().date)
        assertFalse(month.weeks.first().first().inMonth)
        assertTrue(month.weeks.first()[1].inMonth)
        assertFalse(month.weeks.last().last().inMonth)
    }

    @Test
    fun `months can have four or six weeks`() {
        assertEquals(4, calendar(emptyList()).month(YearMonth.of(2027, 2), today).weeks.size)
        assertEquals(6, calendar(emptyList()).month(YearMonth.of(2026, 8), today).weeks.size)
    }

    @Test
    fun `days show training, sickness, rest and future`() {
        val calendar = calendar(listOf(bench("2026-12-22", 15)), listOf(SickPeriod(from = date("2026-12-14"), to = date("2026-12-15"))))
        val states = calendar.month(YearMonth.of(2026, 12), today).weeks.flatten().associate { it.date to it.state }
        assertEquals(MEDIUM, states[date("2026-12-22")])
        assertEquals(SICK, states[date("2026-12-14")])
        assertEquals(SICK, states[date("2026-12-15")])
        assertEquals(REST, states[date("2026-12-16")])
        assertEquals(REST, states[today])
        assertEquals(FUTURE, states[date("2026-12-25")])
    }

    @Test
    fun `sick days ahead are shown as sick`() {
        val calendar = calendar(emptyList(), listOf(SickPeriod(from = today, to = date("2026-12-26"))))
        assertEquals(SICK, calendar.stateOf(date("2026-12-26"), today))
        assertEquals(FUTURE, calendar.stateOf(date("2026-12-27"), today))
    }

    @Test
    fun `training wins over sickness`() {
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 20), sick = listOf(SickPeriod(from = today, to = today))))
    }

    // Feste Grenzen am Anfang

    @Test
    fun `the first workouts are measured by the number of sets`() {
        fun state(sets: Int) = stateToday(bench("2026-12-24", sets), before = usual.take(2))
        assertEquals(LIGHT, state(11))
        assertEquals(MEDIUM, state(12))
        assertEquals(MEDIUM, state(19))
        assertEquals(HARD, state(20))
    }

    @Test
    fun `after a long break the fixed limits apply again`() {
        val old = listOf("2026-10-01", "2026-10-03", "2026-10-05", "2026-10-07").map { bench(it, 40) }
        assertEquals(HARD, stateToday(bench("2026-12-24", 20), before = old))
    }

    // Verglichen mit den letzten vier Wochen

    @Test
    fun `more or fewer sets than usual are hard or light`() {
        assertEquals(LIGHT, stateToday(bench("2026-12-24", 15)))
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 16)))
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 23)))
        assertEquals(HARD, stateToday(bench("2026-12-24", 24)))
    }

    @Test
    fun `heavier sets than usual are harder`() {
        assertEquals(HARD, stateToday(bench("2026-12-24", 20, weight = 75.0)))
        assertEquals(LIGHT, stateToday(bench("2026-12-24", 20, weight = 45.0)))
    }

    @Test
    fun `an exercise without comparison counts by its sets`() {
        val planks = workout("2026-12-24", entry(PLANK, *Array(20) { set(seconds = 60) }))
        assertEquals(MEDIUM, stateToday(planks))
    }

    @Test
    fun `workouts older than four weeks do not count`() {
        // Der 26. November liegt 28 Tage zurück und zählt, der 25. nicht mehr.
        val three = listOf("2026-12-08", "2026-12-15", "2026-11-26").map { bench(it, 20) }
        assertEquals(LIGHT, stateToday(bench("2026-12-24", 15), before = three))
        val two = listOf("2026-12-08", "2026-12-15", "2026-11-25").map { bench(it, 20) }
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 15), before = two))
    }

    @Test
    fun `short workouts do not lower the average`() {
        val short = listOf("2026-12-02", "2026-12-05", "2026-12-09").map { bench(it, 1) }
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 20), before = usual + short))
    }

    @Test
    fun `later workouts do not change how hard a day was`() {
        val harder = listOf("2026-12-25", "2026-12-26", "2026-12-27").map { bench(it, 60) }
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 20), before = usual + harder))
    }

    @Test
    fun `warm-ups do not make a workout harder`() {
        val warmUps = Array(20) { warmUp(60.0, 10) }
        assertEquals(MEDIUM, stateToday(workout("2026-12-24", entry(BENCH, *warmUps, *Array(20) { set(60.0, 10) }))))
    }

    @Test
    fun `fewer than eight done sets are always light`() {
        val short = listOf("2026-12-08", "2026-12-15", "2026-12-20").map { bench(it, 8) }
        assertEquals(LIGHT, stateToday(bench("2026-12-24", 7), before = short))
        assertEquals(MEDIUM, stateToday(bench("2026-12-24", 8), before = short))
    }

    @Test
    fun `without a single done set the day stays empty`() {
        assertEquals(REST, stateToday(workout("2026-12-24", entry(BENCH, set(60.0, 10, done = false)))))
    }

    @Test
    fun `two workouts a day add up`() {
        assertEquals(HARD, stateToday(bench("2026-12-24T08:00", 12), bench("2026-12-24T18:00", 12)))
    }

    @Test
    fun `the running workout is already visible`() {
        assertEquals(LIGHT, stateToday(workoutWithSets("2026-12-24", 2, minutes = null)))
        assertEquals(MEDIUM, stateToday(workoutWithSets("2026-12-24", 20, minutes = null)))
    }
}
