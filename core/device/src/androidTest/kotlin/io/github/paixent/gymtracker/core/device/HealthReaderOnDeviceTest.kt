package io.github.paixent.gymtracker.core.device

import android.app.Activity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Length
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.paixent.gymtracker.core.model.ActivityKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant

/** Nur das Ziel für die Berechtigungen im Manifest. */
class RationaleActivity : Activity()

/** Legt in Health Connect einen Lauf ab wie Strava und liest ihn wieder. Braucht Android 14 oder neuer. */
@RunWith(AndroidJUnit4::class)
class HealthReaderOnDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val reader = HealthReader(context)

    private fun grant(permission: String) = instrumentation.uiAutomation.grantRuntimePermission(context.packageName, permission)

    @Test
    fun aRunComesBackWithDistance() = runBlocking {
        assertTrue(reader.available)
        val end = Instant.now().minusSeconds(3600)
        val start = end.minusSeconds(1710)
        assertNull("Ohne Erlaubnis gibt es nichts", reader.read(end.minus(Duration.ofDays(30)), Instant.now()))

        reader.permissions.forEach(::grant)
        grant(HealthPermission.getWritePermission(ExerciseSessionRecord::class))
        grant(HealthPermission.getWritePermission(DistanceRecord::class))
        assertTrue(reader.allowed())
        fun session(from: Instant, to: Instant, type: Int, title: String?) =
            ExerciseSessionRecord(startTime = from, startZoneOffset = null, endTime = to, endZoneOffset = null, metadata = Metadata.manualEntry(), exerciseType = type, title = title)
        val ids = HealthConnectClient.getOrCreate(context).insertRecords(
            listOf(
                session(start, end, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, "Abendlauf"),
                DistanceRecord(startTime = start, startZoneOffset = null, endTime = end, endZoneOffset = null, distance = Length.meters(5200.0), metadata = Metadata.manualEntry()),
                session(start.minusSeconds(9000), end.minusSeconds(9000), ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, null),
            ),
        ).recordIdsList

        val found = reader.read(end.minus(Duration.ofDays(30)), Instant.now())
        assertNotNull(found)
        val run = found!!.single()
        assertEquals(ActivityKind.LAUFEN, run.kind)
        assertEquals(5200, run.meters)
        assertEquals(1710, run.seconds)
        assertEquals("Abendlauf", run.note)
        assertEquals(ids.first(), run.externalId)
    }
}
