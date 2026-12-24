package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.repository.BundledExercises
import io.github.paixent.gymtracker.core.data.repository.PhotoFolder
import io.github.paixent.gymtracker.core.data.repository.RoomCoinRepository
import io.github.paixent.gymtracker.core.data.repository.RoomExerciseRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSickRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/** Arbeitet mit einer echten Datei, damit Schließen und Wiederöffnen dasselbe tut wie eine beendete App. */
@RunWith(AndroidJUnit4::class)
abstract class DatabaseTest {
    @get:Rule
    val folder = TemporaryFolder()

    protected val context: Application = ApplicationProvider.getApplicationContext()
    internal lateinit var db: GymDatabase

    @Before
    fun openDatabase() {
        db = GymDatabase.open(context, File(folder.root, "test.db").path)
    }

    @After
    fun closeDatabase() = db.close()

    internal fun exerciseRepository() = RoomExerciseRepository(db, BundledExercises(context.assets), PhotoFolder(File(folder.root, "photos")))

    internal fun coinRepository(weeklyGoal: Int = 3) = RoomCoinRepository(
        db, RoomWorkoutRepository(db), exerciseRepository(), RoomSickRepository(db), RoomWeeklyGoalRepository(db), { weeklyGoal },
    )

    protected fun reopenDatabase() {
        db.close()
        openDatabase()
    }
}
