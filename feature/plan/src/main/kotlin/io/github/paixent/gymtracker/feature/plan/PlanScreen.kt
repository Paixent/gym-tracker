package io.github.paixent.gymtracker.feature.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanMode
import io.github.paixent.gymtracker.core.model.PlanTemplate
import io.github.paixent.gymtracker.core.model.WEEKDAYS_SHORT
import io.github.paixent.gymtracker.core.model.cycleAt
import io.github.paixent.gymtracker.core.model.day
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.rhythmText
import io.github.paixent.gymtracker.core.model.shortDayName
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Card
import io.github.paixent.gymtracker.core.ui.ChoiceRow
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.ScreenTitle
import io.github.paixent.gymtracker.core.ui.SectionTitle
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.bleed
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.tap
import java.time.LocalDate

@Composable
fun PlanScreen(viewModel: PlanViewModel = gymViewModel { PlanViewModel(it) }) {
    val navigator = LocalNavigator.current
    val scroll = rememberScrollState()
    LaunchedEffect(navigator) { navigator.reselected.collect { if (it == Tab.PLAN) scroll.animateScrollTo(0) } }
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val plan = state.active
    var choosing by rememberSaveable { mutableStateOf(false) }

    Screen(scroll = scroll) {
        if (plan == null) {
            ScreenTitle("Plan")
            Muted(
                "Wähl einen Split. Er gibt nur die Tage und den Rhythmus vor, die Übungen trägst du selbst ein. Alles lässt sich später ändern.",
                Modifier.padding(top = 6.dp, bottom = 16.dp),
                Gym.type.body,
            )
            Templates(state.today, viewModel::create)
            RowList(Modifier.padding(top = 28.dp)) { ListRow("Alle Übungen", "Suchen, mit Bildern und Anleitung", onTap = { navigator.open(Route.Exercises) }) }
            return@Screen
        }
        Row(Modifier.fillMaxWidth().offset(y = (-4).dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(shrinkTo = 0.985f) { choosing = true }.semantics(mergeDescendants = true) { contentDescription = "${plan.name}, Plan wechseln" }.heightIn(min = 48.dp),
                Arrangement.spacedBy(6.dp),
                Alignment.CenterVertically,
            ) {
                ScreenTitle(plan.name, Modifier.weight(1f, fill = false))
                Icon(GymIcon.RUNTER, size = 22.dp, color = Gym.colors.muted)
            }
            IconButton(GymIcon.SUCHE, "Alle Übungen", { navigator.open(Route.Exercises) }, Modifier.offset(x = 12.dp))
        }
        Card(Modifier.padding(top = 6.dp).semantics { contentDescription = "Rhythmus ändern" }, onTap = { navigator.open(Route.Rhythm) }) {
            CardHead("Rhythmus", if (plan.mode == PlanMode.WOCHE) "Feste Wochentage" else "Im Wechsel")
            Rhythm(plan, state.today)
        }
        Column(Modifier.padding(top = 10.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
            for (day in plan.days) Card(onTap = { navigator.open(Route.PlanDay(plan.id, day.id)) }) {
                CardHead(day.name, plural(day.exercises.sumOf { it.sets }, "Satz", "Sätze"))
                Muted(day.exerciseNames(state), Modifier.padding(top = 4.dp))
            }
        }
        GymButton("Tag hinzufügen", { viewModel.addDay(plan.id) { navigator.open(Route.PlanDay(plan.id, it)) } }, icon = GymIcon.PLUS)
    }
    if (choosing && plan != null) ChoosePlanSheet(state.plans, plan, viewModel) { choosing = false }
}

private fun PlanDay.exerciseNames(state: PlanState): String =
    if (exercises.isEmpty()) "Noch leer. Tipp hier und füg Übungen hinzu." else exercises.joinToString(", ") { state.exercises[it.exerciseId].name }

@Composable
private fun CardHead(title: String, about: String) {
    SplitRow {
        SectionTitle(title, Modifier.weight(1f))
        Muted(about, Modifier.padding(start = 12.dp), maxLines = 1)
        Icon(GymIcon.RECHTS, Modifier.padding(start = 2.dp).offset(x = 4.dp), 18.dp, color = Gym.colors.steel)
    }
}

/** Der Rhythmus als Reihe von Feldern, heute hervorgehoben. */
@Composable
private fun Rhythm(plan: Plan, today: LocalDate) {
    val colors = Gym.colors
    if (plan.mode == PlanMode.WOCHE) {
        val now = today.dayOfWeek.value - 1
        Row(Modifier.padding(top = 10.dp).bleed(8.dp), Arrangement.spacedBy(2.dp)) {
            plan.week.forEachIndexed { i, id ->
                val day = plan.day(id)
                val ink = if (i == now) colors.onAccent else if (day == null) colors.muted else colors.text
                Column(
                    Modifier.weight(1f).frame(if (i == now) colors.accent else Color.Transparent, corner = 8.dp).padding(top = 4.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(WEEKDAYS_SHORT[i], style = Gym.type.tiny, color = if (i == now) ink else colors.muted)
                    Text(day?.let { shortDayName(it.name) } ?: "–", style = Gym.type.tinyStrong, color = ink, align = TextAlign.Center, maxLines = 1)
                }
            }
        }
        return
    }
    val now = plan.cycleAt(today)
    FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        plan.cycle.forEachIndexed { i, id ->
            val day = plan.day(id)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    day?.name ?: "Pause",
                    Modifier.frame(if (i == now) colors.accent else Color.Transparent, if (i == now) Color.Unspecified else colors.lineStrong, 16.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                    Gym.type.smallStrong,
                    if (i == now) colors.onAccent else if (day == null) colors.muted else colors.text,
                )
                if (i < plan.cycle.lastIndex) Icon(GymIcon.RECHTS, size = 14.dp, color = colors.steel)
            }
        }
    }
}

// ---------------------------------------------------------------- Vorlagen

@Composable
fun PlanTemplatesScreen(viewModel: PlanViewModel = gymViewModel { PlanViewModel(it) }) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    Screen {
        BackHeader("Neuer Plan")
        Muted("Ein Split gibt nur die Tage und den Rhythmus vor. Die Übungen trägst du selbst ein.", Modifier.padding(top = 4.dp, bottom = 14.dp), Gym.type.body)
        if (state != null) Templates(state.today, viewModel::create)
    }
}

@Composable
private fun Templates(today: LocalDate, onCreate: (PlanTemplate, () -> Unit) -> Unit) {
    val navigator = LocalNavigator.current
    RowList {
        for (template in PlanTemplate.entries) ListRow(template.nameDe, template.about(today), onTap = {
            onCreate(template) {
                navigator.go(Tab.PLAN)
                navigator.toast("Plan angelegt. Füll jetzt die Tage mit Übungen.")
            }
        })
    }
}

/** „Torso, Limbs, Pause im Wechsel“ oder „Mo Upper, Di Lower, …“ */
internal fun PlanTemplate.about(today: LocalDate): String {
    if (this == PlanTemplate.EIGEN) return "Leer anfangen und alles selbst bauen"
    val plan = create(today)
    if (plan.mode == PlanMode.WECHSEL) return "${plan.rhythmText()} im Wechsel"
    return plan.week.mapIndexedNotNull { i, id -> plan.day(id)?.let { "${WEEKDAYS_SHORT[i]} ${it.name}" } }.joinToString(", ")
}

// ---------------------------------------------------------------- Pläne wechseln

@Composable
private fun ChoosePlanSheet(plans: List<Plan>, active: Plan, viewModel: PlanViewModel, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    var deleting by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable(active.id) { mutableStateOf(active.name) }
    GymSheet(
        onClose,
        "Deine Pläne",
        foot = {
            ButtonPair {
                GymButton("Plan löschen", { deleting = true }, Modifier.weight(1f), size = ButtonSize.SMALL)
                GymButton("Neuer Plan", { onClose(); navigator.open(Route.PlanTemplates) }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL, icon = GymIcon.PLUS)
            }
        },
    ) {
        RowList {
            for (plan in plans) ChoiceRow(plan.name, plan.id == active.id, { viewModel.activate(plan.id); onClose() }, plan.rhythmText())
        }
        GymField(name, { name = it; viewModel.rename(active.id, it) }, "Name von diesem Plan", Modifier.padding(top = 16.dp), maxLength = 40, onSheet = true)
    }
    if (deleting) ConfirmSheet(
        "Plan löschen?",
        "„${active.name}“ verschwindet mit allen Tagen. Deine alten Trainings bleiben.",
        onClose = { deleting = false },
        onDelete = {
            viewModel.delete(active.id)
            onClose()
            navigator.toast("Plan gelöscht")
        },
    )
}

@Composable
internal fun ConfirmSheet(title: String, text: String, onClose: () -> Unit, onDelete: () -> Unit) {
    GymSheet(
        onClose,
        title,
        foot = {
            ButtonPair {
                GymButton("Behalten", onClose, Modifier.weight(1f), size = ButtonSize.SMALL)
                GymButton("Löschen", { onClose(); onDelete() }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
            }
        },
    ) { Text(text) }
}
