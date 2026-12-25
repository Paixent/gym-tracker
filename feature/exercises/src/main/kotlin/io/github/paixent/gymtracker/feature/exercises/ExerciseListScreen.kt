package io.github.paixent.gymtracker.feature.exercises

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.MuscleGroup
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.subtitleDe
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.CheckButton
import io.github.paixent.gymtracker.core.ui.Chips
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
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.StepButton
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TitleAndSub
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.lazyRow
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.screenPadding
import io.github.paixent.gymtracker.core.ui.tap

/** Reihenfolge wie in der Auswahl der Muskelgruppen überall in der App. */
internal val GROUPS = listOf(MuscleGroup.BRUST, MuscleGroup.RUECKEN, MuscleGroup.BEINE, MuscleGroup.SCHULTERN, MuscleGroup.ARME, MuscleGroup.RUMPF)

@Composable
fun ExerciseListScreen(viewModel: ExerciseListViewModel = gymViewModel { ExerciseListViewModel(it) }) {
    val navigator = LocalNavigator.current
    var inPlan by rememberSaveable { mutableStateOf<String?>(null) }
    ExerciseList(
        viewModel,
        onTap = { navigator.show(Overlay.ExerciseDetail(it.id)) },
        padding = screenPadding(),
        header = { BackHeader("Übungen") },
        onCreated = { navigator.toast("Übung angelegt") },
    ) { exercise, planned ->
        if (planned) Row(
            Modifier.tap { inPlan = exercise.id }.semantics(mergeDescendants = true) { contentDescription = "${exercise.nameDe}: im Plan, ändern" }.heightIn(min = 48.dp),
            Arrangement.spacedBy(5.dp),
            Alignment.CenterVertically,
        ) {
            Icon(GymIcon.HAKEN, size = 24.dp, color = Gym.colors.accentEdge)
            Text("Im Plan", style = Gym.type.smallStrong)
        } else StepButton(GymIcon.PLUS, "${exercise.nameDe} in den Plan", { inPlan = exercise.id })
    }
    inPlan?.let { InPlanSheet(it) { inPlan = null } }
}

/** Dieselbe Liste als Blatt: Ein Tipp nimmt die Übung und schließt es. */
@Composable
fun PickExerciseSheet(target: PickTarget, onClose: () -> Unit) {
    val viewModel = gymViewModel { ExerciseListViewModel(it, target) }
    val pick = { exercise: Exercise ->
        viewModel.pick(exercise)
        onClose()
    }
    GymSheet(onClose, if (target is PickTarget.ReplaceInTraining) "Übung tauschen" else "Übung wählen", fill = true, scroll = false) {
        ExerciseList(viewModel, pick, PaddingValues(bottom = 16.dp), onSheet = true, onCreated = pick)
    }
}

@Composable
private fun ExerciseList(
    viewModel: ExerciseListViewModel,
    onTap: (Exercise) -> Unit,
    padding: PaddingValues,
    onSheet: Boolean = false,
    header: (@Composable () -> Unit)? = null,
    onCreated: (Exercise) -> Unit,
    trailing: (@Composable (Exercise, inPlan: Boolean) -> Unit)? = null,
) {
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results = viewModel.results.collectAsStateWithLifecycle().value
    val list = rememberLazyListState()
    var choosingGear by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    ScrollUpOnNewResults(results, list)
    LazyColumn(Modifier.fillMaxSize(), list, padding) {
        if (header != null) item("kopf") { header() }
        item("suche") { SearchField(filter, viewModel, onSheet) }
        if (results == null) return@LazyColumn
        if (results.hits.isEmpty()) item("leer") { NothingFound { creating = true } }
        else hits(results, { choosingGear = true }, onTap, trailing)
    }
    if (choosingGear) GymSheet({ choosingGear = false }, "Gerät") {
        RowList {
            for (gear in listOf(null) + Equipment.entries) ChoiceRow(gear?.nameDe ?: "Alle Geräte", gear == filter.equipment, {
                viewModel.setEquipment(gear)
                choosingGear = false
            })
        }
    }
    if (creating) CreateSheet(filter, { name, group, gear -> viewModel.create(name, group, gear, onCreated) }) { creating = false }
}

@Composable
private fun ScrollUpOnNewResults(results: ExerciseResults?, list: LazyListState) {
    var shown by remember { mutableStateOf(results?.filter) }
    LaunchedEffect(results?.filter) {
        val filter = results?.filter ?: return@LaunchedEffect
        if (shown != null && shown != filter && list.firstVisibleItemIndex > 1) list.scrollToItem(0)
        shown = filter
    }
}

@Composable
private fun SearchField(filter: ExerciseFilter, viewModel: ExerciseListViewModel, onSheet: Boolean) {
    Column {
        GymField(
            filter.text, viewModel::setText, "Übung suchen", Modifier.padding(top = if (onSheet) 0.dp else 10.dp),
            placeholder = "Name, Muskel oder Gerät",
            showLabel = false,
            onSheet = onSheet,
            keyboard = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
            leading = { Icon(GymIcon.SUCHE, color = Gym.colors.muted) },
            trailing = { if (filter.text.isNotEmpty()) IconButton(GymIcon.KREUZ, "Suche leeren", { viewModel.setText("") }, Modifier.offset(x = 12.dp), 22.dp) },
        )
        Chips(listOf<Pair<MuscleGroup?, String>>(null to "Alle") + GROUPS.map { it to it.nameDe }, filter.group, viewModel::setGroup, Modifier.padding(top = 8.dp))
    }
}

private fun LazyListScope.hits(results: ExerciseResults, onGear: () -> Unit, onTap: (Exercise) -> Unit, trailing: (@Composable (Exercise, Boolean) -> Unit)?) {
    item("anzahl") {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Muted(plural(results.hits.size, "Übung", "Übungen"))
            Row(Modifier.tap(onTap = onGear).heightIn(min = 48.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Text(results.filter.equipment?.nameDe ?: "Alle Geräte", style = Gym.type.label)
                Icon(GymIcon.RUNTER, size = 20.dp)
            }
        }
    }
    itemsIndexed(results.hits, { _, it -> it.id }, { _, _ -> "übung" }) { i, exercise ->
        Row(Modifier.fillMaxWidth().lazyRow(i == 0, i == results.hits.lastIndex).padding(horizontal = Gym.shapes.rowSide).heightIn(min = 92.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(shrinkTo = 0.985f) { onTap(exercise) }.heightIn(min = 90.dp).padding(vertical = Gym.shapes.rowAir),
                Arrangement.spacedBy(14.dp),
                Alignment.CenterVertically,
            ) {
                ExerciseThumb(exercise, 74.dp, background = if (trailing == null) Gym.colors.surfaceHigh else Gym.colors.tile)
                TitleAndSub(exercise.nameDe, exercise.subtitleDe, Modifier.weight(1f))
            }
            trailing?.invoke(exercise, exercise.id in results.inPlan)
        }
    }
}

@Composable
private fun NothingFound(onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Nichts gefunden", style = Gym.type.item)
        Muted("Prüf die Schreibweise oder leg die Übung selbst an.", Modifier.padding(top = 4.dp, bottom = 16.dp), Gym.type.body, TextAlign.Center)
        GymButton("Eigene Übung anlegen", onCreate, size = ButtonSize.SMALL)
    }
}

@Composable
private fun CreateSheet(filter: ExerciseFilter, onCreate: (String, MuscleGroup, Equipment) -> Unit, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    var name by rememberSaveable { mutableStateOf(filter.text) }
    var group by rememberSaveable { mutableStateOf(filter.group ?: MuscleGroup.BRUST) }
    var gear by rememberSaveable { mutableStateOf(filter.equipment ?: Equipment.SONSTIGES) }
    GymSheet(onClose, "Eigene Übung", foot = {
        GymButton("Anlegen", {
            if (name.isBlank()) navigator.toast("Gib der Übung einen Namen") else {
                onClose()
                onCreate(name, group, gear)
            }
        }, accent = true, size = ButtonSize.SMALL)
    }) {
        GymField(name, { name = it }, "Name", maxLength = 60, onSheet = true)
        Muted("Muskelgruppe", Modifier.padding(top = 16.dp))
        Chips(GROUPS.map { it to it.nameDe }, group, { group = it })
        Muted("Gerät", Modifier.padding(top = 12.dp))
        Chips(Equipment.entries.map { it to it.nameDe }, gear, { gear = it })
    }
}

// ---------------------------------------------------------------- In den Plan

@Composable
internal fun InPlanSheet(exerciseId: String, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    val viewModel = gymViewModel(key = "inplan$exerciseId") { InPlanViewModel(it, exerciseId) }
    val state = viewModel.state.collectAsStateWithLifecycle().value
    GymSheet(onClose, "In den Plan", state?.exercise.name.takeIf { state != null }, foot = {
        GymButton("Fertig", onClose, accent = true, size = ButtonSize.SMALL)
    }) {
        if (state == null) return@GymSheet
        val exercise = state.exercise
        if (state.plan == null) Muted("Leg erst einen Plan an, dann kannst du Übungen hineinlegen.", Modifier.padding(top = 8.dp, bottom = 16.dp), Gym.type.body)
        RowList {
            if (state.running != null && exercise != null) ListRow("Jetzt gleich", "Zum laufenden Training", onTap = {
                viewModel.addToTraining(exercise)
                onClose()
                navigator.closeOverlay()
                navigator.toast("Zum Training hinzugefügt")
            }, arrow = false) { Icon(GymIcon.PLUS, color = Gym.colors.steel) }
            val plan = state.plan
            for (day in plan?.days.orEmpty()) ListRow(day.name, plural(day.exercises.size, "Übung", "Übungen"), onTap = { viewModel.toggle(plan!!.id, day.id) }, arrow = false) {
                CheckButton(day.exercises.any { it.exerciseId == exerciseId }, day.name, { viewModel.toggle(plan!!.id, day.id) })
            }
        }
    }
}
