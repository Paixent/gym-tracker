package io.github.paixent.gymtracker.feature.stats

import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import io.github.paixent.gymtracker.core.model.BodyWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class CardioAndBodyTest {
    private val today = LocalDate.of(2026, 12, 25)

    private fun activity(daysAgo: Long, meters: Int?, kind: ActivityKind = ActivityKind.LAUFEN, seconds: Int = 1800) =
        Activity(daysAgo + 1, kind, today.minusDays(daysAgo).atTime(8, 0).toInstant(ZoneOffset.UTC), seconds, meters)

    private fun state(vararg activities: Activity, choice: CardioChoice = CardioChoice()) =
        cardioState(History(emptyList(), emptyMap(), emptyList(), { 3 }, ZoneOffset.UTC, activities = activities.sortedBy { it.startedAt }), choice, today)

    @Test
    fun `Monat, Wochen und Liste`() {
        val state = state(activity(0, 5000), activity(3, 7000), activity(30, 9000), activity(1, 20_000, ActivityKind.RADFAHREN))
        assertEquals(32_000, state.month.meters)
        assertEquals(3, state.month.count)
        assertEquals(12, state.weeks.size)
        assertEquals(25.0 + 7.0, state.weeks.last().value, 0.0)
        assertEquals(listOf(ActivityKind.LAUFEN, ActivityKind.RADFAHREN), state.kinds)
        assertEquals(today, state.rows.first().date)
    }

    @Test
    fun `eine Art allein, und eine verschwundene Art zeigt wieder alles`() {
        val all = arrayOf(activity(0, 5000), activity(1, 20_000, ActivityKind.RADFAHREN))
        assertEquals(20_000, state(*all, choice = CardioChoice(ActivityKind.RADFAHREN)).month.meters)
        assertNull(state(activity(0, 5000), choice = CardioChoice(ActivityKind.RADFAHREN)).kind)
    }

    @Test
    fun `ohne Einträge und ohne Strecke`() {
        assertTrue(state().rows.isEmpty())
        val state = state(activity(0, null))
        assertTrue(state.bests.isEmpty())
        assertEquals(1, state.month.count)
    }

    @Test
    fun `Eingaben lesen`() {
        assertEquals(5200, parseMeters(" 5,2 "))
        assertEquals(5200, parseMeters("5.2"))
        for (wrong in listOf("", "0", "-3", "abc", "1.234,5", "5000", "NaN")) assertNull(wrong, parseMeters(wrong))
        assertEquals(1710, parseSeconds("28", "30"))
        assertEquals(30, parseSeconds("", "30"))
        for ((minutes, seconds) in listOf("" to "", "0" to "0", "5" to "75", "-1" to "", "x" to "1")) assertNull(parseSeconds(minutes, seconds))
        assertEquals(78.5, parseBodyWeight("78,46")!!, 0.0)
        for (wrong in listOf("", "0", "785", "NaN", "78 kg")) assertNull(wrong, parseBodyWeight(wrong))
    }

    @Test
    fun `Körpergewicht im Zeitraum`() {
        val weights = listOf(BodyWeight(today.minusDays(200), 84.0), BodyWeight(today.minusDays(20), 80.2), BodyWeight(today, 78.8))
        val month = bodyState(weights, emptyList(), Span.MONAT, today)
        assertEquals(2, month.points.size)
        assertTrue(month.change().startsWith("1,4 kg weniger als am "))
        assertEquals(3, bodyState(weights, emptyList(), Span.ALLES, today).points.size)
        assertEquals(today, month.all.first().date)
    }
}
