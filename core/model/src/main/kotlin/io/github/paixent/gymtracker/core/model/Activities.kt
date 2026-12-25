package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

enum class ActivityKind(
    val nameDe: String,
    /** Übung aus der Liste, deren Zeichnung dazu passt. */
    val exerciseId: String,
) {
    LAUFEN("Laufen", "outdoor-running"),
    RADFAHREN("Radfahren", "outdoor-cycling"),
    GEHEN("Spazieren", "outdoor-walking"),
    WANDERN("Wandern", "hiking"),
    SCHWIMMEN("Schwimmen", "swimming"),
    RUDERN("Rudern", "rowing-machine"),
    ANDERES("Anderes", "elliptical-trainer"),
}

/** Etwas Ausdauer außerhalb des Trainings: ein Lauf, eine Radtour. Von Hand eingetragen oder aus Health Connect. */
data class Activity(
    val id: Long = 0,
    val kind: ActivityKind,
    val startedAt: Instant,
    val seconds: Int,
    val meters: Int? = null,
    val calories: Int? = null,
    val note: String = "",
    /** Kennung in Health Connect, null bei eigenen Einträgen. */
    val externalId: String? = null,
    /** Name der App, aus der es kommt, zum Beispiel „Strava“. */
    val source: String? = null,
) {
    val endedAt: Instant get() = startedAt.plusSeconds(seconds.toLong())

    fun date(zone: ZoneId): LocalDate = startedAt.atZone(zone).toLocalDate()
}

/** Tempo in der Einheit, die zur Sportart passt: „5:24 min/km“, „22,4 km/h“, „2:10 min/100 m“. Null ohne Strecke. */
val Activity.paceText: String?
    get() {
        val meters = meters?.takeIf { it > 0 } ?: return null
        if (seconds <= 0) return null
        fun per(distance: Int) = clock(Math.round(seconds.toDouble() * distance / meters).toInt())
        return when (kind) {
            ActivityKind.RADFAHREN -> "${formatDecimal(meters * 3.6 / seconds)} km/h"
            ActivityKind.SCHWIMMEN -> "${per(100)} min/100 m"
            ActivityKind.RUDERN -> "${per(500)} min/500 m"
            else -> "${per(1000)} min/km"
        }
    }

private fun clock(seconds: Int): String = formatTimer(Duration.ofSeconds(seconds.toLong()))

/** „5,24 km“, unter einem Kilometer „800 m“ */
fun formatDistance(meters: Int): String = if (meters < 1000) "$meters m" else "${formatWeight(Math.round(meters / 10.0) / 100.0)} km"

/** „5,24 km in 28:10, 5:22 min/km“ */
val Activity.textDe: String
    get() {
        val time = clock(seconds)
        val distance = meters?.takeIf { it > 0 } ?: return time
        return "${formatDistance(distance)} in $time" + (paceText?.let { ", $it" } ?: "")
    }

private const val SAME_SHARE = 0.5

/**
 * Was von [found] wirklich neu ist. Schon Bekanntes steht in [known], dazu gehören auch gelöschte Einträge. Melden zwei
 * Apps dieselbe Runde, überschneiden sich die Zeiten, dann bleibt nur die erste. Strava geht dabei vor.
 */
fun newActivities(found: List<Activity>, known: List<Activity>): List<Activity> {
    val ids = known.mapNotNullTo(HashSet()) { it.externalId }
    val all = known.toMutableList()
    val new = ArrayList<Activity>()
    for (activity in found.sortedWith(compareBy({ it.source != STRAVA }, { it.startedAt }))) {
        if (!ids.add(activity.externalId ?: continue)) continue
        if (all.any { it.isSameAs(activity) }) continue
        all += activity
        new += activity
    }
    return new.sortedBy { it.startedAt }
}

const val STRAVA = "Strava"

private const val TYPED_WITHIN_HOURS = 12L
private const val TYPED_DISTANCE_SHARE = 0.1

private fun Activity.isSameAs(other: Activity): Boolean {
    if (externalId == null && kind == other.kind) {
        // Von Hand gibt es keine Uhrzeit, der Eintrag steht dann auf Mittag. Tag und Strecke müssen passen.
        val mine = meters ?: 0
        val near = Duration.between(startedAt, other.startedAt).abs() <= Duration.ofHours(TYPED_WITHIN_HOURS)
        if (near && mine > 0 && abs(mine - (other.meters ?: 0)) <= mine * TYPED_DISTANCE_SHARE) return true
    }
    val start = maxOf(startedAt, other.startedAt)
    val end = minOf(endedAt, other.endedAt)
    if (end <= start) return false
    return Duration.between(start, end).seconds >= SAME_SHARE * minOf(seconds, other.seconds)
}

// ---------------------------------------------------------------- Auswertung

data class ActivitySums(val count: Int, val meters: Int, val seconds: Int)

fun List<Activity>.sums(): ActivitySums = ActivitySums(size, sumOf { it.meters ?: 0 }, sumOf { it.seconds })

/** Unter dieser Strecke sagt ein Tempo noch nichts. */
private const val PACE_FROM_METERS = 3000

class ActivityBests(val longest: Activity?, val fastest: Activity?)

/** Weiteste und schnellste Einheit einer Sportart. Fürs Tempo zählt nur, was mindestens drei Kilometer lang war. */
fun activityBests(activities: List<Activity>, kind: ActivityKind): ActivityBests {
    val same = activities.filter { it.kind == kind && (it.meters ?: 0) > 0 && it.seconds > 0 }
    return ActivityBests(
        same.maxByOrNull { it.meters!! },
        same.filter { it.meters!! >= PACE_FROM_METERS }.maxByOrNull { it.meters!!.toDouble() / it.seconds },
    )
}
