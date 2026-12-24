package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomPlaceRepository
import io.github.paixent.gymtracker.core.model.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceRepositoryTest : DatabaseTest() {
    private val places by lazy { RoomPlaceRepository(db) }
    private val park = Place(name = "Gym am Park", lat = 52.5106, lon = 13.3625, directoryId = "park")

    @Test
    fun `gespeicherte Gyms kommen mit allen Angaben in der Reihenfolge zurueck, in der sie dazukamen`() = runTest {
        val first = places.save(Place(name = "Urlaub", lat = null, lon = null))
        val second = places.save(park)
        assertTrue(first.id > 0 && second == park.copy(id = second.id))
        assertEquals(listOf(first, second), places.observeAll().first())
    }

    @Test
    fun `umbenennen und loeschen`() = runTest {
        val saved = places.save(park)
        places.rename(saved.id, "Mein Stammgym")
        assertEquals(listOf(saved.copy(name = "Mein Stammgym")), places.observeAll().first())
        assertEquals(saved.copy(lat = 1.0), places.save(saved.copy(lat = 1.0)))
        assertEquals(listOf(saved.copy(lat = 1.0)), places.observeAll().first())

        places.delete(saved.id)
        assertEquals(emptyList<Place>(), places.observeAll().first())
        assertEquals("Löschen lässt sich rückgängig machen", saved, places.save(saved))
        assertEquals(listOf(saved), places.observeAll().first())
    }

    @Test
    fun `ein Gym aus der Liste gibt es nur einmal, mit dem Namen des Nutzers`() = runTest {
        val saved = places.save(park)
        places.rename(saved.id, "Mein Stammgym")

        val again = withContext(Dispatchers.IO) { List(4) { async { places.save(park) } }.awaitAll() }

        assertEquals(setOf(saved.copy(name = "Mein Stammgym")), again.toSet())
        assertEquals(1, places.observeAll().first().size)
    }
}
