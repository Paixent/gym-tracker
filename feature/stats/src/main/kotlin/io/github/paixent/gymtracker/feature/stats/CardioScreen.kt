package io.github.paixent.gymtracker.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import io.github.paixent.gymtracker.core.model.ActivitySums
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.activityBests
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatDayWithWeekday
import io.github.paixent.gymtracker.core.model.formatDecimal
import io.github.paixent.gymtracker.core.model.formatDistance
import io.github.paixent.gymtracker.core.model.formatRelativeDate
import io.github.paixent.gymtracker.core.model.formatWeight
import io.github.paixent.gymtracker.core.model.paceText
import io.github.paixent.gymtracker.core.model.sickDays
import io.github.paixent.gymtracker.core.model.sums
import io.github.paixent.gymtracker.core.model.textDe
import io.github.paixent.gymtracker.core.model.weekStart
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Chips
import io.github.paixent.gymtracker.core.ui.ExerciseThumb
import io.github.paixent.gymtracker.core.ui.Figure
import io.github.paixent.gymtracker.core.ui.Figures
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.LocalServices
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.StepButton
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TextButton
import io.github.paixent.gymtracker.core.ui.gymViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

private const val WEEKS = 12
private const val FIRST_SHOWN = 20
private const val MORE = 40

/** [kind] null zeigt alles zusammen. */
data class CardioChoice(val kind: ActivityKind? = null, val shown: Int = FIRST_SHOWN)

class CardioRow(val activity: Activity, val date: LocalDate, val title: String, val sub: String, val picture: Exercise?)

class CardioState(
    val kinds: List<ActivityKind>,
    val kind: ActivityKind?,
    val month: ActivitySums,
    val weeks: List<WeekBar>,
    /** Beschriftung, Wert und Tag. */
    val bests: List<Triple<String, String, LocalDate>>,
    val rows: List<CardioRow>,
    val hasMore: Boolean,
)

fun cardioState(history: History, choice: CardioChoice, today: LocalDate): CardioState {
    val kinds = history.activities.groupingBy { it.kind }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    val kind = choice.kind?.takeIf { it in kinds }
    val all = if (kind == null) history.activities else history.activities.filter { it.kind == kind }
    val monday = today.weekStart()
    val perWeek = all.groupingBy { it.date(history.zone).weekStart() }.fold(0) { sum, a -> sum + (a.meters ?: 0) }
    val bests = (kind ?: kinds.firstOrNull())?.let { activityBests(history.activities, it) }
    return CardioState(
        kinds = kinds,
        kind = kind,
        month = all.filter { it.date(history.zone).let { day -> day.year == today.year && day.month == today.month } }.sums(),
        weeks = (WEEKS - 1 downTo 0).map { back ->
            val start = monday.minusWeeks(back.toLong())
            WeekBar(start, (perWeek[start] ?: 0) / 1000.0, sickDays(history.sick, start, start.plusDays(6)) > 0)
        },
        bests = listOfNotNull(
            bests?.longest?.let { Triple("Am weitesten", formatDistance(it.meters!!), it.date(history.zone)) },
            bests?.fastest?.let { Triple("Am schnellsten", it.paceText!!, it.date(history.zone)) },
        ),
        rows = all.takeLast(choice.shown).asReversed().map { activity ->
            val date = activity.date(history.zone)
            CardioRow(activity, date, activity.kind.nameDe, "${formatRelativeDate(date, today)}, ${activity.textDe}", history.exercises[activity.kind.exerciseId])
        },
        hasMore = all.size > choice.shown,
    )
}

/** „2:05“ Stunden */
internal fun hoursText(seconds: Int): String = "${seconds / 3600}:${"%02d".format(seconds / 60 % 60)}"

class CardioViewModel(services: AppServices) : ViewModel() {
    private val choice = MutableStateFlow(CardioChoice())

    val state: StateFlow<CardioState?> = combine(services.data.history.filterNotNull(), choice, services.today, ::cardioState)
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val linked: StateFlow<Boolean> = services.data.settings.settings.map { it.healthSync }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun show(kind: ActivityKind?) = choice.update { CardioChoice(kind) }

    fun showMore() = choice.update { it.copy(shown = it.shown + MORE) }
}

@Composable
fun CardioScreen(viewModel: CardioViewModel = gymViewModel { CardioViewModel(it) }) {
    val navigator = LocalNavigator.current
    val today by LocalServices.current.today.collectAsStateWithLifecycle()
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val linked by viewModel.linked.collectAsStateWithLifecycle()
    Screen(foot = {
        GymButton("Eintragen", { navigator.show(Overlay.Cardio(today.toEpochDay())) }, accent = true, icon = GymIcon.PLUS)
    }) {
        BackHeader("Ausdauer")
        if (state == null) return@Screen
        if (state.kinds.isEmpty()) Empty("Warst du laufen oder Rad fahren? Trag es unten ein oder hol es von selbst aus Strava.")
        else {
            if (state.kinds.size > 1) Chips(listOf(null to "Alles") + state.kinds.map { it to it.nameDe }, state.kind, viewModel::show, Modifier.padding(bottom = 10.dp))
            Muted("Dieser Monat", Modifier.padding(bottom = 2.dp))
            Figures(
                listOf(
                    Figure(formatDecimal(state.month.meters / 1000.0), "Kilometer"),
                    Figure(hoursText(state.month.seconds), "Stunden"),
                    Figure("${state.month.count}", "mal unterwegs"),
                ),
            )
            if (state.weeks.any { it.value > 0 }) Section("Kilometer pro Woche") { Panel { WeekBars(state.weeks, "Kilometer", ::formatDecimal) } }
            if (state.bests.isNotEmpty()) Section("Bestwerte" + if (state.kind == null && state.kinds.size > 1) ", ${state.kinds.first().nameDe}" else "") {
                RowList { for ((name, value, date) in state.bests) ListRow(name, formatDay(date), minHeight = 58.dp) { Text(value, style = Gym.type.number(22, 28)) } }
            }
        }
        Section("Aus anderen Apps") {
            RowList { ListRow("Strava verbinden", if (linked) "Eingeschaltet, neue Läufe kommen von selbst" else "Holt Läufe und Radtouren von selbst", onTap = { navigator.open(Route.HealthLink) }) }
        }
        if (state.rows.isNotEmpty()) Section("Einträge") {
            RowList {
                for (row in state.rows) ListRow(
                    row.title, row.sub,
                    onTap = { navigator.show(Overlay.Cardio(row.date.toEpochDay(), row.activity.id)) },
                    leading = { ExerciseThumb(row.picture, 48.dp) },
                )
            }
            if (state.hasMore) TextButton("Mehr zeigen", viewModel::showMore, Modifier.padding(top = 8.dp))
        }
    }
}

// ---------------------------------------------------------------- Eintragen

/** Was im Blatt steht. Leer oder unlesbar gilt als nichts. */
internal fun parseMeters(kilometers: String): Int? =
    kilometers.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.001..MAX_KILOMETERS }?.let { Math.round(it * 1000).toInt() }

internal fun parseSeconds(minutes: String, seconds: String): Int? {
    val whole = minutes.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..MAX_MINUTES } ?: return null
    val rest = seconds.trim().ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    return (whole * 60 + rest).takeIf { it > 0 }
}

private const val MAX_KILOMETERS = 1000.0
private const val MAX_MINUTES = 6000

/** Einen Lauf eintragen oder ändern. Ohne [id] ein neuer. */
@Composable
fun CardioSheet(epochDay: Long, id: Long?, onClose: () -> Unit) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val today by services.today.collectAsStateWithLifecycle()
    var old by remember { mutableStateOf<Activity?>(null) }
    var loaded by rememberSaveable { mutableStateOf(id == null) }
    var kind by rememberSaveable { mutableStateOf(ActivityKind.LAUFEN) }
    var day by rememberSaveable { mutableLongStateOf(epochDay) }
    var kilometers by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("") }
    var seconds by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(id) {
        val history = services.data.history.filterNotNull().first()
        if (id == null) {
            // Meist ist es wieder dasselbe wie beim letzten Mal.
            if (kilometers.isEmpty() && minutes.isEmpty()) history.activities.lastOrNull()?.let { kind = it.kind }
            return@LaunchedEffect
        }
        val activity = history.activities.find { it.id == id } ?: return@LaunchedEffect onClose()
        old = activity
        if (loaded) return@LaunchedEffect
        kind = activity.kind
        day = activity.date(history.zone).toEpochDay()
        kilometers = activity.meters?.let { formatWeight(Math.round(it / 10.0) / 100.0).replace(".", "") }.orEmpty()
        minutes = "${activity.seconds / 60}"
        seconds = if (activity.seconds % 60 == 0) "" else "${activity.seconds % 60}"
        note = activity.note
        loaded = true
    }

    fun save() {
        val time = parseSeconds(minutes, seconds)
        val meters = parseMeters(kilometers)
        when {
            time == null -> navigator.toast("Trag noch ein, wie lange du unterwegs warst")
            kilometers.isNotBlank() && meters == null -> navigator.toast("Die Strecke versteht die App nicht, zum Beispiel 5,2")
            else -> {
                val zone = services.data.history.value?.zone ?: ZoneId.systemDefault()
                val date = LocalDate.ofEpochDay(day)
                val before = old
                val start = if (before != null && before.date(zone) == date) before.startedAt else date.atTime(LocalTime.NOON).atZone(zone).toInstant()
                // Eine unveränderte Strecke behält ihre Meter, auch wenn das Feld nur auf zehn genau ist.
                val exact = before?.meters?.takeIf { meters != null && abs(it - meters) < 10 } ?: meters
                val activity = (before ?: Activity(kind = kind, startedAt = start, seconds = time))
                    .copy(kind = kind, startedAt = start, seconds = time, meters = exact, note = note.trim())
                services.scope.launch { services.data.activities.save(activity) }
                onClose()
                navigator.toast(if (before == null) "Eingetragen" else "Geändert")
            }
        }
    }

    GymSheet(
        onClose,
        if (id == null) "Ausdauer eintragen" else "Eintrag ändern",
        old?.source?.let { "Kommt aus $it" },
        foot = {
            ButtonPair {
                if (id != null) GymButton("Löschen", {
                    services.scope.launch { services.data.activities.delete(id) }
                    onClose()
                    navigator.toast("Gelöscht")
                }, Modifier.weight(1f), size = ButtonSize.SMALL)
                GymButton("Speichern", ::save, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL, enabled = loaded)
            }
        },
    ) {
        Chips(ActivityKind.entries.map { it to it.nameDe }, kind, { kind = it })
        RowList(Modifier.padding(top = 10.dp)) {
            ListRow("Tag", formatDayWithWeekday(LocalDate.ofEpochDay(day))) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepButton(GymIcon.MINUS, "Einen Tag früher", { day-- })
                    StepButton(GymIcon.PLUS, "Einen Tag später", { if (day < today.toEpochDay()) day++ })
                }
            }
        }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) {
            GymField(kilometers, { kilometers = it }, "Kilometer", Modifier.weight(1.2f), "5,2", 7, onSheet = true, keyboard = Decimal)
            GymField(minutes, { minutes = it }, "Minuten", Modifier.weight(1f), "28", 4, onSheet = true, keyboard = Whole)
            GymField(seconds, { seconds = it }, "Sekunden", Modifier.weight(1f), "30", 2, onSheet = true, keyboard = Whole)
        }
        val time = parseSeconds(minutes, seconds)
        val pace = time?.let { Activity(kind = kind, startedAt = Instant.EPOCH, seconds = it, meters = parseMeters(kilometers)).paceText }
        Muted(pace?.let { "Das sind $it" } ?: "Die Strecke darf leer bleiben.", Modifier.padding(top = 8.dp))
        GymField(note, { note = it }, "Notiz, freiwillig", Modifier.padding(top = 14.dp), placeholder = "zum Beispiel am Fluss entlang", onSheet = true)
        old?.calories?.let { Muted("Etwa $it Kilokalorien", Modifier.padding(top = 10.dp)) }
    }
}

private val Decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done)
private val Whole = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)
