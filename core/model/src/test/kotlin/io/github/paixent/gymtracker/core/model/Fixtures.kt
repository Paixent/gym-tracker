package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

internal val BERLIN: ZoneId = ZoneId.of("Europe/Berlin")

/** Haken an einem Satz, dessen Uhrzeit im Test keine Rolle spielt. */
internal val TICKED: Instant = Instant.parse("2026-01-01T00:00:00Z")

internal val BENCH = exercise("bench", "Bankdrücken", primary = listOf(Muscle.BRUST), secondary = listOf(Muscle.TRIZEPS))
internal val SQUAT = exercise("squat", "Kniebeuge", primary = listOf(Muscle.BEINE_VORNE), secondary = listOf(Muscle.GESAESS))
internal val PULL_UP = exercise(
    "pull-up",
    "Klimmzug",
    tracking = Tracking.KOERPERGEWICHT_WDH,
    equipment = Equipment.KOERPERGEWICHT,
    primary = listOf(Muscle.RUECKEN_LAT),
    secondary = listOf(Muscle.BIZEPS),
)
internal val PLANK = exercise(
    "plank",
    "Plank",
    tracking = Tracking.ZEIT,
    equipment = Equipment.KOERPERGEWICHT,
    primary = listOf(Muscle.BAUCH),
)
internal val RUN = exercise(
    "run",
    "Laufband",
    tracking = Tracking.STRECKE,
    equipment = Equipment.CARDIO,
    primary = listOf(Muscle.BEINE_VORNE),
)
internal val EXERCISES: Map<String, Exercise> = listOf(BENCH, SQUAT, PULL_UP, PLANK, RUN).associateBy { it.id }

internal fun exercise(
    id: String,
    nameDe: String,
    tracking: Tracking = Tracking.GEWICHT_WDH,
    equipment: Equipment = Equipment.LANGHANTEL,
    primary: List<Muscle> = listOf(Muscle.BRUST),
    secondary: List<Muscle> = emptyList(),
): Exercise = Exercise(id = id, nameDe = nameDe, tracking = tracking, equipment = equipment, primary = primary, secondary = secondary)

internal fun date(text: String): LocalDate = LocalDate.parse(text)

/** Berliner Ortszeit, zum Beispiel "2026-12-24T18:00". */
internal fun at(text: String): Instant = LocalDateTime.parse(text).atZone(BERLIN).toInstant()

internal fun set(
    weight: Double? = null,
    reps: Int? = null,
    kind: SetKind = SetKind.NORMAL,
    done: Boolean = true,
    seconds: Int? = null,
    meters: Int? = null,
): WorkoutSet = WorkoutSet(
    kind = kind,
    weightKg = weight,
    reps = reps,
    seconds = seconds,
    meters = meters,
    doneAt = if (done) TICKED else null,
)

internal fun warmUp(weight: Double? = null, reps: Int? = null): WorkoutSet = set(weight, reps, SetKind.AUFWAERMEN)

internal fun entry(exercise: Exercise, vararg sets: WorkoutSet): WorkoutEntry = WorkoutEntry(exerciseId = exercise.id, sets = sets.toList())

/** Beendetes Training. [start] ohne Uhrzeit bedeutet 18 Uhr. */
internal fun workout(
    start: String,
    vararg entries: WorkoutEntry,
    minutes: Long? = 60,
    bodyWeight: Double? = null,
    planDayId: Long? = null,
    id: Long = 0,
): Workout {
    val startedAt = at(if ('T' in start) start else start + "T18:00")
    return Workout(
        id = id,
        title = "Training",
        startedAt = startedAt,
        endedAt = minutes?.let { startedAt + Duration.ofMinutes(it) },
        planDayId = planDayId,
        entries = entries.toList(),
        bodyWeightKg = bodyWeight,
    )
}

/** Training mit [sets] gleichen Sätzen Bankdrücken, für Tests, in denen nur die Anzahl zählt. */
internal fun workoutWithSets(start: String, sets: Int, minutes: Long? = 60): Workout =
    workout(start, WorkoutEntry(exerciseId = BENCH.id, sets = List(sets) { set(60.0, 10) }), minutes = minutes)
