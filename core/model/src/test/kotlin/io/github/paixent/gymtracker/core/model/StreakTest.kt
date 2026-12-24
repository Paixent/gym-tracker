package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakTest {
    /** Donnerstag; die laufende Woche beginnt am 21. Dezember. */
    private val today = date("2026-12-24")

    /** [visits] Besuche in der Woche, die [weeksAgo] Wochen zurückliegt, ab Montag. */
    private fun week(weeksAgo: Long, visits: Int): List<LocalDate> =
        List(visits) { date("2026-12-21").minusWeeks(weeksAgo).plusDays(it.toLong()) }

    private fun streakOf(vararg weeks: List<LocalDate>, sick: List<SickPeriod> = emptyList(), goal: (LocalDate) -> Int = { 3 }) =
        streak(weeks.toList().flatten(), sick, today, goal)

    @Test
    fun `counts weeks in a row that reached the goal`() {
        assertEquals(2, streakOf(week(1, 3), week(2, 4)).weeks)
        assertEquals(0, streakOf().weeks)
    }

    @Test
    fun `a week below the goal ends the streak`() {
        assertEquals(1, streakOf(week(1, 3), week(2, 2), week(3, 3)).weeks)
    }

    @Test
    fun `a week without any visit ends the streak`() {
        assertEquals(1, streakOf(week(1, 3), week(3, 3)).weeks)
    }

    @Test
    fun `the running week never breaks the streak`() {
        val streak = streakOf(week(0, 1), week(1, 3))
        assertEquals(1, streak.weeks)
        assertFalse(streak.goalReached)
        assertEquals(1, streak.visitsThisWeek)
        assertEquals(3, streak.goalThisWeek)
    }

    @Test
    fun `the running week counts as soon as the goal is reached`() {
        val streak = streakOf(week(0, 3), week(1, 3))
        assertEquals(2, streak.weeks)
        assertTrue(streak.goalReached)
    }

    @Test
    fun `a missed last week ends the streak on Monday`() {
        assertEquals(0, streakOf(week(1, 2), week(2, 3)).weeks)
    }

    @Test
    fun `a week with a sick day pauses the streak`() {
        val sick = listOf(SickPeriod(from = date("2026-12-16"), to = date("2026-12-16")))
        val streak = streakOf(week(1, 1), week(2, 3), week(3, 3), sick = sick)
        assertEquals(2, streak.weeks)
        assertFalse(streak.pausedThisWeek)
    }

    @Test
    fun `a sick week with the goal reached still extends the streak`() {
        val sick = listOf(SickPeriod(from = date("2026-12-20"), to = date("2026-12-20")))
        assertEquals(2, streakOf(week(1, 3), week(2, 3), sick = sick).weeks)
    }

    @Test
    fun `a long sickness pauses every week it touches`() {
        // Von Sonntag bis Montag drei Wochen später, dazu überlappend ein zweiter Eintrag.
        val sick = listOf(
            SickPeriod(from = date("2026-11-29"), to = date("2026-12-14")),
            SickPeriod(from = date("2026-12-10"), to = date("2026-12-15")),
        )
        assertEquals(1, streakOf(week(5, 3), sick = sick).weeks)
        assertEquals(0, streakOf(week(6, 3), sick = sick).weeks)
    }

    @Test
    fun `being sick this week is reported as pause`() {
        val sick = listOf(SickPeriod(from = today, to = today))
        assertTrue(streakOf(week(1, 3), sick = sick).pausedThisWeek)
        assertFalse(streakOf(week(0, 3), sick = sick).pausedThisWeek)
    }

    @Test
    fun `an entry with swapped dates counts as no sick day`() {
        val sick = listOf(SickPeriod(from = date("2026-12-17"), to = date("2026-12-15")))
        assertEquals(0, streakOf(week(2, 3), sick = sick).weeks)
    }

    @Test
    fun `sick weeks before the first visit do not run forever`() {
        val sick = listOf(SickPeriod(from = LocalDate.MIN, to = date("2026-12-20")))
        assertEquals(1, streakOf(week(2, 3), sick = sick).weeks)
    }

    @Test
    fun `each week is measured by the goal of that time`() {
        val goalRaised: (LocalDate) -> Int = { if (it < date("2026-12-14")) 2 else 4 }
        assertEquals(3, streakOf(week(1, 4), week(2, 2), week(3, 2), goal = goalRaised).weeks)
        assertEquals(0, streakOf(week(1, 3), week(2, 2), goal = goalRaised).weeks)
    }

    @Test
    fun `a goal of zero does not count empty weeks`() {
        assertEquals(0, streakOf(week(3, 1), goal = { 0 }).weeks)
    }

    @Test
    fun `the streak runs across the year with 53 weeks`() {
        val days = listOf("2026-12-21", "2026-12-28", "2027-01-04").map(::date)
        assertEquals(3, streak(days, emptyList(), date("2027-01-05")) { 1 }.weeks)
    }

    @Test
    fun `visits later than today do not count`() {
        assertEquals(0, streak(week(0, 7), emptyList(), date("2026-12-22")) { 3 }.weeks)
    }

    // Längste Serie

    @Test
    fun `die laengste Serie folgt denselben Regeln und bleibt nach einem Abbruch stehen`() {
        val sick = listOf(SickPeriod(from = date("2026-11-18"), to = date("2026-11-18")))
        fun longest(vararg weeks: List<LocalDate>, sick: List<SickPeriod> = emptyList()) = longestStreak(weeks.toList().flatten(), sick, today) { 3 }
        assertEquals(0, longest())
        assertEquals(2, longest(week(6, 3), week(4, 3), week(3, 3), week(2, 2), week(1, 3)))
        assertEquals("Kranke Wochen pausieren nur", 3, longest(week(6, 3), week(4, 3), week(3, 3), sick = sick))
        assertEquals("die laufende Woche bricht nichts ab", 2, longest(week(2, 3), week(1, 3), week(0, 1)))
        assertEquals(3, longest(week(2, 3), week(1, 3), week(0, 3)))
    }

    // Wochenziel im Lauf der Zeit

    @Test
    fun `a changed goal applies from the week of the change`() {
        val goals = WeeklyGoals(listOf(GoalChange(date("2026-12-16"), 4), GoalChange(date("2026-12-01"), 2)), initial = 3)
        assertEquals(3, goals(date("2026-11-23")))
        assertEquals(2, goals(date("2026-11-30")))
        assertEquals(2, goals(date("2026-12-07")))
        assertEquals(4, goals(date("2026-12-14")))
        assertEquals(4, goals(date("2026-12-21")))
    }

    @Test
    fun `the last change within a week wins`() {
        val goals = WeeklyGoals(listOf(GoalChange(date("2026-12-15"), 5), GoalChange(date("2026-12-17"), 2)), initial = 3)
        assertEquals(2, goals(date("2026-12-14")))
    }
}
