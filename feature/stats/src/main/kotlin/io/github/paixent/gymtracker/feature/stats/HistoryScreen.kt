package io.github.paixent.gymtracker.feature.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.CalendarDay
import io.github.paixent.gymtracker.core.model.CalendarMonth
import io.github.paixent.gymtracker.core.model.DayState
import io.github.paixent.gymtracker.core.model.WEEKDAYS_SHORT
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.Card
import io.github.paixent.gymtracker.core.ui.Ease
import io.github.paixent.gymtracker.core.ui.Figure
import io.github.paixent.gymtracker.core.ui.Figures
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.Plate
import io.github.paixent.gymtracker.core.ui.PlateCell
import io.github.paixent.gymtracker.core.ui.PlateMark
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.SectionTitle
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.core.ui.TabHeader
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TextButton
import io.github.paixent.gymtracker.core.ui.bleed
import io.github.paixent.gymtracker.core.ui.drawPlate
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.tap
import io.github.paixent.gymtracker.core.ui.toPlate
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

private const val FIRST_RECENT = 5
private const val MORE_RECENT = 15

class HistoryViewModel(services: AppServices) : ViewModel() {
    private val month = MutableStateFlow<YearMonth?>(null)
    private val recentCount = MutableStateFlow(FIRST_RECENT)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val achievements = services.today.flatMapLatest { services.data.achievements.observe(it) }

    val state: StateFlow<HistoryState?> = combine(services.data.history.filterNotNull(), month, services.today, achievements, recentCount) { history, month, today, achievements, recent ->
        historyState(history, month ?: YearMonth.from(today), today, achievements, recent)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun move(by: Long) {
        val state = state.value ?: return
        val now = YearMonth.from(state.today)
        val to = state.month.month.plusMonths(by)
        // Beim laufenden Monat null, damit er an Neujahr von selbst weiterspringt.
        if (if (by < 0) state.canGoBack else state.canGoForward) month.value = to.takeIf { it != now }
    }

    fun showMore() = recentCount.update { it + MORE_RECENT }
}

@Composable
fun HistoryScreen(viewModel: HistoryViewModel = gymViewModel { HistoryViewModel(it) }) {
    val navigator = LocalNavigator.current
    val scroll = rememberScrollState()
    LaunchedEffect(navigator) { navigator.reselected.collect { if (it == Tab.VERLAUF) scroll.animateScrollTo(0) } }
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return

    Screen(scroll = scroll) {
        TabHeader(state.title) {
            IconButton(GymIcon.LINKS, "Voriger Monat", { viewModel.move(-1) }, color = if (state.canGoBack) Gym.colors.text else Gym.colors.lineStrong)
            IconButton(GymIcon.RECHTS, "Nächster Monat", { viewModel.move(1) }, color = if (state.canGoForward) Gym.colors.text else Gym.colors.lineStrong)
        }
        Panel {
            Calendar(state.month, state.today) { navigator.show(Overlay.Day(it.toEpochDay())) }
            Legend()
        }
        Figures(
            listOf(
                Figure("${state.visits}", if (state.visits == 1) "Besuch" else "Besuche"),
                Figure("${state.weeksInRow}", if (state.weeksInRow == 1) "Woche in Folge" else "Wochen in Folge"),
                Figure("${state.sickDays}", if (state.sickDays == 1) "Tag krank" else "Tage krank"),
            ),
            Modifier.padding(top = 16.dp, bottom = 18.dp),
        )
        Tiles {
            Tile(GymIcon.VERLAUF, "Kraft", "Gewichte und Rekorde") { navigator.open(Route.Strength) }
            Tile(GymIcon.HANTEL, "Muskeln", "Sätze und Menge") { navigator.open(Route.Muscles) }
        }
        Tiles(Modifier.padding(top = 10.dp)) {
            Tile(GymIcon.SCHUH, "Ausdauer", "Läufe und Radtouren") { navigator.open(Route.Cardio) }
            Tile(GymIcon.WAAGE, "Körpergewicht", "Werte und Kurve") { navigator.open(Route.Body) }
        }
        Tiles(Modifier.padding(top = 10.dp)) {
            Tile(GymIcon.ORDEN, "Erfolge", "${state.earned} von ${state.achievements}") { navigator.open(Route.Achievements) }
            Tile(GymIcon.ORT, "Meine Gyms", if (state.gyms == 0) "Noch keins" else plural(state.gyms, "Gym", "Gyms")) { navigator.open(Route.Places) }
        }
        Recent(state, viewModel::showMore) { navigator.show(Overlay.Day(it.date.toEpochDay())) }
    }
}

@Composable
private fun ColumnScope.Recent(state: HistoryState, onMore: () -> Unit, onTap: (RecentWorkout) -> Unit) {
    if (state.recent.isEmpty()) {
        Empty("Nach deinem ersten Training füllt sich der Kalender.")
        return
    }
    Section("Letzte Trainings") {
        RowList {
            for (workout in state.recent) ListRow(workout.title, workout.sub, onTap = { onTap(workout) }, leading = {
                PlateCell(workout.state.toPlate() ?: Plate.LEICHT, Modifier.offset(x = (-6).dp))
            })
        }
    }
    if (state.hasMore) TextButton("Mehr zeigen", onMore, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
}

/** Hinweis, solange es noch nichts zu zeigen gibt. */
@Composable
internal fun Empty(text: String) = Muted(text, Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp), Gym.type.body, TextAlign.Center)

// ---------------------------------------------------------------- Kalender

/** So lange baut sich beim ersten Öffnen eine Scheibe auf, die nächste beginnt jeweils kurz danach. */
private const val BUILD_MILLIS = 220
private const val BUILD_STAGGER_MILLIS = 9
private const val BUILD_TOTAL_MILLIS = BUILD_MILLIS + 31 * BUILD_STAGGER_MILLIS

@Composable
private fun Calendar(month: CalendarMonth, today: LocalDate, onTap: (LocalDate) -> Unit) {
    var built by rememberSaveable { mutableStateOf(false) }
    val build = remember { Animatable(if (built) BUILD_TOTAL_MILLIS.toFloat() else 0f) }
    LaunchedEffect(Unit) {
        build.animateTo(BUILD_TOTAL_MILLIS.toFloat(), tween(BUILD_TOTAL_MILLIS, easing = { it }))
        built = true
    }
    // Der neue Monat rückt aus der Richtung herein, in die man geblättert hat.
    val slide = remember { Animatable(0f) }
    val before = remember { arrayOf(month.month) }
    if (before[0] != month.month) LaunchedEffect(month.month) {
        slide.snapTo(if (month.month > before[0]) 1f else -1f)
        before[0] = month.month
        slide.animateTo(0f, tween(180, easing = Ease))
    }
    val colors = Gym.colors
    Column(
        Modifier.padding(top = 8.dp).bleed(6.dp).graphicsLayer {
            translationX = slide.value * 28.dp.toPx()
            alpha = 1f - kotlin.math.abs(slide.value)
        },
    ) {
        Row(Modifier.height(24.dp)) {
            for ((i, name) in WEEKDAYS_SHORT.withIndex()) {
                val now = i == today.dayOfWeek.value - 1 && YearMonth.from(today) == month.month
                Text(name, Modifier.weight(1f), if (now) Gym.type.tinyStrong else Gym.type.tiny, if (now) colors.text else colors.muted, TextAlign.Center)
            }
        }
        for (week in month.weeks) Row {
            for (day in week) DayCell(day, today, { ((build.value - day.date.dayOfMonth * BUILD_STAGGER_MILLIS) / BUILD_MILLIS).coerceIn(0f, 1f) }) { onTap(day.date) }
        }
    }
}

@Composable
private fun RowScope.DayCell(day: CalendarDay, today: LocalDate, built: () -> Float, onTap: () -> Unit) {
    val colors = Gym.colors
    val cell = Modifier.weight(1f).height(48.dp)
    val number = "${day.date.dayOfMonth}"
    when {
        !day.inMonth -> Box(cell)
        day.date > today && day.state == DayState.FUTURE -> Box(cell, contentAlignment = Alignment.Center) { Text(number, style = Gym.type.small, color = colors.steel) }
        else -> {
            val isToday = day.date == today
            val plate = day.state.toPlate().takeUnless { isToday && it == Plate.RUHETAG }
            Box(
                cell.tap(shrinkTo = 0.88f, onTap = onTap)
                    .clearAndSetSemantics {
                        contentDescription = spoken(day, today)
                        onClick("Tag öffnen") { onTap(); true }
                    }
                    .drawBehind {
                        if (plate != null) {
                            if (isToday) mark(48.dp.toPx(), colors.steel)
                            drawPlate(plate, colors, center, 0.3f + 0.7f * Ease.transform(built()))
                        } else {
                            val side = 32.5.dp.toPx()
                            drawRoundRect(colors.text, Offset(center.x - side / 2, center.y - side / 2), Size(side, side), CornerRadius(8.dp.toPx()), Stroke(1.5.dp.toPx()))
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { if (plate == null) Text(number, style = Gym.type.item) }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.mark(side: Float, color: androidx.compose.ui.graphics.Color) {
    val line = 1.5.dp.toPx()
    drawRoundRect(color, Offset(center.x - side / 2 + line / 2, line / 2), Size(side - line, size.height - line), CornerRadius(10.dp.toPx()), Stroke(line))
}

private fun spoken(day: CalendarDay, today: LocalDate): String {
    val what = when (day.state) {
        DayState.LIGHT -> "leichtes Training"
        DayState.MEDIUM -> "mittleres Training"
        DayState.HARD -> "schweres Training"
        DayState.ACTIVE -> "Ausdauer"
        DayState.SICK -> "krank"
        DayState.REST, DayState.FUTURE -> "kein Training"
    }
    return formatDay(day.date) + (if (day.date == today) ", heute, " else ", ") + what
}

@Composable
private fun Legend() {
    FlowRow(Modifier.padding(top = 8.dp).heightIn(min = 28.dp), Arrangement.spacedBy(18.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        for ((plate, scale, name) in LEGEND) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            PlateMark(plate, scale = scale)
            Muted(name, style = Gym.type.tiny)
        }
    }
}

private val LEGEND = listOf(
    Triple(Plate.LEICHT, 0.7f, "Leicht"),
    Triple(Plate.MITTEL, 0.7f, "Mittel"),
    Triple(Plate.SCHWER, 0.6f, "Schwer"),
    Triple(Plate.AKTIV, 0.75f, "Ausdauer"),
    Triple(Plate.KRANK, 0.8f, "Krank"),
)

// ---------------------------------------------------------------- Kacheln

@Composable
private fun Tiles(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp), content = content)

@Composable
private fun RowScope.Tile(icon: GymIcon, name: String, sub: String, onTap: () -> Unit) {
    Card(Modifier.weight(1f).fillMaxHeight(), onTap, 14.dp) {
        Icon(icon, Modifier.padding(bottom = 8.dp), color = Gym.colors.accentEdge)
        SectionTitle(name)
        Muted(sub)
    }
}
