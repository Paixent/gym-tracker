package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.Instant

// Alle Änderungen an einem laufenden Training. Übungen und Sätze werden über ihre Position angesprochen, weil neue noch
// keine Id haben. Positionen, die es nicht gibt, ändern nichts, etwa bei einem zweiten Tipp auf einen gelöschten Satz.

// ---------------------------------------------------------------- Beginnen

/** [lastSets] sind die Sätze vom letzten Mal je Übung, siehe die gleichnamige Funktion. */
fun startWorkout(
    day: PlanDay,
    lastSets: Map<String, List<WorkoutSet>>,
    exercises: Map<String, Exercise>,
    now: Instant,
    bodyWeightKg: Double?,
): Workout = Workout(
    title = day.name,
    startedAt = now,
    planDayId = day.id,
    entries = day.exercises.map { planned ->
        WorkoutEntry(
            exerciseId = planned.exerciseId,
            sets = plannedSets(planned, lastSets[planned.exerciseId], exercises[planned.exerciseId]?.tracking),
            restSeconds = planned.restSeconds,
            supersetGroup = planned.supersetGroup,
            note = planned.note,
        )
    },
    bodyWeightKg = bodyWeightKg,
)

fun emptyWorkout(now: Instant, bodyWeightKg: Double?): Workout =
    Workout(title = "Freies Training", startedAt = now, bodyWeightKg = bodyWeightKg)

private const val FIRST_SECONDS = 45
private const val FIRST_METERS = 2000
private const val FIRST_DISTANCE_SECONDS = 12 * 60

/**
 * Aufwärmsätze wie beim letzten Mal, dazu so viele Arbeitssätze wie geplant mit den Werten vom letzten Mal. Waren es
 * damals weniger, wiederholt sich der letzte normale Satz. Beim ersten Mal kommen die Wiederholungen aus dem Plan.
 */
private fun plannedSets(planned: PlanExercise, last: List<WorkoutSet>?, tracking: Tracking?): List<WorkoutSet> {
    val (warmUps, working) = last.orEmpty().partition { it.kind == SetKind.AUFWAERMEN }
    val first = when (tracking) {
        Tracking.ZEIT -> WorkoutSet(seconds = planned.seconds ?: FIRST_SECONDS)
        Tracking.STRECKE -> WorkoutSet(seconds = planned.seconds ?: FIRST_DISTANCE_SECONDS, meters = planned.meters ?: FIRST_METERS)
        else -> WorkoutSet(reps = planned.repsMin, seconds = planned.seconds, meters = planned.meters)
    }
    val filler = (working.lastOrNull { it.kind != SetKind.DROPSATZ } ?: working.lastOrNull() ?: first).asPlanned()
    return warmUps.map { it.asPlanned(it.kind) } + List(planned.sets) { i -> working.getOrNull(i)?.let { it.asPlanned(it.kind) } ?: filler }
}

/** „Bis zum Versagen“ ist ein Ergebnis und kein Vorhaben, deshalb wird daraus wieder ein normaler Satz. */
private fun WorkoutSet.asPlanned(kind: SetKind = SetKind.NORMAL): WorkoutSet =
    copy(id = 0, doneAt = null, kind = if (kind == SetKind.BIS_VERSAGEN) SetKind.NORMAL else kind)

// ---------------------------------------------------------------- Letztes Mal

/** Abgehakte Sätze jeder Übung aus dem jeweils neuesten beendeten Training. */
fun lastSets(workouts: List<Workout>): Map<String, List<WorkoutSet>> {
    val result = HashMap<String, List<WorkoutSet>>()
    for (workout in workouts.filter { !it.running }.sortedByDescending { it.startedAt }) {
        for ((exerciseId, entries) in workout.entries.groupBy { it.exerciseId }) {
            if (exerciseId in result) continue
            val done = entries.flatMap { entry -> entry.sets.filter { it.done } }
            if (done.isNotEmpty()) result[exerciseId] = done
        }
    }
    return result
}

/** Je Satz der entsprechende vom letzten Mal oder null. Aufwärmsätze werden nur mit Aufwärmsätzen verglichen. */
fun Workout.previousSets(entryIndex: Int, lastSets: Map<String, List<WorkoutSet>>): List<WorkoutSet?> {
    val entry = entries.getOrNull(entryIndex) ?: return emptyList()
    val (warmUps, working) = lastSets[entry.exerciseId].orEmpty().partition { it.kind == SetKind.AUFWAERMEN }
    var warmUp = 0
    var work = 0
    return entry.sets.map { if (it.kind == SetKind.AUFWAERMEN) warmUps.getOrNull(warmUp++) else working.getOrNull(work++) }
}

// ---------------------------------------------------------------- Sätze

fun Workout.tickSet(entryIndex: Int, setIndex: Int, now: Instant): Workout =
    updateSet(entryIndex, setIndex) { if (it.done) it else it.copy(doneAt = now) }

fun Workout.untickSet(entryIndex: Int, setIndex: Int): Workout = updateSet(entryIndex, setIndex) { it.copy(doneAt = null) }

/** Schrittweite der Knöpfe für das Gewicht. */
val Exercise.weightStepKg: Double get() = if (equipment == Equipment.KURZHANTEL) 2.0 else 2.5

fun Workout.changeWeight(entryIndex: Int, setIndex: Int, steps: Int, exercise: Exercise): Workout =
    editSet(entryIndex, setIndex, exercise) { it.copy(weightKg = (it.weightKg ?: 0.0) + steps * exercise.weightStepKg) }

fun Workout.changeReps(entryIndex: Int, setIndex: Int, steps: Int): Workout =
    updateSet(entryIndex, setIndex) { it.copy(reps = ((it.reps ?: 0) + steps).coerceAtLeast(1)) }

/**
 * Ändert beliebige Werte, etwa nach einer Eingabe von Hand, und hebt zu kleine auf den kleinsten gültigen Wert an.
 *
 * Bei Körpergewichtsübungen darf das Gewicht negativ sein (Unterstützung), höchstens bis zum eigenen Körpergewicht.
 */
fun Workout.editSet(entryIndex: Int, setIndex: Int, exercise: Exercise, change: (WorkoutSet) -> WorkoutSet): Workout {
    val lowest = when {
        exercise.tracking != Tracking.KOERPERGEWICHT_WDH -> 0.0
        bodyWeightKg != null -> -bodyWeightKg
        else -> Double.NEGATIVE_INFINITY
    }
    return updateSet(entryIndex, setIndex) { old ->
        val new = change(old)
        new.copy(
            weightKg = new.weightKg?.takeIf { it.isFinite() }?.let { Math.round(it * 100) / 100.0 }?.coerceAtLeast(lowest),
            reps = new.reps?.coerceAtLeast(1),
            seconds = new.seconds?.coerceAtLeast(1),
            meters = new.meters?.coerceAtLeast(1),
        )
    }
}

fun Workout.changeKind(entryIndex: Int, setIndex: Int, kind: SetKind): Workout = updateSet(entryIndex, setIndex) { it.copy(kind = kind) }

/** Hängt einen offenen Satz mit den Werten des letzten an. */
fun Workout.addSet(entryIndex: Int): Workout =
    updateEntry(entryIndex) { it.copy(sets = it.sets + (it.sets.lastOrNull() ?: WorkoutSet()).asPlanned()) }

fun Workout.removeSet(entryIndex: Int, setIndex: Int): Workout =
    updateEntry(entryIndex) { entry -> entry.copy(sets = entry.sets.filterIndexed { i, _ -> i != setIndex }) }

// ---------------------------------------------------------------- Übungen

/** Hängt eine Übung an, mit so vielen Sätzen wie beim letzten Mal. */
fun Workout.addExercise(exercise: Exercise, lastSets: Map<String, List<WorkoutSet>>): Workout {
    val last = lastSets[exercise.id]
    val lastCount = last.orEmpty().count { it.kind != SetKind.AUFWAERMEN }
    val planned = PlanExercise(exerciseId = exercise.id).let { if (lastCount > 0) it.copy(sets = lastCount) else it }
    return copy(entries = entries + WorkoutEntry(exerciseId = exercise.id, sets = plannedSets(planned, last, exercise.tracking)))
}

fun Workout.removeEntry(entryIndex: Int): Workout =
    if (entryIndex in entries.indices) copy(entries = entries.filterIndexed { i, _ -> i != entryIndex }.withCleanSupersets()) else this

/**
 * Tauscht die Übung. Schon abgehakte Sätze gehören weiter zur alten Übung, sie bleibt dann mit ihnen stehen und die neue
 * folgt mit den restlichen Sätzen.
 */
fun Workout.replaceExercise(entryIndex: Int, exercise: Exercise, lastSets: Map<String, List<WorkoutSet>>): Workout {
    val old = entries.getOrNull(entryIndex) ?: return this
    if (old.exerciseId == exercise.id) return this
    val open = old.sets.count { !it.done && it.kind != SetKind.AUFWAERMEN }.coerceAtLeast(1)
    val sets = plannedSets(PlanExercise(exerciseId = exercise.id, sets = open), lastSets[exercise.id], exercise.tracking)
    val new = old.copy(exerciseId = exercise.id, sets = sets, note = "")
    val done = old.sets.filter { it.done }
    val replacement = if (done.isEmpty()) listOf(new) else listOf(old.copy(sets = done), new.copy(id = 0))
    return copy(entries = entries.take(entryIndex) + replacement + entries.drop(entryIndex + 1))
}

/** Verschiebt eine Übung an die Position [to]. Landet sie mitten in einem Supersatz, gehört sie dazu. */
fun Workout.moveEntry(from: Int, to: Int): Workout {
    if (from !in entries.indices || to !in entries.indices || from == to) return this
    val list = entries.toMutableList()
    val entry = list.removeAt(from)
    val before = list.getOrNull(to - 1)?.supersetGroup
    val after = list.getOrNull(to)?.supersetGroup
    val group = if (before != null && before == after) before else entry.supersetGroup.takeIf { it == before || it == after }
    list.add(to, entry.copy(supersetGroup = group))
    return copy(entries = list.withCleanSupersets())
}

/** Pause nach jedem Satz dieser Übung. */
fun Workout.changeRestSeconds(entryIndex: Int, seconds: Int): Workout =
    updateEntry(entryIndex) { it.copy(restSeconds = seconds.coerceIn(MIN_REST_SECONDS, MAX_REST_SECONDS)) }

private const val MIN_REST_SECONDS = 15
private const val MAX_REST_SECONDS = 600

fun Workout.changeNote(entryIndex: Int, note: String): Workout = updateEntry(entryIndex) { it.copy(note = note) }

// ---------------------------------------------------------------- Supersätze

fun Workout.linkWithNext(entryIndex: Int): Workout {
    val first = entries.getOrNull(entryIndex) ?: return this
    val second = entries.getOrNull(entryIndex + 1) ?: return this
    val group = first.supersetGroup ?: second.supersetGroup ?: entries.freeGroup()
    return copy(
        entries = entries.mapIndexed { i, entry ->
            val joins = i == entryIndex || i == entryIndex + 1 || entry.supersetGroup != null && entry.supersetGroup == second.supersetGroup
            if (joins) entry.copy(supersetGroup = group) else entry
        },
    )
}

/** Löst die Übung aus ihrem Supersatz. */
fun Workout.unlink(entryIndex: Int): Workout {
    val changed = updateEntry(entryIndex) { it.copy(supersetGroup = null) }
    return changed.copy(entries = changed.entries.withCleanSupersets())
}

private fun List<WorkoutEntry>.freeGroup(): Int = (maxOfOrNull { it.supersetGroup ?: 0 } ?: 0) + 1

/** Ein Supersatz sind mindestens zwei Übungen direkt nacheinander. Zerfällt einer, bekommt der hintere Teil eine neue Zahl. */
private fun List<WorkoutEntry>.withCleanSupersets(): List<WorkoutEntry> {
    val result = ArrayList<WorkoutEntry>(size)
    val used = HashSet<Int>()
    var free = freeGroup()
    var start = 0
    while (start < size) {
        val group = this[start].supersetGroup
        var end = start + 1
        while (group != null && end < size && this[end].supersetGroup == group) end++
        val kept = if (group == null || end - start < 2) null else if (used.add(group)) group else free++
        for (i in start until end) result += if (this[i].supersetGroup == kept) this[i] else this[i].copy(supersetGroup = kept)
        start = end
    }
    return result
}

// ---------------------------------------------------------------- Pausenuhr und Ende

/**
 * Ende der Pause nach dem zuletzt abgehakten Satz, auch wenn es schon vorbei ist. Null, wenn keine Pause vorgesehen ist:
 * im Supersatz, solange eine spätere Übung in dieser Runde noch fehlt, und vor einem Dropsatz.
 *
 * Weil die Zeit aus den Haken folgt, läuft die Uhr nach einem Neustart der App richtig weiter.
 */
val Workout.restEndsAt: Instant?
    get() {
        if (!running) return null
        var lastEntry = -1
        var lastSet = -1
        var last: Instant? = null
        entries.forEachIndexed { e, entry ->
            entry.sets.forEachIndexed { s, set ->
                val at = set.doneAt
                if (at != null && (last == null || at >= last)) {
                    last = at
                    lastEntry = e
                    lastSet = s
                }
            }
        }
        val tickedAt = last ?: return null
        val entry = entries[lastEntry]
        val next = entry.sets.getOrNull(lastSet + 1)
        val dropSetFollows = next != null && !next.done && next.kind == SetKind.DROPSATZ
        if (entry.restSeconds <= 0 || dropSetFollows || partnerFollows(lastEntry)) return null
        return tickedAt.plusSeconds(entry.restSeconds.toLong())
    }

private fun Workout.partnerFollows(entryIndex: Int): Boolean {
    val group = entries[entryIndex].supersetGroup ?: return false
    val round = entries[entryIndex].sets.count { it.done }
    return entries.drop(entryIndex + 1).any { partner ->
        partner.supersetGroup == group && partner.sets.count { it.done } < round && partner.sets.any { !it.done }
    }
}

/** Letzter Haken oder, solange es keinen gibt, der Beginn. */
val Workout.lastTickAt: Instant
    get() = maxOf(startedAt, entries.maxOfOrNull { entry -> entry.sets.maxOfOrNull { it.doneAt ?: startedAt } ?: startedAt } ?: startedAt)

private val FORGOTTEN_AFTER: Duration = Duration.ofHours(3)

/**
 * Ob die App nachfragen soll, weil drei Stunden nichts eingegeben wurde. Andere Eingaben als Haken stehen nicht im
 * Training, wer sie kennt, übergibt [lastInputAt]. Zum Beenden passt dann `finish(lastInputAt)`.
 */
fun Workout.isForgotten(now: Instant, lastInputAt: Instant = lastTickAt): Boolean =
    running && Duration.between(lastInputAt, now) >= FORGOTTEN_AFTER

/**
 * Beendet das Training und lässt weg, was nicht abgehakt wurde. Ohne einen einzigen Haken bleiben keine Übungen übrig,
 * so ein Training muss nicht gespeichert werden.
 */
fun Workout.finish(now: Instant): Workout {
    if (!running) return this
    val done = entries.map { entry -> entry.copy(sets = entry.sets.filter { it.done }) }.filter { it.sets.isNotEmpty() }
    return copy(endedAt = maxOf(now, lastTickAt), entries = done.withCleanSupersets())
}

// ---------------------------------------------------------------- Helfer

private inline fun Workout.updateEntry(entryIndex: Int, change: (WorkoutEntry) -> WorkoutEntry): Workout {
    if (entryIndex !in entries.indices) return this
    return copy(entries = entries.mapIndexed { i, entry -> if (i == entryIndex) change(entry) else entry })
}

private inline fun Workout.updateSet(entryIndex: Int, setIndex: Int, change: (WorkoutSet) -> WorkoutSet): Workout =
    updateEntry(entryIndex) { entry -> entry.copy(sets = entry.sets.mapIndexed { i, set -> if (i == setIndex) change(set) else set }) }
