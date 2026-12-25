package io.github.paixent.gymtracker.feature.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.day
import io.github.paixent.gymtracker.core.model.formatDecimal
import io.github.paixent.gymtracker.core.model.formatTimer
import io.github.paixent.gymtracker.core.model.partners
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.ExerciseThumb
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.PickTarget
import io.github.paixent.gymtracker.core.ui.PlainRow
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Stepper
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TitleAndSub
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.tap
import java.time.Duration

@Composable
fun PlanDayScreen(planId: Long, dayId: Long, viewModel: PlanViewModel = gymViewModel { PlanViewModel(it) }) {
    val navigator = LocalNavigator.current
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val plan = state?.plans?.find { it.id == planId }
    val day = plan?.day(dayId)
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var linking by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    Screen(foot = {
        GymButton("Übung hinzufügen", { navigator.show(Overlay.PickExercise(PickTarget.ToPlanDay(planId, dayId))) }, accent = true, icon = GymIcon.PLUS, enabled = day != null)
    }) {
        BackHeader("Trainingstag")
        if (day == null) return@Screen
        // Der Text gehört dem Feld, solange es offen ist, sonst springt beim schnellen Tippen der Cursor.
        var name by rememberSaveable(dayId) { mutableStateOf(day.name) }
        GymField(name, { name = it; viewModel.renameDay(planId, dayId, it) }, "Name", Modifier.padding(top = 8.dp), maxLength = 40)
        Section("Übungen") {
            if (day.exercises.isEmpty()) Muted("Noch leer. Füg deine erste Übung hinzu.", style = Gym.type.body)
            else RowList { ExerciseRows(day, state.exercises, { editing = it.id }) { viewModel.moveExerciseUp(planId, dayId, it) } }
        }
        if (plan.days.size > 1) GymButton("Tag löschen", { deleting = true }, Modifier.padding(top = 24.dp), size = ButtonSize.SMALL)
    }
    val planned = day?.exercises?.find { it.id == editing }
    if (planned != null && linking) SupersetSheet(planned, day, state.exercises, { viewModel.superset(planId, dayId, planned.id, it) }) { linking = false; editing = null }
    else if (planned != null) PlanExerciseSheet(
        planned,
        state.exercises[planned.exerciseId],
        onEdit = { viewModel.editExercise(planId, dayId, planned.id, it) },
        partners = partnerNames(day, day.exercises.indexOf(planned), state.exercises),
        onLink = if (day.exercises.size > 1) ({ linking = true }) else null,
        onUnlink = { viewModel.unlink(planId, dayId, planned.id) },
        onRemove = { viewModel.removeExercise(planId, dayId, planned.id) },
        onClose = { editing = null },
    )
    if (deleting && day != null) ConfirmSheet(
        "Tag löschen?",
        "„${day.name}“ verschwindet aus dem Plan und aus dem Rhythmus. Deine alten Trainings bleiben.",
        onClose = { deleting = false },
        onDelete = {
            navigator.back()
            viewModel.deleteDay(planId, dayId)
            navigator.toast("Tag gelöscht")
        },
    )
}

@Composable
private fun ExerciseRows(day: PlanDay, exercises: Map<String, Exercise>, onEdit: (PlanExercise) -> Unit, onUp: (Int) -> Unit) {
    day.exercises.forEachIndexed { i, planned ->
        val exercise = exercises[planned.exerciseId]
        PlainRow {
            Row(
                Modifier.weight(1f).tap(shrinkTo = 0.985f) { onEdit(planned) }.semantics(mergeDescendants = true) { contentDescription = "${exercise.name} einstellen" }.heightIn(min = 48.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                ExerciseThumb(exercise, 48.dp)
                Column(Modifier.weight(1f)) {
                    TitleAndSub(exercise.name, planned.targetText(exercise?.tracking))
                    val partners = partnerNames(day, i, exercises)
                    if (partners.isNotEmpty()) Text("Supersatz mit $partners", style = Gym.type.small, color = Gym.colors.accentText)
                }
            }
            if (i > 0) IconButton(GymIcon.HOCH, "${exercise.name} nach oben schieben", { onUp(i) }, size = 22.dp, color = Gym.colors.muted)
        }
    }
}

/** Mit welchen Übungen die an [index] einen Supersatz bildet, sonst leer. */
private fun partnerNames(day: PlanDay, index: Int, exercises: Map<String, Exercise>): String =
    day.exercises.partners(index).joinToString(" und ") { exercises[day.exercises[it].exerciseId].name }

@Composable
private fun SupersetSheet(planned: PlanExercise, day: PlanDay, exercises: Map<String, Exercise>, onChoose: (Long) -> Unit, onClose: () -> Unit) {
    val partners = day.exercises.partners(day.exercises.indexOf(planned))
    GymSheet(onClose, "Supersatz", "Womit wechselt ${exercises[planned.exerciseId].name} sich ab? Pause ist erst nach beiden.") {
        RowList {
            day.exercises.forEachIndexed { i, other ->
                if (other.id != planned.id && i !in partners) ListRow(
                    exercises[other.exerciseId].name, onTap = { onChoose(other.id); onClose() }, arrow = false,
                    leading = { ExerciseThumb(exercises[other.exerciseId], 48.dp, background = Gym.colors.surfaceHigh) },
                )
            }
        }
    }
}

/** „3 × 8 bis 12, Pause 2:00“ */
internal fun PlanExercise.targetText(tracking: Tracking?): String {
    val goal = when (tracking) {
        Tracking.ZEIT -> "${seconds ?: DEFAULT_SECONDS} s"
        Tracking.STRECKE -> "${formatDecimal((meters ?: DEFAULT_METERS) / 1000.0)} km"
        else -> if (repsMin == repsMax) "$repsMin" else "$repsMin bis $repsMax"
    }
    return "$sets × $goal, Pause ${formatTimer(Duration.ofSeconds(restSeconds.toLong()))}"
}

private const val DEFAULT_SECONDS = 45
private const val DEFAULT_METERS = 2000

internal fun PlanExercise.stepSets(step: Int) = copy(sets = (sets + step).coerceIn(1, 12))
internal fun PlanExercise.stepRepsMin(step: Int) = (repsMin + step).coerceIn(1, 50).let { copy(repsMin = it, repsMax = maxOf(repsMax, it)) }
internal fun PlanExercise.stepRepsMax(step: Int) = (repsMax + step).coerceIn(1, 50).let { copy(repsMax = it, repsMin = minOf(repsMin, it)) }
internal fun PlanExercise.stepRest(step: Int) = copy(restSeconds = (restSeconds + step * 15).coerceIn(15, 600))
internal fun PlanExercise.stepSeconds(step: Int) = copy(seconds = ((seconds ?: DEFAULT_SECONDS) + step * 5).coerceIn(5, 3600))
internal fun PlanExercise.stepMeters(step: Int) = copy(meters = ((meters ?: DEFAULT_METERS) + step * 100).coerceIn(100, 50_000))

@Composable
private fun PlanExerciseSheet(
    planned: PlanExercise,
    exercise: Exercise?,
    onEdit: ((PlanExercise) -> PlanExercise) -> Unit,
    /** Namen aus demselben Supersatz, leer ohne. */
    partners: String,
    onLink: (() -> Unit)?,
    onUnlink: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    var note by rememberSaveable(planned.id) { mutableStateOf(planned.note) }
    GymSheet(
        onClose,
        exercise.name,
        foot = {
            ButtonPair {
                GymButton("Entfernen", { onClose(); onRemove() }, Modifier.weight(1f), size = ButtonSize.SMALL)
                GymButton("Fertig", onClose, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
            }
        },
    ) {
        RowList {
            ListRow("Sätze") { Stepper("${planned.sets}", "Sätze", { step -> onEdit { it.stepSets(step) } }) }
            when (exercise?.tracking) {
                Tracking.ZEIT -> ListRow("Sekunden") { Stepper("${planned.seconds ?: DEFAULT_SECONDS}", "Sekunden", { step -> onEdit { it.stepSeconds(step) } }) }
                Tracking.STRECKE -> ListRow("Kilometer") { Stepper(formatDecimal((planned.meters ?: DEFAULT_METERS) / 1000.0), "Kilometer", { step -> onEdit { it.stepMeters(step) } }) }
                else -> {
                    ListRow("Wdh von") { Stepper("${planned.repsMin}", "Wdh von", { step -> onEdit { it.stepRepsMin(step) } }) }
                    ListRow("Wdh bis") { Stepper("${planned.repsMax}", "Wdh bis", { step -> onEdit { it.stepRepsMax(step) } }) }
                }
            }
            ListRow("Pause") { Stepper(formatTimer(Duration.ofSeconds(planned.restSeconds.toLong())), "Pause", { step -> onEdit { it.stepRest(step) } }, wide = true) }
            if (partners.isNotEmpty()) ListRow("Supersatz auflösen", "Mit $partners", onTap = onUnlink, arrow = false)
            else if (onLink != null) ListRow("Supersatz", "Mit einer anderen Übung abwechseln", onTap = onLink)
        }
        GymField(
            note, { text -> note = text; onEdit { it.copy(note = text) } }, "Notiz", Modifier.padding(top = 16.dp),
            placeholder = "zum Beispiel Sitz auf Stufe 4", onSheet = true,
        )
    }
}
