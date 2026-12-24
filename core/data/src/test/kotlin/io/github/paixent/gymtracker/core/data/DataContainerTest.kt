package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.Plan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DataContainerTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `alle Teile arbeiten auf derselben Datenbank`() = runTest {
        val data = DataContainer(context)
        assertEquals(AppDesign(), data.settings.startDesign())
        assertFalse("Das Aussehen darf nicht auf die Datenbank warten", context.getDatabasePath("gym-tracker.db").exists())

        data.plans.save(Plan(name = "Push/Pull"))
        data.settings.update { it.copy(weeklyGoal = 4) }
        data.coins.syncEarned(listOf(CoinEntry("start", 300, CoinReason.START, LocalDate.of(2026, 12, 24))))
        data.gym.buyItem(GymItem.MATTE)
        val file = ByteArrayOutputStream().also { data.backups.export().writeTo(it) }.toByteArray()

        assertTrue(context.getDatabasePath("gym-tracker.db").exists())
        assertEquals(200, data.coins.observeBalance().first())
        assertEquals(4, data.weeklyGoals.observeAll().first().last().visits)
        assertEquals(361, data.exercises.observeAll().first().size)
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
}
