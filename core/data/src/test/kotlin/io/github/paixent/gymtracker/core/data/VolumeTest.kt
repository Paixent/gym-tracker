package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/**
 * Fünf Jahre Training: 800 Trainings mit je 20 Sätzen.
 *
 * Die Grenzen sind weit gefasst, weil auf dem Rechner nebenher andere Builds laufen. Sie fangen nur ab,
 * dass etwas um Größenordnungen langsamer wird, etwa durch einen fehlenden Index.
 */
class VolumeTest : DatabaseTest() {
    private val exercises = List(40) { "exercise-$it" }
    private val firstDay = Instant.parse("2021-12-24T17:00:00Z")

    private fun workout(index: Int): Workout {
        val start = firstDay + Duration.ofHours(index * 55L)
        return Workout(
            title = "Tag ${'A' + index % 3}",
            startedAt = start,
            endedAt = start + Duration.ofMinutes(70),
            entries = List(5) { e ->
                WorkoutEntry(
                    exerciseId = exercises[(index * 5 + e) % exercises.size],
                    sets = List(4) { s -> WorkoutSet(weightKg = 40.0 + s * 2.5, reps = 8 + s, doneAt = start.plusSeconds(e * 600L + s * 150L)) },
                )
            },
        )
    }

    private inline fun <T> measure(name: String, limitMillis: Double, times: Int = 1, block: (Int) -> T): T {
        val durations = DoubleArray(times)
        var result: T? = null
        repeat(times) {
            val start = System.nanoTime()
            result = block(it)
            durations[it] = (System.nanoTime() - start) / 1e6
        }
        durations.sort()
        val median = durations[times / 2]
        println("MENGE  %-52s Median %8.2f ms   langsamster %8.2f ms".format(name, median, durations.last()))
        assertTrue("$name: $median ms", median < limitMillis)
        return result as T
    }

    @Test
    fun `fuenf Jahre Training bleiben schnell`() = runBlocking {
        val writer = RoomWorkoutRepository(db)
        measure("Training nachtragen (20 Sätze)", 50.0, times = 800) { writer.saveFinished(workout(it)) }
        assertEquals(16_000, db.count("workout_sets"))

        reopenDatabase()
        val workouts = RoomWorkoutRepository(db)
        val all = measure("Statistik laden, erste Abfrage nach dem Öffnen", 1_000.0) { workouts.observeFinished().first() }
        assertEquals(800, all.size)
        assertEquals(16_000, all.sumOf { it.doneSets })
        measure("Statistik laden", 300.0, times = 15) { workouts.observeFinished().first() }

        var running = workouts.start(
            workout(900).copy(endedAt = null, entries = workout(900).entries.map { e -> e.copy(sets = e.sets.map { it.copy(doneAt = null) }) }),
        )
        measure("Satz abhaken", 20.0, times = 20) { tick ->
            running = workouts.saveRunning(
                running.copy(
                    entries = running.entries.mapIndexed { e, entry ->
                        if (e != tick / 4) entry
                        else entry.copy(sets = entry.sets.mapIndexed { s, set -> if (s == tick % 4) set.copy(doneAt = firstDay) else set })
                    },
                ),
            )!!
        }
        assertEquals(20, workouts.observeRunning().first()!!.doneSets)

        measure("Laufendes Training laden", 50.0, times = 15) { workouts.observeRunning().first() }
        val planned = exercises.take(8)
        assertEquals(8, measure("Letzte Leistung für 8 Übungen", 50.0, times = 15) { workouts.lastPerformances(planned) }.size)
        measure("Erste Seite im Verlauf (30 Trainings)", 100.0, times = 15) { workouts.history() }
        val old = HistoryCursor(all[100].startedAt, all[100].id)
        assertEquals(all[99].id, measure("Seite weit hinten im Verlauf", 100.0, times = 15) { workouts.history(after = old) }.workouts[0].id)
        val coins = coinRepository()
        measure("Coins aus dem ganzen Verlauf berechnen, erstes Mal", 2_000.0) { coins.sync() }
        assertTrue(coins.observeBalance().first() > 10_000)
        measure("Coins neu berechnen", 500.0, times = 15) { coins.sync() }
        val gym = gymRepository()
        measure("Gerät kaufen", 50.0, times = 15) { gym.buyItem(GymItem.MATTE) }
        val achievements = achievementRepository()
        assertTrue(Achievement.TONNEN150 in measure("Erfolge eintragen, erstes Mal", 2_000.0) { achievements.collect() })
        measure("Erfolge prüfen", 500.0, times = 15) { achievements.collect() }
        println("MENGE  Größe der Datenbank: ${java.io.File(folder.root, "test.db").length() / 1024} KB")
    }

    @Test
    fun `Sicherung mit fuenf Jahren Training`() = runBlocking {
        val old = Phone(context, folder.newFolder())
        val new = Phone(context, folder.newFolder())
        try {
            old.fill()
            repeat(800) { old.workouts.saveFinished(workout(it)) }
            var file = ByteArray(0)
            measure("Sicherung schreiben", 2_000.0, times = 5) {
                file = java.io.ByteArrayOutputStream().also { old.backups.export().writeTo(it) }.toByteArray()
            }
            measure("Sicherung prüfen", 2_000.0, times = 5) { old.backups.inspect(file.inputStream()) }
            measure("Sicherung einspielen", 5_000.0, times = 5) { new.backups.import(file.inputStream()) }
            assertEquals(old.workouts.observeFinished().first(), new.workouts.observeFinished().first())
            println("MENGE  Größe der Sicherung: ${file.size / 1024} KB")
        } finally {
            old.close()
            new.close()
        }
    }
}
