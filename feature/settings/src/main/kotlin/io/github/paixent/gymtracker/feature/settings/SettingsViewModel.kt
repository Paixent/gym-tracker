package io.github.paixent.gymtracker.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.BackupException
import io.github.paixent.gymtracker.core.data.BackupSummary
import io.github.paixent.gymtracker.core.data.StoredBackup
import io.github.paixent.gymtracker.core.model.AppSettings
import io.github.paixent.gymtracker.core.model.formatTime
import io.github.paixent.gymtracker.core.ui.AppServices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val MAX_GOAL = 7

class SettingsViewModel(services: AppServices) : ViewModel() {
    private val data = services.data

    class State(val settings: AppSettings, /** „Kreatin 8:00, Magnesium 21:00“ */ val supplements: String)

    val state: StateFlow<State?> = combine(data.settings.settings, data.supplements.observeAll(), services.today) { settings, supplements, today ->
        val active = supplements.filter { it.endDate == null || it.endDate!! > today }
        State(settings, active.flatMap { supplement -> supplement.times.map { "${supplement.name} ${formatTime(it)}" } }.joinToString(", "))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(change: (AppSettings) -> AppSettings) {
        viewModelScope.launch { data.settings.update(change) }
    }

    fun changeGoal(by: Int) = change { it.copy(weeklyGoal = (it.weeklyGoal + by).coerceIn(1, MAX_GOAL)) }
}

/** Sicherungen im Ordner, den man selbst ausgesucht hat. */
class BackupViewModel(private val services: AppServices) : ViewModel() {
    private val data = services.data

    sealed interface State {
        data object Loading : State
        data object NoFolder : State
        class Ready(val backups: List<StoredBackup>) : State

        /** Der Ordner ist weg oder nicht mehr erlaubt. */
        class Problem(val text: String) : State
    }

    class Question(val file: Uri, val summary: BackupSummary)

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    /** Vor dem Einspielen wird immer gefragt. */
    private val _question = MutableStateFlow<Question?>(null)
    val question: StateFlow<Question?> = _question

    val today: StateFlow<LocalDate> = services.today

    init {
        viewModelScope.launch { data.settings.settings.map { it.backupFolder }.distinctUntilChanged().collect { refresh(it != null) } }
    }

    private suspend fun refresh(hasFolder: Boolean) {
        _state.value = if (!hasFolder) State.NoFolder else try {
            State.Ready(data.backupStore.list())
        } catch (e: BackupException) {
            State.Problem(e.message)
        }
    }

    fun useFolder(tree: Uri, say: (String) -> Unit) = work(say) {
        data.backupStore.useFolder(tree)
        data.backupStore.write()
        refresh(true)
        "Erste Sicherung ist gespeichert"
    }

    fun backUpNow(say: (String) -> Unit) = work(say) {
        data.backupStore.write()
        refresh(true)
        "Gesichert"
    }

    fun ask(file: Uri, say: (String) -> Unit) = work(say) {
        if (data.session.workout.value != null) return@work "Beende erst dein Training"
        _question.value = Question(file, data.backupStore.inspect(file))
        null
    }

    fun cancelRestore() {
        _question.value = null
    }

    /** Sichert vorher den jetzigen Stand. Läuft zu Ende, auch wenn man den Bildschirm verlässt. */
    fun restore(say: (String) -> Unit) {
        val file = _question.value?.file ?: return
        _question.value = null
        if (_busy.value) return
        _busy.value = true
        services.scope.launch {
            try {
                data.backupStore.restore(file)
                data.session.reload()
                say("Deine Daten sind wieder da")
            } catch (e: BackupException) {
                say(e.message)
            } finally {
                _busy.value = false
            }
        }
    }

    private fun work(say: (String) -> Unit, action: suspend () -> String?) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                action()?.let(say)
            } catch (e: BackupException) {
                say(e.message)
            } finally {
                _busy.value = false
            }
        }
    }
}
