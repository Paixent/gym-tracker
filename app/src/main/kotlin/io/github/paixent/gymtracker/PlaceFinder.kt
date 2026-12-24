package io.github.paixent.gymtracker

import android.location.Location
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.device.LocationReader
import io.github.paixent.gymtracker.core.model.KnownGym
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.distanceMeters
import io.github.paixent.gymtracker.core.ui.FoundPlace
import kotlinx.coroutines.flow.first

private const val NEAR_METERS = 150

/** Ungenauer nützt der Standort nichts, etwa wenn nur der ungefähre erlaubt ist. */
private const val USABLE_METERS = 300

/** Findet zum Standort das Gym. Alles passiert auf dem Handy. */
class PlaceFinder(private val data: DataContainer, private val reader: LocationReader) {
    suspend fun find(): FoundPlace? {
        val here: Location = reader.current() ?: return null
        if (here.accuracy > USABLE_METERS) return null
        val own = nearestPlace(data.places.observeAll().first(), here.latitude, here.longitude, NEAR_METERS + here.accuracy.toInt())
        if (own != null) return FoundPlace.Known(own)
        val listed = data.gymDirectory.nearest(here.latitude, here.longitude, NEAR_METERS + here.accuracy.toInt())
        return listed.singleOrNull()?.let { FoundPlace.Known(data.places.save(it.toPlace())) } ?: FoundPlace.Unknown(here.latitude, here.longitude, listed.take(5))
    }
}

private fun KnownGym.toPlace() = Place(name = name, lat = lat, lon = lon, directoryId = directoryId)

internal fun nearestPlace(places: List<Place>, lat: Double, lon: Double, withinMeters: Int): Place? = places
    .mapNotNull { place -> place.lat?.let { placeLat -> place.lon?.let { placeLon -> place to distanceMeters(lat, lon, placeLat, placeLon) } } }
    .filter { it.second <= withinMeters }
    .minByOrNull { it.second }?.first
