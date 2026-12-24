package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.ZoneId

/** Darüber wird die Schätzung zu ungenau. */
private const val MAX_REPS_FOR_ESTIMATE = 10

/** Geschätztes Maximalgewicht: Gewicht × (1 + Wiederholungen ÷ 30), nur bei 1 bis 10 Wiederholungen. */
fun estimatedOneRepMax(weightKg: Double, reps: Int): Double? = when {
    !(weightKg > 0.0) || reps !in 1..MAX_REPS_FOR_ESTIMATE -> null
    reps == 1 -> weightKg
    else -> weightKg * (1 + reps / 30.0)
}

/** Abgehakt und kein Aufwärmsatz. Nur solche Sätze zählen für Menge, Fortschritt, Rekorde und Muskelgruppen. */
val WorkoutSet.counts: Boolean get() = done && kind != SetKind.AUFWAERMEN

/**
 * Trainingsmenge des Satzes in kg. Offene Sätze und Aufwärmsätze ergeben 0, ebenso Zeit und Strecke.
 *
 * Bei Körpergewichtsübungen zählt das Körpergewicht samt Zusatzgewicht; ist es unbekannt, nur das Zusatzgewicht.
 * Bei [tracking] null (gelöschte Übung) zählt Gewicht × Wiederholungen.
 */
fun WorkoutSet.volumeKg(tracking: Tracking?, bodyWeightKg: Double?): Double {
    if (!counts) return 0.0
    val load = when (tracking) {
        Tracking.ZEIT, Tracking.STRECKE -> return 0.0
        Tracking.KOERPERGEWICHT_WDH -> (bodyWeightKg ?: 0.0) + (weightKg ?: 0.0)
        Tracking.GEWICHT_WDH, null -> weightKg ?: 0.0
    }
    return if (load > 0) load * (reps ?: 0).coerceAtLeast(0) else 0.0
}

fun WorkoutEntry.volumeKg(exercise: Exercise?, bodyWeightKg: Double?): Double =
    sets.sumOf { it.volumeKg(exercise?.tracking, bodyWeightKg) }

fun Workout.volumeKg(exercises: Map<String, Exercise>): Double =
    entries.sumOf { it.volumeKg(exercises[it.exerciseId], bodyWeightKg) }

/**
 * Gewicht, mit dem Sätze derselben Übung verglichen werden, oder null, wenn der Satz dafür nicht taugt.
 *
 * Bei Körpergewichtsübungen ist das nur das Zusatzgewicht. Mit Körpergewicht wäre jeder Tag, an dem es neu
 * eingetragen wird, ein scheinbarer Rekord.
 */
internal fun WorkoutSet.comparableWeightKg(tracking: Tracking?): Double? = when {
    !counts || (reps ?: 0) < 1 -> null
    tracking == Tracking.ZEIT || tracking == Tracking.STRECKE -> null
    tracking == Tracking.GEWICHT_WDH -> weightKg?.takeIf { it > 0 }
    else -> weightKg ?: 0.0
}

/** Geschätztes Maximum des Satzes. Bei Körpergewichtsübungen nur mit bekanntem Körpergewicht. */
internal fun WorkoutSet.oneRepMaxKg(tracking: Tracking?, bodyWeightKg: Double?): Double? {
    val weight = comparableWeightKg(tracking) ?: return null
    val load = if (tracking == Tracking.KOERPERGEWICHT_WDH) weight + (bodyWeightKg ?: return null) else weight
    return estimatedOneRepMax(load, reps ?: 0)
}

/** Schwerer als [other], bei gleichem Gewicht mit mehr Wiederholungen. */
private fun WorkoutSet.isHeavierThan(other: WorkoutSet): Boolean {
    val difference = (weightKg ?: 0.0).compareTo(other.weightKg ?: 0.0)
    return difference > 0 || difference == 0 && (reps ?: 0) > (other.reps ?: 0)
}

data class ProgressPoint(
    val date: LocalDate,
    val bestOneRepMaxKg: Double?,
    val heaviest: WorkoutSet?,
    val volumeKg: Double,
    val longestSeconds: Int?,
    val farthestMeters: Int?,
    val mostReps: Int? = null,
)

/** Fortschritt einer Übung mit höchstens einem Punkt pro Tag, der älteste zuerst. */
data class ExerciseProgress(val exerciseId: String, val points: List<ProgressPoint>)

fun exerciseProgress(
    exerciseId: String,
    workouts: List<Workout>,
    exercises: Map<String, Exercise>,
    zone: ZoneId,
): ExerciseProgress {
    val tracking = exercises[exerciseId]?.tracking
    val byDay = HashMap<LocalDate, ProgressPoint>()
    for (workout in workouts) {
        for (entry in workout.entries) {
            if (entry.exerciseId != exerciseId || entry.sets.none { it.counts }) continue
            val date = workout.date(zone)
            var point = byDay[date] ?: ProgressPoint(date, null, null, 0.0, null, null)
            for (set in entry.sets) if (set.counts) point = point.plus(set, tracking, workout.bodyWeightKg)
            byDay[date] = point
        }
    }
    return ExerciseProgress(exerciseId, byDay.values.sortedBy { it.date })
}

private fun ProgressPoint.plus(set: WorkoutSet, tracking: Tracking?, bodyWeightKg: Double?): ProgressPoint {
    val best = heaviest
    val heavier = set.comparableWeightKg(tracking) != null && (best == null || set.isHeavierThan(best))
    return copy(
        bestOneRepMaxKg = maxOfNullable(bestOneRepMaxKg, set.oneRepMaxKg(tracking, bodyWeightKg)),
        heaviest = if (heavier) set else best,
        volumeKg = volumeKg + set.volumeKg(tracking, bodyWeightKg),
        longestSeconds = maxOfNullable(longestSeconds, set.seconds),
        farthestMeters = maxOfNullable(farthestMeters, set.meters),
        mostReps = maxOfNullable(mostReps, set.reps),
    )
}

private fun <T : Comparable<T>> maxOfNullable(a: T?, b: T?): T? = if (a == null) b else if (b == null) a else maxOf(a, b)

/** Was ein Graph zum Fortschritt einer Übung zeigt. */
enum class Metric(val nameDe: String, val unit: String, val about: String) {
    MAXIMUM("Maximum", "kg", "geschätztes Maximum"),
    MENGE("Menge", "kg", "bewegt im Training"),
    WIEDERHOLUNGEN("Wdh", "Wdh", "meiste Wiederholungen"),
    ZEIT("Zeit", "s", "längste Zeit"),
    STRECKE("Strecke", "km", "weiteste Strecke"),
    ;

    fun valueOf(point: ProgressPoint): Double? = when (this) {
        MAXIMUM -> point.bestOneRepMaxKg
        MENGE -> point.volumeKg
        WIEDERHOLUNGEN -> point.mostReps?.toDouble()
        ZEIT -> point.longestSeconds?.toDouble()
        STRECKE -> point.farthestMeters?.let { it / 1000.0 }
    }?.takeIf { it > 0 }

    fun textOf(value: Double): String = if (this == MAXIMUM || this == STRECKE) formatDecimal(value) else formatNumber(Math.round(value))
}

/** Passende Werte zu dem, was die Übung misst, der wichtigste zuerst. */
val Tracking.metrics: List<Metric>
    get() = when (this) {
        Tracking.GEWICHT_WDH -> listOf(Metric.MAXIMUM, Metric.MENGE, Metric.WIEDERHOLUNGEN)
        Tracking.KOERPERGEWICHT_WDH -> listOf(Metric.WIEDERHOLUNGEN)
        Tracking.ZEIT -> listOf(Metric.ZEIT)
        Tracking.STRECKE -> listOf(Metric.STRECKE)
    }

data class DatedValue(val date: LocalDate, val value: Double)

fun ExerciseProgress.values(metric: Metric): List<DatedValue> = points.mapNotNull { point -> metric.valueOf(point)?.let { DatedValue(point.date, it) } }
