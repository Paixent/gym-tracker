package io.github.paixent.gymtracker.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.DatedValue
import io.github.paixent.gymtracker.core.model.Metric
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.exerciseProgress
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatMonth
import io.github.paixent.gymtracker.core.model.lastRecords
import io.github.paixent.gymtracker.core.model.metrics
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.valueText
import io.github.paixent.gymtracker.core.model.values
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ChoiceRow
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.LineChart
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Segmented
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.tap
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class Span(val label: String) {
    MONAT("1 M"),
    QUARTAL("3 M"),
    HALBJAHR("6 M"),
    ALLES("Alles"),
    ;

    /** Erster Tag, bei mehreren Monaten ein Monatserster. Null heißt von Anfang an. */
    fun start(today: LocalDate): LocalDate? = when (this) {
        MONAT -> today.minusDays(30)
        QUARTAL -> today.withDayOfMonth(1).minusMonths(2)
        HALBJAHR -> today.withDayOfMonth(1).minusMonths(5)
        ALLES -> null
    }
}

data class StrengthChoice(val exerciseId: String? = null, val metric: Metric = Metric.MAXIMUM, val span: Span = Span.HALBJAHR)

data class TrainedExercise(val id: String, val name: String, val workouts: Int)

data class RecordRow(val date: LocalDate, val name: String, val sub: String, val value: String)

class StrengthState(
    val today: LocalDate,
    /** Alle trainierten Übungen, die häufigste zuerst. */
    val trained: List<TrainedExercise>,
    val chosen: TrainedExercise?,
    val metrics: List<Metric>,
    val metric: Metric,
    val span: Span,
    val points: List<DatedValue>,
    val from: LocalDate,
    val sick: List<SickPeriod>,
)

/** Bei dieser Übung sieht man den Fortschritt am besten, deshalb steht sie anfangs da. */
private const val FAVOURITE = "barbell-bench-press"

fun strengthState(history: History, choice: StrengthChoice, today: LocalDate): StrengthState {
    val counts = HashMap<String, Int>()
    for (workout in history.workouts) for (id in workout.entries.filter { entry -> entry.sets.any { it.done } }.mapTo(HashSet()) { it.exerciseId }) counts.merge(id, 1, Int::plus)
    val trained = counts.map { (id, count) -> TrainedExercise(id, history.exercises[id].name, count) }.sortedWith(compareBy({ -it.workouts }, { it.name }))
    val chosen = trained.find { it.id == choice.exerciseId } ?: trained.find { it.id == FAVOURITE } ?: trained.firstOrNull()
    val metrics = history.exercises[chosen?.id]?.tracking?.metrics ?: listOf(Metric.MAXIMUM)
    val metric = choice.metric.takeIf { it in metrics } ?: metrics.first()
    val all = if (chosen == null) emptyList() else exerciseProgress(chosen.id, history.workouts, history.exercises, history.zone).values(metric)
    val start = choice.span.start(today)
    val points = if (start == null) all else all.filter { it.date >= start }
    val first = all.firstOrNull()?.date ?: today
    return StrengthState(today, trained, chosen, metrics, metric, choice.span, points, if (start != null && start > first) start else first, history.sick)
}

/** „3 kg mehr als im August 2026“ */
internal fun StrengthState.change(): String {
    val last = points.last()
    if (points.size < 2) return formatDay(last.date)
    val first = points.first()
    val since = if (span == Span.MONAT) "vor einem Monat" else "im ${formatMonth(YearMonth.from(first.date))}"
    return "${metric.textOf(abs(last.value - first.value))} ${metric.unit} ${if (last.value >= first.value) "mehr" else "weniger"} als $since"
}

fun recordRows(history: History): List<RecordRow> = lastRecords(history.workouts, history.exercises, 4).map { (workout, line) ->
    val exercise = history.exercises[line.exerciseId]
    val date = workout.date(history.zone)
    RecordRow(date, exercise.name, "${line.kind.nameDe}, ${formatDay(date)}", line.valueText(exercise, workout.bodyWeightKg))
}

class StrengthViewModel(services: AppServices) : ViewModel() {
    private val choice = MutableStateFlow(StrengthChoice())
    private val history = services.data.history.filterNotNull()

    val state: StateFlow<StrengthState?> = combine(history, choice, services.today, ::strengthState)
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val records: StateFlow<List<RecordRow>> = history.map(::recordRows)
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun choose(change: (StrengthChoice) -> StrengthChoice) = choice.update(change)
}

@Composable
fun StrengthScreen(viewModel: StrengthViewModel = gymViewModel { StrengthViewModel(it) }) {
    val navigator = LocalNavigator.current
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val records by viewModel.records.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    Screen {
        BackHeader("Kraft")
        if (state == null) return@Screen
        if (state.chosen == null) {
            Empty("Nach deinem ersten Training siehst du hier deinen Verlauf.")
            return@Screen
        }
        Row(Modifier.tap { choosing = true }.heightIn(min = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text(state.chosen.name, Modifier.weight(1f, fill = false), Gym.type.item)
            Icon(GymIcon.RUNTER, size = 22.dp)
        }
        Panel(Modifier.padding(bottom = Gym.shapes.panelGap)) { key(state.chosen.id, state.metric, state.span) { Progress(state) } }
        Segmented(Span.entries.map { it to it.label }, state.span, { span -> viewModel.choose { it.copy(span = span) } })
        if (state.metrics.size > 1) Segmented(state.metrics.map { it to it.nameDe }, state.metric, { metric -> viewModel.choose { it.copy(metric = metric) } }, Modifier.padding(top = 8.dp))
        if (records.isNotEmpty()) Section("Letzte Rekorde") {
            RowList {
                for (record in records) ListRow(record.name, record.sub, onTap = { navigator.show(Overlay.Day(record.date.toEpochDay())) }, arrow = false) {
                    Text(record.value, style = Gym.type.number)
                }
            }
        }
    }
    if (choosing && state != null) GymSheet({ choosing = false }, "Übung") {
        RowList {
            for (exercise in state.trained) ChoiceRow(exercise.name, exercise.id == state.chosen?.id, {
                viewModel.choose { it.copy(exerciseId = exercise.id) }
                choosing = false
            }, plural(exercise.workouts, "Training", "Trainings"))
        }
    }
}

@Composable
private fun Progress(state: StrengthState) {
    if (state.points.isEmpty()) {
        Empty("In diesem Zeitraum gibt es dazu nichts.")
        return
    }
    var read by remember { mutableStateOf<DatedValue?>(null) }
    val metric = state.metric
    val shown = read ?: state.points.last()
    Row(Modifier.heightIn(min = 60.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.Bottom) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(metric.textOf(shown.value), Modifier.alignByBaseline(), Gym.type.number(52, 54), maxLines = 1)
            Text(metric.unit, Modifier.alignByBaseline(), Gym.type.number(26, 32), maxLines = 1)
        }
        Muted("${metric.about},\n${read?.let { formatDay(it.date) } ?: state.change()}", Modifier.weight(1f).padding(bottom = 4.dp))
    }
    if (state.points.size == 1) Empty("Für einen Verlauf braucht es zwei Trainings in diesem Zeitraum.")
    else LineChart(
        state.points, state.sick, state.from, state.today, metric.unit,
        "${metric.nameDe} im Verlauf, zuletzt ${metric.textOf(state.points.last().value)} ${metric.unit}, ${state.change()}",
        Modifier.padding(top = 8.dp, bottom = 12.dp),
        onRead = { read = it },
    )
}
