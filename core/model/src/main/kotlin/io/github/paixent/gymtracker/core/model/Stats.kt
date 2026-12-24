package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.EnumMap
import java.util.TreeMap

data class WorkoutVolume(val workoutId: Long, val date: LocalDate, val volumeKg: Double)

data class WeekVolume(val weekStart: LocalDate, val volumeKg: Double)

/** Trainingsmenge je Training, das älteste zuerst. */
fun volumePerWorkout(workouts: List<Workout>, exercises: Map<String, Exercise>, zone: ZoneId): List<WorkoutVolume> =
    workouts.sortedBy { it.startedAt }.map { WorkoutVolume(it.id, it.date(zone), it.volumeKg(exercises)) }

/** Trainingsmenge je Woche, lückenlos vom ersten Training bis zur Woche von [today]. Wochen ohne Training haben 0. */
fun volumePerWeek(workouts: List<Workout>, exercises: Map<String, Exercise>, today: LocalDate, zone: ZoneId): List<WeekVolume> {
    val byWeek = TreeMap<LocalDate, Double>()
    for (workout in workouts) byWeek.merge(workout.date(zone).weekStart(), workout.volumeKg(exercises), Double::plus)
    if (byWeek.isEmpty()) return emptyList()
    val last = maxOf(byWeek.lastKey(), today.weekStart())
    return generateSequence(byWeek.firstKey()) { it.plusWeeks(1) }
        .takeWhile { it <= last }
        .map { WeekVolume(it, byWeek[it] ?: 0.0) }
        .toList()
}

private const val PRIMARY = 1.0
private const val SECONDARY = 0.5

/**
 * Sätze je Muskelgruppe von [from] bis [to] einschließlich. Hauptmuskeln zählen 1, Hilfsmuskeln 0,5; kommt eine Gruppe
 * bei einer Übung mehrfach vor, zählt sie einmal mit dem höheren Wert. Alle Gruppen sind enthalten, auch mit 0.
 */
fun setsPerMuscleGroup(
    workouts: List<Workout>,
    exercises: Map<String, Exercise>,
    from: LocalDate,
    to: LocalDate,
    zone: ZoneId,
): Map<MuscleGroup, Double> {
    val setsPerExercise = HashMap<String, Int>()
    for (workout in workouts) {
        if (workout.date(zone) !in from..to) continue
        for (entry in workout.entries) setsPerExercise.merge(entry.exerciseId, entry.sets.count { it.counts }, Int::plus)
    }
    val result = EnumMap<MuscleGroup, Double>(MuscleGroup::class.java)
    for (group in MuscleGroup.entries) result[group] = 0.0
    for ((exerciseId, sets) in setsPerExercise) {
        val exercise = exercises[exerciseId] ?: continue
        val primary = exercise.primary.mapTo(HashSet()) { it.group }
        val secondary = exercise.secondary.mapTo(HashSet()) { it.group } - primary
        for (group in primary) result.merge(group, sets * PRIMARY, Double::plus)
        for (group in secondary) result.merge(group, sets * SECONDARY, Double::plus)
    }
    return result
}

/** Kranktage je Monat. Überlappende Einträge zählen jeden Tag nur einmal. Monate ohne Kranktag fehlen. */
fun sickDaysPerMonth(periods: List<SickPeriod>): Map<YearMonth, Int> {
    val result = TreeMap<YearMonth, Int>()
    var next = LocalDate.MIN
    for (period in periods.sortedBy { it.from }) {
        var day = maxOf(period.from, next)
        while (day <= period.to) {
            val month = YearMonth.from(day)
            val last = minOf(period.to, month.atEndOfMonth())
            result.merge(month, last.dayOfMonth - day.dayOfMonth + 1, Int::plus)
            day = last.plusDays(1)
        }
        next = maxOf(next, day)
    }
    return result
}

fun sickDaysPerYear(periods: List<SickPeriod>): Map<Int, Int> =
    sickDaysPerMonth(periods).entries.groupingBy { it.key.year }.fold(0) { sum, (_, days) -> sum + days }

/** Kranktage von [from] bis [to] einschließlich. */
fun sickDays(periods: List<SickPeriod>, from: LocalDate, to: LocalDate): Int {
    var days = 0
    var next = from
    for (period in periods.sortedBy { it.from }) {
        val start = maxOf(period.from, next)
        val end = minOf(period.to, to)
        if (start > end) continue
        days += (end.toEpochDay() - start.toEpochDay() + 1).toInt()
        next = end.plusDays(1)
    }
    return days
}

/** Dauer eines beendeten Trainings. */
val Workout.duration: Duration? get() = endedAt?.let { Duration.between(startedAt, it) }

/** Durchschnitt über beendete Trainings mit mindestens einem abgehakten Satz. */
fun averageDuration(workouts: List<Workout>): Duration? {
    val durations = workouts.mapNotNull { if (it.doneSets > 0) it.duration else null }
    return if (durations.isEmpty()) null else Duration.ofMillis(durations.sumOf { it.toMillis() } / durations.size)
}
