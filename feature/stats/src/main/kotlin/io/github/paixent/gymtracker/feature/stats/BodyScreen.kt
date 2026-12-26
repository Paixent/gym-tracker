package io.github.paixent.gymtracker.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.BodyWeight
import io.github.paixent.gymtracker.core.model.DatedValue
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatDayWithWeekday
import io.github.paixent.gymtracker.core.model.formatDecimal
import io.github.paixent.gymtracker.core.model.formatRelativeDate
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.LineChart
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Segmented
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

class BodyState(
    val today: LocalDate,
    val span: Span,
    /** Alle Werte, der neueste zuerst. */
    val all: List<BodyWeight>,
    /** Was im gewählten Zeitraum liegt, der älteste zuerst. */
    val points: List<DatedValue>,
    val from: LocalDate,
    val sick: List<SickPeriod>,
)

fun bodyState(weights: List<BodyWeight>, sick: List<SickPeriod>, span: Span, today: LocalDate): BodyState {
    val start = span.start(today)
    val first = weights.firstOrNull()?.date ?: today
    return BodyState(
        today, span, weights.asReversed(),
        weights.filter { start == null || it.date >= start }.map { DatedValue(it.date, it.kg) },
        if (start != null && start > first) start else first,
        sick,
    )
}

/** „1,4 kg weniger als am 3. Oktober“ */
internal fun BodyState.change(): String {
    val last = points.last()
    val first = points.first()
    val difference = Math.round((last.value - first.value) * 10) / 10.0
    return when {
        points.size < 2 -> formatDay(last.date)
        difference == 0.0 -> "gleich wie am ${formatDay(first.date)}"
        else -> "${formatDecimal(abs(difference))} kg ${if (difference > 0) "mehr" else "weniger"} als am ${formatDay(first.date)}"
    }
}

private const val LIGHTEST_KG = 20.0
private const val HEAVIEST_KG = 400.0

/** Auf 100 Gramm genau. Null, wenn es kein Körpergewicht sein kann. */
internal fun parseBodyWeight(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in LIGHTEST_KG..HEAVIEST_KG }?.let { Math.round(it * 10) / 10.0 }

class BodyViewModel(private val services: AppServices) : ViewModel() {
    private val span = MutableStateFlow(Span.QUARTAL)
    private val weights = services.data.bodyWeights

    val state: StateFlow<BodyState?> = combine(weights.observeAll(), services.data.history.filterNotNull(), span, services.today) { all, history, span, today ->
        bodyState(all, history.sick, span, today)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun show(new: Span) {
        span.value = new
    }

    /** [before] ist der Tag, an dem der Wert vorher stand. */
    fun save(weight: BodyWeight, before: LocalDate?) {
        services.scope.launch {
            weights.save(weight)
            if (before != null && before != weight.date) weights.delete(before)
        }
    }

    fun delete(date: LocalDate) {
        services.scope.launch { weights.delete(date) }
    }
}

private const val FIRST_SHOWN = 10
private const val MORE = 30

@Composable
fun BodyScreen(viewModel: BodyViewModel = gymViewModel { BodyViewModel(it) }) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var shown by rememberSaveable { mutableStateOf(FIRST_SHOWN) }
    Screen(foot = { GymButton("Eintragen", { adding = true }, accent = true, icon = GymIcon.PLUS, enabled = state != null) }) {
        BackHeader("Körpergewicht")
        if (state == null) return@Screen
        if (state.all.isEmpty()) {
            Empty("Trag dein Gewicht ein, dann siehst du hier, wie es sich verändert. Bei Klimmzügen und Dips rechnet die App es mit.")
            return@Screen
        }
        Panel(Modifier.padding(bottom = Gym.shapes.panelGap)) { Progress(state) }
        Segmented(Span.entries.map { it to it.label }, state.span, viewModel::show)
        Section("Einträge") {
            RowList {
                for (weight in state.all.take(shown)) ListRow(formatRelativeDate(weight.date, state.today), minHeight = 58.dp, onTap = { editing = weight.date.toEpochDay() }, arrow = false) {
                    Text("${formatDecimal(weight.kg)} kg", style = Gym.type.number(22, 28))
                }
            }
            if (state.all.size > shown) TextButton("Mehr zeigen", { shown += MORE }, Modifier.padding(top = 8.dp))
        }
    }
    val old = editing?.let { day -> state?.all?.find { it.date.toEpochDay() == day } }
    if (state != null && (adding || old != null)) BodyWeightSheet(state, old, viewModel) { adding = false; editing = null }
}

@Composable
private fun Progress(state: BodyState) {
    var read by remember(state.span) { mutableStateOf<DatedValue?>(null) }
    val latest = state.all.first()
    val shown = read ?: DatedValue(latest.date, latest.kg)
    Row(Modifier.padding(top = 8.dp).heightIn(min = 60.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.Bottom) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(formatDecimal(shown.value), Modifier.alignByBaseline(), Gym.type.number(52, 54), maxLines = 1)
            Text("kg", Modifier.alignByBaseline(), Gym.type.number(26, 32), maxLines = 1)
        }
        Muted(if (read != null || state.points.isEmpty()) formatDay(shown.date) else state.change(), Modifier.weight(1f).padding(bottom = 4.dp))
    }
    if (state.points.size < 2) Empty("Für eine Kurve braucht es zwei Einträge in diesem Zeitraum.")
    else LineChart(
        state.points, state.sick, state.from, state.today, "kg",
        "Körpergewicht im Verlauf, zuletzt ${formatDecimal(state.points.last().value)} kg, ${state.change()}",
        Modifier.padding(top = 8.dp, bottom = 12.dp),
        onRead = { read = it },
    )
}

@Composable
private fun BodyWeightSheet(state: BodyState, old: BodyWeight?, viewModel: BodyViewModel, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    val today = state.today.toEpochDay()
    var day by rememberSaveable { mutableLongStateOf(old?.date?.toEpochDay() ?: today) }
    var text by rememberSaveable { mutableStateOf(old?.let { formatDecimal(it.kg) }.orEmpty()) }
    val save = {
        val kg = parseBodyWeight(text)
        if (kg == null) navigator.toast("Trag dein Gewicht ein, zum Beispiel 78,5") else {
            viewModel.save(BodyWeight(LocalDate.ofEpochDay(day), kg), old?.date)
            onClose()
        }
    }
    GymSheet(onClose, if (old == null) "Körpergewicht eintragen" else "Eintrag ändern", foot = {
        ButtonPair {
            if (old != null) GymButton("Löschen", { viewModel.delete(old.date); onClose() }, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Speichern", save, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) {
        RowList {
            ListRow("Tag", formatDayWithWeekday(LocalDate.ofEpochDay(day))) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepButton(GymIcon.MINUS, "Einen Tag früher", { day-- })
                    StepButton(GymIcon.PLUS, "Einen Tag später", { if (day < today) day++ })
                }
            }
        }
        GymField(
            text, { text = it }, "Kilogramm", Modifier.padding(top = 14.dp), state.all.firstOrNull()?.let { formatDecimal(it.kg) } ?: "78,5", 6, onSheet = true,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        )
        if (state.all.any { it.date.toEpochDay() == day && it.date != old?.date }) Muted("Der Eintrag von diesem Tag wird ersetzt.", Modifier.padding(top = 8.dp))
    }
}
