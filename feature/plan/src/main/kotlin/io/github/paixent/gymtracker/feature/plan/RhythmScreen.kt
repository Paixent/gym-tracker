package io.github.paixent.gymtracker.feature.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.MissedRule
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanMode
import io.github.paixent.gymtracker.core.model.WEEKDAYS_SHORT
import io.github.paixent.gymtracker.core.model.cycleAt
import io.github.paixent.gymtracker.core.model.day
import io.github.paixent.gymtracker.core.model.dueOn
import io.github.paixent.gymtracker.core.model.formatDayWithWeekday
import io.github.paixent.gymtracker.core.model.shortDayName
import io.github.paixent.gymtracker.core.model.weekStart
import io.github.paixent.gymtracker.core.model.weekdayName
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ChoiceRow
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.PlainRow
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Segmented
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TextButton
import io.github.paixent.gymtracker.core.ui.bleed
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.tap
import java.time.LocalDate

@Composable
fun RhythmScreen(viewModel: PlanViewModel = gymViewModel { PlanViewModel(it) }) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val plan = state?.active
    var weekday by rememberSaveable { mutableStateOf<Int?>(null) }
    Screen {
        BackHeader("Rhythmus")
        if (plan == null) return@Screen
        val fixed = plan.mode == PlanMode.WOCHE
        Segmented(listOf(PlanMode.WECHSEL to "Im Wechsel", PlanMode.WOCHE to "Feste Wochentage"), plan.mode, { viewModel.setMode(plan.id, it) }, Modifier.padding(top = 8.dp))
        Muted(
            if (fixed) "Jeder Wochentag hat seinen festen Platz, zum Beispiel montags immer Torso."
            else "Die Reihe läuft immer weiter, egal welcher Wochentag ist. Ist heute etwas anderes dran, tipp dort auf „Heute“.",
            Modifier.padding(top = 10.dp, bottom = 12.dp),
        )
        if (fixed) RowList {
            plan.week.forEachIndexed { i, id ->
                val day = plan.day(id)
                ListRow(weekdayName(i), onTap = { weekday = i }) { Text(day?.name ?: "Pause", style = Gym.type.item, color = if (day == null) Gym.colors.muted else Color.Unspecified) }
            }
        } else {
            Cycle(plan, state.today, viewModel)
            Section("Wenn du ein Training auslässt") {
                Segmented(listOf(MissedRule.WARTEN to "Plan wartet", MissedRule.WEITER to "Plan läuft weiter"), plan.missed, { viewModel.setMissedRule(plan.id, it) })
                Muted(
                    if (plan.missed == MissedRule.WARTEN) "Das Training bleibt dran, bis du es gemacht hast." else "Am nächsten Tag kommt das Nächste, das Ausgelassene fällt weg.",
                    Modifier.padding(top = 8.dp),
                )
            }
        }
        Section("So sieht es aus") { Panel { Preview(plan, state.today) } }
    }
    val index = weekday
    if (index != null && plan != null) WeekdaySheet(plan, index, { viewModel.setWeekday(plan.id, index, it) }) { weekday = null }
}

@Composable
private fun Cycle(plan: Plan, today: LocalDate, viewModel: PlanViewModel) {
    val navigator = LocalNavigator.current
    val colors = Gym.colors
    val now = plan.cycleAt(today)
    RowList {
        plan.cycle.forEachIndexed { i, id ->
            val name = plan.day(id)?.name ?: "Pause"
            PlainRow {
                Muted("${i + 1}", Modifier.width(24.dp), Gym.type.body)
                val label = @Composable { modifier: Modifier -> Text(name, modifier, Gym.type.item, if (id == null) colors.muted else Color.Unspecified) }
                val start = @Composable {
                    if (i == now) Text("heute", Modifier.frame(colors.accent, corner = 12.dp).padding(horizontal = 10.dp, vertical = 3.dp), Gym.type.tinyStrong, colors.onAccent)
                    else TextButton("Heute", { viewModel.startTodayAt(plan.id, i) }, if (Gym.shapes.stacked) Modifier.offset(x = (-10).dp) else Modifier, spoken = "$name soll heute dran sein", style = Gym.type.smallStrong)
                }
                if (Gym.shapes.stacked) Column(Modifier.weight(1f).padding(vertical = 10.dp)) { label(Modifier); start() }
                else { label(Modifier.weight(1f)); start() }
                if (i > 0) IconButton(GymIcon.HOCH, "Nach oben schieben", { viewModel.moveStepUp(plan.id, i) }, size = 22.dp, color = colors.muted)
                else Spacer(Modifier.size(48.dp))
                IconButton(GymIcon.KREUZ, "Aus dem Rhythmus nehmen", {
                    if (id != null && plan.cycle.count { it != null } == 1) navigator.toast("Mindestens ein Training muss bleiben") else viewModel.removeStep(plan.id, i)
                }, size = 20.dp, color = colors.muted)
            }
        }
    }
    FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        for (day in plan.days) AddStep(day.name) { viewModel.addStep(plan.id, day.id) }
        AddStep("Pause") { viewModel.addStep(plan.id, null) }
    }
}

@Composable
private fun AddStep(name: String, onTap: () -> Unit) {
    Row(
        Modifier.tap(onTap = onTap).frame(Gym.colors.chip, Gym.colors.edge).heightIn(min = 48.dp).padding(start = 10.dp, end = 14.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(GymIcon.PLUS, size = 18.dp)
        Text(name, style = Gym.type.label)
    }
}

private const val PREVIEW_WEEKS = 3

/** Drei Wochen ab Montag, wie der Plan mit diesem Rhythmus läuft. */
@Composable
private fun Preview(plan: Plan, today: LocalDate) {
    val colors = Gym.colors
    val monday = today.weekStart()
    val due = remember(plan, today) { List(PREVIEW_WEEKS * 7) { i -> monday.plusDays(i.toLong()).let { if (it >= today) plan.dueOn(it, today)?.day else null } } }
    Column(Modifier.bleed(4.dp), Arrangement.spacedBy(3.dp)) {
        Row(Modifier.height(22.dp)) { for (day in WEEKDAYS_SHORT) Muted(day, Modifier.weight(1f), Gym.type.tiny, TextAlign.Center) }
        repeat(PREVIEW_WEEKS) { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { weekday ->
                    val date = monday.plusDays(week * 7L + weekday)
                    val day = due[week * 7 + weekday]
                    Column(
                        Modifier.weight(1f)
                            .frame(if (day == null) Color.Transparent else colors.surfaceHigh, if (date == today) colors.accentEdge else Color.Unspecified, width = if (date == today) 1.5.dp else 1.dp)
                            .heightIn(min = 48.dp).padding(top = 4.dp)
                            .clearAndSetSemantics { contentDescription = "${formatDayWithWeekday(date)}: ${if (date < today) "vorbei" else day?.name ?: "Pause"}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("${date.dayOfMonth}", style = Gym.type.tiny, color = colors.muted)
                        if (date >= today) Text(day?.let { shortDayName(it.name) } ?: "–", Modifier.fillMaxWidth(), Gym.type.tinyStrong, if (day == null) colors.steel else colors.text, TextAlign.Center, 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekdaySheet(plan: Plan, index: Int, onChoose: (Long?) -> Unit, onClose: () -> Unit) {
    GymSheet(onClose, weekdayName(index)) {
        RowList {
            for (day in plan.days) ChoiceRow(day.name, plan.week[index] == day.id, { onChoose(day.id); onClose() })
            ChoiceRow("Pause", plan.day(plan.week[index]) == null, { onChoose(null); onClose() })
        }
    }
}
