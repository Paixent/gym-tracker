package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomCoinRepository
import io.github.paixent.gymtracker.core.data.repository.RoomGymRepository
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.GymItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class CoinRepositoryTest : DatabaseTest() {
    private val coins by lazy { RoomCoinRepository(db) }
    private val day = LocalDate.of(2026, 12, 21)

    private val start = CoinEntry("start", 300, CoinReason.START, day)
    private val monday = CoinEntry("besuch:2026-12-21", 100, CoinReason.BESUCH, day)
    private val wednesday = CoinEntry("besuch:2026-12-23", 100, CoinReason.BESUCH, day.plusDays(2))

    @Test
    fun `neue Buchungen zaehlen genau einmal`() = runTest {
        assertEquals(listOf(start, monday), coins.syncEarned(listOf(start, monday)))
        assertEquals(listOf(wednesday), coins.syncEarned(listOf(start, monday, wednesday)))
        assertEquals(emptyList<CoinEntry>(), coins.syncEarned(listOf(start, monday, wednesday)))
        assertEquals(500, coins.observeBalance().first())
        assertEquals("neueste zuerst", listOf(wednesday, monday, start), coins.observeAll().first())
    }

    @Test
    fun `was nicht mehr gilt, verschwindet, geaenderte Betraege werden angepasst`() = runTest {
        coins.syncEarned(listOf(start, monday, wednesday))
        assertEquals(emptyList<CoinEntry>(), coins.syncEarned(listOf(start, wednesday.copy(amount = 120))))
        assertEquals(listOf(wednesday.copy(amount = 120), start), coins.observeAll().first())
    }

    @Test
    fun `Startguthaben und Kaeufe bleiben immer`() = runTest {
        coins.syncEarned(listOf(start, monday))
        RoomGymRepository(db).buyItem(GymItem.MATTE, date = day)
        coins.syncEarned(emptyList())
        assertEquals(listOf(CoinReason.KAUF, CoinReason.START), coins.observeAll().first().map { it.reason }.sortedBy { it.name })
        assertEquals(200, coins.observeBalance().first())
    }

    @Test
    fun `Abgleich nimmt keine Kaeufe an`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { coins.syncEarned(listOf(CoinEntry("kauf:1", -100, CoinReason.KAUF, day))) }
        }
    }

    @Test
    fun `ohne Buchungen ist der Kontostand null`() = runTest {
        assertEquals(0, coins.observeBalance().first())
    }
}
