package io.github.paixent.gymtracker.core.device

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.location.LocationManager.GPS_PROVIDER
import android.location.LocationManager.NETWORK_PROVIDER
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class LocationReaderTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val locations = shadowOf(context.getSystemService(LocationManager::class.java))
    private val reader = LocationReader(context)

    @Before
    fun turnOnLocation() {
        shadowOf(context).grantPermissions(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        // Vor Android 9 stellt Robolectric beim ersten Mal nur den Schalter in den Einstellungen um, erst beim zweiten die Quelle.
        repeat(2) {
            locations.setProviderEnabled(GPS_PROVIDER, true)
            locations.setProviderEnabled(NETWORK_PROVIDER, true)
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofHours(1))
    }

    private fun fix(provider: String, accuracy: Float, age: Duration = Duration.ZERO) = Location(provider).apply {
        latitude = 52.5106
        longitude = 13.3625
        this.accuracy = accuracy
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - age.toNanos()
        time = System.currentTimeMillis() - age.toMillis()
    }

    /** Hört gerade jemand auf GPS, das viel Strom braucht? */
    @Suppress("DEPRECATION")
    private fun gpsRuns() = locations.getLocationUpdateListeners(GPS_PROVIDER).isNotEmpty()

    @Suppress("DEPRECATION")
    private fun setLastKnown(location: Location) = locations.setLastKnownLocation(location.provider, location)

    private fun TestScope.arrive(location: Location) {
        locations.simulateLocation(location)
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
    }

    @Test
    fun `der erste genaue Standort beendet die Suche`() = runTest {
        val result = async { reader.current() }
        runCurrent()
        assertFalse(result.isCompleted)

        arrive(fix(NETWORK_PROVIDER, accuracy = 25f))

        assertTrue(result.isCompleted)
        assertEquals(25f, result.await()?.accuracy)
        assertFalse("Danach läuft kein GPS weiter", gpsRuns())
    }

    @Test
    fun `ungenaue Standorte zaehlen erst, wenn die Zeit um ist`() = runTest {
        val result = async { reader.current(timeout = 5.seconds) }
        runCurrent()
        arrive(fix(NETWORK_PROVIDER, accuracy = 900f))
        assertFalse("Vielleicht kommt noch ein genauerer", result.isCompleted)

        advanceTimeBy(5.seconds)
        runCurrent()

        assertEquals(900f, result.await()?.accuracy)
    }

    @Test
    fun `GPS darf den ungenauen Standort aus dem Netz verbessern`() = runTest {
        val result = async { reader.current() }
        runCurrent()
        arrive(fix(NETWORK_PROVIDER, accuracy = 900f))
        arrive(fix(GPS_PROVIDER, accuracy = 8f))
        assertEquals(8f, result.await()?.accuracy)
        assertEquals(0, currentTime)
    }

    @Test
    fun `nach der Zeit zaehlt der letzte bekannte Standort nur, wenn er frisch ist`() = runTest {
        setLastKnown(fix(GPS_PROVIDER, 10f, age = Duration.ofMinutes(10)))
        assertNull(reader.current())
        assertEquals(10_000, currentTime)

        setLastKnown(fix(GPS_PROVIDER, 10f, age = Duration.ofSeconds(40)))
        assertEquals(10f, reader.current()?.accuracy)
    }

    @Test
    fun `ohne Berechtigung oder bei ausgeschaltetem Standort kommt gleich nichts`() = runTest {
        locations.setProviderEnabled(GPS_PROVIDER, false)
        locations.setProviderEnabled(NETWORK_PROVIDER, false)
        assertNull(reader.current())

        turnOnLocation()
        shadowOf(context).denyPermissions(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        assertNull(reader.current())
        assertEquals("Ohne Warten", 0, currentTime)
    }

    @Test
    fun `der ungefaehre Standort reicht als Berechtigung`() = runTest {
        shadowOf(context).denyPermissions(ACCESS_FINE_LOCATION)
        val result = async { reader.current() }
        runCurrent()
        arrive(fix(NETWORK_PROVIDER, accuracy = 30f))
        assertEquals(30f, result.await()?.accuracy)
        assertEquals(0, currentTime)
    }

    @Test
    fun `Abbrechen beendet die Suche`() = runTest {
        val search = async { reader.current() }
        runCurrent()
        assertTrue(gpsRuns())
        search.cancel()
        runCurrent()
        assertFalse(gpsRuns())
    }
}
