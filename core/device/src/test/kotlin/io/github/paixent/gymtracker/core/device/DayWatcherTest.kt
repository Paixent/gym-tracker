package io.github.paixent.gymtracker.core.device

import android.app.Application
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
class DayWatcherTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val zone = TimeZone.getDefault()

    /** Zwischen beiden liegen 26 Stunden, dort ist also nie derselbe Tag. */
    private val west = TimeZone.getTimeZone("Etc/GMT+12")
    private val east = TimeZone.getTimeZone("Pacific/Kiritimati")

    @After
    fun restoreZone() = TimeZone.setDefault(zone)

    private fun newDayAfter(action: String) {
        TimeZone.setDefault(west)
        val watcher = DayWatcher(context)
        val before = watcher.today.value
        assertEquals(LocalDate.now(west.toZoneId()), before)

        TimeZone.setDefault(east)
        assertEquals("Ohne Meldung bleibt der Tag", before, watcher.today.value)
        context.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()

        assertNotEquals(before, watcher.today.value)
        assertEquals(LocalDate.now(east.toZoneId()), watcher.today.value)
    }

    @Test
    fun `um Mitternacht beginnt ein neuer Tag`() = newDayAfter(Intent.ACTION_DATE_CHANGED)

    @Test
    fun `gestellte Uhr aendert den Tag`() = newDayAfter(Intent.ACTION_TIME_CHANGED)

    @Test
    fun `Reise in eine andere Zeitzone aendert den Tag`() = newDayAfter(Intent.ACTION_TIMEZONE_CHANGED)
}
