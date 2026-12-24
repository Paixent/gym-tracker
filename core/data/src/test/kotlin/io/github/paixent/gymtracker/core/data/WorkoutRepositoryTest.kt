package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomPlaceRepository
import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.SetKind
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class WorkoutRepositoryTest : DatabaseTest() {
    private val workouts get() = RoomWorkoutRepository(db)

    private val monday = Instant.parse("2026-12-21T17:00:00Z")

    private fun workout(start: Instant = monday, vararg entries: WorkoutEntry) =
        Workout(title = "Tag A", startedAt = start, entries = entries.toList())

    private fun entry(exerciseId: String, vararg sets: WorkoutSet) = WorkoutEntry(exerciseId = exerciseId, sets = sets.toList())

    private fun open(kg: Double, reps: Int) = WorkoutSet(weightKg = kg, reps = reps)

    private fun done(kg: Double, reps: Int, at: Instant = monday.plusSeconds(60)) =
        WorkoutSet(weightKg = kg, reps = reps, doneAt = at)

    private suspend fun finished(start: Instant, vararg entries: WorkoutEntry): Workout =
        workouts.saveFinished(workout(start, *entries).copy(endedAt = start + Duration.ofHours(1)))

    // Laufendes Training

    @Test
    fun `gestartetes Training kommt mit allen Angaben zurueck`() = runTest {
        val full = Workout(
            title = "Tag A",
            startedAt = monday,
            note = "Müde",
            bodyWeightKg = 81.5,
            entries = listOf(
                WorkoutEntry(
                    exerciseId = "bench-press",
                    restSeconds = 180,
                    supersetGroup = 2,
                    note = "Griff enger",
                    sets = listOf(
                        WorkoutSet(kind = SetKind.AUFWAERMEN, weightKg = 40.0, reps = 10, doneAt = monday.plusSeconds(90)),
                        WorkoutSet(kind = SetKind.BIS_VERSAGEN, weightKg = -12.5, reps = 7),
                    ),
                ),
                entry("plank", WorkoutSet(seconds = 90)),
                entry("treadmill", WorkoutSet(kind = SetKind.DROPSATZ, meters = 2500, seconds = 900)),
            ),
        )

        val started = workouts.start(full)
        val loaded = workouts.observeRunning().first()

        assertEquals(started, loaded)
        fun Workout.withoutIds() = copy(id = 0, entries = entries.map { e -> e.copy(id = 0, sets = e.sets.map { it.copy(id = 0) }) })
        assertEquals(full, loaded!!.withoutIds())
    }

    @Test
    fun `nach einem Abbruch der App geht es genau dort weiter`() = runTest {
        val started = workouts.start(workout(monday, entry("bench-press", open(80.0, 8), open(80.0, 8))))
        val (first, second) = started.entries[0].sets
        val ticked = started.copy(
            entries = listOf(started.entries[0].copy(sets = listOf(first.copy(doneAt = monday.plusSeconds(100)), second.copy(reps = 6)))),
        )
        workouts.saveRunning(ticked)

        reopenDatabase()

        assertEquals(ticked, workouts.observeRunning().first())
    }

    @Test
    fun `zweiter Start liefert das laufende Training`() = runTest {
        val first = workouts.start(workout(monday, entry("bench-press", open(80.0, 8))))
        assertEquals(first, workouts.start(workout(monday.plusSeconds(5))))
        assertEquals(1, db.count("workouts"))
    }

    @Test
    fun `altes Training als Vorlage bekommt eigene Ids`() = runTest {
        val old = finished(monday.minusSeconds(100_000), entry("squat", done(100.0, 5)))

        val again = workouts.start(old.copy(startedAt = monday, endedAt = null))

        assertEquals(again, workouts.observeRunning().first())
        assertEquals(old, workouts.observe(old.id).first())
        assertTrue(again.id != old.id && again.entries[0].id != old.entries[0].id)
    }

    @Test
    fun `gleichzeitige Starts ergeben ein einziges Training`() = runTest {
        val ids = withContext(Dispatchers.IO) { List(8) { async { workouts.start(workout()).id } }.awaitAll() }
        assertEquals(1, ids.toSet().size)
        assertEquals(1, db.count("workouts"))
    }

    @Test
    fun `Abhaken schreibt nur die eine geaenderte Zeile`() = runTest {
        val started = workouts.start(
            workout(monday, entry("bench-press", open(80.0, 8), open(80.0, 8)), entry("squat", open(100.0, 5), open(100.0, 5))),
        )
        val squat = started.entries[1]
        val ticked = started.copy(
            entries = listOf(started.entries[0], squat.copy(sets = listOf(squat.sets[0].copy(doneAt = monday), squat.sets[1]))),
        )

        val before = db.scalar("SELECT total_changes()", writer = true).toInt()
        workouts.saveRunning(ticked)
        val changes = db.scalar("SELECT total_changes()", writer = true).toInt() - before

        assertEquals(ticked, workouts.observeRunning().first())
        // Der Satz und der Zeitpunkt der Eingabe. Room merkt sich zu jeder geänderten Tabelle noch eine Zeile.
        assertTrue("$changes Zeilen geschrieben", changes in 2..4)
    }

    @Test
    fun `Uebungen und Saetze lassen sich verschieben, tauschen, ergaenzen und loeschen`() = runTest {
        val started = workouts.start(
            workout(monday, entry("bench-press", open(80.0, 8), open(82.5, 6)), entry("squat", open(100.0, 5)), entry("curl", open(15.0, 12))),
        )
        val (bench, squat, curl) = started.entries

        val saved = workouts.saveRunning(
            started.copy(
                entries = listOf(
                    curl.copy(exerciseId = "hammer-curl"),
                    bench.copy(sets = listOf(bench.sets[1], open(70.0, 12))),
                    entry("dip", open(0.0, 10)),
                ),
            ),
        )!!

        assertEquals(saved, workouts.observeRunning().first())
        assertEquals(listOf(curl.id, bench.id), saved.entries.take(2).map { it.id })
        assertEquals(bench.sets[1], saved.entries[1].sets[0])
        assertEquals(listOf("hammer-curl", "bench-press", "dip"), saved.entries.map { it.exerciseId })
        assertTrue(squat.id !in saved.entries.map { it.id })
        assertEquals(3, db.count("workout_entries"))
        assertEquals(4, db.count("workout_sets"))
    }

    @Test
    fun `verspaetetes Speichern belebt ein beendetes oder verworfenes Training nicht wieder`() = runTest {
        val first = workouts.start(workout(monday, entry("bench-press", done(80.0, 8))))
        workouts.finish(first.id, monday.plusSeconds(3600))
        assertNull(workouts.saveRunning(first.copy(title = "Zu spät")))
        assertNull(workouts.observeRunning().first())
        assertEquals("Tag A", workouts.observe(first.id).first()?.title)

        val second = workouts.start(workout(monday.plusSeconds(9000)))
        workouts.discard(second.id)
        assertNull(workouts.saveRunning(second))
        assertNull(workouts.observe(second.id).first())
    }

    @Test
    fun `Beenden setzt die Endzeit und behaelt nur abgehakte Saetze`() = runTest {
        val started = workouts.start(
            workout(monday, entry("bench-press", done(80.0, 8), open(80.0, 8)), entry("curl", open(15.0, 12)), entry("dip", open(0.0, 9), done(0.0, 10))),
        )
        val (bench, _, dip) = started.entries
        val end = monday.plusSeconds(3600)
        val expected = started.copy(
            endedAt = end,
            entries = listOf(bench.copy(sets = bench.sets.take(1)), dip.copy(sets = dip.sets.drop(1))),
        )

        assertEquals(expected, workouts.finish(started.id, end))

        assertNull(workouts.observeRunning().first())
        assertEquals(expected, workouts.observe(started.id).first())
        assertEquals(2, db.count("workout_entries"))
        assertEquals(2, db.count("workout_sets"))
        assertNull("Zweimal beenden ändert nichts mehr", workouts.finish(started.id, end.plusSeconds(50)))
        assertEquals(end, workouts.observe(started.id).first()?.endedAt)
    }

    @Test
    fun `Beenden vor dem letzten Haken endet mit ihm`() = runTest {
        val lastTick = monday.plusSeconds(5000)
        val started = workouts.start(workout(monday, entry("bench-press", done(80.0, 8, lastTick))))
        assertEquals(lastTick, workouts.finish(started.id, monday)?.endedAt)
    }

    @Test
    fun `Beenden ohne einen Haken hinterlaesst kein leeres Training`() = runTest {
        val started = workouts.start(workout(monday, entry("bench-press", open(80.0, 8))))
        assertNull(workouts.finish(started.id, monday.plusSeconds(3600)))
        for (table in listOf("workouts", "workout_entries", "workout_sets")) assertEquals(table, 0, db.count(table))
    }

    @Test
    fun `Zeitpunkt der letzten Eingabe uebersteht einen Neustart der App`() = runTest {
        assertNull(workouts.lastInputAt())
        val started = workouts.start(workout(monday, entry("bench-press", open(80.0, 8))))
        assertEquals(monday, workouts.lastInputAt())

        val input = monday.plusSeconds(700)
        val heavier = started.copy(entries = listOf(started.entries[0].copy(sets = listOf(started.entries[0].sets[0].copy(weightKg = 82.5)))))
        workouts.saveRunning(heavier, now = input)
        workouts.saveRunning(heavier, now = input.plusSeconds(900))
        reopenDatabase()

        assertEquals("Speichern ohne Änderung ist keine Eingabe", input, workouts.lastInputAt())
        workouts.saveRunning(heavier.copy(entries = listOf(heavier.entries[0].copy(sets = listOf(heavier.entries[0].sets[0].copy(doneAt = input))))), now = input)
        workouts.finish(started.id, input)
        assertNull(workouts.lastInputAt())
    }

    @Test
    fun `Verwerfen loescht nur ein laufendes Training samt Saetzen`() = runTest {
        val old = finished(monday.minusSeconds(100_000), entry("squat", done(100.0, 5)))
        val running = workouts.start(workout(monday, entry("bench-press", done(80.0, 8))))

        workouts.discard(old.id)
        workouts.discard(running.id)

        assertEquals(1, db.count("workouts"))
        assertEquals(1, db.count("workout_entries"))
        assertEquals(1, db.count("workout_sets"))
        assertNotNull(workouts.observe(old.id).first())
    }

    @Test
    fun `geloeschter Plantag wird aus dem Training ausgetragen`() = runTest {
        val plans = RoomPlanRepository(db)
        val plan = plans.save(plan("P", listOf(PlanDay(name = "Tag A"))))
        val started = workouts.start(workout().copy(planDayId = plan.days[0].id))
        assertEquals(plan.days[0].id, workouts.observeRunning().first()?.planDayId)

        plans.delete(plan.id)
        assertNull(workouts.observeRunning().first()?.planDayId)

        val saved = workouts.saveRunning(started.copy(note = "geht weiter"))
        assertEquals(started.copy(note = "geht weiter", planDayId = null), saved)
    }

    @Test
    fun `geloeschtes Gym wird ueberall ausgetragen, das Training bleibt`() = runTest {
        val places = RoomPlaceRepository(db)
        val gym = places.save(Place(name = "Gym am Park", lat = 52.5106, lon = 13.3625))
        val old = finished(monday, entry("squat", done(100.0, 5))).let { workouts.saveFinished(it.copy(placeId = gym.id)) }
        val started = workouts.start(workout().copy(placeId = gym.id))
        val running = observe(workouts.observeRunning())
        val statistics = observe(workouts.observeFinished())
        assertEquals(gym.id, running.next()?.placeId)
        assertEquals(listOf(old), statistics.next())

        places.delete(gym.id)

        assertEquals(started.copy(placeId = null), running.next())
        assertEquals(listOf(old.copy(placeId = null)), statistics.next())
        val saved = workouts.saveRunning(started.copy(note = "geht weiter"))
        assertEquals(started.copy(note = "geht weiter", placeId = null), saved)
    }

    // Verlauf

    @Test
    fun `Verlauf kommt seitenweise mit dem neuesten zuerst und ohne das laufende`() = runTest {
        val saved = (0 until 7).map { finished(monday.minus(Duration.ofDays(it / 2L)), entry("squat", done(100.0 + it, 5))) }
        workouts.start(workout(monday.plusSeconds(9999)))

        val seen = mutableListOf<Workout>()
        var cursor: HistoryCursor? = null
        val sizes = mutableListOf<Int>()
        do {
            val page = workouts.history(after = cursor, limit = 3)
            seen += page.workouts
            sizes += page.workouts.size
            cursor = page.next
        } while (cursor != null)

        assertEquals(listOf(3, 3, 1), sizes)
        assertEquals(saved.sortedWith(compareByDescending<Workout> { it.startedAt }.thenByDescending { it.id }), seen)
    }

    @Test
    fun `letzte Seite hat keinen Nachfolger, auch wenn sie genau voll ist`() = runTest {
        repeat(4) { finished(monday.minus(Duration.ofDays(it.toLong()))) }
        val first = workouts.history(limit = 2)
        val second = workouts.history(after = first.next, limit = 2)
        assertEquals(2, second.workouts.size)
        assertNull(second.next)
    }

    @Test
    fun `altes Training aendern und loeschen`() = runTest {
        val old = finished(monday, entry("bench-press", done(80.0, 8)), entry("squat", done(100.0, 5)))
        val changed = old.copy(
            title = "Korrigiert",
            startedAt = monday.minusSeconds(600),
            entries = listOf(old.entries[1].copy(sets = listOf(old.entries[1].sets[0].copy(weightKg = 110.0)))),
        )

        assertEquals(changed, workouts.saveFinished(changed))
        assertEquals(changed, workouts.observe(old.id).first())
        assertEquals(1, db.count("workout_sets"))

        workouts.delete(old.id)
        assertNull(workouts.observe(old.id).first())
        assertEquals(0, db.count("workout_entries"))
        assertEquals(0, db.count("workout_sets"))

        assertEquals("Rückgängig", changed, workouts.saveFinished(changed))
        assertEquals(changed, workouts.observe(old.id).first())
    }

    @Test
    fun `ein laufendes Training laesst sich nicht als beendetes speichern`() = runTest {
        val running = workouts.start(workout())
        assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { workouts.saveFinished(running) } }
    }

    // Statistik

    @Test
    fun `Statistik enthaelt beendete Trainings der Reihe nach, nur mit abgehakten Saetzen`() = runTest {
        val later = finished(monday, entry("bench-press", done(80.0, 8), open(80.0, 8)), entry("curl", open(15.0, 10)))
        val sprint = WorkoutSet(kind = SetKind.BIS_VERSAGEN, seconds = 60, meters = 250, doneAt = monday.minusSeconds(199_000))
        val earlier = finished(monday.minusSeconds(200_000), entry("squat", done(100.0, 5)), entry("rowing", sprint))
        val empty = finished(monday.minusSeconds(100_000))
        workouts.start(workout(monday.plusSeconds(9999), entry("dip", done(0.0, 10))))

        val all = workouts.observeFinished().first()

        assertEquals(listOf(earlier.id, empty.id, later.id), all.map { it.id })
        assertEquals(earlier, all[0])
        assertEquals(empty, all[1])
        assertEquals(later.copy(entries = listOf(later.entries[0].copy(sets = later.entries[0].sets.take(1)))), all[2])
    }

    @Test
    fun `Statistik laedt nach Beenden, Aendern und Loeschen neu, aber nicht bei jedem Haekchen`() = runTest {
        val running = workouts.start(workout(monday, entry("bench-press", open(80.0, 8))))
        val seen = observe(workouts.observeFinished())
        assertEquals(emptyList<Workout>(), seen.next())

        workouts.saveRunning(running.copy(entries = listOf(running.entries[0].copy(sets = listOf(running.entries[0].sets[0].copy(doneAt = monday))))))
        assertFalse("Häkchen darf die Statistik nicht neu laden", seen.hasNextWithin(300))

        val done = workouts.finish(running.id, monday.plusSeconds(3600))!!
        assertEquals(listOf(done), seen.next())
        workouts.saveFinished(done.copy(entries = listOf(done.entries[0].copy(sets = listOf(done.entries[0].sets[0].copy(reps = 9))))))
        assertEquals(9, seen.next().single().entries[0].sets[0].reps)
        workouts.delete(done.id)
        assertEquals(emptyList<Workout>(), seen.next())
    }

    // Beim letzten Mal

    @Test
    fun `letzte Leistung stammt aus dem neuesten beendeten Training mit abgehakten Saetzen`() = runTest {
        finished(monday.minusSeconds(300_000), entry("bench-press", done(75.0, 8)))
        val last = finished(monday.minusSeconds(200_000), entry("squat", done(100.0, 5)), entry("bench-press", done(80.0, 8), open(80.0, 8)))
        finished(monday.minusSeconds(100_000), entry("bench-press", open(90.0, 1)))
        workouts.start(workout(monday, entry("bench-press", done(85.0, 5))))

        val result = workouts.lastPerformances(listOf("bench-press", "squat", "curl"))

        assertEquals(setOf("bench-press", "squat"), result.keys)
        val bench = result.getValue("bench-press")
        assertEquals(last.startedAt, bench.startedAt)
        assertEquals(last.id, bench.workoutId)
        assertEquals(last.entries[1].copy(sets = last.entries[1].sets.take(1)), bench.entry)
    }

    @Test
    fun `letzte Leistung vor einem Zeitpunkt`() = runTest {
        val first = finished(monday.minusSeconds(200_000), entry("bench-press", done(75.0, 8)))
        val second = finished(monday, entry("bench-press", done(80.0, 8)))

        assertEquals(first.id, workouts.lastPerformances(listOf("bench-press"), before = second.startedAt)["bench-press"]?.workoutId)
    }
}
