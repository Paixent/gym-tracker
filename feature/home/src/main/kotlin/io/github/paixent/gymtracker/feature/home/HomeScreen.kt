package io.github.paixent.gymtracker.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.DueIntake
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.PlanMode
import io.github.paixent.gymtracker.core.model.WEEKDAYS_SHORT
import io.github.paixent.gymtracker.core.model.formatDistance
import io.github.paixent.gymtracker.core.model.formatTime
import io.github.paixent.gymtracker.core.model.formatVolume
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.weekdayName
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Card
import io.github.paixent.gymtracker.core.ui.CheckButton
import io.github.paixent.gymtracker.core.ui.ExerciseThumb
import io.github.paixent.gymtracker.core.ui.GoalBar
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.PlateCell
import io.github.paixent.gymtracker.core.ui.PlateMark
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.SectionTitle
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.core.ui.TabHeader
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.bleed
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.lineAbove
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.tap
import io.github.paixent.gymtracker.core.ui.toPlate
import java.time.ZoneId

@Composable
fun HomeScreen(viewModel: HomeViewModel = gymViewModel { HomeViewModel(it) }) {
    val navigator = LocalNavigator.current
    val scroll = rememberScrollState()
    LaunchedEffect(navigator) { navigator.reselected.collect { if (it == Tab.HEUTE) scroll.animateScrollTo(0) } }
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    var choosing by rememberSaveable { mutableStateOf(false) }
    val start = { day: PlanDay? -> viewModel.start(day) { navigator.open(Route.Training) } }

    Screen(scroll = scroll) {
        TabHeader(state.today.weekdayName) {
            IconButton(GymIcon.ZAHNRAD, "Einstellungen", { navigator.open(Route.Settings) }, size = 26.dp)
        }
        WeekStrip(state.week) { navigator.show(Overlay.Day(it.date.toEpochDay())) }
        TodayCard(
            state,
            onStart = { start(state.dueDay) },
            onFree = { start(null) },
            onChoose = { choosing = true },
            onHealthy = viewModel::healthyAgain,
        )
        Supplements(state, viewModel::take)
        LinkRow("Ausdauer", cardioText(state)) { navigator.open(Route.Cardio) }
        ThisWeek(state)
    }
    if (choosing) ChooseDaySheet(
        state,
        onClose = { choosing = false },
        onDay = { choosing = false; start(it) },
        onPause = { choosing = false; viewModel.pauseToday() },
    )
}

@Composable
private fun WeekStrip(week: List<WeekCell>, onTap: (WeekCell) -> Unit) {
    val colors = Gym.colors
    Row(Modifier.padding(top = 6.dp, bottom = 16.dp).bleed(6.dp), Arrangement.spacedBy(2.dp)) {
        week.forEachIndexed { i, cell ->
            Column(
                Modifier.weight(1f).tap(shrinkTo = 0.92f) { onTap(cell) }.clearAndSetSemantics { contentDescription = cell.spoken }
                    .then(if (cell.today) Modifier.frame(colors.surfaceHigh, corner = Gym.shapes.row) else Modifier)
                    .heightIn(min = 76.dp).padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(WEEKDAYS_SHORT[i], style = if (cell.today) Gym.type.tinyStrong else Gym.type.tiny, color = if (cell.today) colors.text else colors.muted)
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    val plate = cell.state?.toPlate()
                    if (plate != null) PlateCell(plate, Modifier.offset(y = (-2).dp))
                    cell.text?.let { Text(it, style = if (it == "Pause") Gym.type.tiny else Gym.type.tinyStrong, color = if (it == "Pause") colors.steel else colors.text, maxLines = 1) }
                }
            }
        }
    }
}

@Composable
private fun TodayCard(state: HomeState, onStart: () -> Unit, onFree: () -> Unit, onChoose: () -> Unit, onHealthy: () -> Unit) {
    val navigator = LocalNavigator.current
    Card {
        when (val card = state.card) {
            is TodayCard.Running -> {
                CardTitle("Läuft gerade", card.title, "${card.done} von ${plural(card.sets, "Satz", "Sätzen")} geschafft")
                MainButton("Zum Training") { navigator.open(Route.Training) }
            }
            is TodayCard.Done -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        CardTitle("Heute geschafft", card.workout.title, "${plural(card.minutes, "Minute", "Minuten")}, ${plural(card.workout.doneSets, "Satz", "Sätze")}, ${formatVolume(card.volumeKg)}")
                    }
                    card.state.toPlate()?.let { PlateMark(it, Modifier.padding(6.dp), 1.5f) }
                }
                card.next?.let { Muted(it.whenText(state.today), Modifier.padding(top = 10.dp).fillMaxWidth().lineAbove(Gym.colors.line).padding(top = 10.dp), Gym.type.body) }
                GymButton("Ansehen", { navigator.show(Overlay.Day(state.today.toEpochDay())) }, Modifier.padding(top = 14.dp))
            }
            TodayCard.NoPlan -> {
                CardTitle(null, "Noch kein Plan", "Such dir einen Split aus oder bau deinen eigenen. Dann steht hier jeden Tag, was dran ist.")
                MainButton("Plan anlegen") { navigator.open(Route.PlanTemplates) }
                GymButton("Ohne Plan trainieren", onFree, Modifier.padding(top = 8.dp))
            }
            TodayCard.Sick -> {
                CardTitle(null, "Gute Besserung", "Du bist krank eingetragen. Deine Serie pausiert, der Plan wartet auf dich.")
                GymButton("Ich bin wieder fit", onHealthy, Modifier.padding(top = 14.dp))
            }
            is TodayCard.Pause -> {
                CardTitle(card.plan, "Heute ist Pause", card.next?.whenText(state.today))
                GymButton("Trotzdem trainieren", onChoose, Modifier.padding(top = 14.dp))
            }
            is TodayCard.Training -> TrainingCard(card, onStart, onChoose) { navigator.show(Overlay.Sick(state.today.toEpochDay())) }
        }
    }
}

@Composable
private fun ColumnScope.TrainingCard(card: TodayCard.Training, onStart: () -> Unit, onChoose: () -> Unit, onSick: () -> Unit) {
    val navigator = LocalNavigator.current
    val day = card.day
    val edit = { navigator.open(Route.PlanDay(card.planId, day.id)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            val about = if (day.exercises.isEmpty()) "Noch keine Übungen eingetragen" else
                "${plural(day.exercises.size, "Übung", "Übungen")}, ${plural(day.setCount, "Satz", "Sätze")}, etwa ${card.minutes} Minuten"
            CardTitle(card.plan, day.name, about)
        }
        IconButton(GymIcon.STIFT, "${day.name} bearbeiten", edit, Modifier.offset(x = 10.dp, y = (-8).dp), 22.dp, Gym.colors.muted)
    }
    if (day.exercises.isEmpty()) {
        MainButton("Übungen eintragen", edit)
        GymButton("Ich bin im Gym", onStart, Modifier.padding(top = 8.dp))
    } else {
        Column(Modifier.padding(top = 10.dp)) { for (planned in day.exercises) ExerciseLine(planned, card.exercises[planned.exerciseId]) }
        MainButton("Ich bin im Gym", onStart)
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).offset(y = 10.dp)) {
        QuietButton(GymIcon.TAUSCHEN, "Anderer Tag", onChoose, Modifier.weight(1f))
        QuietButton(GymIcon.PLUS, "Krank", onSick, Modifier.weight(1f))
    }
}

internal val PlanDay.setCount: Int get() = exercises.sumOf { it.sets }

@Composable
private fun ExerciseLine(planned: PlanExercise, exercise: Exercise?) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (Gym.compact) 44.dp else 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        ExerciseThumb(exercise, 40.dp, background = Gym.colors.surfaceHigh)
        Text(exercise.name, Modifier.weight(1f), Gym.type.body)
        Muted("${planned.sets} × ${planned.repsText()}", maxLines = 1)
    }
}

@Composable
private fun CardTitle(above: String?, title: String, below: String?) {
    if (above != null) Muted(above)
    Text(title, Modifier.padding(vertical = 2.dp), Gym.type.hero)
    if (below != null) Muted(below, style = Gym.type.body)
}

@Composable
private fun MainButton(label: String, onTap: () -> Unit) =
    GymButton(label, onTap, Modifier.padding(top = 14.dp), accent = true, size = ButtonSize.MAIN)

@Composable
private fun QuietButton(icon: GymIcon, label: String, onTap: () -> Unit, modifier: Modifier) {
    val muted = Gym.colors.muted
    Row(modifier.tap(onTap = onTap).heightIn(min = 48.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Icon(icon, size = 20.dp, color = muted)
        Text(label, style = Gym.type.label, color = muted)
    }
}

/** Überschrift, die weiterführt, rechts der Stand. */
@Composable
private fun LinkRow(title: String, status: String, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Gym.shapes.sectionTop).tap(shrinkTo = 0.985f, onTap = onTap).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title)
        Muted(status, Modifier.weight(1f).padding(start = 12.dp), align = TextAlign.End, maxLines = 1)
        Icon(GymIcon.RECHTS, Modifier.padding(start = 4.dp).offset(x = 4.dp), 20.dp, color = Gym.colors.steel)
    }
}

/** „12,4 km diese Woche“ */
internal fun cardioText(state: HomeState): String = when {
    !state.hasCardio -> "Eintragen"
    state.cardio.count == 0 -> "Diese Woche nichts"
    state.cardio.meters > 0 -> "${formatDistance(state.cardio.meters)} diese Woche"
    else -> "${state.cardio.count} mal diese Woche"
}

@Composable
private fun Supplements(state: HomeState, onTake: (DueIntake) -> Unit) {
    val navigator = LocalNavigator.current
    val open = { navigator.open(Route.Supplements) }
    val status = when {
        state.intakes.isEmpty() -> if (state.hasSupplements) "Heute nichts" else "Eintragen"
        state.intakes.all { it.status == IntakeStatus.GENOMMEN } -> "Alles genommen"
        else -> "${state.intakes.count { it.status == IntakeStatus.GENOMMEN }} von ${state.intakes.size} genommen"
    }
    LinkRow("Supplements", status, open)
    if (state.shownIntakes.isNotEmpty()) RowList {
        for (intake in state.shownIntakes) {
            val taken = intake.status == IntakeStatus.GENOMMEN
            val at = state.takenAt[intake.key]?.atZone(ZoneId.systemDefault())?.toLocalTime()
            ListRow(
                intake.supplement.name,
                if (taken && at != null) "${intake.supplement.amount}, genommen um ${formatTime(at)}" else "${intake.supplement.amount} um ${formatTime(intake.key.time)}",
                onTap = open,
                arrow = false,
            ) { CheckButton(taken, "${intake.supplement.name} genommen", { onTake(intake) }) }
        }
    }
}

@Composable
private fun ThisWeek(state: HomeState) {
    Column(Modifier.padding(top = Gym.shapes.sectionTop)) {
        SplitRow(Modifier.padding(bottom = Gym.shapes.sectionGap).semantics(mergeDescendants = true) {}) {
            SectionTitle("Diese Woche")
            Muted("${state.streak.visitsThisWeek} von ${plural(state.streak.goalThisWeek, "Besuch", "Besuchen")}")
        }
        Panel {
            GoalBar(state.streak.visitsThisWeek, state.streak.goalThisWeek)
            if (state.streak.weeks > 0) Muted("${plural(state.streak.weeks, "Woche", "Wochen")} in Folge geschafft", Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun ChooseDaySheet(state: HomeState, onClose: () -> Unit, onDay: (PlanDay?) -> Unit, onPause: () -> Unit) {
    val plan = state.plan ?: return onClose()
    val rotating = plan.mode == PlanMode.WECHSEL
    GymSheet(
        onClose,
        "Was trainierst du?",
        if (rotating) "Der Plan macht danach mit dem nächsten Tag weiter." else "Die festen Tage bleiben, wie sie sind.",
    ) {
        RowList {
            for (day in plan.days) {
                val due = if (day.id == state.dueDay?.id) "Heute dran, " else ""
                ListRow(day.name, due + plural(day.exercises.size, "Übung", "Übungen"), onTap = { onDay(day) })
            }
            ListRow("Freies Training", "Ohne Plan, Übungen unterwegs wählen", onTap = { onDay(null) })
            if (state.dueDay != null && rotating && null in plan.cycle) ListRow("Heute lieber Pause", "Der Plan rückt um einen Tag weiter", onTap = onPause)
        }
    }
}
