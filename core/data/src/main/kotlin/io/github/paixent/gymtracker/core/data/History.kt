package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Streak
import io.github.paixent.gymtracker.core.model.TrainingCalendar
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.streak
import io.github.paixent.gymtracker.core.model.visitDays
import java.time.LocalDate
import java.time.ZoneId

/** Der ganze Verlauf und was daraus folgt. Einmal für alle Bildschirme, jede Änderung ergibt ein neues Objekt. */
class History(
    /** Beendete Trainings, das älteste zuerst. */
    val workouts: List<Workout>,
    val exercises: Map<String, Exercise>,
    val sick: List<SickPeriod>,
    /** Wochenziel zum Montag einer Woche. */
    val goalFor: (weekStart: LocalDate) -> Int,
    val zone: ZoneId,
    private val rules: GameRules = GameRules(),
) {
    val calendar: TrainingCalendar by lazy { TrainingCalendar(workouts, sick, exercises, zone, rules) }
    val visitDays: List<LocalDate> by lazy { visitDays(workouts, zone, rules) }
    private val byDay: Map<LocalDate, List<Workout>> by lazy { workouts.groupBy { it.date(zone) } }

    fun on(date: LocalDate): List<Workout> = byDay[date].orEmpty()

    fun sickOn(date: LocalDate): SickPeriod? = sick.find { date in it }

    fun streak(today: LocalDate): Streak = streak(visitDays, sick, today, goalFor)
}
