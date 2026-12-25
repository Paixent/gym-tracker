package io.github.paixent.gymtracker.feature.training

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.Rest
import io.github.paixent.gymtracker.core.model.AppSettings
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.KnownGym
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.Raise
import io.github.paixent.gymtracker.core.model.SetField
import io.github.paixent.gymtracker.core.model.SetKind
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import io.github.paixent.gymtracker.core.model.addSet
import io.github.paixent.gymtracker.core.model.addWarmUp
import io.github.paixent.gymtracker.core.model.barFor
import io.github.paixent.gymtracker.core.model.brokenRecords
import io.github.paixent.gymtracker.core.model.changeKind
import io.github.paixent.gymtracker.core.model.changeNote
import io.github.paixent.gymtracker.core.model.changeRestSeconds
import io.github.paixent.gymtracker.core.model.day
import io.github.paixent.gymtracker.core.model.moveEntry
import io.github.paixent.gymtracker.core.model.nextInSuperset
import io.github.paixent.gymtracker.core.model.raise
import io.github.paixent.gymtracker.core.model.removeEntry
import io.github.paixent.gymtracker.core.model.removeSet
import io.github.paixent.gymtracker.core.model.setValue
import io.github.paixent.gymtracker.core.model.superset
import io.github.paixent.gymtracker.core.model.text
import io.github.paixent.gymtracker.core.model.tickSet
import io.github.paixent.gymtracker.core.model.unlink
import io.github.paixent.gymtracker.core.model.untickSet
import io.github.paixent.gymtracker.core.model.visitedPlaces
import io.github.paixent.gymtracker.core.model.withBar
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.FoundPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/** Stelle eines Satzes im laufenden Training. */
data class SetPosition(val entry: Int, val set: Int)

/** Was zu den Zahlen im Training dazugehört und im Hintergrund berechnet wird. */
class TrainingInfo(
    val exercises: Map<String, Exercise> = emptyMap(),
    /** Sätze vom letzten Mal je Übung. */
    val last: Map<String, List<WorkoutSet>> = emptyMap(),
    /** Sätze, die gerade alles von früher schlagen. */
    val records: Set<SetPosition> = emptySet(),
    /** Der Tag im Plan, nach dem trainiert wird, für die Ziele. */
    val planDay: PlanDay? = null,
    val places: List<Place> = emptyList(),
    val locate: Boolean = true,
    val settings: AppSettings = AppSettings(),
)

sealed interface TrainingSheet {
    data class Number(val set: Int, val field: SetField) : TrainingSheet
    data class Kind(val set: Int) : TrainingSheet
    data object More : TrainingSheet
    data object Note : TrainingSheet
    data object Order : TrainingSheet
    data object Superset : TrainingSheet
    data class Plates(val set: Int) : TrainingSheet
    data object Finish : TrainingSheet
    data object ChoosePlace : TrainingSheet
    data object NewPlace : TrainingSheet
}

class TrainingViewModel(private val services: AppServices) : ViewModel() {
    private val data = services.data
    private val session = data.session

    val workout: StateFlow<Workout?> = session.workout
    val loaded: StateFlow<Boolean> = session.loaded
    val entryIndex: StateFlow<Int> = session.entry
    val rest: StateFlow<Rest?> = session.rest

    var sheet by mutableStateOf<TrainingSheet?>(null)

    /** Angetippter Satz. Ohne ist es der erste offene. */
    var selected by mutableStateOf<Int?>(null)
        private set

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val last = session.workout.map { workout -> workout?.entries.orEmpty().mapTo(LinkedHashSet()) { it.exerciseId } }
        .distinctUntilChanged().map { session.lastSets(it) }

    val info: StateFlow<TrainingInfo> = combine(
        data.history.filterNotNull(),
        session.workout,
        last,
        combine(data.plans.observeActive(), data.places.observeAll(), data.settings.settings, ::Triple),
    ) { history, workout, last, (plan: Plan?, places, settings) ->
        val records = if (workout == null) emptySet() else
            brokenRecords(workout, history.workouts, history.exercises).mapTo(HashSet()) { SetPosition(it.entryIndex, it.setIndex) }
        val visited = visitedPlaces(history.workouts, places, history.zone).map { it.place }
        TrainingInfo(history.exercises, last, records, plan?.day(workout?.planDayId), (visited + places).distinctBy { it.id }, settings.locateGym, settings)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainingInfo())

    private fun exercise(entry: Int): Exercise? = workout.value?.entries?.getOrNull(entry)?.let { info.value.exercises[it.exerciseId] }

    // ------------------------------------------------------------ Sätze

    fun toggle(set: Int) {
        val entry = entryIndex.value
        val now = workout.value?.entries?.getOrNull(entry)?.sets?.getOrNull(set) ?: return
        selected = null
        if (now.done) return session.edit { it.untickSet(entry, set) }
        session.edit { it.tickSet(entry, set, Instant.now()) }
        followSuperset(entry)
        viewModelScope.launch(Dispatchers.Default) {
            val history = data.history.value ?: return@launch
            val workout = workout.value ?: return@launch
            brokenRecords(workout, history.workouts, history.exercises).find { it.entryIndex == entry && it.setIndex == set }
                ?.let { _messages.send("Neuer Rekord: ${it.set.text(history.exercises[it.exerciseId]?.tracking)}") }
        }
    }

    /** Im Supersatz geht es gleich mit der nächsten Übung weiter, aber erst, wenn man den Haken gesehen hat. */
    private fun followSuperset(entry: Int) {
        if (workout.value?.nextInSuperset(entry) == null) return
        viewModelScope.launch {
            delay(SHOW_TICK_MILLIS)
            // Inzwischen kann der Haken wieder weg oder eine andere Übung offen sein.
            if (entryIndex.value == entry && selected == null) workout.value?.nextInSuperset(entry)?.let(::openEntry)
        }
    }

    fun select(set: Int) {
        selected = if (selected == set) null else set
    }

    fun step(set: Int, field: SetField, step: Int) {
        val exercise = exercise(entryIndex.value) ?: return
        val now = workout.value?.entries?.getOrNull(entryIndex.value)?.sets?.getOrNull(set) ?: return
        enter(set, field, field.valueOf(now) + step * field.step(exercise))
    }

    fun enter(set: Int, field: SetField, value: Double) {
        val entry = entryIndex.value
        val exercise = exercise(entry) ?: return
        session.edit { it.setValue(entry, set, field, value, exercise) }
    }

    fun addSet() {
        selected = null
        session.edit { it.addSet(entryIndex.value) }
    }

    fun removeSet(set: Int) {
        selected = null
        session.edit { it.removeSet(entryIndex.value, set) }
    }

    fun setKind(set: Int, kind: SetKind) = session.edit { it.changeKind(entryIndex.value, set, kind) }

    // ------------------------------------------------------------ Übungen

    fun openEntry(index: Int) {
        selected = null
        session.openEntry(index)
    }

    fun changeRestSeconds(step: Int) {
        val entry = entryIndex.value
        session.edit { it.changeRestSeconds(entry, it.entries[entry].restSeconds + step * 15) }
    }

    /** Verbindet die offene Übung mit der an [other]. Sie bleibt offen, auch wenn sie dabei ihre Stelle wechselt. */
    fun superset(other: Int) {
        val open = entryIndex.value
        val before = workout.value?.entries?.getOrNull(open) ?: return
        selected = null
        session.edit { it.superset(open, other) }
        val entries = workout.value?.entries.orEmpty()
        val now = entries.indices.filter { entries[it].exerciseId == before.exerciseId && entries[it].sets == before.sets }.minByOrNull { abs(it - open) }
        if (now != null) session.openEntry(now)
    }

    fun unlink() = session.edit { it.unlink(entryIndex.value) }

    fun addWarmUp() {
        val exercise = exercise(entryIndex.value) ?: return
        selected = null
        session.edit { it.addWarmUp(entryIndex.value, exercise) }
    }

    fun raise(raise: Raise) = session.edit { it.raise(entryIndex.value, raise) }

    /** Ein Tipp ändert die Stange um 2,5 kg. */
    fun changeBar(step: Int) {
        val exercise = exercise(entryIndex.value) ?: return
        viewModelScope.launch { data.settings.update { it.withBar(exercise, it.barFor(exercise) + step * 2.5) } }
    }

    fun setNote(note: String) = session.edit { it.changeNote(entryIndex.value, note.trim()) }

    /** Die offene Übung bleibt offen, auch wenn sie dabei ihre Stelle wechselt. */
    fun moveUp(index: Int) {
        if (index <= 0) return
        val open = entryIndex.value
        session.edit { it.moveEntry(index, index - 1) }
        session.openEntry(if (open == index) index - 1 else if (open == index - 1) index else open)
    }

    fun removeEntry(index: Int) {
        selected = null
        val open = entryIndex.value
        session.edit { it.removeEntry(index) }
        session.openEntry(if (open > index) open - 1 else open)
    }

    // ------------------------------------------------------------ Pause und Ende

    fun changeRest(seconds: Long) = session.changeRest(Duration.ofSeconds(seconds))

    fun skipRest() = session.skipRest()

    /** Fragt nach, wenn noch etwas offen ist oder das Training nicht als Besuch zählt. */
    fun finishOrAsk(onFinished: (workoutId: Long?) -> Unit) {
        val workout = workout.value ?: return
        val open = workout.entries.any { entry -> entry.sets.any { !it.done } }
        if (open || workout.doneSets < GameRules().minSetsForVisit) sheet = TrainingSheet.Finish else finish(onFinished)
    }

    fun finish(onFinished: (workoutId: Long?) -> Unit) {
        sheet = null
        viewModelScope.launch { onFinished(session.finish()?.id) }
    }

    fun discard(onDone: () -> Unit) {
        sheet = null
        viewModelScope.launch {
            session.discard()
            onDone()
        }
    }

    // ------------------------------------------------------------ Gym

    fun setPlace(id: Long?) = session.edit { it.copy(placeId = id) }

    /** Der Standort von eben, damit ein neues Gym beim nächsten Mal erkannt wird. */
    private var here: FoundPlace.Unknown? = null

    /** Gyms aus der Liste, die am jetzigen Standort in Frage kommen. */
    val nearby: List<KnownGym> get() = here?.nearby.orEmpty()

    fun savePlace(name: String) = savePlace(Place(name = name.trim(), lat = here?.lat, lon = here?.lon))

    fun savePlace(gym: KnownGym) = savePlace(Place(name = gym.name, lat = gym.lat, lon = gym.lon, directoryId = gym.directoryId))

    private fun savePlace(new: Place) {
        viewModelScope.launch {
            val place = data.places.save(new)
            setPlace(place.id)
            _messages.send("${place.name} gemerkt")
        }
    }

    /**
     * Sucht das Gym zum Standort: erst unter den eigenen, dann in der mitgelieferten Liste. Kennt es keine von beiden,
     * fragt die App einmal nach dem Namen.
     */
    fun recognisePlace() {
        viewModelScope.launch {
            if (workout.value?.placeId != null || !data.settings.settings.first().locateGym) return@launch
            when (val found = services.findPlace()) {
                is FoundPlace.Known -> if (workout.value?.placeId == null) setPlace(found.place.id)
                is FoundPlace.Unknown -> {
                    here = found
                    if (workout.value != null && workout.value?.placeId == null && sheet == null) sheet = TrainingSheet.NewPlace
                }
                null -> Unit
            }
        }
    }
}

private const val SHOW_TICK_MILLIS = 420L

/** Der erste offene Satz, -1, wenn alle geschafft sind. */
internal val WorkoutEntry.firstOpen: Int get() = sets.indexOfFirst { !it.done }

