package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.repository.BundledGymDirectory
import io.github.paixent.gymtracker.core.model.distanceMeters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureNanoTime

@RunWith(AndroidJUnit4::class)
class GymDirectoryTest {
    private val gyms = BundledGymDirectory(ApplicationProvider.getApplicationContext<Application>().assets)

    private suspend fun all() = gyms.nearest(50.5, 11.0, withinMeters = 2_000_000)

    @Test
    fun `findet das Gym am Standort`() = runTest {
        // Rund 45 m daneben, so ungenau ist der Standort in der Stadt.
        val found = gyms.nearest(47.05456 + 0.0003, 15.44861 + 0.0004).first()
        assertEquals("JOHN REED Fitness Graz", found.name)
        assertEquals(47.05456 to 15.44861, found.lat to found.lon)
        assertEquals(found, gyms.nearest(found.lat, found.lon, withinMeters = 1).single())
        assertTrue("Emoji im Namen", gyms.nearest(46.99705, 6.94729, withinMeters = 1).single().name.startsWith("🏋️"))
    }

    @Test
    fun `alle Gyms sind lesbar und jedes hat seine eigene Id`() = runTest {
        val all = all()
        assertEquals(27_240, all.size)
        assertEquals(all.size, all.map { it.directoryId }.toSet().size)
        assertTrue(all.all { it.lat in 45.8..55.0 && it.lon in 5.8..17.1 && it.name.isNotBlank() && '\uFFFD' !in it.name })
    }

    @Test
    fun `das naechste zuerst und keines im Umkreis vergessen`() = runTest {
        val all = all()
        for (at in all.indices step 53) {
            val (lat, lon) = all[at].let { it.lat + 0.004 to it.lon - 0.003 }
            val expected = all.filter { distanceMeters(lat, lon, it.lat, it.lon) <= 1_500 }
            val found = gyms.nearest(lat, lon, withinMeters = 1_500)
            assertEquals("um $lat, $lon", expected.map { it.directoryId }.toSet(), found.map { it.directoryId }.toSet())
            assertEquals(found.sortedBy { distanceMeters(lat, lon, it.lat, it.lon) }, found)
        }
    }

    @Test
    fun `ausserhalb der Liste ist nichts in der Naehe`() = runTest {
        for ((lat, lon) in listOf(0.0 to 0.0, 90.0 to 0.0, -90.0 to 180.0, 60.0 to 10.0, 40.0 to 10.0)) {
            assertEquals(emptyList<Any>(), gyms.nearest(lat, lon))
        }
    }

    @Test
    fun `eine Suche dauert hoechstens wenige Millisekunden`() = runTest {
        val first = measureNanoTime { gyms.nearest(52.52, 13.4) } / 1e6
        val times = List(200) { measureNanoTime { gyms.nearest(47.0 + it * 0.03, 7.0 + it * 0.04) } / 1e6 }.sorted()
        println("GYMS  erste Suche %.2f ms, danach Median %.2f ms, langsamste %.2f ms".format(first, times[100], times.last()))
        assertTrue("Median ${times[100]} ms", times[100] < 5)
    }
}
