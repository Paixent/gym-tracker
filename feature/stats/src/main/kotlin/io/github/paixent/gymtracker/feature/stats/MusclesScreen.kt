package io.github.paixent.gymtracker.feature.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.MuscleGroup
import io.github.paixent.gymtracker.core.model.formatDecimal
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.setsPerMuscleGroup
import io.github.paixent.gymtracker.core.model.shortNameDe
import io.github.paixent.gymtracker.core.model.sickDays
import io.github.paixent.gymtracker.core.model.volumeKg
import io.github.paixent.gymtracker.core.model.weekStart
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.Ease
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Segmented
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.hatch
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class Bars { BESUCHE, MENGE }

data class MuscleChoice(val lastFourWeeks: Boolean = false, val bars: Bars = Bars.BESUCHE)

/** [sets] je Woche */
data class MuscleRow(val group: MuscleGroup, val sets: Double)

data class WeekBar(val monday: LocalDate, val value: Double, val sick: Boolean)

class MusclesState(
    val empty: Boolean,
    val choice: MuscleChoice,
    val muscles: List<MuscleRow>,
    /** Die letzten zwölf Wochen, die laufende zuletzt. */
    val weeks: List<WeekBar>,
    val goal: Int,
    val facts: List<Pair<String, String>>,
)

private const val WEEKS = 12

fun musclesState(history: History, choice: MuscleChoice, today: LocalDate): MusclesState {
    val monday = today.weekStart()
    val muscleWeeks = if (choice.lastFourWeeks) 4 else 1
    val sets = setsPerMuscleGroup(history.workouts, history.exercises, monday.minusWeeks(muscleWeeks - 1L), today, history.zone)
    val volumes = if (choice.bars == Bars.MENGE) history.workouts.groupingBy { it.date(history.zone).weekStart() }.fold(0.0) { sum, w -> sum + w.volumeKg(history.exercises) } else emptyMap()
    val visits = history.visitDays.groupingBy { it.weekStart() }.eachCount()
    val streak = history.streak(today)
    fun visitsSince(from: LocalDate) = "${history.visitDays.count { it in from..today }}"
    fun sickSince(from: LocalDate) = "${sickDays(history.sick, from, today)}"
    val month = today.withDayOfMonth(1)
    val year = today.withDayOfYear(1)
    return MusclesState(
        empty = history.workouts.isEmpty(),
        choice = choice,
        muscles = MuscleGroup.entries.map { MuscleRow(it, (sets[it] ?: 0.0) / muscleWeeks) }.sortedByDescending { it.sets },
        weeks = (WEEKS - 1 downTo 0).map { back ->
            val start = monday.minusWeeks(back.toLong())
            val value = if (choice.bars == Bars.MENGE) volumes[start] ?: 0.0 else (visits[start] ?: 0).toDouble()
            WeekBar(start, value, sickDays(history.sick, start, start.plusDays(6)) > 0)
        },
        goal = streak.goalThisWeek,
        facts = listOf(
            "Besuche dieser Monat" to visitsSince(month),
            "Besuche dieses Jahr" to visitsSince(year),
            "Serie" to plural(streak.weeks, "Woche", "Wochen"),
            "Kranktage dieser Monat" to sickSince(month),
            "Kranktage dieses Jahr" to sickSince(year),
        ),
    )
}

class MusclesViewModel(services: AppServices) : ViewModel() {
    private val choice = MutableStateFlow(MuscleChoice())

    val state: StateFlow<MusclesState?> = combine(services.data.history.filterNotNull(), choice, services.today, ::musclesState)
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun choose(change: (MuscleChoice) -> MuscleChoice) = choice.update(change)
}

@Composable
fun MusclesScreen(viewModel: MusclesViewModel = gymViewModel { MusclesViewModel(it) }) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    Screen {
        BackHeader("Muskeln")
        if (state == null) return@Screen
        if (state.empty) {
            Empty("Nach deinem ersten Training siehst du hier deinen Verlauf.")
            return@Screen
        }
        Section("Sätze pro Muskelgruppe", Modifier.layoutUp()) {
            Segmented(listOf(false to "Diese Woche", true to "Schnitt 4 Wochen"), state.choice.lastFourWeeks, { four -> viewModel.choose { it.copy(lastFourWeeks = four) } }, Modifier.padding(bottom = 10.dp))
            Panel { MuscleBars(state.muscles) }
        }
        Section("Pro Woche") {
            Segmented(listOf(Bars.BESUCHE to "Besuche", Bars.MENGE to "Menge"), state.choice.bars, { bars -> viewModel.choose { it.copy(bars = bars) } })
            Panel(Modifier.padding(top = Gym.shapes.panelGap)) {
                if (state.choice.bars == Bars.BESUCHE) WeekBars(state.weeks, "Besuche", { "${it.toInt()}" }, state.goal)
                else WeekBars(state.weeks, "Trainingsmenge", { formatDecimal(it / 1000) + " t" })
            }
        }
        Section("Zahlen") {
            RowList { for ((name, value) in state.facts) ListRow(name, minHeight = 52.dp) { Text(value, style = Gym.type.number) } }
        }
    }
}

/** Der erste Abschnitt rückt näher an den Titel. */
private fun Modifier.layoutUp(): Modifier = layout { measurable, constraints ->
    val up = 16.dp.roundToPx()
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height - up) { placeable.place(0, -up) }
}

@Composable
private fun MuscleBars(rows: List<MuscleRow>) {
    val colors = Gym.colors
    val top = maxOf(1.0, rows.maxOf { it.sets })
    val grown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(300, easing = Ease)) }
    for (row in rows) Row(Modifier.fillMaxWidth().heightIn(min = 28.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Text(row.group.nameDe, Modifier.width(84.dp), Gym.type.label.copy(fontWeight = FontWeight.Normal), maxLines = 1)
        val share = (row.sets / top * 0.8).toFloat()
        Row(
            Modifier.weight(1f).drawBehind {
                drawLine(colors.lineStrong, Offset.Zero, Offset(0f, size.height), 1.dp.toPx())
                val height = 12.dp.toPx()
                val y = (size.height - height) / 2
                val end = size.width * share * grown.value
                val corner = CornerRadius(minOf(4.dp.toPx(), end))
                if (end > 0) drawPath(Path().apply { addRoundRect(RoundRect(0f, y, end, y + height, topRightCornerRadius = corner, bottomRightCornerRadius = corner)) }, colors.level2)
            }.height(28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.shareOfWidth(share))
            Text(formatDecimal(row.sets), Modifier.padding(start = 8.dp), Gym.type.label)
        }
    }
}

private fun Modifier.shareOfWidth(share: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixedWidth((constraints.maxWidth * share).toInt()))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Zwölf Wochen als Säulen. Mit [goal] steht an jeder die Zahl und eine Linie zeigt das Ziel, sonst nur an der höchsten und der letzten. */
@Composable
internal fun WeekBars(weeks: List<WeekBar>, name: String, label: (Double) -> String, goal: Int? = null) {
    val colors = Gym.colors
    val measurer = rememberTextMeasurer(32)
    val quiet = Gym.type.tiny.copy(color = colors.muted)
    val strong = Gym.type.tiny.copy(color = colors.text, fontWeight = FontWeight.SemiBold)
    val most = weeks.maxOf { it.value }
    val top = maxOf(1.0, maxOf(most, goal?.toDouble() ?: 0.0))
    val spoken = "$name pro Woche, letzte zwölf Wochen: " + weeks.joinToString(", ") { label(it.value) }
    Spacer(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(168.dp).semantics { contentDescription = spoken }.drawWithCache {
            val floor = size.height - 28.dp.toPx()
            val full = floor - 26.dp.toPx()
            val goalText = measurer.measure("Ziel $goal", quiet)
            // Rechts bleibt Platz für das Ziel, damit es auf keiner Zahl steht.
            val right = if (goal != null) size.width - goalText.size.width - 6.dp.toPx() else size.width
            val step = right / weeks.size
            val gap = 3.dp.toPx()
            val values = weeks.mapIndexed { i, week ->
                val shown = if (goal != null) week.value > 0 else i == weeks.lastIndex || week.value == most && most > 0
                if (shown) measurer.measure(label(week.value), strong) else null
            }
            val months = weeks.mapIndexedNotNull { i, week ->
                val month = YearMonth.from(week.monday)
                if (i > 0 && YearMonth.from(weeks[i - 1].monday) == month) null else i to measurer.measure(month.shortNameDe, quiet)
            }.let { all -> if (all.size > 1 && all[1].first == 1) all.drop(1) else all }
            onDrawBehind {
                weeks.forEachIndexed { i, week ->
                    val x = i * step + gap
                    val width = step - 2 * gap
                    if (week.sick) hatch(Offset(x, floor - full), Size(width, full), colors.muted, 0.3f)
                    val height = (week.value / top * full).toFloat()
                    drawRect(if (i == weeks.lastIndex) colors.accentEdge else colors.level2, Offset(x, floor - height), Size(width, height))
                }
                drawLine(colors.steel, Offset(0f, floor), Offset(right, floor), 2.dp.toPx())
                if (goal != null) {
                    val y = floor - (goal / top * full).toFloat()
                    drawLine(colors.line, Offset(0f, y), Offset(right, y), 2.dp.toPx())
                    drawText(goalText, topLeft = Offset(size.width - goalText.size.width, y - goalText.size.height / 2f))
                }
                values.forEachIndexed { i, text ->
                    if (text == null) return@forEachIndexed
                    val x = (i * step + step / 2 - text.size.width / 2f).coerceIn(0f, right - text.size.width)
                    drawText(text, topLeft = Offset(x, floor - (weeks[i].value / top * full).toFloat() - text.size.height - 1.dp.toPx()))
                }
                for ((i, text) in months) drawText(text, topLeft = Offset(i * step + gap, floor + 7.dp.toPx()))
            }
        },
    )
}
