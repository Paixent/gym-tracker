package io.github.paixent.gymtracker.feature.stats

import io.github.paixent.gymtracker.core.model.Metric
import io.github.paixent.gymtracker.core.model.MuscleGroup
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class StatsStateTest {
    private val sick = listOf(SickPeriod(1, LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 2)))
    private val history = history(
        workout(LocalDate.of(2026, 7, 10), kg = 50.0, placeId = 1), workout(LocalDate.of(2026, 10, 10), kg = 60.0, placeId = 1),
        workout(LocalDate.of(2026, 12, 14), kg = 70.0, placeId = 2), workout(LocalDate.of(2026, 12, 21), kg = 72.0, sets = 7, placeId = 1), sick = sick,
    )

    @Test
    fun `der Monat im Verlauf`() {
        val state = historyState(history, YearMonth.of(2026, 12), TODAY, emptyList(), 3)
        assertEquals("Dezember", state.title)
        assertEquals("nur ab acht Sätzen", 1, state.visits)
        assertEquals("nur die Tage im Dezember", 2, state.sickDays)
        assertEquals(2, state.gyms)
        assertEquals(3, state.recent.size)
        assertEquals("Montag, 7 Sätze, 5.040 kg", state.recent[0].sub)
        assertTrue(state.hasMore && state.canGoBack && !state.canGoForward)
    }

    @Test
    fun `im ersten Monat geht es nicht weiter zurück`() {
        val state = historyState(history, YearMonth.of(2026, 7), TODAY, emptyList(), 10)
        assertFalse(state.canGoBack)
        assertTrue(state.canGoForward)
        assertFalse(state.hasMore)
        assertFalse(historyState(history(), YearMonth.of(2026, 12), TODAY, emptyList(), 10).canGoBack)
    }

    @Test
    fun `Kraft je Zeitraum`() {
        fun points(span: Span) = strengthState(history, StrengthChoice(span = span), TODAY).points.map { it.date.monthValue }
        assertEquals(listOf(12, 12), points(Span.MONAT))
        assertEquals(listOf(10, 12, 12), points(Span.QUARTAL))
        assertEquals(listOf(7, 10, 12, 12), points(Span.HALBJAHR))
        assertEquals(listOf(7, 10, 12, 12), points(Span.ALLES))
        assertEquals("29,3 kg mehr als im Juli 2026", strengthState(history, StrengthChoice(), TODAY).change())
    }

    @Test
    fun `Übungen auf Zeit zeigen Zeit, auch wenn vorher das Maximum gewählt war`() {
        val plank = workout(TODAY).copy(entries = listOf(WorkoutEntry(1, PLANK.id, listOf(WorkoutSet(seconds = 45, doneAt = workout(TODAY).startedAt)))))
        val state = strengthState(history(plank), StrengthChoice(PLANK.id, Metric.MAXIMUM), TODAY)
        assertEquals(Metric.ZEIT, state.metric)
        assertEquals(45.0, state.points.single().value, 0.0)
        assertEquals("24. Dezember", state.change())
    }

    @Test
    fun `ohne Trainings bleibt alles leer`() {
        val state = strengthState(history(), StrengthChoice(), TODAY)
        assertNull(state.chosen)
        assertTrue(state.points.isEmpty())
        assertTrue(musclesState(history(), MuscleChoice(), TODAY).empty)
        assertTrue(recordRows(history()).isEmpty())
    }

    @Test
    fun `Muskeln und Wochen`() {
        val state = musclesState(history, MuscleChoice(), TODAY)
        assertEquals(MuscleRow(MuscleGroup.BRUST, 7.0), state.muscles.first())
        assertEquals((7 + 10) / 4.0, musclesState(history, MuscleChoice(lastFourWeeks = true), TODAY).muscles.first().sets, 0.001)
        assertEquals(12, state.weeks.size)
        assertEquals(listOf(1.0, 0.0), state.weeks.takeLast(2).map { it.value })
        assertEquals(2, state.weeks.count { it.sick })
        assertEquals(5040.0, musclesState(history, MuscleChoice(bars = Bars.MENGE), TODAY).weeks.last().value, 0.001)
        assertEquals(listOf("1", "3"), state.facts.take(2).map { it.second })
        assertEquals("4", state.facts.last().second)
    }

    @Test
    fun `Karte mit allen Gyms, auch dem von gerade eben`() {
        val places = listOf(Place(1, "Gym am Park", 52.0, 13.0), Place(2, "Gym Nord", 53.0, 13.0), Place(3, "Neu", 54.0, 13.0), Place(4, "Nie da", 55.0, 13.0))
        val before = placesState(history.workouts, null, places, TODAY, ZONE)
        assertEquals(1L, before.here)
        assertEquals(setOf("Gym am Park" to 3, "Gym Nord" to 1), before.places.map { it.place.name to it.visits }.toSet())
        val during = placesState(history.workouts, workout(TODAY, running = true, placeId = 3), places, TODAY, ZONE)
        assertEquals(3L, during.here)
        assertEquals(3, during.places.size)
    }
}
