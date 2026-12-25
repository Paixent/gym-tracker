package io.github.paixent.gymtracker.feature.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.CycleStep
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.MissedRule
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.PlanMode
import io.github.paixent.gymtracker.core.model.PlanTemplate
import io.github.paixent.gymtracker.core.model.cycleAt
import io.github.paixent.gymtracker.core.model.editCycle
import io.github.paixent.gymtracker.core.model.moveExercise
import io.github.paixent.gymtracker.core.model.removeDay
import io.github.paixent.gymtracker.core.model.removeExercise
import io.github.paixent.gymtracker.core.model.shiftTo
import io.github.paixent.gymtracker.core.model.superset
import io.github.paixent.gymtracker.core.model.unlink
import io.github.paixent.gymtracker.core.ui.AppServices
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class PlanState(
    val plans: List<Plan>,
    val exercises: Map<String, Exercise>,
    val today: LocalDate,
) {
    val active: Plan? = plans.find { it.active }
}

/** Liest und ändert Pläne. Jede Änderung wird sofort gespeichert, auch wenn der Bildschirm gleich danach zugeht. */
class PlanViewModel(private val services: AppServices) : ViewModel() {
    private val plans = services.data.plans

    val state: StateFlow<PlanState?> = combine(plans.observeAll(), services.data.exerciseMap.filterNotNull(), services.today, ::PlanState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val today get() = services.today.value

    private fun edit(planId: Long, change: (Plan) -> Plan) {
        services.scope.launch { plans.update(planId, change) }
    }

    fun create(template: PlanTemplate, onCreated: () -> Unit) {
        viewModelScope.launch {
            plans.setActive(plans.save(template.create(today)).id)
            onCreated()
        }
    }

    fun activate(planId: Long) {
        services.scope.launch { plans.setActive(planId) }
    }

    fun delete(planId: Long) {
        services.scope.launch { plans.delete(planId) }
    }

    fun rename(planId: Long, name: String) = edit(planId) { it.copy(name = name) }

    // ------------------------------------------------------------ Rhythmus

    fun setMode(planId: Long, mode: PlanMode) = edit(planId) { plan ->
        val filled = if (mode == PlanMode.WECHSEL && plan.cycle.isEmpty()) plan.copy(cycle = plan.days.map { it.id } + null) else plan
        filled.copy(mode = mode)
    }

    /** Was heute dran ist, bleibt dabei gleich. */
    fun setMissedRule(planId: Long, rule: MissedRule) = edit(planId) { it.copy(missed = rule).shiftTo(it.cycleAt(today).coerceAtLeast(0), today) }

    fun startTodayAt(planId: Long, index: Int) = edit(planId) { it.shiftTo(index, today) }

    fun moveStepUp(planId: Long, index: Int) = edit(planId) { plan ->
        plan.editCycle(today) { steps -> if (index in 1..steps.lastIndex) steps.swapped(index - 1, index) else steps }
    }

    fun removeStep(planId: Long, index: Int) = edit(planId) { plan ->
        plan.editCycle(today) { steps -> steps.filterIndexed { i, _ -> i != index } }
    }

    fun addStep(planId: Long, dayId: Long?) = edit(planId) { plan -> plan.editCycle(today) { it + CycleStep(dayId) } }

    fun setWeekday(planId: Long, index: Int, dayId: Long?) =
        edit(planId) { plan -> plan.copy(week = plan.week.mapIndexed { i, id -> if (i == index) dayId else id }) }

    // ------------------------------------------------------------ Tage

    /** Im Wechsel kommt der neue Tag hinter den letzten Trainingstag, also vor die Pause am Ende. */
    fun addDay(planId: Long, onAdded: (dayId: Long) -> Unit) {
        viewModelScope.launch {
            plans.update(planId) { plan -> plan.withNewDay(today) }?.let { onAdded(it.days.last().id) }
        }
    }

    fun deleteDay(planId: Long, dayId: Long) = edit(planId) { it.removeDay(dayId, today) }

    fun renameDay(planId: Long, dayId: Long, name: String) = editDay(planId, dayId) { it.copy(name = name) }

    fun moveExerciseUp(planId: Long, dayId: Long, index: Int) = editDay(planId, dayId) { it.moveExercise(index, index - 1) }

    fun removeExercise(planId: Long, dayId: Long, exerciseRow: Long) =
        editDay(planId, dayId) { day -> day.removeExercise(day.exercises.indexOfFirst { it.id == exerciseRow }) }

    fun superset(planId: Long, dayId: Long, first: Long, second: Long) = editDay(planId, dayId) { day ->
        day.superset(day.exercises.indexOfFirst { it.id == first }, day.exercises.indexOfFirst { it.id == second })
    }

    fun unlink(planId: Long, dayId: Long, exerciseRow: Long) = editDay(planId, dayId) { day -> day.unlink(day.exercises.indexOfFirst { it.id == exerciseRow }) }

    fun editExercise(planId: Long, dayId: Long, exerciseRow: Long, change: (PlanExercise) -> PlanExercise) =
        editDay(planId, dayId) { day -> day.copy(exercises = day.exercises.map { if (it.id == exerciseRow) change(it) else it }) }

    private fun editDay(planId: Long, dayId: Long, change: (PlanDay) -> PlanDay) =
        edit(planId) { plan -> plan.copy(days = plan.days.map { if (it.id == dayId) change(it) else it }) }
}

internal fun <T> List<T>.swapped(a: Int, b: Int): List<T> = toMutableList().also { it[a] = this[b]; it[b] = this[a] }

internal fun Plan.withNewDay(today: LocalDate): Plan {
    val id = minOf(0L, days.minOfOrNull { it.id } ?: 0) - 1
    val added = copy(days = days + PlanDay(id, "Tag ${days.size + 1}"))
    if (mode != PlanMode.WECHSEL) return added
    return added.editCycle(today) { steps ->
        val at = steps.indexOfLast { it.dayId != null } + 1
        steps.take(at) + CycleStep(id) + steps.drop(at)
    }
}
