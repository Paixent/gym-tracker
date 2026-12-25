package io.github.paixent.gymtracker.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class SetKind { NORMAL, AUFWAERMEN, DROPSATZ, BIS_VERSAGEN }

/**
 * Ein Satz. Welche Werte gefüllt sind, bestimmt [Tracking] der Übung.
 *
 * Bei Körpergewichtsübungen ist [weightKg] das Zusatzgewicht und darf negativ sein (Unterstützung).
 */
data class WorkoutSet(
    val id: Long = 0,
    val kind: SetKind = SetKind.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    val meters: Int? = null,
    val doneAt: Instant? = null,
) {
    val done: Boolean get() = doneAt != null
}

data class WorkoutEntry(
    val id: Long = 0,
    val exerciseId: String,
    val sets: List<WorkoutSet> = emptyList(),
    val restSeconds: Int = 120,
    override val supersetGroup: Int? = null,
    val note: String = "",
) : Groupable

/** Ein Training. [endedAt] ist null, solange es läuft; es gibt höchstens ein laufendes. */
data class Workout(
    val id: Long = 0,
    val title: String,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val planDayId: Long? = null,
    val entries: List<WorkoutEntry> = emptyList(),
    val note: String = "",
    /** Körpergewicht zum Zeitpunkt des Trainings, wenn eingetragen. */
    val bodyWeightKg: Double? = null,
    /** [Place.id] des Gyms, wenn bekannt. */
    val placeId: Long? = null,
) {
    val running: Boolean get() = endedAt == null
    val doneSets: Int get() = entries.sumOf { e -> e.sets.count { it.done } }

    /** Ein Training zählt zu dem Tag, an dem es begonnen hat, auch wenn es über Mitternacht geht. */
    fun date(zone: ZoneId): LocalDate = startedAt.atZone(zone).toLocalDate()
}

data class SickPeriod(
    val id: Long = 0,
    val from: LocalDate,
    val to: LocalDate,
    val note: String = "",
) {
    operator fun contains(day: LocalDate): Boolean = day in from..to
}

data class BodyWeight(val date: LocalDate, val kg: Double)
