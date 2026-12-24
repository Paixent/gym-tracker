package io.github.paixent.gymtracker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.DueIntake
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.shiftTo
import io.github.paixent.gymtracker.core.ui.AppServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

class HomeViewModel(services: AppServices) : ViewModel() {
    private val data = services.data
    private val today = services.today
    private val justTaken = MutableStateFlow(emptySet<IntakeKey>())

    private class Training(val plan: Plan?, val running: Workout?)
    private class Intakes(val supplements: List<Supplement>, val logs: List<IntakeLog>, val justTaken: Set<IntakeKey>)

    /** Springt zu jeder vollen Minute, damit offene Einnahmen pünktlich erscheinen. */
    private val minutes: Flow<Instant> = flow {
        while (true) {
            val now = Instant.now()
            emit(now)
            delay(60_000 - now.toEpochMilli() % 60_000)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val intakes = today.flatMapLatest { day ->
        combine(data.supplements.observeAll(), data.supplements.observeLogs(day, day), justTaken, ::Intakes)
    }

    /** Null, bis alles einmal geladen ist. */
    val state: StateFlow<HomeState?> = combine(
        data.history.filterNotNull(),
        combine(data.plans.observeActive(), data.session.workout, ::Training),
        intakes,
        today,
        minutes,
    ) { history, training, intakes, today, now ->
        homeState(HomeInput(today, now, history, training.plan, training.running, intakes.supplements, intakes.logs, intakes.justTaken))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun take(intake: DueIntake) {
        val taken = intake.status != IntakeStatus.GENOMMEN
        if (taken) justTaken.update { it + intake.key }
        viewModelScope.launch {
            if (taken) data.supplements.log(IntakeLog(intake.key, true, Instant.now())) else data.supplements.clearLog(intake.key)
        }
    }

    fun start(day: PlanDay?, onStarted: () -> Unit) {
        viewModelScope.launch {
            data.session.start(day)
            onStarted()
        }
    }

    /** Der Wechsel rückt auf die nächste Pause vor, ab da geht es normal weiter. */
    fun pauseToday() {
        val plan = state.value?.plan ?: return
        val pause = plan.cycle.indexOf(null)
        if (pause >= 0) viewModelScope.launch { data.plans.save(plan.shiftTo(pause, today.value)) }
    }

    /** Die Krankheit endet gestern. Fing sie erst heute an, verschwindet sie. */
    fun healthyAgain() {
        val day = today.value
        val period = data.history.value?.sickOn(day) ?: return
        viewModelScope.launch {
            val yesterday: LocalDate = day.minusDays(1)
            if (period.from > yesterday) data.sick.delete(period.id) else data.sick.save(period.copy(to = yesterday))
        }
    }
}
