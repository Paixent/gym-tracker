package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PlacesTest {
    private val stamm = Place(1, "Stammgym", 52.5262, 13.4085, "stamm")
    private val nord = Place(2, "Gym Nord", 52.5466, 13.3920)
    private val unused = Place(3, "Nie besucht", null, null)

    private fun at(place: Place?, vararg starts: String) = starts.map { workoutWithSets(it, 1).copy(placeId = place?.id) }

    @Test
    fun `zaehlt Tage je Gym, das meistbesuchte zuerst`() {
        val workouts = at(nord, "2026-12-01") + at(stamm, "2026-12-02", "2026-12-04T08:00", "2026-12-04T19:00") + at(null, "2026-12-05")

        assertEquals(
            listOf(VisitedPlace(stamm, 2, date("2026-12-04")), VisitedPlace(nord, 1, date("2026-12-01"))),
            visitedPlaces(workouts, listOf(stamm, nord, unused), BERLIN),
        )
    }

    @Test
    fun `geloeschte Gyms fehlen`() {
        assertEquals(emptyList<VisitedPlace>(), visitedPlaces(at(nord, "2026-12-01"), listOf(stamm), BERLIN))
    }

    @Test
    fun `Entfernung in Metern`() {
        assertEquals(0.0, distanceMeters(52.5, 13.4, 52.5, 13.4), 0.0)
        // Ein Tausendstel Grad nach Norden und nach Osten in Berlin.
        assertEquals(111.2, distanceMeters(52.5, 13.4, 52.501, 13.4), 0.1)
        assertEquals(67.7, distanceMeters(52.5, 13.4, 52.5, 13.401), 0.1)
        // Berlin nach München.
        assertEquals(504_400.0, distanceMeters(52.52, 13.405, 48.137, 11.575), 1_000.0)
    }
}
