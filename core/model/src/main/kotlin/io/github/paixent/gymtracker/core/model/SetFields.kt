package io.github.paixent.gymtracker.core.model

/** Ein Wert eines Satzes, den man mit Plus, Minus oder dem Zahlenfeld ändert. */
enum class SetField(
    /** Überschrift der Spalte. */
    val label: String,
    val nameDe: String,
    val min: Double,
    val max: Double,
    /** Ob das Zahlenfeld ein Komma anbietet. */
    val decimal: Boolean,
) {
    GEWICHT("kg", "Gewicht in kg", 0.0, 999.0, true),
    ZUSATZGEWICHT("± kg", "Zusatzgewicht in kg", -200.0, 300.0, true),
    WIEDERHOLUNGEN("Wdh", "Wiederholungen", 1.0, 200.0, false),
    SEKUNDEN("Sekunden", "Zeit in Sekunden", 1.0, 7200.0, false),
    KILOMETER("km", "Strecke in km", 0.1, 300.0, true),
    MINUTEN("Min", "Zeit in Minuten", 1.0, 900.0, false),
    ;

    fun valueOf(set: WorkoutSet): Double = when (this) {
        GEWICHT, ZUSATZGEWICHT -> set.weightKg ?: 0.0
        WIEDERHOLUNGEN -> (set.reps ?: 0).toDouble()
        SEKUNDEN -> (set.seconds ?: 0).toDouble()
        KILOMETER -> (set.meters ?: 0) / 1000.0
        MINUTEN -> Math.round((set.seconds ?: 0) / 60.0).toDouble()
    }

    fun textOf(set: WorkoutSet): String = formatWeight(valueOf(set))

    /** Um so viel ändert ein Tipp auf Plus oder Minus. */
    fun step(exercise: Exercise): Double = when (this) {
        GEWICHT, ZUSATZGEWICHT -> exercise.weightStepKg
        WIEDERHOLUNGEN, MINUTEN -> 1.0
        SEKUNDEN -> 5.0
        KILOMETER -> 0.1
    }

    internal fun write(set: WorkoutSet, value: Double): WorkoutSet = when (this) {
        GEWICHT, ZUSATZGEWICHT -> set.copy(weightKg = value)
        WIEDERHOLUNGEN -> set.copy(reps = Math.round(value).toInt())
        SEKUNDEN -> set.copy(seconds = Math.round(value).toInt())
        KILOMETER -> set.copy(meters = Math.round(value * 1000).toInt())
        MINUTEN -> set.copy(seconds = Math.round(value).toInt() * 60)
    }
}

/** Was man bei einer Übung je Satz einträgt, höchstens zwei Werte. */
val Tracking.fields: List<SetField>
    get() = when (this) {
        Tracking.GEWICHT_WDH -> listOf(SetField.GEWICHT, SetField.WIEDERHOLUNGEN)
        Tracking.KOERPERGEWICHT_WDH -> listOf(SetField.ZUSATZGEWICHT, SetField.WIEDERHOLUNGEN)
        Tracking.ZEIT -> listOf(SetField.SEKUNDEN)
        Tracking.STRECKE -> listOf(SetField.KILOMETER, SetField.MINUTEN)
    }

/**
 * Setzt einen Wert innerhalb seiner Grenzen. Ein neues Gewicht gilt gleich für alle offenen Sätze danach, die bisher
 * dasselbe hatten.
 */
fun Workout.setValue(entryIndex: Int, setIndex: Int, field: SetField, value: Double, exercise: Exercise): Workout {
    val old = entries.getOrNull(entryIndex)?.sets?.getOrNull(setIndex) ?: return this
    if (!value.isFinite()) return this
    val new = value.coerceIn(field.min, field.max)
    var changed = editSet(entryIndex, setIndex, exercise) { field.write(it, new) }
    if (field == SetField.GEWICHT || field == SetField.ZUSATZGEWICHT) {
        entries[entryIndex].sets.forEachIndexed { i, set ->
            if (i > setIndex && !set.done && set.weightKg == old.weightKg) changed = changed.editSet(entryIndex, i, exercise) { field.write(it, new) }
        }
    }
    return changed
}
