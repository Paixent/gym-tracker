package io.github.paixent.gymtracker.core.model

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {
    private val now = at("2026-12-24T18:00")

    private fun plan(exercise: Exercise, sets: Int = 3, superset: Int? = null, rest: Int = 120, note: String = "") =
        PlanExercise(exerciseId = exercise.id, sets = sets, repsMin = 8, repsMax = 12, restSeconds = rest, supersetGroup = superset, note = note)

    private fun start(vararg exercises: PlanExercise, last: Map<String, List<WorkoutSet>> = emptyMap()) =
        startWorkout(PlanDay(id = 5, name = "Tag A", exercises = exercises.toList()), last, EXERCISES, now, bodyWeightKg = 80.0)

    private val Workout.sets: List<WorkoutSet> get() = entries.single().sets

    private fun Workout.order(): String = entries.joinToString(" ") { it.exerciseId + (it.supersetGroup ?: "") }

    // Beginnen

    @Test
    fun `starting a plan day takes over its exercises`() {
        val workout = start(plan(BENCH, sets = 4, rest = 180, note = "Pause auf der Brust"), plan(SQUAT, superset = 1), plan(PULL_UP, superset = 1))
        assertEquals("Tag A", workout.title)
        assertEquals(5L, workout.planDayId)
        assertEquals(now, workout.startedAt)
        assertEquals(80.0, workout.bodyWeightKg!!, 0.0)
        assertTrue(workout.running)
        assertEquals("bench squat1 pull-up1", workout.order())
        assertEquals(180, workout.entries[0].restSeconds)
        assertEquals("Pause auf der Brust", workout.entries[0].note)
        assertEquals(List(4) { WorkoutSet(reps = 8) }, workout.entries[0].sets)
        assertEquals(0, workout.doneSets)
    }

    @Test
    fun `exercises for time and distance start with a usual value instead of reps`() {
        assertEquals(List(3) { WorkoutSet(seconds = 45) }, start(plan(PLANK)).sets)
        assertEquals(List(3) { WorkoutSet(seconds = 720, meters = 2_000) }, start(plan(RUN)).sets)
    }

    @Test
    fun `planned time and distance fill the first training`() {
        assertEquals(List(3) { WorkoutSet(seconds = 60) }, start(plan(PLANK).copy(seconds = 60)).sets)
        assertEquals(List(3) { WorkoutSet(seconds = 720, meters = 5_000) }, start(plan(RUN).copy(meters = 5_000)).sets)
    }

    @Test
    fun `sets start with the values of the last time`() {
        val last = mapOf(BENCH.id to listOf(set(80.0, 10).copy(id = 4), set(77.5, 9), set(75.0, 8)))
        assertEquals(
            listOf(WorkoutSet(weightKg = 80.0, reps = 10), WorkoutSet(weightKg = 77.5, reps = 9), WorkoutSet(weightKg = 75.0, reps = 8)),
            start(plan(BENCH), last = last).sets,
        )
    }

    @Test
    fun `the plan decides the number of working sets, warm-ups are kept`() {
        val last = mapOf(BENCH.id to listOf(warmUp(40.0, 10), set(80.0, 10), set(77.5, 9)))
        assertEquals(listOf(40.0, 80.0, 77.5, 77.5, 77.5), start(plan(BENCH, sets = 4), last = last).sets.map { it.weightKg })
        assertEquals(listOf(40.0, 80.0), start(plan(BENCH, sets = 1), last = last).sets.map { it.weightKg })
        assertEquals(SetKind.AUFWAERMEN, start(plan(BENCH), last = last).sets.first().kind)
    }

    @Test
    fun `drop sets are planned again, sets to failure are not`() {
        val last = mapOf(BENCH.id to listOf(set(80.0, 10, SetKind.BIS_VERSAGEN), set(60.0, 12, SetKind.DROPSATZ)))
        val sets = start(plan(BENCH), last = last).sets
        assertEquals(listOf(SetKind.NORMAL, SetKind.DROPSATZ, SetKind.NORMAL), sets.map { it.kind })
        assertEquals(listOf(80.0, 60.0, 80.0), sets.map { it.weightKg })
    }

    @Test
    fun `a free workout starts empty`() {
        val workout = emptyWorkout(now, bodyWeightKg = null)
        assertTrue(workout.running)
        assertTrue(workout.entries.isEmpty())
        assertNull(workout.planDayId)
        assertTrue(workout.title.isNotBlank())
    }

    // Letztes Mal

    @Test
    fun `last sets come from the latest workout with done sets of the exercise`() {
        val history = listOf(
            workout("2026-12-10", entry(BENCH, set(70.0, 8)), entry(SQUAT, set(100.0, 5))),
            workout("2026-12-20", entry(BENCH, set(80.0, 8), set(80.0, 7, done = false))),
            workout("2026-12-22", entry(BENCH, set(90.0, 8, done = false))),
            workout("2026-12-24", entry(BENCH, set(95.0, 8)), minutes = null),
        )
        val last = lastSets(history)
        assertEquals(listOf(set(80.0, 8)), last[BENCH.id])
        assertEquals(listOf(set(100.0, 5)), last[SQUAT.id])
        assertNull(last[PULL_UP.id])
    }

    @Test
    fun `previous values are shown next to the matching set`() {
        val last = mapOf(BENCH.id to listOf(warmUp(40.0, 10), set(80.0, 10), set(77.5, 9)))
        val workout = start(plan(BENCH)).changeKind(0, 1, SetKind.AUFWAERMEN).addSet(0)
        // Satz 2 ist diesmal der Aufwärmsatz.
        assertEquals(listOf(80.0, 40.0, 77.5, null), workout.previousSets(0, last).map { it?.weightKg })
        assertEquals(listOf(null, null, null, null), workout.previousSets(0, emptyMap()))
        assertTrue(workout.previousSets(7, last).isEmpty())
    }

    // Sätze

    @Test
    fun `ticking a set stores the time and unticking removes it`() {
        val ticked = start(plan(BENCH)).tickSet(0, 1, now)
        assertEquals(listOf(null, now, null), ticked.sets.map { it.doneAt })
        assertEquals(start(plan(BENCH)), ticked.untickSet(0, 1))
    }

    @Test
    fun `ticking twice keeps the first time`() {
        val ticked = start(plan(BENCH)).tickSet(0, 0, now)
        assertEquals(ticked, ticked.tickSet(0, 0, now.plusSeconds(1)))
    }

    @Test
    fun `positions that do not exist change nothing`() {
        val workout = start(plan(BENCH))
        assertEquals(workout, workout.tickSet(0, 3, now))
        assertEquals(workout, workout.tickSet(1, 0, now))
        assertEquals(workout, workout.removeSet(0, -1))
        assertEquals(workout, workout.moveEntry(0, 4))
        assertEquals(workout, workout.moveEntry(3, 0))
        assertEquals(workout, workout.removeEntry(2))
        assertEquals(workout, workout.superset(0, 1))
        assertEquals(workout, workout.replaceExercise(2, SQUAT, emptyMap()))
    }

    private fun weightAfter(exercise: Exercise, from: Double?, steps: Int, bodyWeight: Double? = 80.0): Double? {
        val start = start(plan(exercise), last = mapOf(exercise.id to listOf(set(from, 8)))).copy(bodyWeightKg = bodyWeight)
        return start.changeWeight(0, 0, steps, exercise).sets[0].weightKg
    }

    @Test
    fun `weight changes in steps of two and a half kilos, dumbbells in two`() {
        assertEquals(82.5, weightAfter(BENCH, 80.0, 1))
        assertEquals(75.0, weightAfter(BENCH, 80.0, -2))
        assertEquals(2.5, weightAfter(BENCH, null, 1))
        val dumbbell = exercise("dumbbell", "Kurzhantelcurl", equipment = Equipment.KURZHANTEL)
        val workout = emptyWorkout(now, null).addExercise(dumbbell, mapOf(dumbbell.id to listOf(set(14.0, 8))))
        assertEquals(16.0, workout.changeWeight(0, 0, 1, dumbbell).sets[0].weightKg!!, 0.0)
    }

    @Test
    fun `weight never drops below zero`() {
        assertEquals(0.0, weightAfter(BENCH, 2.0, -1))
        assertEquals(0.0, weightAfter(BENCH, null, -1))
    }

    @Test
    fun `support can be entered down to the body weight`() {
        assertEquals(-2.5, weightAfter(PULL_UP, null, -1))
        assertEquals(-80.0, weightAfter(PULL_UP, -79.0, -1))
        assertEquals(-81.5, weightAfter(PULL_UP, -79.0, -1, bodyWeight = null))
    }

    @Test
    fun `steps do not add up rounding errors`() {
        val workout = start(plan(BENCH), last = mapOf(BENCH.id to listOf(set(77.3, 8))))
        assertEquals(79.8, workout.changeWeight(0, 0, 1, BENCH).sets[0].weightKg!!, 0.0)
    }

    @Test
    fun `reps change by one and never below one`() {
        val workout = start(plan(BENCH))
        assertEquals(9, workout.changeReps(0, 0, 1).sets[0].reps)
        assertEquals(1, workout.changeReps(0, 0, -20).sets[0].reps)
        assertEquals(1, start(plan(PLANK)).changeReps(0, 0, 1).sets[0].reps)
    }

    @Test
    fun `typed values are limited as well`() {
        val workout = start(plan(BENCH))
        val typed = workout.editSet(0, 0, BENCH) { it.copy(weightKg = -5.0, reps = 0, seconds = -1, meters = 0) }.sets[0]
        assertEquals(WorkoutSet(weightKg = 0.0, reps = 1, seconds = 1, meters = 1), typed)
        assertNull(workout.editSet(0, 0, BENCH) { it.copy(weightKg = Double.NaN) }.sets[0].weightKg)
        assertEquals(61.25, workout.editSet(0, 0, BENCH) { it.copy(weightKg = 61.25) }.sets[0].weightKg!!, 0.0)
    }

    @Test
    fun `a new set repeats the last one`() {
        val workout = start(plan(BENCH, sets = 1), last = mapOf(BENCH.id to listOf(set(80.0, 10).copy(id = 3))))
            .tickSet(0, 0, now)
            .changeKind(0, 0, SetKind.BIS_VERSAGEN)
            .addSet(0)
        assertEquals(WorkoutSet(weightKg = 80.0, reps = 10), workout.sets[1])
        assertTrue(workout.sets[0].done)
    }

    @Test
    fun `all sets can be removed and added again`() {
        val empty = start(plan(BENCH, sets = 1)).removeSet(0, 0)
        assertTrue(empty.sets.isEmpty())
        assertEquals(listOf(WorkoutSet()), empty.addSet(0).sets)
    }

    @Test
    fun `changing the kind keeps the values`() {
        val changed = start(plan(BENCH)).changeKind(0, 2, SetKind.DROPSATZ)
        assertEquals(WorkoutSet(kind = SetKind.DROPSATZ, reps = 8), changed.sets[2])
    }

    // Übungen

    @Test
    fun `an added exercise brings the sets of the last time`() {
        val last = mapOf(BENCH.id to listOf(warmUp(40.0, 10), set(80.0, 10), set(80.0, 9)))
        val workout = emptyWorkout(now, null).addExercise(BENCH, last).addExercise(PULL_UP, last)
        assertEquals(listOf(40.0, 80.0, 80.0), workout.entries[0].sets.map { it.weightKg })
        assertEquals(List(3) { WorkoutSet(reps = 8) }, workout.entries[1].sets)
        assertEquals(List(3) { WorkoutSet(seconds = 45) }, workout.addExercise(PLANK, last).entries[2].sets)
        assertEquals(0, workout.doneSets)
    }

    @Test
    fun `replacing an untouched exercise keeps place, rest and superset`() {
        val workout = start(plan(BENCH, superset = 1, rest = 90, note = "alt"), plan(PULL_UP, superset = 1))
            .replaceExercise(0, SQUAT, mapOf(SQUAT.id to listOf(set(100.0, 5))))
        assertEquals("squat1 pull-up1", workout.order())
        assertEquals(90, workout.entries[0].restSeconds)
        assertEquals("", workout.entries[0].note)
        assertEquals(List(3) { WorkoutSet(weightKg = 100.0, reps = 5) }, workout.entries[0].sets)
    }

    @Test
    fun `done sets stay with the old exercise when it is replaced`() {
        val workout = start(plan(BENCH, sets = 4), plan(PULL_UP)).tickSet(0, 0, now).replaceExercise(0, SQUAT, emptyMap())
        assertEquals("bench squat pull-up", workout.order())
        assertEquals(listOf(true), workout.entries[0].sets.map { it.done })
        assertEquals(List(3) { WorkoutSet(reps = 8) }, workout.entries[1].sets)
    }

    @Test
    fun `replacing after the last set still gives one set`() {
        val workout = start(plan(BENCH, sets = 1)).tickSet(0, 0, now).replaceExercise(0, SQUAT, emptyMap())
        assertEquals(listOf(1, 1), workout.entries.map { it.sets.size })
    }

    @Test
    fun `an exercise can be moved and removed`() {
        val workout = start(plan(BENCH), plan(SQUAT), plan(PULL_UP))
        assertEquals("squat pull-up bench", workout.moveEntry(0, 2).order())
        assertEquals("pull-up bench squat", workout.moveEntry(2, 0).order())
        assertEquals("bench pull-up", workout.removeEntry(1).order())
        assertEquals(workout, workout.moveEntry(1, 1))
    }

    // Supersätze

    private val five = start(plan(BENCH), plan(SQUAT), plan(PULL_UP), plan(PLANK), plan(RUN))

    @Test
    fun `linking connects an exercise with the next one`() {
        assertEquals("bench1 squat1 pull-up plank run", five.superset(0, 1).order())
        assertEquals("bench1 squat1 pull-up1 plank run", five.superset(0, 1).superset(1, 2).order())
        assertEquals("bench1 squat1 pull-up plank2 run2", five.superset(0, 1).superset(3, 4).order())
    }

    @Test
    fun `a partner leaves its old superset and moves next to the new one`() {
        assertEquals("bench1 run1 squat pull-up plank", five.superset(0, 4).order())
        assertEquals("bench1 squat1 pull-up1 plank run", five.superset(0, 1).superset(2, 3).superset(1, 2).order())
        assertEquals("Eine dritte kommt dazu", "bench1 squat1 plank1 pull-up run", five.superset(0, 1).superset(3, 0).order())
    }

    @Test
    fun `after a set the next one in the round follows, then the first again`() {
        val linked = start(plan(BENCH, sets = 2), plan(SQUAT, sets = 2), plan(PULL_UP, sets = 1), plan(PLANK)).superset(0, 1).superset(0, 2)
        val one = linked.tickSet(0, 0, now)
        assertEquals(1, one.nextInSuperset(0))
        val two = one.tickSet(1, 0, now)
        assertEquals(2, two.nextInSuperset(1))
        val three = two.tickSet(2, 0, now)
        assertEquals(0, three.nextInSuperset(2))
        val four = three.tickSet(0, 1, now)
        assertEquals(1, four.nextInSuperset(0))
        assertNull(four.tickSet(1, 1, now).nextInSuperset(1))
        assertNull(linked.nextInSuperset(3))
    }

    @Test
    fun `plans follow the same rules`() {
        val day = PlanDay(name = "Tag", exercises = listOf(plan(BENCH), plan(SQUAT), plan(PULL_UP)))
        fun PlanDay.order() = exercises.joinToString(" ") { it.exerciseId + (it.supersetGroup ?: "") }
        val linked = day.superset(0, 2)
        assertEquals("bench1 pull-up1 squat", linked.order())
        assertEquals(listOf(1), linked.exercises.partners(0))
        assertEquals("pull-up1 bench1 squat", linked.moveExercise(1, 0).order())
        assertEquals("bench squat", linked.removeExercise(1).order())
        assertEquals("bench pull-up squat", linked.unlink(1).order())
    }

    @Test
    fun `a superset needs two exercises`() {
        val linked = five.superset(0, 1)
        assertEquals("bench squat pull-up plank run", linked.unlink(0).order())
        assertEquals("squat pull-up plank run", linked.removeEntry(0).order())
    }

    @Test
    fun `unlinking in the middle leaves two separate supersets`() {
        val all = (0..3).fold(five) { workout, i -> workout.superset(i, i + 1) }
        val groups = all.unlink(2).entries.map { it.supersetGroup }
        assertEquals(groups[0], groups[1])
        assertNull(groups[2])
        assertEquals(groups[3], groups[4])
        assertNotEquals(groups[0], groups[3])
    }

    @Test
    fun `moving an exercise out of a superset removes the link`() {
        assertEquals("squat1 pull-up1 plank bench run", five.superset(0, 1).superset(1, 2).moveEntry(0, 3).order())
        assertEquals("squat pull-up bench plank run", five.superset(0, 1).moveEntry(0, 2).order())
    }

    @Test
    fun `moving within a superset keeps the link and moving into it joins`() {
        assertEquals("squat1 bench1 pull-up plank run", five.superset(0, 1).moveEntry(0, 1).order())
        assertEquals("bench1 run1 squat1 pull-up plank", five.superset(0, 1).moveEntry(4, 1).order())
    }

    // Pausenuhr

    @Test
    fun `the rest runs from the last ticked set`() {
        val workout = start(plan(BENCH, rest = 90), plan(SQUAT, rest = 180))
        assertNull(workout.restEndsAt)
        val first = workout.tickSet(0, 0, now)
        assertEquals(now.plusSeconds(90), first.restEndsAt)
        val second = first.tickSet(1, 0, now.plusSeconds(200))
        assertEquals(now.plusSeconds(380), second.restEndsAt)
        assertEquals(now.plusSeconds(90), second.untickSet(1, 0).restEndsAt)
    }

    @Test
    fun `no rest without a rest time or after the workout`() {
        assertNull(start(plan(BENCH, rest = 0)).tickSet(0, 0, now).restEndsAt)
        assertNull(start(plan(BENCH)).tickSet(0, 0, now).finish(now).restEndsAt)
    }

    @Test
    fun `a superset rests only after its last exercise`() {
        val workout = start(plan(BENCH, sets = 2, superset = 1), plan(SQUAT, sets = 2, superset = 1))
        val first = workout.tickSet(0, 0, now)
        assertNull(first.restEndsAt)
        val round = first.tickSet(1, 0, now.plusSeconds(60))
        assertEquals(now.plusSeconds(180), round.restEndsAt)
        assertNull(round.tickSet(0, 1, now.plusSeconds(200)).restEndsAt)
    }

    @Test
    fun `a superset rests when the partner has no sets left`() {
        val workout = start(plan(BENCH, sets = 2, superset = 1), plan(SQUAT, sets = 1, superset = 1))
            .tickSet(0, 0, now).tickSet(1, 0, now.plusSeconds(1)).tickSet(0, 1, now.plusSeconds(2))
        assertEquals(now.plusSeconds(122), workout.restEndsAt)
    }

    @Test
    fun `there is no rest before a drop set`() {
        val workout = start(plan(BENCH)).changeKind(0, 1, SetKind.DROPSATZ)
        assertNull(workout.tickSet(0, 0, now).restEndsAt)
        assertEquals(now.plusSeconds(121), workout.tickSet(0, 0, now).tickSet(0, 1, now.plusSeconds(1)).restEndsAt)
    }

    // Beenden

    @Test
    fun `finishing keeps only what was done`() {
        val end = now.plus(Duration.ofMinutes(50))
        val finished = start(plan(BENCH, superset = 1), plan(SQUAT, superset = 1), plan(PULL_UP)).tickSet(0, 1, now).tickSet(2, 0, now).finish(end)
        assertEquals(end, finished.endedAt)
        assertEquals("bench pull-up", finished.order())
        assertEquals(listOf(1, 1), finished.entries.map { it.sets.size })
    }

    @Test
    fun `finishing without any done set leaves nothing`() {
        val finished = start(plan(BENCH)).finish(now)
        assertTrue(finished.entries.isEmpty())
        assertFalse(finished.running)
    }

    @Test
    fun `a workout never ends before its last set`() {
        val ticked = start(plan(BENCH)).tickSet(0, 0, now.plusSeconds(600))
        assertEquals(now.plusSeconds(600), ticked.finish(now.minusSeconds(60)).endedAt)
        assertEquals(now, start(plan(BENCH)).finish(now.minusSeconds(60)).endedAt)
    }

    @Test
    fun `finishing twice changes nothing`() {
        val finished = start(plan(BENCH)).tickSet(0, 0, now).finish(now.plusSeconds(60))
        assertSame(finished, finished.finish(now.plusSeconds(900)))
    }

    // Vergessenes Training

    @Test
    fun `a workout is forgotten after three hours without input`() {
        val workout = start(plan(BENCH))
        assertFalse(workout.isForgotten(now.plusSeconds(3 * 3600 - 1)))
        assertTrue(workout.isForgotten(now.plusSeconds(3 * 3600)))
        val ticked = workout.tickSet(0, 0, now.plusSeconds(3600))
        assertEquals(now.plusSeconds(3600), ticked.lastTickAt)
        assertFalse(ticked.isForgotten(now.plusSeconds(3 * 3600)))
        assertTrue(ticked.isForgotten(now.plusSeconds(4 * 3600)))
    }

    @Test
    fun `other input also counts and finished workouts are never forgotten`() {
        val later = now.plusSeconds(5 * 3600)
        assertFalse(start(plan(BENCH)).isForgotten(later, lastInputAt = now.plusSeconds(3 * 3600)))
        assertFalse(start(plan(BENCH)).finish(now).isForgotten(later))
    }
}
