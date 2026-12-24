package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.db.GymDatabase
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

    protected fun reopenDatabase() {
        db.close()
        openDatabase()
    }
}
