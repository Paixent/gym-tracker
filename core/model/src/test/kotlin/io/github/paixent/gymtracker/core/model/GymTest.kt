package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class GymTest {
    private val today = date("2026-12-24")

    private fun ledger(coins: Int, vararg entries: CoinEntry?) =
        CoinLedger(listOf(CoinEntry("start", coins, CoinReason.START, today)) + entries.map { it!! })

    @Test
    fun `jedes Geraet kennt seine hoechste Stufe`() {
        assertEquals(1, GymItem.MATTE.maxLevel)
        assertEquals(3, GymItem.BRUSTPRESSE.maxLevel)
        assertEquals(4, GymItem.MUSIKANLAGE.maxLevel)
        assertThrows(IllegalArgumentException::class.java) { GymItem.MATTE.upgradePrice(2) }
        assertThrows(IllegalArgumentException::class.java) { GymItem.BRUSTPRESSE.upgradePrice(4) }
    }

    @Test
    fun `die Musikanlage hat eigene Preise und heisst in jeder Stufe anders`() {
        val anlage = GymItem.MUSIKANLAGE
        assertEquals(listOf(150, 300, 600, 1200), listOf(anlage.price) + (2..4).map(anlage::upgradePrice))
        assertEquals(listOf("Bluetooth-Box", "Partybox", "Standboxen mit Bass", "Ganze Anlage"), (1..4).map(anlage::nameAt))
        assertEquals("Brustpresse", GymItem.BRUSTPRESSE.nameAt(3))

        val owned = OwnedItem(id = 1, item = anlage)
        assertEquals(300, owned.nextUpgradePrice)
        assertEquals(1200, owned.copy(level = 3).nextUpgradePrice)
        assertNull(owned.copy(level = 4).nextUpgradePrice)
    }

    @Test
    fun `Renovierungen stehen mit Preis und Reihenfolge fest`() {
        assertEquals(
            listOf(
                "muell" to 100, "schimmel" to 150, "licht" to 250, "rohr" to 300, "fenster" to 400, "tuer" to 500,
                "waende" to 700, "boden" to 900, "clean" to 1500,
            ),
            Renovation.entries.map { it.id to it.price },
        )
        assertEquals("Der moderne Umbau ist ein Extra", Renovation.entries - Renovation.CLEAN, Renovation.BASIC)
        assertEquals(Renovation.TUER, Renovation.byId("tuer"))
        assertNull(Renovation.byId("dach"))
    }

    @Test
    fun `eine Renovierung kostet einmal`() {
        val paid = ledger(100).renovate(Renovation.MUELL, today)
        assertEquals(CoinEntry("reno:muell", -100, CoinReason.RENOVIERUNG, today), paid)
        assertNull(ledger(1000, paid).renovate(Renovation.MUELL, today))
        assertNull(ledger(149).renovate(Renovation.SCHIMMEL, today))
    }
}
