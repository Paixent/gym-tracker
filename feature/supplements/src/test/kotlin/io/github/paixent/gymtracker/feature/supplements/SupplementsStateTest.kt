package io.github.paixent.gymtracker.feature.supplements

import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.SupplementDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

class SupplementsStateTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 24)
    private val now = today.atTime(12, 0).atZone(zone).toInstant()
    private val creatine = Supplement(1, "Kreatin", "5 g", listOf(LocalTime.of(8, 0)), startDate = today.minusDays(10))
    private val magnesium = Supplement(2, "Magnesium", "1 Tablette", listOf(LocalTime.of(8, 0), LocalTime.of(21, 0)), SupplementDays.Wochentage(setOf(DayOfWeek.MONDAY)), today.minusDays(40), reminder = false)

    private fun taken(supplement: Supplement, date: LocalDate, time: LocalTime = LocalTime.of(8, 0)) =
        IntakeLog(IntakeKey(supplement.id, date, time), true, date.atTime(8, 3).atZone(zone).toInstant())

    private fun state(all: List<Supplement>, logs: List<IntakeLog> = emptyList(), chosen: Long? = null, month: YearMonth = YearMonth.from(today)) =
        supplementsState(all, logs, chosen, month, emptySet(), now, zone)

    @Test
    fun `die Zeilen von heute`() {
        assertEquals(listOf("5 g, Erinnerung um 8:00", "1 Tablette, heute nicht, Mo"), state(listOf(creatine, magnesium)).rows.map { it.sub })
        assertEquals("5 g, genommen um 8:03", state(listOf(creatine), listOf(taken(creatine, today))).rows.single().sub)
    }

    @Test
    fun `vergessene Tage zählen ohne heute`() {
        val state = state(listOf(creatine), (1L..9L).filter { it != 4L }.map { taken(creatine, today.minusDays(it)) })
        assertEquals(8, state.taken)
        assertEquals(2, state.missed)
    }

    @Test
    fun `beendete Supplements sind weg und der Kalender beginnt nicht vor dem ersten Tag`() {
        assertTrue(state(listOf(creatine.copy(endDate = today))).supplements.isEmpty())
        val early = state(listOf(creatine), month = YearMonth.of(2026, 1))
        assertEquals(YearMonth.of(2026, 12), early.month)
        assertFalse(early.canGoBack)
        assertFalse(early.canGoForward)
        assertTrue(state(listOf(magnesium)).canGoBack)
    }

    @Test
    fun `ein Tipp auf einen Tag nimmt alles, der nächste nimmt es zurück`() {
        val half = dayToggle(magnesium, today, listOf(taken(magnesium, today)))
        assertEquals(listOf(LocalTime.of(21, 0)), half.take.map { it.time })
        val all = dayToggle(magnesium, today, magnesium.times.map { taken(magnesium, today, it) })
        assertEquals(0, all.take.size)
        assertEquals(2, all.clear.size)
    }

    @Test
    fun `der Entwurf`() {
        assertNull(SupplementDraft(name = " ").toSupplement(today))
        val new = SupplementDraft(name = " Zink ", times = listOf(LocalTime.of(21, 0), LocalTime.of(8, 0), LocalTime.of(8, 0))).toSupplement(today)!!
        assertEquals(Supplement(name = "Zink", amount = "1 Portion", times = listOf(LocalTime.of(8, 0), LocalTime.of(21, 0)), startDate = today), new)
        assertEquals(magnesium.copy(times = magnesium.times.sorted()), SupplementDraft(magnesium).toSupplement(today))
        val monday = SupplementDraft(magnesium)
        assertEquals("der letzte Tag bleibt", monday, monday.toggle(DayOfWeek.MONDAY))
        assertEquals("Mo, Fr", monday.toggle(DayOfWeek.FRIDAY).days.textDe)
        assertEquals(LocalTime.of(23, 45), SupplementDraft(times = listOf(LocalTime.MIDNIGHT)).moveTime(0, -1).times.single())
    }
}
