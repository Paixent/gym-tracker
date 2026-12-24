package io.github.paixent.gymtracker.feature.supplements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.DueIntake
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.trainingDays
import io.github.paixent.gymtracker.core.ui.AppServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class SupplementsViewModel(private val services: AppServices) : ViewModel() {
    private val data = services.data
    private val chosenId = MutableStateFlow<Long?>(null)

    /** Null ist der laufende Monat. */
    private val month = MutableStateFlow<YearMonth?>(null)

    private class Month(val month: YearMonth, val today: LocalDate, val logs: List<IntakeLog>)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val shownMonth = combine(month, services.today) { month, today -> (month ?: YearMonth.from(today)) to today }.flatMapLatest { (month, today) ->
        data.supplements.observeLogs(minOf(month.atDay(1), today), maxOf(month.atEndOfMonth(), today)).map { Month(month, today, it) }
    }

    private val trainingDays = data.history.filterNotNull().map { trainingDays(it.workouts, it.zone) }

    val state: StateFlow<SupplementsState?> = combine(data.supplements.observeAll(), shownMonth, chosenId, trainingDays, data.session.workout) { all, month, chosen, trainingDays, running ->
        // Ein laufendes Training macht den Tag schon zum Trainingstag.
        val days = if (running == null) trainingDays else trainingDays + running.date(ZoneId.systemDefault())
        supplementsState(all, month.logs, chosen, month.month, days, Instant.now(), ZoneId.systemDefault())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _draft = MutableStateFlow<SupplementDraft?>(null)

    /** Offen, solange das Blatt zum Eintragen offen ist. */
    val draft: StateFlow<SupplementDraft?> = _draft

    fun choose(id: Long) {
        chosenId.value = id
    }

    fun move(by: Long) {
        val state = state.value ?: return
        if (if (by < 0) !state.canGoBack else !state.canGoForward) return
        month.value = state.month.plusMonths(by).takeIf { it != YearMonth.from(state.today) }
    }

    fun take(intake: DueIntake) {
        viewModelScope.launch {
            if (intake.status == IntakeStatus.GENOMMEN) data.supplements.clearLog(intake.key) else data.supplements.log(IntakeLog(intake.key, true, Instant.now()))
        }
    }

    /** Meldet, ob an dem Tag danach alles genommen ist. */
    fun toggleDay(supplement: Supplement, date: LocalDate, onDone: (taken: Boolean) -> Unit) {
        viewModelScope.launch {
            val toggle = dayToggle(supplement, date, data.supplements.observeLogs(date, date).first())
            for (key in toggle.clear) data.supplements.clearLog(key)
            for (key in toggle.take) data.supplements.log(IntakeLog(key, true, Instant.now()))
            onDone(toggle.clear.isEmpty())
        }
    }

    fun edit(supplement: Supplement?) {
        _draft.value = if (supplement == null) SupplementDraft() else SupplementDraft(supplement)
    }

    fun change(change: (SupplementDraft) -> SupplementDraft) {
        _draft.value = _draft.value?.let(change)
    }

    fun closeDraft() {
        _draft.value = null
    }

    /** False, wenn der Name fehlt. */
    fun save(onSaved: (Supplement) -> Unit): Boolean {
        val supplement = _draft.value?.toSupplement(services.today.value) ?: return false
        _draft.value = null
        viewModelScope.launch {
            val saved = data.supplements.save(supplement)
            chosenId.value = saved.id
            onSaved(saved)
        }
        return true
    }

    /** Vergangene Tage bleiben im Verlauf. */
    fun delete() {
        val supplement = _draft.value?.original ?: return
        _draft.value = null
        val today = services.today.value
        viewModelScope.launch {
            if (supplement.startDate >= today) data.supplements.delete(supplement.id) else data.supplements.save(supplement.copy(endDate = today))
        }
    }
}
