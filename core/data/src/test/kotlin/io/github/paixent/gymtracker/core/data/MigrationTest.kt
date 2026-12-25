package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.repository.RoomActivityRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant

/** Wer schon Version 0.1.0 auf dem Handy hat, darf beim Aktualisieren nichts verlieren. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** Legt eine Datenbank genau so an wie die App mit dieser Version. */
    private fun createOld(version: Int, file: File, fill: SQLiteConnection.() -> Unit) {
        val schema = Json.parseToJsonElement(File("schemas/${GymDatabase::class.java.name}/$version.json").readText()).jsonObject["database"]!!.jsonObject
        val connection = BundledSQLiteDriver().open(file.path)
        for (entity in schema["entities"]!!.jsonArray.map { it.jsonObject }) {
            val table = entity["tableName"]!!.jsonPrimitive.content
            fun JsonObject.run() = connection.execSQL(this["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            entity.run()
            entity["indices"]?.jsonArray?.forEach { it.jsonObject.run() }
        }
        schema["setupQueries"]!!.jsonArray.forEach { connection.execSQL(it.jsonPrimitive.content) }
        connection.execSQL("PRAGMA user_version = $version")
        connection.fill()
        connection.close()
    }

    @Test
    fun `Daten aus der ersten Version bleiben erhalten`() = runTest {
        val file = File(folder.root, "alt.db")
        createOld(1, file) {
            execSQL("INSERT INTO workouts (id, title, startedAt, endedAt, note, bodyWeightKg) VALUES (7, 'Torso', 1000, 5000, 'gut', 80.5)")
            execSQL("INSERT INTO workout_entries (id, workoutId, position, exerciseId, restSeconds, note) VALUES (3, 7, 0, 'barbell-bench-press', 90, '')")
            execSQL("INSERT INTO workout_sets (entryId, position, kind, weightKg, reps, doneAt) VALUES (3, 0, 'NORMAL', 60.0, 8, 2000)")
        }
        val db = GymDatabase.open(ApplicationProvider.getApplicationContext<Application>(), file.path)
        val workout = RoomWorkoutRepository(db).history(limit = 10).workouts.single()
        assertEquals("Torso", workout.title)
        assertEquals(60.0, workout.entries.single().sets.single().weightKg!!, 0.0)
        val activities = RoomActivityRepository(db)
        activities.save(Activity(kind = ActivityKind.LAUFEN, startedAt = Instant.EPOCH, seconds = 60))
        assertEquals(1, activities.observeAll().first().size)
        db.close()
    }
}
