package io.github.paixent.gymtracker.feature.exercises

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.DatedValue
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.ExerciseImages
import io.github.paixent.gymtracker.core.model.Metric
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.WorkoutSet
import io.github.paixent.gymtracker.core.model.exerciseProgress
import io.github.paixent.gymtracker.core.model.exerciseRecords
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatDecimal
import io.github.paixent.gymtracker.core.model.metrics
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.textWithUnit
import io.github.paixent.gymtracker.core.model.values
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Drawing
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.LineChart
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Panel
import io.github.paixent.gymtracker.core.ui.Photo
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

class ExerciseDetails(
    val exercise: Exercise,
    /** Tag und bester Satz vom letzten Mal. */
    val last: Pair<LocalDate, WorkoutSet>?,
    val oneRepMaxKg: Double?,
    val metric: Metric,
    val progress: List<DatedValue>,
    val history: History,
    val today: LocalDate,
    val inPlan: Boolean,
)

fun exerciseDetails(id: String, history: History, plan: Plan?, today: LocalDate): ExerciseDetails? {
    val exercise = history.exercises[id] ?: return null
    val last = history.workouts.lastOrNull { workout -> workout.entries.any { it.exerciseId == id } }
    val sets = last?.entries?.filter { it.exerciseId == id }?.flatMap { it.sets }.orEmpty()
    val metric = exercise.tracking.metrics.first()
    return ExerciseDetails(
        exercise = exercise,
        last = sets.maxByOrNull { it.weightKg ?: 0.0 }?.let { last!!.date(history.zone) to it },
        oneRepMaxKg = exerciseRecords(id, history.workouts, history.exercises).bestOneRepMax?.oneRepMaxKg.takeIf { metric == Metric.MAXIMUM },
        metric = metric,
        progress = exerciseProgress(id, history.workouts, history.exercises, history.zone).values(metric),
        history = history,
        today = today,
        inPlan = plan?.days.orEmpty().any { day -> day.exercises.any { it.exerciseId == id } },
    )
}

class ExerciseDetailViewModel(services: AppServices, id: String) : ViewModel() {
    val state: StateFlow<ExerciseDetails?> = combine(services.data.history.filterNotNull(), services.data.plans.observeActive(), services.today) { history, plan, today ->
        exerciseDetails(id, history, plan, today)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun ExerciseDetailSheet(exerciseId: String, onClose: () -> Unit) {
    val viewModel = gymViewModel(key = "übung$exerciseId") { ExerciseDetailViewModel(it, exerciseId) }
    val state = viewModel.state.collectAsStateWithLifecycle().value
    var inPlan by rememberSaveable { mutableStateOf(false) }
    val exercise = state?.exercise
    GymSheet(
        onClose,
        exercise?.nameDe.orEmpty(),
        exercise?.let { listOf(it.nameEn, it.equipment.nameDe).filter(String::isNotEmpty).joinToString(", ") },
        foot = { GymButton(if (state?.inPlan == true) "Im Plan ändern" else "In den Plan", { inPlan = true }, accent = true, size = ButtonSize.SMALL, enabled = state != null) },
    ) {
        if (state != null) Details(state)
        if (exercise?.isCustom == true) OwnExerciseRows(exercise, onClose)
    }
    if (inPlan) InPlanSheet(exerciseId) { inPlan = false }
}

@Composable
private fun Details(state: ExerciseDetails) {
    val exercise = state.exercise
    val photo = exercise.photoPath
    val images = exercise.images
    if (photo != null) Photo(photo, Modifier.fillMaxWidth().height(260.dp), ContentScale.Fit)
    else if (images != null) MovingPicture(images)
    Panel {
        Fact("Trainiert", exercise.primary.joinToString(", ") { it.nameDe }, strong = true)
        if (exercise.secondary.isNotEmpty()) Fact("Hilft mit", exercise.secondary.joinToString(", ") { it.nameDe })
    }
    state.last?.let { (date, set) ->
        Section("Dein Verlauf") {
            Panel {
                SplitRow {
                    Muted("Letztes Mal, ${formatDay(date)}", style = Gym.type.body)
                    Text(set.textWithUnit(exercise.tracking), style = Gym.type.number)
                }
                state.oneRepMaxKg?.let {
                    SplitRow {
                        Muted("Geschätztes Maximum", style = Gym.type.body)
                        Text("${formatDecimal(it)} kg", style = Gym.type.number)
                    }
                }
                if (state.progress.size > 2) LineChart(
                    state.progress, state.history.sick, state.progress.first().date, state.today, state.metric.unit,
                    "${state.metric.about} im Verlauf", Modifier.padding(top = 10.dp), 170.dp,
                )
            }
        }
    }
    if (exercise.stepsDe.isNotEmpty()) Section("So geht es") {
        exercise.stepsDe.forEachIndexed { i, step ->
            Row(Modifier.padding(vertical = 6.dp)) {
                Text("${i + 1}", Modifier.width(30.dp), Gym.type.item, Gym.colors.accentText)
                Text(step, Modifier.weight(1f))
            }
        }
    }
    if (exercise.images != null) Muted("Zeichnung nach Everkinetic, CC BY-SA", Modifier.padding(top = 14.dp))
}

@Composable
private fun Fact(label: String, value: String, strong: Boolean = false) = SplitRow(Modifier.padding(vertical = 4.dp)) {
    Muted(label, style = Gym.type.body)
    Text(value, Modifier.weight(1f).padding(start = 12.dp), if (strong) Gym.type.item else Gym.type.body, align = TextAlign.End)
}

/** Anfang und Ende der Bewegung blenden abwechselnd ineinander. */
@Composable
private fun MovingPicture(images: ExerciseImages) {
    val end = images.end
    val blend = if (end == null) null else rememberInfiniteTransition(label = "Übung").animateFloat(
        0f, 0f,
        infiniteRepeatable(
            keyframes { durationMillis = 3200; 0f at 0; 0f at 1216 using LinearEasing; 1f at 1600; 1f at 2816 using LinearEasing; 0f at 3200 },
            RepeatMode.Restart,
        ),
        label = "Blende",
    )
    Box(
        Modifier.fillMaxWidth().padding(bottom = 14.dp).height(260.dp).frame(Gym.colors.onSheet, corner = Gym.shapes.card).semantics { contentDescription = "Zeichnung der Übung, Anfang und Ende" },
        contentAlignment = Alignment.Center,
    ) {
        Drawing("img/${images.start}", Modifier.size(250.dp).graphicsLayer { alpha = 1f - (blend?.value ?: 0f) })
        if (end != null && blend != null) Drawing("img/$end", Modifier.size(250.dp).graphicsLayer { alpha = blend.value })
    }
}
