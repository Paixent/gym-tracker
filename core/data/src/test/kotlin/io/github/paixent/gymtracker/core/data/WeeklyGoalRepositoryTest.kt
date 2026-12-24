package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomWeeklyGoalRepository
import io.github.paixent.gymtracker.core.model.GoalChange
import io.github.paixent.gymtracker.core.model.WeeklyGoals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class WeeklyGoalRepositoryTest : DatabaseTest() {
    private val goals by lazy { RoomWeeklyGoalRepository(db) }
    private val thursday = LocalDate.of(2026, 12, 24)
    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `erste Aenderung bewahrt das alte Ziel fuer alle Wochen davor`() = runTest {
        assertEquals(emptyList<GoalChange>(), goals.observeAll().first())

        goals.change(from = 3, to = 4, day = thursday)

        val (before, now) = goals.observeAll().first()
        assertEquals(3, before.goal)
        assertEquals(DayOfWeek.MONDAY, before.date.dayOfWeek)
        assertEquals("gilt ab Montag dieser Woche", GoalChange(monday, 4), now)
    }

    @Test
    fun `mehrere Aenderungen in einer Woche ergeben eine Zeile`() = runTest {
        goals.change(3, 4, thursday)
        goals.change(4, 5, thursday.plusDays(3))
        goals.change(5, 2, thursday.plusDays(4))
        assertEquals(listOf(3, 5, 2), goals.observeAll().first().map { it.goal })
        assertEquals(GoalChange(monday.plusWeeks(1), 2), goals.observeAll().first().last())
    }

    @Test
    fun `alte Wochen zaehlen nach ihrem damaligen Ziel`() = runTest {
        goals.change(from = 3, to = 5, day = thursday)
        val goalFor = WeeklyGoals(goals.observeAll().first(), initial = 5)
        assertEquals(listOf(3, 3, 5, 5), listOf(-200L, -1L, 0L, 1L).map { goalFor(monday.plusWeeks(it)) })
    }
}
