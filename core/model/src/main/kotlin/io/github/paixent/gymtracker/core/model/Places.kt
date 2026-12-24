package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Ein Gym, in dem man trainiert. Ohne Standort, wenn es von Hand eingetragen wurde und die Erkennung aus war. */
data class Place(
    val id: Long = 0,
    val name: String,
    val lat: Double?,
    val lon: Double?,
    /** [KnownGym.directoryId], wenn es aus der mitgelieferten Gym-Liste kommt. */
    val directoryId: String? = null,
)

/** Ein Gym aus der mitgelieferten Liste. */
data class KnownGym(val directoryId: String, val name: String, val lat: Double, val lon: Double)

data class VisitedPlace(val place: Place, val visits: Int, val last: LocalDate)

/** Alle Gyms mit Training, das meistbesuchte zuerst. Mehrere Trainings am selben Tag zählen als ein Besuch. */
fun visitedPlaces(workouts: List<Workout>, places: List<Place>, zone: ZoneId): List<VisitedPlace> {
    val days = HashMap<Long, MutableSet<LocalDate>>()
    for (workout in workouts) workout.placeId?.let { days.getOrPut(it, ::HashSet) += workout.date(zone) }
    return places.mapNotNull { place -> days[place.id]?.let { VisitedPlace(place, it.size, it.max()) } }
        .sortedByDescending { it.visits }
}

private const val EARTH_RADIUS_METERS = 6_371_000.0

fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    fun haversine(degrees: Double) = sin(Math.toRadians(degrees) / 2).pow(2)
    val a = haversine(lat2 - lat1) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * haversine(lon2 - lon1)
    return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
}
