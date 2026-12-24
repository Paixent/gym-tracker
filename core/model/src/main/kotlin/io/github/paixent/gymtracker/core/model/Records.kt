package io.github.paixent.gymtracker.core.model

enum class RecordKind { SCHWERSTER_SATZ, MEISTE_WDH, BESTES_MAXIMUM }

/** Bestleistung mit dem Training, in dem sie zuerst erreicht wurde. */
data class RecordSet(val workout: Workout, val set: WorkoutSet, val oneRepMaxKg: Double?)

/** Bestwerte einer Übung. Bei Körpergewichtsübungen zählt als Gewicht nur das Zusatzgewicht. */
class ExerciseRecords internal constructor(
    val heaviest: RecordSet?,
    val bestOneRepMax: RecordSet?,
    /** Vom schwersten zum leichtesten, dabei immer mehr Wiederholungen. */
    private val repsByWeight: List<RecordSet>,
) {
    val mostReps: RecordSet? get() = repsByWeight.lastOrNull()

    /** Meiste Wiederholungen mit [minWeightKg] oder mehr. */
    fun mostReps(minWeightKg: Double): RecordSet? = repsByWeight.lastOrNull { (it.set.weightKg ?: 0.0) >= minWeightKg }
}

fun exerciseRecords(exerciseId: String, workouts: List<Workout>, exercises: Map<String, Exercise>): ExerciseRecords {
    val book = RecordBook(exercises)
    for (workout in workouts.sortedBy { it.startedAt }) book.add(workout) { it == exerciseId }
    return book.recordsOf(exerciseId)
}

/** Ein Satz, der mindestens einen Rekord gebrochen hat. Die Nummern zeigen auf [Workout.entries] und deren Sätze. */
data class BrokenRecord(
    val exerciseId: String,
    val entryIndex: Int,
    val setIndex: Int,
    val set: WorkoutSet,
    val kinds: Set<RecordKind>,
)

/**
 * Sätze in [workout], die alles aus früheren Trainings schlagen. Gleichstand ist kein Rekord, das erste Training
 * einer Übung auch nicht. Je Übung und Art gilt nur der beste Satz, damit Steigern im Training nicht mehrfach zählt.
 *
 * [history] darf unsortiert sein, spätere Trainings und [workout] selbst enthalten.
 */
fun brokenRecords(workout: Workout, history: List<Workout>, exercises: Map<String, Exercise>): List<BrokenRecord> {
    val relevant = workout.entries.mapTo(HashSet()) { it.exerciseId }
    val book = RecordBook(exercises)
    for (earlier in history) if (earlier.startedAt < workout.startedAt) book.add(earlier) { it in relevant }
    return book.brokenBy(workout)
}

/** Bestwerte aller Übungen, Training für Training aufgebaut. */
internal class RecordBook(private val exercises: Map<String, Exercise>) {
    private val best = HashMap<String, Best>()

    inline fun add(workout: Workout, wanted: (exerciseId: String) -> Boolean = { true }) {
        for (entry in workout.entries) if (wanted(entry.exerciseId)) addEntry(workout, entry)
    }

    fun addEntry(workout: Workout, entry: WorkoutEntry) {
        val tracking = exercises[entry.exerciseId]?.tracking
        var bestOfExercise = best[entry.exerciseId]
        for (set in entry.sets) {
            val weight = set.comparableWeightKg(tracking) ?: continue
            val known = bestOfExercise ?: Best().also {
                best[entry.exerciseId] = it
                bestOfExercise = it
            }
            known.add(workout, set, weight, set.oneRepMaxKg(tracking, workout.bodyWeightKg))
        }
    }

    fun recordsOf(exerciseId: String): ExerciseRecords =
        best[exerciseId]?.let { ExerciseRecords(it.heaviest, it.oneRepMax, it.repsByWeight.toList()) }
            ?: ExerciseRecords(null, null, emptyList())

    fun brokenBy(workout: Workout): List<BrokenRecord> {
        val today = LinkedHashMap<String, Candidates>()
        workout.entries.forEachIndexed { entryIndex, entry ->
            val old = best[entry.exerciseId] ?: return@forEachIndexed
            val tracking = exercises[entry.exerciseId]?.tracking
            entry.sets.forEachIndexed { setIndex, set ->
                val weight = set.comparableWeightKg(tracking) ?: return@forEachIndexed
                val oneRepMax = set.oneRepMaxKg(tracking, workout.bodyWeightKg)
                if (!old.isBeatenBy(weight, set.reps ?: 0, oneRepMax)) return@forEachIndexed
                val candidate = Candidate(entryIndex, setIndex, set, weight, oneRepMax)
                today.getOrPut(entry.exerciseId, ::Candidates).add(candidate, old)
            }
        }
        return today.flatMap { (exerciseId, candidates) -> candidates.toRecords(exerciseId) }
            .sortedWith(compareBy({ it.entryIndex }, { it.setIndex }))
    }

    /** Legt nur bei einer neuen Bestleistung etwas an, denn hier kommt jeder Satz aus allen Jahren vorbei. */
    private class Best {
        var heaviest: RecordSet? = null
        var heaviestKg = 0.0
        var oneRepMax: RecordSet? = null
        val repsByWeight = ArrayList<RecordSet>()

        fun add(workout: Workout, set: WorkoutSet, weight: Double, max: Double?) {
            val reps = set.reps ?: 0
            val heavy = heaviest
            if (heavy == null || weight > heaviestKg || weight == heaviestKg && reps > (heavy.set.reps ?: 0)) {
                heaviest = RecordSet(workout, set, max)
                heaviestKg = weight
            }
            if (max.beats(oneRepMax?.oneRepMaxKg) || oneRepMax == null && max != null) oneRepMax = RecordSet(workout, set, max)
            if (reps > repsFrom(weight)) {
                repsByWeight.removeAll { (it.set.weightKg ?: 0.0) <= weight && (it.set.reps ?: 0) <= reps }
                val at = repsByWeight.indexOfFirst { (it.set.weightKg ?: 0.0) < weight }
                repsByWeight.add(if (at < 0) repsByWeight.size else at, RecordSet(workout, set, max))
            }
        }

        fun isBeatenBy(weight: Double, reps: Int, max: Double?): Boolean =
            weight > heaviestKg || reps > repsFrom(weight) || max.beats(oneRepMax?.oneRepMaxKg)

        /** Meiste Wiederholungen mit diesem Gewicht oder mehr, 0 ohne Vergleich. */
        fun repsFrom(weight: Double): Int {
            for (i in repsByWeight.indices.reversed()) {
                val set = repsByWeight[i].set
                if ((set.weightKg ?: 0.0) >= weight) return set.reps ?: 0
            }
            return 0
        }
    }

    private class Candidate(val entryIndex: Int, val setIndex: Int, val set: WorkoutSet, val weight: Double, val oneRepMax: Double?) {
        val reps: Int = set.reps ?: 0
    }

    private class Candidates {
        private var heaviest: Candidate? = null
        private var mostReps: Candidate? = null
        private var oneRepMax: Candidate? = null

        fun add(c: Candidate, old: Best) {
            val heavy = heaviest
            if (c.weight > old.heaviestKg && (heavy == null || c.weight > heavy.weight || c.weight == heavy.weight && c.reps > heavy.reps)) {
                heaviest = c
            }
            val oldReps = old.repsFrom(c.weight)
            val most = mostReps
            if (oldReps in 1 until c.reps && (most == null || c.reps > most.reps || c.reps == most.reps && c.weight > most.weight)) {
                mostReps = c
            }
            if (c.oneRepMax.beats(old.oneRepMax?.oneRepMaxKg) && (oneRepMax == null || c.oneRepMax.beats(oneRepMax?.oneRepMax))) {
                oneRepMax = c
            }
        }

        fun toRecords(exerciseId: String): List<BrokenRecord> {
            val kinds = LinkedHashMap<Candidate, MutableSet<RecordKind>>()
            heaviest?.let { kinds.getOrPut(it, ::linkedSetOf) += RecordKind.SCHWERSTER_SATZ }
            mostReps?.let { kinds.getOrPut(it, ::linkedSetOf) += RecordKind.MEISTE_WDH }
            oneRepMax?.let { kinds.getOrPut(it, ::linkedSetOf) += RecordKind.BESTES_MAXIMUM }
            return kinds.map { (c, k) -> BrokenRecord(exerciseId, c.entryIndex, c.setIndex, c.set, k) }
        }
    }
}

/** Rundungsfehler sollen keinen Rekord ergeben: 100 kg × 8 und 95 kg × 10 sind gleich gut. */
private const val TIE_KG = 0.01

private fun Double?.beats(old: Double?): Boolean = this != null && old != null && this > old + TIE_KG

val RecordKind.nameDe: String
    get() = when (this) {
        RecordKind.SCHWERSTER_SATZ -> "Schwerster Satz"
        RecordKind.BESTES_MAXIMUM -> "Bestes geschätztes Maximum"
        RecordKind.MEISTE_WDH -> "Meiste Wiederholungen"
    }

private val RECORD_WEIGHT = listOf(RecordKind.SCHWERSTER_SATZ, RecordKind.BESTES_MAXIMUM, RecordKind.MEISTE_WDH)

/** Ein Rekord zum Zeigen: je Übung nur der, der am meisten zählt. */
data class RecordLine(val exerciseId: String, val kind: RecordKind, val set: WorkoutSet)

fun List<BrokenRecord>.linePerExercise(): List<RecordLine> = groupBy { it.exerciseId }.map { (exerciseId, records) ->
    val kind = RECORD_WEIGHT.first { kind -> records.any { kind in it.kinds } }
    RecordLine(exerciseId, kind, records.first { kind in it.kinds }.set)
}

/** Der Rekord als Zahl: das geschätzte Maximum in kg oder der ganze Satz. */
fun RecordLine.valueText(exercise: Exercise?, bodyWeightKg: Double?): String {
    val max = if (kind == RecordKind.BESTES_MAXIMUM) set.oneRepMaxKg(exercise?.tracking, bodyWeightKg) else null
    return if (max == null) set.textWithUnit(exercise?.tracking) else "${formatDecimal(max)} kg"
}

data class RecentRecord(val workout: Workout, val line: RecordLine)

/** Die letzten Rekorde, der neueste zuerst und jede Übung nur einmal. */
fun lastRecords(workouts: List<Workout>, exercises: Map<String, Exercise>, count: Int): List<RecentRecord> {
    val book = RecordBook(exercises)
    val newest = LinkedHashMap<String, RecentRecord>()
    for (workout in workouts.sortedBy { it.startedAt }) {
        for (line in book.brokenBy(workout).linePerExercise()) {
            newest.remove(line.exerciseId)
            newest[line.exerciseId] = RecentRecord(workout, line)
        }
        book.add(workout)
    }
    return newest.values.reversed().take(count)
}
