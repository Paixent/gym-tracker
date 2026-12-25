package io.github.paixent.gymtracker

import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import io.github.paixent.gymtracker.core.model.BodyWeight
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.STRAVA
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import io.github.paixent.gymtracker.core.model.superset
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.random.Random

private class Move(val id: String, val sets: Int, val reps: IntRange, val rest: Int, val from: Double, val to: Double)

private val TORSO = listOf(
    Move("barbell-bench-press", 4, 6..8, 150, 70.0, 77.5),
    Move("wide-grip-lat-pulldown", 4, 8..10, 120, 55.0, 67.5),
    Move("incline-dumbbell-bench-press", 3, 8..10, 120, 20.0, 26.0),
    Move("barbell-row", 3, 8..10, 120, 50.0, 62.5),
    Move("dumbbell-lateral-raise", 3, 12..15, 60, 8.0, 12.0),
    Move("crunch", 3, 15..20, 60, 0.0, 0.0),
)
private val LIMBS = listOf(
    Move("barbell-back-squat", 4, 5..8, 180, 95.0, 117.5),
    Move("leg-press", 3, 8..12, 150, 110.0, 140.0),
    Move("lying-leg-curl", 3, 10..12, 90, 22.5, 30.0),
    Move("standing-calf-raise-machine", 3, 10..15, 60, 40.0, 55.0),
    Move("alternating-dumbbell-curl", 3, 8..12, 90, 12.0, 16.0),
    Move("cable-triceps-pushdown", 3, 10..12, 90, 25.0, 32.5),
)

private fun day(id: Long, name: String, moves: List<Move>) =
    PlanDay(id, name, moves.map { PlanExercise(exerciseId = it.id, sets = it.sets, repsMin = it.reps.first, repsMax = it.reps.last, restSeconds = it.rest) })
        .run { if (name == "Torso") superset(4, 5) else this }

/** Ein halbes Jahr Torso, Limbs, Pause wie in der Simulation. */
suspend fun DataContainer.fillWithDemo(today: LocalDate) {
    val zone = ZoneId.systemDefault()
    val random = Random(7)
    val first = today.minusDays(178)
    settings.update { it.copy(weeklyGoal = 4, setupDone = true) }
    val plan = plans.save(
        Plan(name = "Torso / Limbs", days = listOf(day(-1, "Torso", TORSO), day(-2, "Limbs", LIMBS)), active = true, cycle = listOf(-1, -2, null), anchorDate = today, anchorIndex = 0),
    )
    plans.setActive(plan.id)
    sick.save(SickPeriod(from = today.minusDays(15), to = today.minusDays(13), note = "Erkältung"))
    val place = places.save(Place(name = "Mein Stammgym", lat = 52.5262, lon = 13.4085))
    val other = places.save(Place(name = "Gym Nord", lat = 52.5466, lon = 13.3920))
    for (offset in 0L..176) {
        val date = first.plusDays(offset)
        if (offset % 3 == 2L || random.nextFloat() < 0.15f || date in today.minusDays(16)..today.minusDays(12)) continue
        val torso = offset % 3 == 0L
        val share = offset / 177.0
        val start = date.atTime(17, 40).atZone(zone).toInstant()
        val moves = (if (torso) TORSO else LIMBS).take(if (random.nextFloat() < 0.25f) 4 else 6)
        var minute = 0L
        workouts.saveFinished(
            Workout(
                title = if (torso) "Torso" else "Limbs", planDayId = plan.days[if (torso) 0 else 1].id, startedAt = start, endedAt = start.plusSeconds(moves.size * 660L),
                placeId = if (offset % 11 == 0L) other.id else place.id,
                entries = moves.map { move ->
                    WorkoutEntry(exerciseId = move.id, restSeconds = move.rest, sets = List(move.sets) { i ->
                        val weight = Math.round((move.from + (move.to - move.from) * share) / 2.5) * 2.5
                        WorkoutSet(weightKg = weight, reps = if (offset > 150 && move.id == "wide-grip-lat-pulldown") move.reps.last else (move.reps.last - i).coerceAtLeast(move.reps.first), doneAt = start.plusSeconds(60 * minute++))
                    })
                },
            ),
        )
    }
    val creatine = supplements.save(Supplement(name = "Kreatin", amount = "5 g", times = listOf(LocalTime.of(8, 0)), startDate = today.minusDays(60)))
    supplements.save(Supplement(name = "Magnesium", amount = "1 Tablette", times = listOf(LocalTime.of(21, 0)), startDate = today.minusDays(40)))
    for (offset in 1L..60) if (offset % 9 != 0L) {
        val date = today.minusDays(offset)
        supplements.log(IntakeLog(IntakeKey(creatine.id, date, LocalTime.of(8, 0)), true, date.atTime(8, 3).atZone(zone).toInstant()))
    }
    for (offset in 0L..170 step 5) {
        val date = today.minusDays(offset)
        val far = 4200 + random.nextInt(5000)
        val strava = offset % 10 == 0L
        activities.save(
            Activity(
                kind = if (offset % 25 == 5L) ActivityKind.RADFAHREN else ActivityKind.LAUFEN, startedAt = date.atTime(7, 15).atZone(zone).toInstant(),
                seconds = far * (330 + random.nextInt(40)) / 1000, meters = far, externalId = if (strava) "lauf$offset" else null, source = if (strava) STRAVA else null,
            ),
        )
        bodyWeights.save(BodyWeight(date, Math.round((78.0 + offset * 0.018 + random.nextFloat()) * 10) / 10.0))
    }
    // Sonst verdeckt der Hinweis auf die Erfolge jedes Bild.
    finished.first { list -> list != null && list.size > 90 }
    coins.sync()
    while (achievements.collect(today).isNotEmpty()) coins.sync()
}
