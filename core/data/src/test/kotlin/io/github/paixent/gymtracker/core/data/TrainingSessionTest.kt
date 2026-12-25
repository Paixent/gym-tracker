package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomBodyWeightRepository
import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.addSet
import io.github.paixent.gymtracker.core.model.tickSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class TrainingSessionTest : DatabaseTest() {
    private var now: Instant = Instant.parse("2026-12-24T17:00:00Z")
    private val today = LocalDate.of(2026, 12, 24)

    private fun run(test: suspend () -> Unit) = runBlocking { withTimeout(20_000) { test() } }

    /** Wie ein Start der App. Beim nächsten Aufruf ist die vorige beendet. */
    private suspend fun open(): TrainingSession {
        job?.cancelAndJoin()
        val new = Job()
        job = new
        return TrainingSession(
            RoomWorkoutRepository(db), RoomPlanRepository(db), exerciseRepository(), RoomBodyWeightRepository(db),
            CoroutineScope(Dispatchers.IO + new), { now }, { ZoneOffset.UTC },
        )
    }

    private var job: Job? = null

    /** Läuft vor dem Schließen der Datenbank, sonst scheitert die Session daran und reißt einen späteren Test mit. */
    @After
    fun stop() = runBlocking { job?.cancelAndJoin() ?: Unit }

    private suspend fun savedPlan(): Plan = RoomPlanRepository(db).save(
        Plan(
            name = "Torso / Limbs", active = true, anchorDate = today, cycle = listOf(-1, -2, null),
            days = listOf(PlanDay(-1, "Torso", listOf(PlanExercise(exerciseId = "barbell-bench-press", sets = 3, restSeconds = 90))), PlanDay(-2, "Limbs")),
        ),
    )

    private fun TrainingSession.tick(set: Int) = edit { it.tickSet(0, set, now) }

    /** Wartet, bis die letzte Änderung in der Datenbank steht. */
    private suspend fun stored(matches: (Workout) -> Boolean) = RoomWorkoutRepository(db).observeRunning().first { it != null && matches(it) }

    @Test
    fun `nach einem Absturz geht es mit allen Haken weiter`() = run {
        val day = savedPlan().days[0]
        val session = open()
        session.start(day)
        session.tick(0)
        assertEquals("sofort sichtbar", 1, session.workout.value?.doneSets)
        stored { it.doneSets == 1 }
        val again = open()
        again.loaded.first { it }
        assertEquals(1, again.workout.value?.doneSets)
        assertEquals("Torso", again.workout.value?.title)
    }

    @Test
    fun `zweimal starten ergibt ein Training`() = run {
        val session = open()
        assertEquals(session.start(null).id, session.start(null).id)
    }

    @Test
    fun `beenden speichert, meldet es und stellt den Plan weiter`() = run {
        val day = savedPlan().days[0]
        val session = open()
        session.start(day)
        session.tick(0)
        val completed = CoroutineScope(Dispatchers.Unconfined).async { session.completed.first() }
        now += Duration.ofMinutes(50)
        val finished = session.finish()
        assertEquals(finished, completed.await())
        assertEquals(now, finished?.endedAt)
        assertEquals(listOf(1), finished?.entries?.map { it.sets.size })
        assertNull(session.workout.value)
        val plan = RoomPlanRepository(db).observeActive().first()!!
        assertEquals(today.plusDays(1) to 1, plan.anchorDate to plan.anchorIndex)
    }

    @Test
    fun `ohne Haken bleibt nichts uebrig`() = run {
        val session = open()
        session.start(savedPlan().days[0])
        assertNull(session.finish())
        assertNull(session.workout.value)
        assertEquals(0, RoomWorkoutRepository(db).history(limit = 5).workouts.size)
    }

    @Test
    fun `ein vergessenes Training endet mit der letzten Eingabe`() = run {
        val session = open()
        session.start(savedPlan().days[0])
        session.tick(0)
        val lastInput = now
        stored { it.doneSets == 1 }
        now += Duration.ofMinutes(170)
        assertFalse(session.finishForgotten())
        now += Duration.ofMinutes(20)
        assertTrue(session.finishForgotten())
        assertEquals(lastInput, RoomWorkoutRepository(db).history(limit = 1).workouts.single().endedAt)
        assertFalse(session.finishForgotten())
    }

    @Test
    fun `Pause beginnt mit dem Haken und laesst sich aendern`() = run {
        val session = open()
        session.start(savedPlan().days[0])
        assertNull(session.rest.value)
        session.tick(0)
        assertEquals(now.plusSeconds(90), session.rest.first { it != null }?.endsAt)
        session.changeRest(Duration.ofSeconds(15))
        assertEquals(now.plusSeconds(105), session.rest.first { it?.endsAt != now.plusSeconds(90) }?.endsAt)
        session.skipRest()
        assertNull(session.rest.first { it == null })
        now += Duration.ofMinutes(2)
        session.tick(1)
        assertNotNull(session.rest.first { it != null })
        session.tick(2)
        assertNull("nach dem letzten Satz gibt es keine Pause", session.rest.first { it == null })
    }

    @Test
    fun `viele schnelle Aenderungen gehen nicht verloren`() = run {
        val session = open()
        session.start(savedPlan().days[0])
        repeat(40) {
            session.edit { it.addSet(0) }
            yield()
        }
        val saved = stored { it.entries[0].sets.size == 43 }!!
        assertEquals("jeder Satz hat eine eigene Id", 43, saved.entries[0].sets.map { it.id }.toSet().size)
    }

    @Test
    fun `verwerfen und neu laden`() = run {
        val session = open()
        session.start(null)
        session.discard()
        assertNull(session.workout.value)
        RoomWorkoutRepository(db).start(Workout(title = "Aus der Sicherung", startedAt = now))
        session.reload()
        assertEquals("Aus der Sicherung", session.workout.value?.title)
    }
}
