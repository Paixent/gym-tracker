package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutSet
import io.github.paixent.gymtracker.core.model.addExercise
import io.github.paixent.gymtracker.core.model.advance
import io.github.paixent.gymtracker.core.model.emptyWorkout
import io.github.paixent.gymtracker.core.model.isForgotten
import io.github.paixent.gymtracker.core.model.lastTickAt
import io.github.paixent.gymtracker.core.model.replaceExercise
import io.github.paixent.gymtracker.core.model.restEndsAt
import io.github.paixent.gymtracker.core.model.startWorkout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Eine laufende Pause. Vom Beginn bis zum Ende leert sich der Balken. */
data class Rest(val startedAt: Instant, val endsAt: Instant)

/**
 * Das laufende Training. Nur hier wird es geändert: sofort im Speicher, damit jeder Tipp ohne Wartezeit sichtbar ist, und
 * gleich danach in der Datenbank, damit nach einem Absturz nichts fehlt.
 */
class TrainingSession internal constructor(
    private val workouts: WorkoutRepository,
    private val plans: PlanRepository,
    private val exercises: ExerciseRepository,
    private val bodyWeights: BodyWeightRepository,
    private val scope: CoroutineScope,
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val _workout = MutableStateFlow<Workout?>(null)
    private val _loaded = MutableStateFlow(false)
    private val _entry = MutableStateFlow(0)
    private val changes = Channel<Unit>(Channel.CONFLATED)

    /** Schreibt nacheinander, damit Beenden nie eine noch laufende Änderung überholt. */
    private val writing = Mutex()

    /** Null, wenn keines läuft oder [loaded] noch false ist. */
    val workout: StateFlow<Workout?> = _workout

    /** False, bis nach dem Start der App feststeht, ob ein Training läuft. */
    val loaded: StateFlow<Boolean> = _loaded

    /** Stelle der Übung, die gerade offen ist. */
    val entry: StateFlow<Int> = _entry

    private val _completed = MutableSharedFlow<Workout>(extraBufferCapacity = 4)

    /** Jedes Training, sobald es beendet und gespeichert ist. */
    val completed: SharedFlow<Workout> = _completed

    private class RestChange(val tick: Instant, val endsAt: Instant)

    private val restChange = MutableStateFlow<RestChange?>(null)

    /** Die Pause nach dem letzten Haken, auch wenn sie schon abgelaufen ist. Null ohne Pause oder nach dem letzten Satz. */
    val rest: StateFlow<Rest?> = combine(_workout, restChange, ::restOf).stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            val running = workouts.observeRunning().first()
            writing.withLock {
                if (_workout.value == null && running != null) {
                    _workout.value = running
                    _entry.value = running.entries.indexOfFirst { entry -> entry.sets.any { !it.done } }.coerceAtLeast(0)
                }
                _loaded.value = true
            }
            for (change in changes) writing.withLock { save() }
        }
    }

    /** Beginnt ein Training nach [day] oder ohne Plan. Läuft schon eines, geht es damit weiter. */
    suspend fun start(day: PlanDay?): Workout {
        loaded.first { it }
        return writing.withLock {
            _workout.value ?: create(day).also {
                _entry.value = 0
                restChange.value = null
                _workout.value = it
            }
        }
    }

    private suspend fun create(day: PlanDay?): Workout {
        val now = clock()
        val bodyWeight = bodyWeights.latest(now.atZone(zone()).toLocalDate())?.kg
        val new = if (day == null) emptyWorkout(now, bodyWeight) else {
            val ids = day.exercises.map { it.exerciseId }
            startWorkout(day, lastSets(ids), exercises.get(ids), now, bodyWeight)
        }
        return workouts.start(new)
    }

    suspend fun lastSets(exerciseIds: Collection<String>): Map<String, List<WorkoutSet>> =
        workouts.lastPerformances(exerciseIds, before = _workout.value?.startedAt).mapValues { it.value.entry.sets }

    /** Ändert das laufende Training. Ohne eines passiert nichts. */
    fun edit(change: (Workout) -> Workout) {
        _workout.update { it?.let(change) }
        _entry.update { it.coerceIn(0, (_workout.value?.entries?.lastIndex ?: 0).coerceAtLeast(0)) }
        changes.trySend(Unit)
    }

    fun openEntry(index: Int) {
        if (index in _workout.value?.entries.orEmpty().indices) _entry.value = index
    }

    /** Hängt eine Übung an und öffnet sie. */
    suspend fun add(exercise: Exercise) {
        val last = lastSets(listOf(exercise.id))
        edit { it.addExercise(exercise, last) }
        openEntry(_workout.value?.entries?.lastIndex ?: 0)
    }

    /** Tauscht die Übung an dieser Stelle. Schon abgehakte Sätze bleiben bei der alten. */
    suspend fun replace(index: Int, exercise: Exercise) {
        val last = lastSets(listOf(exercise.id))
        val before = _workout.value?.entries?.size ?: return
        edit { it.replaceExercise(index, exercise, last) }
        openEntry(index + (_workout.value?.entries?.size ?: before) - before)
    }

    fun changeRest(by: Duration) {
        val rest = rest.value ?: return
        val end = maxOf(clock().plusSeconds(1), rest.endsAt + by)
        restChange.value = RestChange(rest.startedAt, end)
    }

    fun skipRest() {
        val rest = rest.value ?: return
        restChange.value = RestChange(rest.startedAt, rest.startedAt)
    }

    /**
     * Beendet das Training und lässt den Plan weiterlaufen. Null, wenn kein Satz abgehakt war; dann bleibt nichts davon übrig.
     */
    suspend fun finish(at: Instant = clock()): Workout? = writing.withLock {
        val running = _workout.value ?: return null
        save()
        val finished = workouts.finish(running.id, at)
        _workout.value = null
        restChange.value = null
        finished?.planDayId?.let { dayId -> advancePlan(dayId, finished.date(zone())) }
        finished?.also { _completed.tryEmit(it) }
    }

    /**
     * Beendet ein vergessenes Training mit der Zeit der letzten Eingabe.
     *
     * @return false, wenn keines vergessen ist
     */
    suspend fun finishForgotten(): Boolean {
        loaded.first { it }
        val running = _workout.value ?: return false
        val lastInput = workouts.lastInputAt() ?: running.lastTickAt
        if (!running.isForgotten(clock(), lastInput)) return false
        finish(lastInput)
        return true
    }

    /** Liest nach dem Einspielen einer Sicherung neu, ob ein Training läuft. */
    suspend fun reload() = writing.withLock {
        restChange.value = null
        _entry.value = 0
        _workout.value = workouts.observeRunning().first()
    }

    suspend fun discard() = writing.withLock {
        val running = _workout.value ?: return@withLock
        workouts.discard(running.id)
        _workout.value = null
        restChange.value = null
    }

    private suspend fun advancePlan(dayId: Long, date: LocalDate) {
        val plan = plans.observeActive().first() ?: return
        plans.update(plan.id) { it.advance(dayId, date) }
    }

    /** Neue Sätze bekommen dabei ihre Id. Hat sich inzwischen etwas geändert, übernimmt sie erst das nächste Speichern. */
    private suspend fun save() {
        val now = _workout.value ?: return
        val saved = workouts.saveRunning(now, clock())
        if (saved != null) _workout.compareAndSet(now, saved)
    }

    private fun restOf(workout: Workout?, change: RestChange?): Rest? {
        if (workout == null || workout.entries.none { entry -> entry.sets.any { !it.done } }) return null
        val planned = workout.restEndsAt ?: return null
        val tick = workout.lastTickAt
        val changed = change?.takeIf { it.tick == tick }?.endsAt
        return Rest(tick, changed ?: planned).takeIf { it.endsAt > it.startedAt }
    }
}
