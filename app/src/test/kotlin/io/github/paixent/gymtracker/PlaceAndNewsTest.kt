package io.github.paixent.gymtracker

import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceAndNewsTest {
    private val park = Place(1, "Gym am Park", 52.5000, 13.4000)
    private val next = Place(2, "Gym Nord", 52.5010, 13.4000)
    private val unknown = Place(3, "Im Urlaub", null, null)

    @Test
    fun `das nächste Gym in Reichweite`() {
        val all = listOf(next, unknown, park)
        assertEquals(park, nearestPlace(all, 52.5001, 13.4000, 150))
        assertEquals(next, nearestPlace(all, 52.5009, 13.4000, 150))
        assertNull(nearestPlace(all, 52.5100, 13.4000, 150))
        assertNull(nearestPlace(emptyList(), 52.5, 13.4, 150))
    }

    @Test
    fun `viele Erfolge auf einmal werden zusammengefasst`() {
        val one = Achievement.entries.take(1)
        assertEquals("Erfolg: ${one[0].nameDe}, ${one[0].coins} Coins", one.textDe())
        assertTrue(Achievement.entries.take(5).textDe().contains(" und 3 weitere"))
    }
}
