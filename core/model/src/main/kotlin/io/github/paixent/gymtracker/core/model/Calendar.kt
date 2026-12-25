package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** [ACTIVE] ist ein Tag ohne Training im Gym, aber mit einem Lauf oder Ähnlichem. */
enum class DayState { REST, ACTIVE, LIGHT, MEDIUM, HARD, SICK, FUTURE }

/** [inMonth] ist false bei Tagen des Nachbarmonats, die nur die erste oder letzte Woche auffüllen. */
data class CalendarDay(val date: LocalDate, val state: DayState, val inMonth: Boolean)

data class CalendarMonth(val month: YearMonth, val weeks: List<List<CalendarDay>>)

/** Verglichen wird mit den vier Wochen davor. */
private const val COMPARE_DAYS = 28

/** Mit weniger Besuchen in dieser Zeit gelten feste Grenzen nach Anzahl der Sätze. */
private const val MIN_VISITS_TO_COMPARE = 3
private const val FIXED_MEDIUM_SETS = 12
private const val FIXED_HARD_SETS = 20

private const val LIGHT_BELOW = 0.8
private const val HARD_ABOVE = 1.18

/**
 * Trainingskalender mit einem Zustand je Tag.
 *
 * Wie hart ein Tag war, ergibt sich aus dem eigenen Durchschnitt der vier Wochen davor: Jeder Satz zählt so viel,
 * wie er schwerer oder leichter war als ein üblicher Satz dieser Übung, höchstens das Anderthalbfache und mindestens
 * die Hälfte. Ohne Aufwärmsätze.
 */
class TrainingCalendar(
    workouts: List<Workout>,
    private val sickPeriods: List<SickPeriod>,
    private val exercises: Map<String, Exercise>,
    zone: ZoneId,
    private val rules: GameRules = GameRules(),
    activities: List<Activity> = emptyList(),
) {
    private val byDay: Map<LocalDate, List<Workout>> = workouts.filter { it.doneSets > 0 }.groupBy { it.date(zone) }
    private val activeDays: Set<LocalDate> = activities.mapTo(HashSet()) { it.date(zone) }

    fun month(month: YearMonth, today: LocalDate): CalendarMonth {
        val weeks = ArrayList<List<CalendarDay>>(6)
        var monday = month.atDay(1).weekStart()
        while (monday <= month.atEndOfMonth()) {
            weeks += List(7) {
                val date = monday.plusDays(it.toLong())
                CalendarDay(date, stateOf(date, today), inMonth = YearMonth.from(date) == month)
            }
            monday = monday.plusWeeks(1)
        }
        return CalendarMonth(month, weeks)
    }

    fun stateOf(date: LocalDate, today: LocalDate): DayState {
        val workouts = byDay[date]
        return when {
            workouts != null -> intensity(date, workouts)
            date in activeDays -> DayState.ACTIVE
            sickPeriods.any { date in it } -> DayState.SICK
            date > today -> DayState.FUTURE
            else -> DayState.REST
        }
    }

    private fun intensity(date: LocalDate, workouts: List<Workout>): DayState {
        if (!workouts.isVisitDay()) return DayState.LIGHT
        val before = (1L..COMPARE_DAYS).mapNotNull { back -> byDay[date.minusDays(back)]?.takeIf { it.isVisitDay() } }
        if (before.size < MIN_VISITS_TO_COMPARE) {
            val sets = workouts.sumOf { w -> w.entries.sumOf { e -> e.sets.count { it.counts } } }
            return if (sets < FIXED_MEDIUM_SETS) DayState.LIGHT else if (sets < FIXED_HARD_SETS) DayState.MEDIUM else DayState.HARD
        }
        val usual = UsualSets(before)
        val ratio = usual.score(workouts) / before.map(usual::score).average()
        return if (ratio < LIGHT_BELOW) DayState.LIGHT else if (ratio > HARD_ABOVE) DayState.HARD else DayState.MEDIUM
    }

    private fun List<Workout>.isVisitDay(): Boolean = any { it.doneSets >= rules.minSetsForVisit }

    /** Durchschnittliche Menge eines Satzes je Übung. */
    private inner class UsualSets(days: List<List<Workout>>) {
        private val volumes = HashMap<String, DoubleArray>()

        init {
            for (workouts in days) forEachSet(workouts) { exerciseId, volume ->
                val sum = volumes.getOrPut(exerciseId) { DoubleArray(2) }
                sum[0] += volume
                sum[1] += 1.0
            }
        }

        fun score(workouts: List<Workout>): Double {
            var score = 0.0
            forEachSet(workouts) { exerciseId, volume ->
                val sum = volumes[exerciseId]
                score += if (sum == null || sum[0] <= 0) 1.0 else (volume / (sum[0] / sum[1])).coerceIn(0.5, 1.5)
            }
            return score
        }

        private inline fun forEachSet(workouts: List<Workout>, action: (exerciseId: String, volume: Double) -> Unit) {
            for (workout in workouts) for (entry in workout.entries) {
                val tracking = exercises[entry.exerciseId]?.tracking
                for (set in entry.sets) if (set.counts) action(entry.exerciseId, set.volumeKg(tracking, workout.bodyWeightKg))
            }
        }
    }
}
