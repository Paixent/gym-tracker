package io.github.paixent.gymtracker.feature.training

import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import java.time.LocalDate
import java.time.ZoneId

internal val ZONE: ZoneId = ZoneId.of("Europe/Berlin")

/** Heiligabend 2026, ein Donnerstag. */
internal val TODAY: LocalDate = LocalDate.of(2026, 12, 24)
internal val BENCH = Exercise("barbell-bench-press", "Bankdrücken", equipment = Equipment.LANGHANTEL, tracking = Tracking.GEWICHT_WDH, primary = listOf(Muscle.BRUST))
internal val PLANK = Exercise("plank", "Plank", equipment = Equipment.KOERPERGEWICHT, tracking = Tracking.ZEIT, primary = listOf(Muscle.BAUCH))

/** Eine Stunde Bankdrücken ab 18 Uhr. */
internal fun workout(date: LocalDate, id: Long = date.toEpochDay(), sets: Int = 10, kg: Double = 60.0, running: Boolean = false, planDayId: Long? = null, placeId: Long? = null): Workout {
    val start = date.atTime(18, 0).atZone(ZONE).toInstant()
    val done = List(sets) { WorkoutSet(id = it + 1L, weightKg = kg, reps = 10, doneAt = start.plusSeconds(60L * it)) }
    return Workout(id, "Torso", start, if (running) null else start.plusSeconds(3600), planDayId, listOf(WorkoutEntry(1, BENCH.id, done)), placeId = placeId)
}

internal fun history(vararg workouts: Workout, sick: List<SickPeriod> = emptyList()) =
    History(workouts.sortedBy { it.startedAt }, listOf(BENCH, PLANK).associateBy { it.id }, sick, { 3 }, ZONE)
