package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.Instant

@RunWith(AndroidJUnit4::class)
class DataContainerTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `alle Teile arbeiten auf derselben Datenbank`() = runTest {
        val data = DataContainer(context)
        assertEquals(AppDesign(), data.settings.startDesign())
        assertFalse("Das Aussehen darf nicht auf die Datenbank warten", context.getDatabasePath("gym-tracker.db").exists())

        data.plans.save(plan("Push/Pull"))
        data.settings.update { it.copy(weeklyGoal = 4) }
        assertEquals(listOf(CoinReason.START), data.coins.sync().map { it.reason })
        data.gym.buyItem(GymItem.MATTE)
        val file = ByteArrayOutputStream().also { data.backups.export().writeTo(it) }.toByteArray()

        assertTrue(context.getDatabasePath("gym-tracker.db").exists())
        assertEquals(200, data.coins.observeBalance().first())
        assertEquals(4, data.weeklyGoals.observeAll().first().last().goal)
        assertEquals(370, data.exercises.observeAll().first().size)
        assertEquals(0, data.workouts.history().workouts.size)
        assertEquals(0, data.sick.observeAll().first().size + data.bodyWeights.observeAll().first().size + data.supplements.observeAll().first().size)

        data.plans.delete(data.plans.observeActive().first()!!.id)
        data.backups.import(file.inputStream())
        assertEquals("Push/Pull", data.plans.observeActive().first()?.name)
        try {
            data.backupStore.write()
            throw AssertionError("Ohne Ordner geschrieben")
        } catch (e: BackupException) {
            assertEquals(BackupException.Reason.NO_FOLDER, e.reason)
        }
    }

    @Test
    fun `Trainings und Uebungen sind fuer alle Bildschirme einmal geladen`() = runTest {
        val data = DataContainer(context)
        val start = Instant.parse("2026-12-24T17:00:00Z")
        val sets = List(8) { WorkoutSet(weightKg = 60.0, reps = 10, doneAt = start) }
        val workout = data.workouts.saveFinished(
            Workout(
                title = "Torso",
                startedAt = start,
                endedAt = start.plusSeconds(3600),
                entries = listOf(WorkoutEntry(exerciseId = "barbell-bench-press", sets = sets)),
            ),
        )

        val finished = observe(data.finished)
        val loaded = finished.next() ?: finished.next()
        assertEquals(listOf(workout), loaded)
        assertSame("Kein zweites Laden", loaded, data.finished.value)
        assertEquals(370, data.exerciseMap.filterNotNull().first().size)

        val gym = data.places.save(Place(name = "Gym am Park", lat = 52.5106, lon = 13.3625))
        data.workouts.saveFinished(workout.copy(placeId = gym.id))
        assertEquals(gym.id, finished.next()!!.single().placeId)
        assertEquals(listOf(Achievement.ERSTES), data.achievements.collect())
        assertEquals(1, data.achievements.observe().first().count { it.earnedOn != null })
        assertEquals("Gym am Park", data.places.observeAll().first().single().name)
    }
}
