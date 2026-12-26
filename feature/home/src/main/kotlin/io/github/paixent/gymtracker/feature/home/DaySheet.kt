package io.github.paixent.gymtracker.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.DayState
import io.github.paixent.gymtracker.core.model.Due
import io.github.paixent.gymtracker.core.model.DueIntake
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.brokenRecords
import io.github.paixent.gymtracker.core.model.dueOn
import io.github.paixent.gymtracker.core.model.duration
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.model.formatRelativeDate
import io.github.paixent.gymtracker.core.model.formatTime
import io.github.paixent.gymtracker.core.model.intakesOn
import io.github.paixent.gymtracker.core.model.isVisit
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.textDe
import io.github.paixent.gymtracker.core.model.trainingDays
import io.github.paixent.gymtracker.core.model.volumeKg
import io.github.paixent.gymtracker.core.model.weekdayName
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.CheckButton
import io.github.paixent.gymtracker.core.ui.ExerciseThumb
import io.github.paixent.gymtracker.core.ui.Figure
import io.github.paixent.gymtracker.core.ui.Figures
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.PlateCell
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.WorkoutList
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.rowLine
import io.github.paixent.gymtracker.core.ui.toPlate
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DayWorkout(
    val workout: Workout,
    val place: String?,
    val minutes: Int,
    val volumeKg: Double,
    /** Namen der Übungen mit einem neuen Bestwert. */
    val records: List<String>,
    val visit: Boolean,
)

class DayDetails(
    val date: LocalDate,
    val today: LocalDate,
    val state: DayState,
    val workouts: List<DayWorkout>,
    val activities: List<Activity>,
    val sick: SickPeriod?,
    /** Was laut Plan ansteht, nur für heute und später. */
    val due: Due?,
    val intakes: List<DueIntake>,
    val exercises: Map<String, Exercise>,
)

/** Alles über einen Tag. Am Tag selbst und davor mit Supplements, danach mit dem, was der Plan vorsieht. */
fun dayDetails(
    date: LocalDate,
    today: LocalDate,
    now: Instant,
    history: History,
    places: List<Place>,
    plan: Plan?,
    supplements: List<Supplement>,
    logs: List<IntakeLog>,
): DayDetails = DayDetails(
    date = date,
    today = today,
    state = history.calendar.stateOf(date, today),
    workouts = history.on(date).map { workout ->
        DayWorkout(
            workout = workout,
            place = places.find { it.id == workout.placeId }?.name,
            minutes = maxOf(1, workout.duration?.toMinutes()?.toInt() ?: 0),
            volumeKg = workout.volumeKg(history.exercises),
            records = brokenRecords(workout, history.workouts, history.exercises).map { history.exercises[it.exerciseId].name }.distinct(),
            visit = workout.isVisit(GameRules()),
        )
    },
    activities = history.activitiesOn(date),
    sick = history.sickOn(date),
    due = if (date >= today) plan?.dueOn(date, today) else null,
    intakes = if (date > today) emptyList() else
        intakesOn(date, supplements, logs, trainingDays(history.workouts, history.zone), now, history.zone).filter { it.status != IntakeStatus.KOMMT_NOCH },
    exercises = history.exercises,
)

class DayViewModel(services: AppServices, date: LocalDate) : ViewModel() {
    private val data = services.data

    val state: StateFlow<DayDetails?> = combine(
        data.history.filterNotNull(),
        combine(data.plans.observeActive(), data.places.observeAll(), ::Pair),
        combine(data.supplements.observeAll(), data.supplements.observeLogs(date, date), ::Pair),
        services.today,
    ) { history, (plan, places), (supplements, logs), today ->
        dayDetails(date, today, Instant.now(), history, places, plan, supplements, logs)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun take(intake: DueIntake) {
        viewModelScope.launch {
            if (intake.status == IntakeStatus.GENOMMEN) data.supplements.clearLog(intake.key)
            else data.supplements.log(IntakeLog(intake.key, true, Instant.now()))
        }
    }
}

@Composable
fun DaySheet(epochDay: Long, onClose: () -> Unit) {
    val date = LocalDate.ofEpochDay(epochDay)
    val viewModel = gymViewModel(key = "tag$epochDay") { DayViewModel(it, date) }
    val details = viewModel.state.collectAsStateWithLifecycle().value
    GymSheet(onClose, formatDay(date), details?.let(::daySubtitle) ?: date.weekdayName) {
        if (details != null) DayContent(details, viewModel::take)
    }
}

private fun daySubtitle(day: DayDetails): String {
    val relative = formatRelativeDate(day.date, day.today)
    return if (day.date <= day.today && relative in listOf("Heute", "Gestern")) relative else day.date.weekdayName
}

@Composable
private fun DayContent(day: DayDetails, onTake: (DueIntake) -> Unit) {
    val navigator = LocalNavigator.current
    for (workout in day.workouts) WorkoutOfDay(workout, day)
    day.sick?.let { sick ->
        val note = sick.note
        val text = if (sick.from == sick.to) note.ifEmpty { "Ein Tag" } else
            "${formatDay(sick.from)} bis ${formatDay(sick.to)}" + if (note.isEmpty()) "" else ", $note"
        RowList { ListRow("Krank", text, onTap = { navigator.show(Overlay.Sick(sick.from.toEpochDay(), sick.id)) }) }
    }
    if (day.activities.isNotEmpty()) RowList {
        for (activity in day.activities) ListRow(
            activity.kind.nameDe,
            activity.textDe + if (activity.note.isEmpty()) "" else "\n${activity.note}",
            onTap = { navigator.show(Overlay.Cardio(day.date.toEpochDay(), activity.id)) },
            leading = { ExerciseThumb(day.exercises[activity.kind.exerciseId], 48.dp, background = Gym.colors.surfaceHigh) },
        )
    }
    val empty = day.workouts.isEmpty() && day.sick == null
    if (day.date > day.today) {
        if (empty) Planned(day)
    } else {
        if (empty && day.activities.isEmpty()) Muted(
            if (day.date == day.today) "Heute hast du noch nicht trainiert." else "Kein Training an diesem Tag.",
            Modifier.padding(top = 6.dp),
            Gym.type.body,
        )
        ButtonPair(Modifier.padding(top = 16.dp)) {
            GymButton("Lauf eintragen", { navigator.show(Overlay.Cardio(day.date.toEpochDay())) }, Modifier.weight(1f), size = ButtonSize.SMALL)
            if (empty) GymButton("Krank eintragen", { navigator.show(Overlay.Sick(day.date.toEpochDay())) }, Modifier.weight(1f), size = ButtonSize.SMALL)
        }
    }
    if (day.intakes.isNotEmpty()) Section("Supplements") {
        RowList {
            for (intake in day.intakes) {
                val forgotten = if (intake.status == IntakeStatus.VERGESSEN) ", vergessen" else ""
                ListRow(intake.supplement.name, "${intake.supplement.amount} um ${formatTime(intake.key.time)}$forgotten") {
                    CheckButton(intake.status == IntakeStatus.GENOMMEN, "${intake.supplement.name} genommen", { onTake(intake) })
                }
            }
        }
    }
}

@Composable
private fun WorkoutOfDay(item: DayWorkout, day: DayDetails) {
    val navigator = LocalNavigator.current
    val level = when (day.state) {
        DayState.HARD -> "Schweres"
        DayState.MEDIUM -> "Mittleres"
        else -> "Leichtes"
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp).offset(x = (-4).dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        day.state.toPlate()?.let { PlateCell(it) }
        Column(Modifier.weight(1f)) {
            Text(item.workout.title, style = Gym.type.section)
            Muted("$level Training" + (item.place?.let { ", $it" } ?: "") + if (item.visit) "" else ", zählt nicht als Besuch")
        }
    }
    Figures(
        listOf(
            Figure("${item.minutes}", if (item.minutes == 1) "Minute" else "Minuten"),
            Figure("${item.workout.doneSets}", if (item.workout.doneSets == 1) "Satz" else "Sätze"),
            Figure(formatNumber(Math.round(item.volumeKg)), "kg bewegt"),
        ),
        Modifier.padding(bottom = 14.dp),
    )
    if (item.records.isNotEmpty()) Text("Rekord bei ${item.records.joinToString(", ")}", Modifier.padding(bottom = 10.dp), Gym.type.small, Gym.colors.accentText)
    WorkoutList(item.workout, day.exercises)
    RowList(Modifier.padding(top = Gym.shapes.panelGap, bottom = 8.dp)) {
        ListRow("Training ändern", "Zahlen verbessern oder alles löschen", onTap = { navigator.open(Route.EditWorkout(item.workout.id)) })
    }
}

@Composable
private fun Planned(day: DayDetails) {
    val planned = day.due?.day
    Text(planned?.name ?: "Pause", style = Gym.type.item)
    Muted(
        when {
            planned != null -> "${plural(planned.exercises.size, "Übung", "Übungen")}, so steht es im Plan"
            day.due != null -> "So steht es im Plan"
            else -> "Dafür steht nichts im Plan"
        },
        Modifier.padding(top = 2.dp, bottom = 8.dp),
        Gym.type.body,
    )
    RowList(closed = false) {
        for (exercise in planned?.exercises.orEmpty())
            Text(day.exercises[exercise.exerciseId].name, Modifier.fillMaxWidth().rowLine().padding(horizontal = Gym.shapes.rowSide, vertical = 9.dp))
    }
}
