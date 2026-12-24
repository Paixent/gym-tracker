package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Montag der Woche, zu der dieser Tag gehört. Wochen werden überall mit diesem Datum benannt. */
fun LocalDate.weekStart(): LocalDate = minusDays(dayOfWeek.value - 1L)

/** Beendet und genug Sätze abgehakt. Aufwärmsätze zählen mit. */
fun Workout.isVisit(rules: GameRules): Boolean = !running && doneSets >= rules.minSetsForVisit

/** Tage mit Besuch, aufsteigend und jeder nur einmal. */
fun visitDays(workouts: List<Workout>, zone: ZoneId, rules: GameRules): List<LocalDate> {
    val days = HashSet<LocalDate>()
    for (workout in workouts) if (workout.isVisit(rules)) days += workout.date(zone)
    return days.sorted()
}

/** Besuche je Woche, Schlüssel ist der Montag. Wochen ohne Besuch fehlen. */
fun visitsPerWeek(visitDays: Collection<LocalDate>): Map<LocalDate, Int> = visitDays.groupingBy { it.weekStart() }.eachCount()

fun visitsPerMonth(visitDays: Collection<LocalDate>): Map<YearMonth, Int> = visitDays.groupingBy { YearMonth.from(it) }.eachCount()

fun visitsPerYear(visitDays: Collection<LocalDate>): Map<Int, Int> = visitDays.groupingBy { it.year }.eachCount()
