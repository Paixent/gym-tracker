package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomSickRepository
import io.github.paixent.gymtracker.core.model.SickPeriod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class SickRepositoryTest : DatabaseTest() {
    private val sick by lazy { RoomSickRepository(db) }

    private fun december(from: Int, to: Int = from, note: String = "", id: Long = 0) =
        SickPeriod(id, LocalDate.of(2026, 12, from), LocalDate.of(2026, 12, to), note)

    private suspend fun ranges() = sick.observeAll().first().map { it.from.dayOfMonth to it.to.dayOfMonth }

    @Test
    fun `getrennte Zeitraeume bleiben getrennt und sind nach Datum geordnet`() = runTest {
        val later = sick.save(december(10, 12, "Grippe"))
        val earlier = sick.save(december(1, 3))
        assertEquals(listOf(earlier, later), sick.observeAll().first())
        assertEquals(december(10, 12, "Grippe", later.id), later)
    }

    @Test
    fun `ueberlappende und angrenzende Zeitraeume verschmelzen`() = runTest {
        val first = sick.save(december(1, 3, "Husten"))
        sick.save(december(8, 9, "Fieber"))
        sick.save(december(20))

        val merged = sick.save(december(4, 7))

        assertEquals(december(1, 9, "Husten; Fieber", first.id), merged)
        assertEquals(listOf(1 to 9, 20 to 20), ranges())
    }

    @Test
    fun `ein Tag Abstand genuegt, um getrennt zu bleiben`() = runTest {
        sick.save(december(1, 3))
        sick.save(december(5, 6))
        assertEquals(listOf(1 to 3, 5 to 6), ranges())
    }

    @Test
    fun `Tag innerhalb eines Zeitraums aendert nichts`() = runTest {
        val period = sick.save(december(1, 9, "Grippe"))
        assertEquals(period, sick.save(december(4, note = "Grippe")))
        assertEquals(listOf(period), sick.observeAll().first())
    }

    @Test
    fun `Bearbeiten kann verkuerzen und verschmilzt nicht mit sich selbst`() = runTest {
        val period = sick.save(december(1, 9, "Grippe"))
        val shorter = sick.save(period.copy(to = LocalDate.of(2026, 12, 4), note = "Erkältung"))
        assertEquals(december(1, 4, "Erkältung", period.id), shorter)
        assertEquals(listOf(shorter), sick.observeAll().first())
    }

    @Test
    fun `Bearbeiten behaelt die eigene Id beim Verschmelzen`() = runTest {
        sick.save(december(1, 3))
        val second = sick.save(december(10, 12))
        assertEquals(second.id, sick.save(second.copy(from = LocalDate.of(2026, 12, 2))).id)
        assertEquals(listOf(1 to 12), ranges())
    }

    @Test
    fun `Loeschen und Zurueckholen`() = runTest {
        val period = sick.save(december(1, 3, "Grippe"))
        sick.delete(period.id)
        assertEquals(emptyList<SickPeriod>(), sick.observeAll().first())
        assertEquals(period, sick.save(period))
    }

    @Test
    fun `Ende vor Anfang wird abgelehnt`() {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { sick.save(december(3, 1)) } }
    }

    @Test
    fun `Zeitraum ueber den Jahreswechsel`() = runTest {
        sick.save(SickPeriod(from = LocalDate.of(2026, 12, 30), to = LocalDate.of(2026, 12, 31)))
        val merged = sick.save(SickPeriod(from = LocalDate.of(2027, 1, 1), to = LocalDate.of(2027, 1, 2)))
        assertEquals(LocalDate.of(2026, 12, 30) to LocalDate.of(2027, 1, 2), merged.from to merged.to)
    }
}
