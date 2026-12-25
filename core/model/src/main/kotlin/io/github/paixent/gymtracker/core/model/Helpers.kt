package io.github.paixent.gymtracker.core.model

import kotlin.math.floor

// Kleine Rechenhilfen im Training: Scheiben, Aufwärmsätze und Steigern.

// ---------------------------------------------------------------- Scheiben

/** Scheiben, die in jedem Gym liegen, von groß nach klein. */
val PLATE_SIZES_KG: List<Double> = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

/** Was auf eine Seite der Stange kommt, von innen nach außen. [missingKg] geht mit diesen Scheiben nicht auf. */
data class PlateLoad(val perSide: List<Double>, val missingKg: Double)

/** Null, wenn das Gewicht kleiner ist als die leere Stange. */
fun plateLoad(totalKg: Double, barKg: Double): PlateLoad? {
    if (!totalKg.isFinite() || totalKg < barKg) return null
    var left = (totalKg - barKg) / 2
    val plates = ArrayList<Double>()
    for (size in PLATE_SIZES_KG) while (left >= size - TINY) {
        plates += size
        left -= size
    }
    return PlateLoad(plates, if (left < TINY) 0.0 else left * 2)
}

private const val TINY = 1e-6

/** „2 × 20, 5, 1,25“ oder „nur die Stange“ */
val PlateLoad.textDe: String
    get() = if (perSide.isEmpty()) "nur die Stange" else
        perSide.groupBy { it }.map { (size, same) -> (if (same.size > 1) "${same.size} × " else "") + formatWeight(size) }.joinToString(" + ")

/** Ob Scheiben auf eine Stange kommen. */
val Exercise.usesBar: Boolean
    get() = tracking == Tracking.GEWICHT_WDH && (equipment == Equipment.LANGHANTEL || equipment == Equipment.SZ_STANGE || equipment == Equipment.SMITH)

/** So schwer ist die leere Stange bei dieser Übung. */
fun AppSettings.barFor(exercise: Exercise): Double = if (exercise.equipment == Equipment.SZ_STANGE) curlBarKg else barKg

fun AppSettings.withBar(exercise: Exercise, kg: Double): AppSettings =
    kg.coerceIn(0.0, 50.0).let { if (exercise.equipment == Equipment.SZ_STANGE) copy(curlBarKg = it) else copy(barKg = it) }

// ---------------------------------------------------------------- Aufwärmen

private val WARM_UP = listOf(0.4 to 10, 0.6 to 6, 0.8 to 3)
private const val EMPTY_BAR_KG = 20.0

/**
 * Drei leichtere Sätze vor dem ersten Arbeitssatz, mit der Langhantel nie leichter als die leere Stange. Leer, wenn es
 * nichts zu steigern gibt.
 */
fun warmUpSets(workingKg: Double, exercise: Exercise): List<WorkoutSet> {
    if (exercise.tracking != Tracking.GEWICHT_WDH) return emptyList()
    val step = exercise.weightStepKg
    val lowest = if (exercise.equipment == Equipment.LANGHANTEL) EMPTY_BAR_KG else step
    return WARM_UP.map { (share, reps) -> WorkoutSet(kind = SetKind.AUFWAERMEN, weightKg = maxOf(lowest, floor(workingKg * share / step) * step), reps = reps) }
        .distinctBy { it.weightKg }.filter { it.weightKg!! < workingKg }
}

/** Setzt Aufwärmsätze vor alles andere. Gibt es schon welche oder ist schon etwas abgehakt, ändert sich nichts. */
fun Workout.addWarmUp(entryIndex: Int, exercise: Exercise): Workout {
    val entry = entries.getOrNull(entryIndex) ?: return this
    if (!entry.canWarmUp) return this
    val warmUps = warmUpSets(entry.sets.first().weightKg ?: 0.0, exercise)
    return copy(entries = entries.mapIndexed { i, old -> if (i == entryIndex) old.copy(sets = warmUps + old.sets) else old })
}

val WorkoutEntry.canWarmUp: Boolean get() = sets.isNotEmpty() && sets.none { it.done || it.kind == SetKind.AUFWAERMEN }

// ---------------------------------------------------------------- Steigern

/** Mehr Gewicht, dafür wieder mit [reps] Wiederholungen anfangen. */
data class Raise(val fromKg: Double, val toKg: Double, val reps: Int)

/**
 * Schlägt mehr Gewicht vor, wenn beim letzten Mal alle geplanten Sätze mit gleichem Gewicht das obere Ziel erreicht
 * haben. Null, solange das nicht so war, bei anderen Übungen als mit Gewicht oder wenn schon ein Satz fertig ist.
 */
fun suggestedRaise(entry: WorkoutEntry, planned: PlanExercise?, last: List<WorkoutSet>, exercise: Exercise): Raise? {
    if (planned == null || exercise.tracking != Tracking.GEWICHT_WDH) return null
    val working = last.filter { it.kind != SetKind.AUFWAERMEN && it.kind != SetKind.DROPSATZ }
    val weight = working.firstOrNull()?.weightKg ?: return null
    if (weight <= 0 || working.size < planned.sets) return null
    if (working.any { it.weightKg != weight || (it.reps ?: 0) < planned.repsMax }) return null
    val open = entry.sets.filter { it.kind != SetKind.AUFWAERMEN }
    if (open.isEmpty() || open.any { it.done || it.weightKg != weight }) return null
    return Raise(weight, weight + exercise.weightStepKg, planned.repsMin)
}

fun Workout.raise(entryIndex: Int, raise: Raise): Workout = copy(
    entries = entries.mapIndexed { i, entry ->
        if (i != entryIndex) entry else entry.copy(
            sets = entry.sets.map { if (it.done || it.kind == SetKind.AUFWAERMEN || it.weightKg != raise.fromKg) it else it.copy(weightKg = raise.toKg, reps = raise.reps) },
        )
    },
)
