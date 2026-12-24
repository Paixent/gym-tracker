package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomBodyWeightRepository
import io.github.paixent.gymtracker.core.model.BodyWeight
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

class BodyWeightRepositoryTest : DatabaseTest() {
    private val weights by lazy { RoomBodyWeightRepository(db) }
    private val day = LocalDate.of(2026, 12, 24)

    @Test
    fun `ein Wert pro Tag, nach Datum geordnet`() = runTest {
        weights.save(BodyWeight(day, 82.0))
        weights.save(BodyWeight(day.minusDays(7), 83.4))
        weights.save(BodyWeight(day, 81.6))
        assertEquals(listOf(BodyWeight(day.minusDays(7), 83.4), BodyWeight(day, 81.6)), weights.observeAll().first())
    }

    @Test
    fun `letzter Wert bis zu einem Tag`() = runTest {
        weights.save(BodyWeight(day, 82.0))
        weights.save(BodyWeight(day.minusDays(7), 83.4))
        assertEquals(82.0, weights.latest(day)?.kg)
        assertEquals(83.4, weights.latest(day.minusDays(1))?.kg)
        assertNull(weights.latest(day.minusDays(8)))
    }

    @Test
    fun `Loeschen`() = runTest {
        weights.save(BodyWeight(day, 82.0))
        weights.delete(day)
        assertEquals(emptyList<BodyWeight>(), weights.observeAll().first())
    }

    @Test
    fun `unmoegliche Werte werden abgelehnt`() {
        for (kg in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { runBlocking { weights.save(BodyWeight(day, kg)) } }
        }
    }
}
