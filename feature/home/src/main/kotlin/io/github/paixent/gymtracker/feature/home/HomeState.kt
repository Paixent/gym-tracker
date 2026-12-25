package io.github.paixent.gymtracker.feature.home

import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.ActivitySums
import io.github.paixent.gymtracker.core.model.DayState
import io.github.paixent.gymtracker.core.model.DueIntake
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.NextTraining
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.Streak
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.dueOn
import io.github.paixent.gymtracker.core.model.duration
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.intakesOn
import io.github.paixent.gymtracker.core.model.nextTraining
import io.github.paixent.gymtracker.core.model.shortDayName
import io.github.paixent.gymtracker.core.model.sums
import io.github.paixent.gymtracker.core.model.trainingDays
import io.github.paixent.gymtracker.core.model.volumeKg
import io.github.paixent.gymtracker.core.model.weekStart
import java.time.Instant
import java.time.LocalDate

/** Eine Zelle im Wochenstreifen: ein Zeichen für vergangene Tage, sonst [text] aus dem Plan. */
data class WeekCell(val date: LocalDate, val today: Boolean, val state: DayState?, val text: String?, val spoken: String)

sealed interface TodayCard {
    data class Running(val title: String, val done: Int, val sets: Int) : TodayCard
    data class Done(val workout: Workout, val minutes: Int, val volumeKg: Double, val state: DayState, val next: NextTraining?) : TodayCard
    data object NoPlan : TodayCard
    data object Sick : TodayCard
    data class Pause(val plan: String, val next: NextTraining?) : TodayCard
    data class Training(val planId: Long, val plan: String, val day: PlanDay, val minutes: Int, val exercises: Map<String, Exercise>) : TodayCard
}

data class HomeState(
    val today: LocalDate,
    val week: List<WeekCell>,
    val card: TodayCard,
    val plan: Plan?,
    /** Heute dran, null an Pausentagen und ohne Plan. */
    val dueDay: PlanDay?,
    /** Alles, was heute fällig ist. */
    val intakes: List<DueIntake>,
    /** Was davon auf der Seite steht: offen oder eben erst abgehakt. */
    val shownIntakes: List<DueIntake>,
    val takenAt: Map<IntakeKey, Instant>,
    val hasSupplements: Boolean,
    val streak: Streak,
    /** Läufe und Ähnliches seit Montag. */
    val cardio: ActivitySums,
    val hasCardio: Boolean,
)

/** Alles, woraus [homeState] die Seite berechnet. */
class HomeInput(
    val today: LocalDate,
    val now: Instant,
    val history: History,
    val plan: Plan?,
    val running: Workout?,
    val supplements: List<Supplement>,
    val logs: List<IntakeLog>,
    /** In dieser Sitzung abgehakt. Sie bleiben sichtbar, damit man sich vertippen darf. */
    val justTaken: Set<IntakeKey>,
)

fun homeState(input: HomeInput): HomeState = with(input) {
    val due = plan?.dueOn(today, today)
    val days = trainingDays(history.workouts + listOfNotNull(running), history.zone)
    val intakes = intakesOn(today, supplements, logs, days, now, history.zone)
    HomeState(
        today = today,
        week = weekCells(),
        card = card(due?.day),
        plan = plan,
        dueDay = due?.day,
        intakes = intakes,
        shownIntakes = intakes.filter { it.status == IntakeStatus.OFFEN || it.status == IntakeStatus.GENOMMEN && it.key in justTaken },
        takenAt = logs.filter { it.taken }.associate { it.key to it.loggedAt },
        hasSupplements = supplements.any { it.endDate == null || today < it.endDate },
        streak = history.streak(today),
        cardio = history.activities.filter { it.date(history.zone) in today.weekStart()..today }.sums(),
        hasCardio = history.activities.isNotEmpty(),
    )
}

private fun HomeInput.weekCells(): List<WeekCell> {
    val monday = today.weekStart()
    return List(7) { i ->
        val date = monday.plusDays(i.toLong())
        val state = history.calendar.stateOf(date, today)
        val due = if (date >= today) plan?.dueOn(date, today) else null
        val open = (state == DayState.REST || state == DayState.ACTIVE) && date == today || state == DayState.FUTURE
        val text = if (open && due != null) due.day?.let { shortDayName(it.name) } ?: "Pause" else null
        val spoken = when {
            text != null -> due?.day?.name ?: "Pause"
            state == DayState.SICK -> "krank"
            state == DayState.ACTIVE -> "Ausdauer"
            state == DayState.REST || state == DayState.FUTURE -> "kein Training"
            else -> "Training"
        }
        WeekCell(date, date == today, if (text == null) state.takeIf { it != DayState.FUTURE } ?: DayState.REST else null, text, "${formatDay(date)}, $spoken")
    }
}

private fun HomeInput.card(dueDay: PlanDay?): TodayCard {
    if (running != null) return TodayCard.Running(running.title, running.doneSets, running.entries.sumOf { it.sets.size })
    val next = plan?.nextTraining(today, today)
    history.on(today).lastOrNull()?.let {
        return TodayCard.Done(it, maxOf(1, it.duration?.toMinutes()?.toInt() ?: 0), it.volumeKg(history.exercises), history.calendar.stateOf(today, today), next)
    }
    if (plan == null) return TodayCard.NoPlan
    if (history.sickOn(today) != null) return TodayCard.Sick
    if (dueDay == null) return TodayCard.Pause(plan.name, next)
    return TodayCard.Training(plan.id, plan.name, dueDay, estimatedMinutes(dueDay.exercises), history.exercises)
}

private const val SECONDS_PER_SET = 40

/** Sätze zu je 40 Sekunden plus die Pausen, auf 5 Minuten gerundet. */
internal fun estimatedMinutes(exercises: List<PlanExercise>): Int =
    maxOf(5, Math.round(exercises.sumOf { it.sets * (SECONDS_PER_SET + it.restSeconds) } / 300f) * 5)

/** „8 bis 12“ oder „10“ */
fun PlanExercise.repsText(): String = if (repsMin == repsMax) "$repsMin" else "$repsMin bis $repsMax"
