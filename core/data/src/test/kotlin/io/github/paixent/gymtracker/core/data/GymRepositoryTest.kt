package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomGymRepository
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinLedger
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.OwnedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class GymRepositoryTest : DatabaseTest() {
    private val gym by lazy { RoomGymRepository(db) }
    private val coins by lazy { coinRepository() }
    private val today = LocalDate.of(2026, 12, 24)

    private suspend fun earn(amount: Int) {
        coins.syncEarned(listOf(CoinEntry("start", amount, CoinReason.START, today)))
    }

    private suspend fun balance() = coins.observeBalance().first()

    @Test
    fun `am Anfang ist das Gym leer`() = runTest {
        assertEquals(GymState(), gym.observe().first())
    }

    @Test
    fun `Kauf bucht Coins ab und stellt das Geraet ins Gym`() = runTest {
        earn(300)

        val result = gym.buyItem(GymItem.LANGHANTEL, GridCell(2, 3), rotation = 1, date = today)

        val item = gym.observe().first().items.single()
        assertEquals(PurchaseResult.Bought(item.id), result)
        assertEquals(OwnedItem(item.id, GymItem.LANGHANTEL, 1, GridCell(2, 3), 1), item)
        assertEquals(0, balance())
        val entry = coins.observeAll().first().single { it.reason == CoinReason.KAUF }
        assertEquals(-300 to today, entry.amount to entry.date)
    }

    @Test
    fun `zu wenig Coins aendern nichts`() = runTest {
        earn(299)
        assertEquals(PurchaseResult.TooFewCoins(missing = 1), gym.buyItem(GymItem.LANGHANTEL, date = today))
        assertEquals(PurchaseResult.TooFewCoins(missing = 1), gym.buyFloor(1, today))
        assertEquals(PurchaseResult.TooFewCoins(missing = 1), gym.buyDecor("wand-rot", 300, today))
        assertEquals(GymState(), gym.observe().first())
        assertEquals(299, balance())
    }

    /** Viele Runden, weil sich Käufe ohne Transaktion nur manchmal überholen. */
    @Test
    fun `gleichzeitige Kaeufe, aber Geld nur fuer einen`() = runTest {
        for (round in 1..30) {
            earn(300 * round)
            val results = withContext(Dispatchers.IO) {
                List(8) { async { gym.buyItem(GymItem.LANGHANTEL, date = today) } }.awaitAll()
            }
            assertEquals("Runde $round", 1, results.count { it is PurchaseResult.Bought })
            assertEquals(7, results.count { it == PurchaseResult.TooFewCoins(missing = 300) })
            assertEquals(round, gym.observe().first().items.size)
            assertEquals(0, balance())
        }
    }

    @Test
    fun `doppelt getippte Ausbauten, Flaechen und Waende kosten nur einmal`() = runTest {
        earn(10_000)
        val id = (gym.buyItem(GymItem.BRUSTPRESSE, date = today) as PurchaseResult.Bought).itemId!!
        val results = withContext(Dispatchers.IO) {
            List(2) {
                listOf(
                    async { gym.upgradeItem(id, toLevel = 2, date = today) },
                    async { gym.buyFloor(toLevel = 1, date = today) },
                    async { gym.buyDecor("wand-rot", 150, today) },
                )
            }.flatten().awaitAll()
        }
        assertEquals(3, results.count { it is PurchaseResult.Bought })
        assertEquals(3, results.count { it == PurchaseResult.NotAvailable })
        assertEquals(10_000 - 500 - 250 - 300 - 150, balance())
        val state = gym.observe().first()
        assertEquals(2, state.items.single().level)
        assertEquals(1, state.floorLevel)
        assertEquals(setOf("wand-rot"), state.ownedDecor)
    }

    @Test
    fun `Ausbau nur in der richtigen Reihenfolge und nur wo es Stufen gibt`() = runTest {
        earn(10_000)
        val press = (gym.buyItem(GymItem.BRUSTPRESSE, date = today) as PurchaseResult.Bought).itemId!!
        val mat = (gym.buyItem(GymItem.MATTE, date = today) as PurchaseResult.Bought).itemId!!

        assertEquals(PurchaseResult.NotAvailable, gym.upgradeItem(press, 3, today))
        assertEquals(PurchaseResult.NotAvailable, gym.upgradeItem(mat, 2, today))
        assertEquals(PurchaseResult.NotAvailable, gym.upgradeItem(press + 100, 2, today))
        assertEquals(PurchaseResult.Bought(press), gym.upgradeItem(press, 2, today))
        assertEquals(PurchaseResult.Bought(press), gym.upgradeItem(press, 3, today))
        assertEquals(PurchaseResult.NotAvailable, gym.upgradeItem(press, 4, today))
        assertEquals(10_000 - 500 - 100 - 250 - 400, balance())

        assertEquals(PurchaseResult.NotAvailable, gym.buyFloor(2, today))
        for (level in 1..5) assertEquals(PurchaseResult.Bought(), gym.buyFloor(level, today))
        assertEquals(PurchaseResult.NotAvailable, gym.buyFloor(6, today))
        assertEquals(5, gym.observe().first().floorLevel)
    }

    @Test
    fun `Verkauf bringt den vollen Preis samt Ausbauten zurueck, aber nur einmal`() = runTest {
        earn(1_000)
        val id = (gym.buyItem(GymItem.BRUSTPRESSE, date = today) as PurchaseResult.Bought).itemId!!
        gym.upgradeItem(id, 2, today)
        assertEquals(250, balance())

        val refunds = withContext(Dispatchers.IO) { List(4) { async { gym.sellItem(id, today) } }.awaitAll() }

        assertEquals(listOf(750), refunds.filterNotNull())
        assertEquals(1_000, balance())
        assertEquals(emptyList<OwnedItem>(), gym.observe().first().items)
        assertEquals(750, coins.observeAll().first().single { it.reason == CoinReason.VERKAUF }.amount)
    }

    @Test
    fun `umstellen, ins Lager und einrichten kostet nichts und bleibt gespeichert`() = runTest {
        earn(500)
        val a = (gym.buyItem(GymItem.MATTE, GridCell(0, 0), date = today) as PurchaseResult.Bought).itemId!!
        val b = (gym.buyItem(GymItem.PFLANZE, date = today) as PurchaseResult.Bought).itemId!!
        gym.placeItem(a, null, 0)
        gym.placeItem(b, GridCell(4, 1), 3)
        gym.setWall("wand-rot")
        gym.setFloor("gummi")
        gym.setSavingsGoal(GymItem.BOXRING)

        reopenDatabase()

        val state = RoomGymRepository(db).observe().first()
        assertEquals(listOf(OwnedItem(a, GymItem.MATTE), OwnedItem(b, GymItem.PFLANZE, 1, GridCell(4, 1), 3)), state.items)
        assertEquals("wand-rot" to "gummi", state.wallId to state.floorId)
        assertEquals(GymItem.BOXRING, state.savingsGoal)
        assertEquals(300, coinRepository().observeBalance().first())

        RoomGymRepository(db).setSavingsGoal(null)
        assertNull(RoomGymRepository(db).observe().first().savingsGoal)
    }

    @Test
    fun `mit negativem Kontostand laesst sich nichts kaufen`() = runTest {
        earn(300)
        gym.buyItem(GymItem.LANGHANTEL, date = today)
        coins.syncEarned(listOf(CoinEntry("start", 100, CoinReason.START, today)))
        assertEquals(-200, balance())
        assertEquals(PurchaseResult.TooFewCoins(missing = 300), gym.buyItem(GymItem.MATTE, date = today))
        assertTrue(gym.observe().first().items.size == 1)
    }

    /** Die Regeln für Rückgabe und Preise stehen im [CoinLedger] und erkennen Käufe nur an diesen Schlüsseln. */
    @Test
    fun `Buchungen passen zum Kontobuch der Spielregeln`() = runTest {
        earn(10_000)
        val press = (gym.buyItem(GymItem.BRUSTPRESSE, date = today) as PurchaseResult.Bought).itemId!!
        val second = (gym.buyItem(GymItem.BRUSTPRESSE, date = today) as PurchaseResult.Bought).itemId!!
        gym.upgradeItem(press, 2, today)
        gym.buyFloor(1, today)
        gym.buyDecor("wand-rot", 150, today)
        gym.sellItem(second, today)

        val ledger = CoinLedger(coins.observeAll().first())
        val owned = gym.observe().first().items.single()
        assertEquals(750, ledger.saleValue(owned))
        assertEquals(0, ledger.saleValue(owned.copy(id = second)))
        assertEquals(300, ledger.sellFloor(1, today)?.amount)
        assertEquals(150, ledger.sellDecor("wand-rot", today)?.amount)
    }

    @Test
    fun `verkaufte Geraete geben ihre Id nicht weiter`() = runTest {
        earn(1_000)
        val sold = (gym.buyItem(GymItem.MATTE, date = today) as PurchaseResult.Bought).itemId!!
        gym.sellItem(sold, today)
        reopenDatabase()
        val next = (RoomGymRepository(db).buyItem(GymItem.MATTE, date = today) as PurchaseResult.Bought).itemId!!
        assertTrue(next > sold)
    }
}
