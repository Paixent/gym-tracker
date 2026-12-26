package io.github.paixent.gymtracker.feature.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.SetField
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutSet
import io.github.paixent.gymtracker.core.model.addSet
import io.github.paixent.gymtracker.core.model.fields
import io.github.paixent.gymtracker.core.model.formatDayWithWeekday
import io.github.paixent.gymtracker.core.model.lastTickAt
import io.github.paixent.gymtracker.core.model.removeEntry
import io.github.paixent.gymtracker.core.model.removeSet
import io.github.paixent.gymtracker.core.model.setValue
import io.github.paixent.gymtracker.core.model.text
import io.github.paixent.gymtracker.core.model.tickSet
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TextButton
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.name
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Ein beendetes Training in Arbeit. Gespeichert wird erst mit [save]. */
class EditWorkoutViewModel(private val services: AppServices, private val id: Long) : ViewModel() {
    private val data = services.data
    private val _workout = MutableStateFlow<Workout?>(null)
    val workout: StateFlow<Workout?> = _workout

    /** True, wenn es das Training nicht mehr gibt. */
    val gone = MutableStateFlow(false)

    var exercises: Map<String, Exercise> = emptyMap()
        private set
    private var before: Workout? = null
    val changed: Boolean get() = _workout.value != before

    init {
        viewModelScope.launch {
            exercises = data.exerciseMap.filterNotNull().first()
            val found = data.workouts.observe(id).first()?.takeIf { !it.running }
            before = found
            _workout.value = found
            gone.value = found == null
        }
    }

    fun rename(title: String) = _workout.update { it?.copy(title = title) }

    fun enter(entry: Int, set: Int, field: SetField, value: Double) = _workout.update { workout ->
        val exercise = workout?.entries?.getOrNull(entry)?.let { exercises[it.exerciseId] } ?: return@update workout
        workout.setValue(entry, set, field, value, exercise)
    }

    fun addSet(entry: Int) = _workout.update { it?.withForgottenSet(entry) }

    fun removeSet(entry: Int, set: Int) = _workout.update { it?.withoutSet(entry, set) }

    /** Ohne einen einzigen Satz bleibt vom Training nichts übrig, dann wird es gelöscht. */
    fun save() {
        val new = _workout.value ?: return
        val title = new.title.trim().ifEmpty { before?.title.orEmpty() }
        services.scope.launch { if (new.entries.isEmpty()) data.workouts.delete(id) else data.workouts.saveFinished(new.copy(title = title)) }
    }

    fun delete() {
        services.scope.launch { data.workouts.delete(id) }
    }
}

/** Ein vergessener Satz, so wie der letzte und zur selben Zeit abgehakt. */
internal fun Workout.withForgottenSet(entry: Int): Workout {
    val sets = entries.getOrNull(entry)?.sets ?: return this
    return addSet(entry).tickSet(entry, sets.size, sets.mapNotNull { it.doneAt }.maxOrNull() ?: lastTickAt)
}

/** Mit dem letzten Satz verschwindet auch die Übung. */
internal fun Workout.withoutSet(entry: Int, set: Int): Workout =
    removeSet(entry, set).let { if (it.entries.getOrNull(entry)?.sets?.isEmpty() == true) it.removeEntry(entry) else it }

private data class Editing(val entry: Int, val set: Int, val field: SetField? = null)

@Composable
fun EditWorkoutScreen(workoutId: Long, viewModel: EditWorkoutViewModel = gymViewModel(key = "ändern$workoutId") { EditWorkoutViewModel(it, workoutId) }) {
    val navigator = LocalNavigator.current
    val workout = viewModel.workout.collectAsStateWithLifecycle().value
    val gone by viewModel.gone.collectAsStateWithLifecycle()
    LaunchedEffect(gone) { if (gone) navigator.back() }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Screen(foot = {
        GymButton("Speichern", {
            viewModel.save()
            navigator.back()
            navigator.toast(if (workout?.entries?.isEmpty() == true) "Training gelöscht" else "Gespeichert")
        }, accent = true, enabled = workout != null && viewModel.changed)
    }) {
        BackHeader("Training ändern")
        if (workout == null) return@Screen
        Muted(formatDayWithWeekday(workout.date(ZoneId.systemDefault())), Modifier.padding(bottom = 12.dp), Gym.type.body)
        GymField(workout.title, viewModel::rename, "Name", maxLength = 40)
        workout.entries.forEachIndexed { e, entry ->
            val exercise = viewModel.exercises[entry.exerciseId]
            Section(exercise.name) {
                RowList {
                    entry.sets.forEachIndexed { s, set ->
                        ListRow(set.text(exercise?.tracking), minHeight = 52.dp, onTap = { editing = Editing(e, s) }, leading = {
                            Text(set.kind.mark ?: "${s + 1}", Modifier.width(26.dp), Gym.type.label, Gym.colors.muted)
                        })
                    }
                }
                TextButton("Satz ergänzen", { viewModel.addSet(e) }, Modifier.offset(x = (-10).dp))
            }
        }
        GymButton("Training löschen", { deleting = true }, Modifier.padding(top = Gym.shapes.sectionTop), size = ButtonSize.SMALL)
    }
    val now = editing
    val entry = workout?.entries?.getOrNull(now?.entry ?: -1)
    val set = entry?.sets?.getOrNull(now?.set ?: -1)
    if (now != null && set != null) {
        val exercise = viewModel.exercises[entry.exerciseId]
        if (now.field != null) NumberSheet(now.field, now.field.textOf(set), { viewModel.enter(now.entry, now.set, now.field, it) }) { editing = now.copy(field = null) }
        else EditSetSheet(
            now, set, exercise,
            onStep = { field, step -> if (exercise != null) viewModel.enter(now.entry, now.set, field, field.valueOf(set) + step * field.step(exercise)) },
            onEnter = { editing = now.copy(field = it) },
            onDelete = { editing = null; viewModel.removeSet(now.entry, now.set) },
            onClose = { editing = null },
        )
    }
    if (deleting) GymSheet({ deleting = false }, "Training löschen?", foot = {
        ButtonPair {
            GymButton("Behalten", { deleting = false }, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Löschen", {
                viewModel.delete()
                navigator.back()
                navigator.toast("Training gelöscht")
            }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) { Text("Es verschwindet aus Kalender, Kraft und Serie, und seine Coins gehen zurück. Das lässt sich nicht rückgängig machen.") }
}

@Composable
private fun EditSetSheet(at: Editing, set: WorkoutSet, exercise: Exercise?, onStep: (SetField, Int) -> Unit, onEnter: (SetField) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    GymSheet(onClose, "Satz ${at.set + 1}", exercise.name, foot = {
        ButtonPair {
            GymButton("Satz löschen", onDelete, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Fertig", onClose, Modifier.weight(1f), accent = true, icon = GymIcon.HAKEN, size = ButtonSize.SMALL)
        }
    }) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
            for (field in exercise?.tracking?.fields.orEmpty()) ValueSetter(field, field.textOf(set), at, { onStep(field, it) }, { onEnter(field) }, Modifier.weight(1f))
        }
    }
}
