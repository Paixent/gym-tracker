package io.github.paixent.gymtracker.feature.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.MuscleGroup
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.day
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.PickTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseFilter(val text: String = "", val group: MuscleGroup? = null, val equipment: Equipment? = null)

/** [filter] steht dabei, damit man merkt, ob die Treffer schon zur Eingabe passen. */
class ExerciseResults(val filter: ExerciseFilter, val hits: List<Exercise>, val inPlan: Set<String>)

/** Suche nach Übungen, mit [target] zum Auswählen für den Plan oder das Training. */
class ExerciseListViewModel(private val services: AppServices, private val target: PickTarget? = null) : ViewModel() {
    private val data = services.data
    private val _filter = MutableStateFlow(ExerciseFilter())
    val filter: StateFlow<ExerciseFilter> = _filter

    private val usage = data.history.filterNotNull().map { history ->
        history.workouts.flatMap { it.entries }.groupingBy { it.exerciseId }.eachCount()
    }

    val results: StateFlow<ExerciseResults?> = combine(_filter, data.exercises.observeSearch(), usage, data.plans.observeActive()) { filter, search, usage, plan ->
        val inPlan = plan?.days.orEmpty().flatMapTo(HashSet()) { day -> day.exercises.map { it.exerciseId } }
        ExerciseResults(filter, search.search(filter.text, filter.group, filter.equipment, usage), inPlan)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Beim Tauschen sind Übungen für denselben Muskel am wahrscheinlichsten.
        if (target is PickTarget.ReplaceInTraining) viewModelScope.launch {
            val id = data.session.workout.value?.entries?.getOrNull(target.entry)?.exerciseId ?: return@launch
            val group = data.exerciseMap.filterNotNull().first()[id]?.primary?.firstOrNull()?.group
            _filter.update { it.copy(group = group) }
        }
    }

    fun setText(text: String) = _filter.update { it.copy(text = text) }

    fun setGroup(group: MuscleGroup?) = _filter.update { it.copy(group = group) }

    fun setEquipment(equipment: Equipment?) = _filter.update { it.copy(equipment = equipment) }

    /** Legt die Übung dorthin, wofür sie ausgesucht wurde. Das läuft weiter, wenn das Blatt schon zu ist. */
    fun pick(exercise: Exercise) {
        val target = target ?: return
        services.scope.launch {
            when (target) {
                PickTarget.ToTraining -> data.session.add(exercise)
                is PickTarget.ReplaceInTraining -> data.session.replace(target.entry, exercise)
                is PickTarget.ToPlanDay -> data.plans.update(target.planId) { it.withExercise(target.dayId, exercise.id) }
            }
        }
    }

    fun create(name: String, group: MuscleGroup, equipment: Equipment, onCreated: (Exercise) -> Unit) {
        viewModelScope.launch {
            val created = data.exercises.add(customExercise(name, group, equipment))
            _filter.value = ExerciseFilter(text = created.nameDe)
            onCreated(created)
        }
    }
}

/** Neue Übungen im Plan beginnen mit 3 × 8 bis 12. */
internal fun Plan.withExercise(dayId: Long, exerciseId: String): Plan =
    copy(days = days.map { if (it.id == dayId) it.copy(exercises = it.exercises + PlanExercise(exerciseId = exerciseId, restSeconds = 90)) else it })

/** Legt die Übung in den Tag oder nimmt sie wieder heraus. */
internal fun Plan.toggleExercise(dayId: Long, exerciseId: String): Plan {
    val day = day(dayId) ?: return this
    if (day.exercises.none { it.exerciseId == exerciseId }) return withExercise(dayId, exerciseId)
    return copy(days = days.map { if (it.id == dayId) day.copy(exercises = day.exercises.filter { e -> e.exerciseId != exerciseId }) else it })
}

internal fun customExercise(name: String, group: MuscleGroup, equipment: Equipment): Exercise = Exercise(
    id = "",
    nameDe = name.trim(),
    equipment = equipment,
    tracking = when (equipment) {
        Equipment.KOERPERGEWICHT -> Tracking.KOERPERGEWICHT_WDH
        Equipment.CARDIO -> Tracking.STRECKE
        else -> Tracking.GEWICHT_WDH
    },
    primary = listOf(
        when (group) {
            MuscleGroup.BRUST -> Muscle.BRUST
            MuscleGroup.RUECKEN -> Muscle.RUECKEN_LAT
            MuscleGroup.BEINE -> Muscle.BEINE_VORNE
            MuscleGroup.SCHULTERN -> Muscle.SCHULTER_SEITE
            MuscleGroup.ARME -> Muscle.BIZEPS
            MuscleGroup.RUMPF -> Muscle.BAUCH
        },
    ),
)

/** Die Übung in den Tagen des aktiven Plans. */
class InPlanViewModel(private val services: AppServices, private val exerciseId: String) : ViewModel() {
    class State(val exercise: Exercise?, val plan: Plan?, val running: Workout?)

    private val data = services.data

    val state: StateFlow<State?> = combine(data.exerciseMap.filterNotNull(), data.plans.observeActive(), data.session.workout) { exercises, plan, running ->
        State(exercises[exerciseId], plan, running)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggle(planId: Long, dayId: Long) {
        services.scope.launch { data.plans.update(planId) { it.toggleExercise(dayId, exerciseId) } }
    }

    fun addToTraining(exercise: Exercise) {
        services.scope.launch { data.session.add(exercise) }
    }
}
