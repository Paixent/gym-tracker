package io.github.paixent.gymtracker.feature.supplements

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.SupplementDay
import io.github.paixent.gymtracker.core.model.SupplementDayState
import io.github.paixent.gymtracker.core.model.SupplementDays
import io.github.paixent.gymtracker.core.model.WEEKDAYS_SHORT
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatMonth
import io.github.paixent.gymtracker.core.model.formatTime
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.weekdayName
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.CheckButton
import io.github.paixent.gymtracker.core.ui.Chips
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymColors
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.PlainRow
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.SectionTitle
import io.github.paixent.gymtracker.core.ui.Segmented
import io.github.paixent.gymtracker.core.ui.StepButton
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TitleAndSub
import io.github.paixent.gymtracker.core.ui.Toggle
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.tap
import java.time.DayOfWeek
import java.time.LocalTime

private val KNOWN = listOf("Kreatin", "Magnesium", "Vitamin D", "Omega 3", "Zink", "Eiweiß", "Koffein")

@Composable
fun SupplementsScreen(viewModel: SupplementsViewModel = gymViewModel { SupplementsViewModel(it) }) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val draft = viewModel.draft.collectAsStateWithLifecycle().value
    val empty = state?.supplements?.isEmpty() == true
    Screen(foot = { GymButton("Hinzufügen", { viewModel.edit(null) }, accent = empty, icon = GymIcon.PLUS) }) {
        BackHeader("Supplements")
        if (state == null) return@Screen
        if (empty) {
            Muted("Trag ein, was du nimmst. Die App erinnert dich und zeigt, was du vergessen hast.", Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 12.dp), Gym.type.body, TextAlign.Center)
            return@Screen
        }
        SectionTitle("Heute", Modifier.padding(top = 12.dp, bottom = Gym.shapes.sectionGap))
        RowList { for (row in state.rows) TodayRow(row, viewModel) }
        if (state.chosen != null) Overview(state, viewModel)
    }
    if (draft != null) SupplementSheet(draft, viewModel)
}

@Composable
private fun TodayRow(row: TodayRow, viewModel: SupplementsViewModel) {
    val supplement = row.supplement
    PlainRow(minHeight = 76.dp) {
        TitleAndSub(supplement.name, row.sub, Modifier.weight(1f).tap { viewModel.edit(supplement) }.padding(vertical = 4.dp))
        IconButton(GymIcon.STIFT, "${supplement.name} bearbeiten", { viewModel.edit(supplement) }, size = 22.dp, color = Gym.colors.muted)
        val intake = row.intake
        if (intake != null) CheckButton(intake.status == IntakeStatus.GENOMMEN, "${supplement.name} genommen", { viewModel.take(intake) })
    }
}

// ---------------------------------------------------------------- Monat

@Composable
private fun Overview(state: SupplementsState, viewModel: SupplementsViewModel) {
    val chosen = state.chosen ?: return
    val navigator = LocalNavigator.current
    if (state.supplements.size > 1) Chips(state.supplements.map { it.id to it.name }, chosen.id, viewModel::choose, Modifier.padding(top = 22.dp))
    Row(Modifier.fillMaxWidth().padding(top = if (state.supplements.size > 1) 8.dp else Gym.shapes.sectionTop), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle("${chosen.name} im ${if (state.month.year == state.today.year) state.month.nameDe else formatMonth(state.month)}", Modifier.weight(1f))
        Row(Modifier.offset(x = 12.dp)) {
            IconButton(GymIcon.LINKS, "Voriger Monat", { viewModel.move(-1) }, color = if (state.canGoBack) Gym.colors.text else Gym.colors.lineStrong)
            IconButton(GymIcon.RECHTS, "Nächster Monat", { viewModel.move(1) }, color = if (state.canGoForward) Gym.colors.text else Gym.colors.lineStrong)
        }
    }
    val days = state.taken + state.missed
    Muted("${state.taken} von $days ${if (days == 1) "Tag" else "Tagen"} genommen, ${state.missed} vergessen")
    Panel(Modifier.padding(top = Gym.shapes.panelGap)) {
        Row(Modifier.padding(top = 8.dp).height(24.dp)) {
            for (name in WEEKDAYS_SHORT) Text(name, Modifier.weight(1f), Gym.type.tinyStrong, Gym.colors.muted, TextAlign.Center)
        }
        val before = state.month.atDay(1).dayOfWeek.value - 1
        for (week in (List<SupplementDay?>(before) { null } + state.days).chunked(7)) Row {
            for (i in 0 until 7) {
                val day = week.getOrNull(i)
                if (day == null) Spacer(Modifier.weight(1f)) else DayCell(day, Modifier.weight(1f)) {
                    viewModel.toggleDay(chosen, day.date) { taken ->
                        navigator.toast("${formatDay(day.date)}: ${if (taken) "genommen" else if (day.date < state.today) "vergessen" else "offen"}")
                    }
                }
            }
        }
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
            for ((look, name) in listOf(Capsule.GENOMMEN to "Genommen", Capsule.VERGESSEN to "Vergessen")) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CapsuleMark(look, 0.7f)
                Muted(name)
            }
        }
    }
}

@Composable
private fun DayCell(day: SupplementDay, modifier: Modifier, onTap: () -> Unit) {
    val colors = Gym.colors
    val (look, spoken) = when (day.state) {
        SupplementDayState.GENOMMEN -> Capsule.GENOMMEN to "genommen"
        SupplementDayState.TEILWEISE -> Capsule.VERGESSEN to "teilweise vergessen"
        SupplementDayState.VERGESSEN -> Capsule.VERGESSEN to "vergessen"
        SupplementDayState.OFFEN -> Capsule.OFFEN to "noch offen"
        SupplementDayState.ZUKUNFT -> Capsule.OFFEN to "kommt noch"
        SupplementDayState.NICHT_FAELLIG -> null to ""
    }
    val cell = modifier.height(48.dp)
    if (look == null) Spacer(cell) else Spacer(
        cell.then(if (day.state == SupplementDayState.ZUKUNFT) Modifier else Modifier.tap(shrinkTo = 0.88f, onTap = onTap))
            .semantics { contentDescription = "${formatDay(day.date)}: $spoken" }
            .drawBehind { drawCapsule(look, colors, center) },
    )
}

private enum class Capsule { GENOMMEN, VERGESSEN, OFFEN }

@Composable
private fun CapsuleMark(look: Capsule, scale: Float) {
    val colors = Gym.colors
    Spacer(Modifier.size((20 * scale).dp, (34 * scale).dp).drawBehind { drawCapsule(look, colors, center, scale) })
}

/** Zweifarbige Kapsel, 20 × 34 dp. Vergessen ist nur ein gestrichelter Umriss, damit es ohne Farbe erkennbar bleibt. */
private fun DrawScope.drawCapsule(look: Capsule, colors: GymColors, center: Offset, scale: Float = 1f) {
    val unit = scale * density
    fun at(x: Float, y: Float) = Offset(center.x + (x - 10) * unit, center.y + (y - 17) * unit)
    if (look != Capsule.GENOMMEN) {
        val dashes = if (look == Capsule.VERGESSEN) PathEffect.dashPathEffect(floatArrayOf(4 * unit, 3.2f * unit)) else null
        drawRoundRect(
            if (look == Capsule.VERGESSEN) colors.text else colors.steel,
            at(2f, 2f), Size(16 * unit, 30 * unit), CornerRadius(8 * unit), Stroke(2 * unit, pathEffect = dashes),
        )
        return
    }
    val round = CornerRadius(9 * unit)
    val upper = Path().apply { addRoundRect(RoundRect(Rect(at(1f, 1f), at(19f, 17f)), topLeft = round, topRight = round)) }
    val lower = Path().apply { addRoundRect(RoundRect(Rect(at(1f, 18.2f), at(19f, 33f)), bottomLeft = round, bottomRight = round)) }
    drawPath(upper, colors.accentEdge)
    drawPath(lower, colors.level1)
    val shine = Path().apply {
        moveTo(at(4.5f, 13.5f).x, at(4.5f, 13.5f).y)
        lineTo(at(4.5f, 10f).x, at(4.5f, 10f).y)
        quadraticTo(at(4.7f, 7f).x, at(4.7f, 7f).y, at(7f, 5.4f).x, at(7f, 5.4f).y)
    }
    drawPath(shine, colors.onAccent, alpha = 0.5f, style = Stroke(1.5f * unit, cap = StrokeCap.Round))
}

// ---------------------------------------------------------------- Eintragen

@Composable
private fun SupplementSheet(draft: SupplementDraft, viewModel: SupplementsViewModel) {
    val navigator = LocalNavigator.current
    // Erst wenn es etwas zu erinnern gibt, ist die Frage von Android verständlich.
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    GymSheet(viewModel::closeDraft, if (draft.original == null) "Neu" else "Ändern", foot = {
        ButtonPair {
            if (draft.original != null) GymButton("Löschen", {
                viewModel.delete()
                navigator.toast("Gelöscht. Vergangene Tage bleiben im Verlauf.")
            }, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Speichern", {
                val saved = viewModel.save { navigator.toast("${it.name} gespeichert") }
                if (!saved) navigator.toast("Wähl eins aus der Liste oder tipp einen Namen")
                else if (draft.reminder && Build.VERSION.SDK_INT >= 33) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) {
        GymField(draft.name, { name -> viewModel.change { it.copy(name = name) } }, "Name", placeholder = "Eigener Name", maxLength = 40, onSheet = true)
        if (draft.original == null) Chips(KNOWN.map { it to it }, draft.name, { name -> viewModel.change { it.copy(name = name) } }, Modifier.padding(top = 8.dp))
        GymField(
            draft.amount, { amount -> viewModel.change { it.copy(amount = amount) } }, "Menge, die bestimmst du selbst",
            Modifier.padding(top = 14.dp), "zum Beispiel 5 g oder 1 Tablette", 30, onSheet = true,
        )
        Muted("Tage", Modifier.padding(top = 16.dp, bottom = 6.dp))
        val kinds = listOf(SupplementDays.Taeglich to "Täglich", MONDAY_WEDNESDAY_FRIDAY to "Tage", SupplementDays.Trainingstage to "Training")
        val chosenDays = draft.days as? SupplementDays.Wochentage
        Segmented(kinds, if (chosenDays == null) draft.days else MONDAY_WEDNESDAY_FRIDAY, { days -> viewModel.change { it.copy(days = days) } })
        if (chosenDays != null) Weekdays(chosenDays.days) { day -> viewModel.change { it.toggle(day) } }
        RowList(Modifier.padding(top = 16.dp)) {
            draft.times.forEachIndexed { i, time ->
                PlainRow {
                    Text("Uhrzeit", Modifier.weight(1f), Gym.type.item)
                    if (draft.times.size > 1) IconButton(GymIcon.EIMER, "Uhrzeit löschen", { viewModel.change { it.copy(times = it.times.filterIndexed { at, _ -> at != i }) } }, size = 22.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StepButton(GymIcon.MINUS, "Früher", { viewModel.change { it.moveTime(i, -1) } })
                        Text(formatTime(time), Modifier.widthIn(min = 66.dp), Gym.type.number, align = TextAlign.Center)
                        StepButton(GymIcon.PLUS, "Später", { viewModel.change { it.moveTime(i, 1) } })
                    }
                }
            }
            PlainRow {
                Text("Erinnern", Modifier.weight(1f), Gym.type.item)
                Toggle(draft.reminder, "Erinnern", { on -> viewModel.change { it.copy(reminder = on) } })
            }
        }
        if (draft.times.size < 4) GymButton("Weitere Uhrzeit", { viewModel.change { it.copy(times = it.times + LocalTime.of(20, 0)) } }, Modifier.padding(top = 12.dp), size = ButtonSize.SMALL)
    }
}

private val MONDAY_WEDNESDAY_FRIDAY = SupplementDays.Wochentage(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))

@Composable
private fun Weekdays(chosen: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    val colors = Gym.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(6.dp)) {
        for (day in DayOfWeek.entries) {
            val on = day in chosen
            Box(
                Modifier.weight(1f).tap { onToggle(day) }.semantics { contentDescription = "${weekdayName(day.value - 1)}, ${if (on) "an" else "aus"}" }
                    .padding(vertical = 4.dp).frame(if (on) colors.accent else colors.surfaceHigh, if (on) colors.accentEdge else colors.edge).heightIn(min = 40.dp),
                contentAlignment = Alignment.Center,
            ) { Text(WEEKDAYS_SHORT[day.value - 1], style = Gym.type.smallStrong, color = if (on) colors.onAccent else colors.text) }
        }
    }
}
