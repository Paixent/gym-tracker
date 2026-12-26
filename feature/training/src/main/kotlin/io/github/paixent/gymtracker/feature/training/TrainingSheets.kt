package io.github.paixent.gymtracker.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.SetField
import io.github.paixent.gymtracker.core.model.SetKind
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.barFor
import io.github.paixent.gymtracker.core.model.canWarmUp
import io.github.paixent.gymtracker.core.model.formatTimer
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.usesBar
import io.github.paixent.gymtracker.core.model.warmUpSets
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.ChoiceRow
import io.github.paixent.gymtracker.core.ui.ExerciseThumb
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
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.PickTarget
import io.github.paixent.gymtracker.core.ui.PlainRow
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Stepper
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TitleAndSub
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.tap
import java.time.Duration

@Composable
internal fun TrainingSheets(workout: Workout, index: Int, info: TrainingInfo, viewModel: TrainingViewModel, onFinished: (Long?) -> Unit, onAdd: () -> Unit) {
    val navigator = LocalNavigator.current
    val close = { viewModel.sheet = null }
    val entry = workout.entries.getOrNull(index)
    when (val sheet = viewModel.sheet) {
        null -> Unit
        TrainingSheet.Finish -> FinishSheet(workout, { viewModel.finish(onFinished) }, {
            viewModel.discard {
                navigator.back()
                navigator.toast("Training verworfen")
            }
        }, close)
        TrainingSheet.ChoosePlace -> ChoosePlaceSheet(workout, info, viewModel, close)
        TrainingSheet.NewPlace -> NewPlaceSheet(viewModel, close)
        TrainingSheet.Order -> OrderSheet(workout, index, info, viewModel, onAdd, close)
        TrainingSheet.Note -> if (entry != null) NoteSheet(entry, info.exercises[entry.exerciseId].name, viewModel::setNote, close)
        TrainingSheet.More -> if (entry != null) MoreSheet(workout, entry, index, info, viewModel, close)
        TrainingSheet.Superset -> if (entry != null) SupersetSheet(workout, index, info, viewModel::superset, close)
        is TrainingSheet.Plates -> {
            val exercise = entry?.let { info.exercises[it.exerciseId] }
            val set = entry?.sets?.getOrNull(sheet.set)
            if (exercise != null && set != null) PlatesSheet(
                set.weightKg ?: 0.0, info.settings.barFor(exercise),
                { viewModel.step(sheet.set, SetField.GEWICHT, it) }, viewModel::changeBar, close,
            )
        }
        is TrainingSheet.Kind -> entry?.sets?.getOrNull(sheet.set)?.let { set ->
            GymSheet(close, "Satz ${sheet.set + 1}") {
                RowList {
                    for (kind in SetKind.entries) ChoiceRow(kind.nameDe, kind == set.kind, { viewModel.setKind(sheet.set, kind); close() }, leading = {
                        val mark = kind.mark
                        Text(mark ?: "${sheet.set + 1}", Modifier.width(34.dp), Gym.type.number, if (mark == null) Gym.colors.text else Gym.colors.accentText, TextAlign.Center)
                    })
                }
                GymButton("Satz löschen", { close(); viewModel.removeSet(sheet.set) }, Modifier.padding(top = 16.dp), size = ButtonSize.SMALL)
            }
        }
        is TrainingSheet.Number -> entry?.sets?.getOrNull(sheet.set)?.let { set ->
            val exercise = info.exercises[entry.exerciseId]?.takeIf { it.usesBar && sheet.field == SetField.GEWICHT }
            NumberSheet(
                sheet.field, sheet.field.textOf(set), { viewModel.enter(sheet.set, sheet.field, it) },
                about = if (exercise == null) null else { kg -> plateText(kg, info.settings.barFor(exercise)) },
                onClose = close,
            )
        }
    }
}

@Composable
private fun MoreSheet(workout: Workout, entry: WorkoutEntry, index: Int, info: TrainingInfo, viewModel: TrainingViewModel, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    val exercise = info.exercises[entry.exerciseId]
    val partners = partnerNames(workout, index, info.exercises)
    GymSheet(onClose, exercise.name) {
        RowList {
            ListRow("Anleitung und Verlauf", onTap = { onClose(); navigator.show(Overlay.ExerciseDetail(entry.exerciseId)) })
            ListRow("Pause nach dem Satz") { Stepper(formatTimer(Duration.ofSeconds(entry.restSeconds.toLong())), "Pause", viewModel::changeRestSeconds, wide = true) }
            if (partners.isNotEmpty()) ListRow("Supersatz auflösen", "Mit $partners", onTap = { onClose(); viewModel.unlink() }, arrow = false)
            else if (workout.entries.size > 1) ListRow("Supersatz", "Mit einer anderen Übung abwechseln", onTap = { viewModel.sheet = TrainingSheet.Superset })
            if (exercise != null && entry.canWarmUp && warmUpSets(entry.sets.first().weightKg ?: 0.0, exercise).isNotEmpty())
                ListRow("Aufwärmsätze einfügen", "Leichtere Sätze vor dem ersten", onTap = { onClose(); viewModel.addWarmUp() }, arrow = false)
            if (exercise?.usesBar == true && entry.sets.isNotEmpty()) ListRow("Scheiben ausrechnen", "Was auf jede Seite der Stange kommt", onTap = {
                viewModel.sheet = TrainingSheet.Plates(viewModel.selected ?: entry.firstOpen.coerceAtLeast(0))
            })
            ListRow(if (entry.note.isEmpty()) "Notiz schreiben" else "Notiz ändern", onTap = { viewModel.sheet = TrainingSheet.Note })
            ListRow("Gegen eine andere tauschen", onTap = { onClose(); navigator.show(Overlay.PickExercise(PickTarget.ReplaceInTraining(index))) })
            ListRow("Reihenfolge ändern", onTap = { viewModel.sheet = TrainingSheet.Order })
            if (entry.sets.none { it.done }) ListRow("Aus dem Training nehmen", onTap = { onClose(); viewModel.removeEntry(index) })
        }
    }
}

@Composable
private fun SupersetSheet(workout: Workout, index: Int, info: TrainingInfo, onChoose: (Int) -> Unit, onClose: () -> Unit) {
    val name = info.exercises[workout.entries[index].exerciseId].name
    GymSheet(onClose, "Supersatz", "Womit wechselt $name sich ab? Pause ist erst nach beiden.") {
        RowList {
            workout.entries.forEachIndexed { i, other ->
                val exercise = info.exercises[other.exerciseId]
                if (i != index) ListRow(exercise.name, onTap = { onClose(); onChoose(i) }, arrow = false, leading = { ExerciseThumb(exercise, 48.dp, background = Gym.colors.surfaceHigh) })
            }
        }
    }
}

@Composable
private fun NoteSheet(entry: WorkoutEntry, name: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var note by rememberSaveable { mutableStateOf(entry.note) }
    GymSheet(onClose, "Notiz", name, foot = {
        GymButton("Speichern", { onSave(note); onClose() }, accent = true, size = ButtonSize.SMALL)
    }) {
        GymField(note, { note = it }, "Notiz", placeholder = "zum Beispiel Griff enger, Sitz auf Stufe 4", maxLength = 240, lines = 4, showLabel = false, onSheet = true)
    }
}

@Composable
private fun OrderSheet(workout: Workout, index: Int, info: TrainingInfo, viewModel: TrainingViewModel, onAdd: () -> Unit, onClose: () -> Unit) {
    GymSheet(onClose, "Übungen heute", foot = {
        GymButton("Übung hinzufügen", { onClose(); onAdd() }, size = ButtonSize.SMALL, icon = GymIcon.PLUS)
    }) {
        RowList {
            workout.entries.forEachIndexed { i, entry ->
                val name = info.exercises[entry.exerciseId].name
                val done = entry.sets.count { it.done }
                PlainRow {
                    Box(Modifier.weight(1f).tap(shrinkTo = 0.985f) { onClose(); viewModel.openEntry(i) }.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        TitleAndSub(name, (if (entry.supersetGroup != null) "Supersatz, " else "") + "$done von ${plural(entry.sets.size, "Satz", "Sätzen")}", titleColor = if (i == index) Gym.colors.accentText else Gym.colors.text)
                    }
                    if (i > 0) IconButton(GymIcon.HOCH, "$name nach oben schieben", { viewModel.moveUp(i) })
                    if (done == 0) IconButton(GymIcon.EIMER, "$name aus diesem Training nehmen", { viewModel.removeEntry(i) })
                }
            }
        }
    }
}

@Composable
private fun FinishSheet(workout: Workout, onFinish: () -> Unit, onDiscard: () -> Unit, onClose: () -> Unit) {
    val done = workout.doneSets
    val open = workout.entries.sumOf { it.sets.size } - done
    val needed = GameRules().minSetsForVisit
    GymSheet(onClose, "Schon fertig?", foot = {
        ButtonPair {
            if (done > 0) GymButton("Beenden", onFinish, Modifier.weight(1f), size = ButtonSize.SMALL)
            else GymButton("Verwerfen", onDiscard, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Weiter", onClose, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) {
        Text("${plural(done, "Satz ist", "Sätze sind")} abgehakt" + if (open > 0) ", ${plural(open, "Satz ist", "Sätze sind")} noch offen." else ".")
        if (done < needed) Muted("Erst ab $needed Sätzen zählt das Training als Besuch und bringt Coins.", Modifier.padding(top = 8.dp), Gym.type.body)
    }
}

// ---------------------------------------------------------------- Gym

@Composable
private fun ChoosePlaceSheet(workout: Workout, info: TrainingInfo, viewModel: TrainingViewModel, onClose: () -> Unit) {
    val about = if (info.locate) "Von selbst erkannt. Stimmt es nicht, wähl das richtige." else "Die Erkennung ist aus, du kannst es selbst eintragen."
    GymSheet(onClose, "Wo trainierst du?", about, foot = {
        GymButton("Anderes Gym", { viewModel.sheet = TrainingSheet.NewPlace }, size = ButtonSize.SMALL, icon = GymIcon.PLUS)
    }) {
        RowList {
            for (place in info.places.sortedByDescending { it.id == workout.placeId }) ChoiceRow(place.name, place.id == workout.placeId, { viewModel.setPlace(place.id); onClose() })
            ChoiceRow("Nicht festhalten", workout.placeId == null, { viewModel.setPlace(null); onClose() })
        }
    }
}

@Composable
private fun NewPlaceSheet(viewModel: TrainingViewModel, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    var name by rememberSaveable { mutableStateOf("") }
    val nearby = viewModel.nearby
    val about = if (nearby.isEmpty()) "Dieses Gym kennt die App noch nicht. Gib ihm einmal einen Namen, danach erkennt sie es."
    else "Hier in der Nähe gibt es mehrere. Wähl deins, danach erkennt die App es."
    GymSheet(onClose, if (nearby.isEmpty()) "Neues Gym" else "Welches Gym ist es?", about, foot = {
        ButtonPair {
            GymButton("Später", onClose, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Speichern", {
                if (name.isBlank()) navigator.toast("Gib dem Gym einen Namen") else {
                    viewModel.savePlace(name)
                    onClose()
                }
            }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) {
        RowList { for (gym in nearby) ListRow(gym.name, onTap = { viewModel.savePlace(gym); onClose() }) }
        GymField(name, { name = it }, if (nearby.isEmpty()) "Name" else "Ein anderes", placeholder = "zum Beispiel Gym im Urlaub", maxLength = 40, onSheet = true)
    }
}

// ---------------------------------------------------------------- Zahlenfeld

private const val MAX_DIGITS = 6

/** Was nach einem Tipp auf eine Taste im Feld steht. */
internal fun typed(text: String, key: Char): String = when (key) {
    '<' -> text.dropLast(1)
    ',' -> if (',' in text) text else text.ifEmpty { "0" } + ','
    '-' -> if (text.startsWith('-')) text.drop(1) else "-$text"
    else -> if (text.removePrefix("-").length < MAX_DIGITS) text + key else text
}

internal fun parseTyped(text: String): Double? = text.replace(',', '.').toDoubleOrNull()

/** Eigene Tasten statt Tastatur: groß genug für verschwitzte Finger und sofort da. */
/** [about] erklärt die Zahl, während man tippt. */
@Composable
internal fun NumberSheet(field: SetField, old: String, onEnter: (Double) -> Unit, about: ((Double) -> String)? = null, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val colors = Gym.colors
    GymSheet(onClose, field.nameDe, foot = {
        GymButton("Übernehmen", { onClose(); parseTyped(text)?.let(onEnter) }, accent = true)
    }) {
        Text(
            text.ifEmpty { old },
            Modifier.fillMaxWidth().padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            Gym.type.number(56, 64),
            if (text.isEmpty()) colors.muted else colors.text,
            TextAlign.Center,
            1,
        )
        if (about != null) Muted((parseTyped(text) ?: parseTyped(old))?.let(about).orEmpty(), Modifier.fillMaxWidth().padding(bottom = 10.dp), align = TextAlign.Center, maxLines = 1)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in listOf("123", "456", "789")) KeyRow { for (digit in row) Key(digit.toString()) { text = typed(text, digit) } }
            KeyRow {
                if (field.decimal) Key(",", "Komma") { text = typed(text, ',') } else Spacer(Modifier.weight(1f))
                Key("0") { text = typed(text, '0') }
                Key("", "Letzte Ziffer löschen", GymIcon.LINKS) { text = typed(text, '<') }
            }
        }
        if (field.min < 0) GymButton("Plus oder minus", { text = typed(text, '-') }, Modifier.padding(top = 8.dp), size = ButtonSize.SMALL)
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun RowScope.Key(label: String, spoken: String = label, icon: GymIcon? = null, onTap: () -> Unit) {
    val colors = Gym.colors
    Box(
        Modifier.weight(1f).tap(shrinkTo = 0.95f, onTap = onTap).semantics { contentDescription = spoken }.frame(colors.surfaceHigh, colors.edge).height(58.dp),
        contentAlignment = Alignment.Center,
    ) { if (icon == null) Text(label, style = Gym.type.number) else Icon(icon, size = 28.dp) }
}
