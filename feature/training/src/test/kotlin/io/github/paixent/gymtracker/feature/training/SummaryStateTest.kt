package io.github.paixent.gymtracker.feature.training

import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.PlanTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryStateTest {
    private val entries = listOf(
        CoinEntry("kauf:geraet:1:1", -200, CoinReason.KAUF, TODAY),
        CoinEntry("rekord:a", 20, CoinReason.REKORD, TODAY),
        CoinEntry("rekord:b", 20, CoinReason.REKORD, TODAY),
        CoinEntry("besuch:x", 100, CoinReason.BESUCH, TODAY),
        CoinEntry("besuch:y", 100, CoinReason.BESUCH, TODAY.minusDays(3)),
        CoinEntry("start", 300, CoinReason.START, TODAY),
    )

    @Test
    fun `zählt die Coins von heute zusammen und nennt das Nächste im Plan`() {
        val history = history(workout(TODAY.minusDays(3), id = 1), workout(TODAY, id = 2, kg = 70.0))
        val state = summaryState(2, history, entries, emptyList(), PlanTemplate.TORSO.create(TODAY), TODAY)!!
        assertEquals(140, state.earned)
        assertEquals(setOf(CoinLine("Gym-Besuch", 100, 1), CoinLine("Neuer Rekord", 40, 2)), state.coins.toSet())
        assertEquals(340, state.balance)
        assertEquals(60, state.minutes)
        assertEquals(7000.0, state.volumeKg, 0.001)
        assertEquals("barbell-bench-press", state.records.single().exerciseId)
        assertEquals("Morgen: Limbs", state.next?.whenText(TODAY))
        assertTrue(state.visit)
    }

    @Test
    fun `zu wenige Sätze sind kein Besuch, ein gelöschtes Training zeigt nichts`() {
        val history = history(workout(TODAY, id = 2, sets = 7))
        assertFalse(summaryState(2, history, emptyList(), emptyList(), null, TODAY)!!.visit)
        assertNull(summaryState(3, history, emptyList(), emptyList(), null, TODAY))
    }
}
