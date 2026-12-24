package io.github.paixent.gymtracker.feature.gym

import io.github.paixent.gymtracker.core.gymengine.FloorKind
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.WallKind
import io.github.paixent.gymtracker.core.gymengine.findPlace
import io.github.paixent.gymtracker.core.gymengine.ROOM_SIZES
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.OwnedItem
import io.github.paixent.gymtracker.core.model.Renovation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class GymStateTest {
    private val today = LocalDate.of(2026, 12, 24)
    private fun state(gym: GymState = GymState(), coins: Int = 300) =
        GymScreenState(gym, listOf(CoinEntry("start", coins, CoinReason.START, today)), GymStyle.KELLER, FigureLook(), null)

    @Test
    fun `App und Zeichner kennen dieselben Geräte, Arbeiten und Flächen`() {
        for (item in GymItem.entries) {
            assertEquals(item.nameDe, item.toEquipment().nameDe)
            assertEquals(item.nameDe, if (item.upgradable) item.maxLevel else item.toEquipment().maxLevel, item.toEquipment().maxLevel)
        }
        assertEquals(Renovation.BASIC.map { it.id }, Job.entries.map { it.id })
        assertEquals(GameRules().floorPrices.size + 1, ROOM_SIZES.size)
    }

    @Test
    fun `jedes Gerät passt in ein leeres Gym oder spätestens in ein größeres`() {
        for (item in GymItem.entries) assertNotNull(item.nameDe, ROOM_SIZES.indices.firstNotNullOfOrNull { findPlace(GymState(floorLevel = it).toLayout(), item.toEquipment()) })
    }

    @Test
    fun `unbekannte Wände und Böden werden zum Standard`() {
        val layout = GymState(wallId = "gibt-es-nicht", floorId = "holz", renovated = setOf(Renovation.CLEAN, Renovation.LICHT)).toLayout()
        assertEquals(WallKind.STANDARD, layout.wall)
        assertEquals(FloorKind.HOLZ, layout.floor)
        assertEquals(setOf(Job.LICHT), layout.renovated)
    }

    @Test
    fun `das Ziel ist das gewählte Gerät, sonst die nächste Arbeit`() {
        val renovation = state().goal()!!
        assertEquals("Als Nächstes: Müll raus", renovation.name)
        assertEquals("100 Coins, reicht", state().goalText(renovation))
        val saving = state(GymState(savingsGoal = GymItem.LANGHANTEL), coins = 150)
        assertEquals("Langhantel", saving.goal()!!.name)
        assertEquals("noch 150 Coins, 2 Besuche", saving.goalText(saving.goal()!!))
        assertNull(state(GymState(renovated = Renovation.entries.toSet())).goal())
    }

    @Test
    fun `Käufe mit Namen`() {
        val gym = GymState(items = listOf(OwnedItem(4, GymItem.MUSIKANLAGE, 2, GridCell(0, 0))))
        fun text(key: String, reason: CoinReason = CoinReason.KAUF) = CoinEntry(key, -1, reason, today).textIn(gym)
        assertEquals("Partybox", text("kauf:geraet:4:1"))
        assertEquals("Kauf im Laden", text("kauf:geraet:9:1"))
        assertEquals("Mehr Fläche", text("kauf:flaeche:2:1"))
        assertEquals("Wand: Alter Ziegel", text("kauf:deko:wand:ziegel:1"))
        assertEquals("Boden: Dielen", text("kauf:deko:boden:holz:1"))
        assertEquals("Gym-Besuch", text("besuch:x", CoinReason.BESUCH))
    }
}
