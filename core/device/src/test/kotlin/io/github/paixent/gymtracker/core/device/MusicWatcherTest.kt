package io.github.paixent.gymtracker.core.device

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class MusicWatcherTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val audio = shadowOf(context.getSystemService(AudioManager::class.java))
    private val watcher = MusicWatcher(context)
    private val seen = mutableListOf<Boolean>()

    private fun TestScope.play(vararg usages: Int) {
        audio.setActivePlaybackConfigurationsFor(usages.map { AudioAttributes.Builder().setUsage(it).build() }, true)
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
    }

    private fun TestScope.collect(scope: CoroutineScope = backgroundScope) = scope.launch { watcher.playing.collect { seen += it } }.also { runCurrent() }

    @Test
    fun `meldet den Anfang und das Ende der Musik`() = runTest {
        collect()
        play(AudioAttributes.USAGE_MEDIA)
        play()
        assertEquals(listOf(false, true, false), seen)
    }

    @Test
    fun `Musik, die schon laeuft, wird sofort erkannt`() = runTest {
        play(AudioAttributes.USAGE_MEDIA)
        collect()
        assertEquals(listOf(true), seen)
    }

    @Test
    fun `ein Player ohne Angabe zaehlt wie Musik`() = runTest {
        play(AudioAttributes.USAGE_UNKNOWN)
        collect()
        assertEquals(listOf(true), seen)
    }

    @Test
    fun `Pausentimer, Wecker, Navigation und Tippgeraeusche sind keine Musik`() = runTest {
        collect()
        play(
            AudioAttributes.USAGE_ALARM,
            AudioAttributes.USAGE_NOTIFICATION,
            AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE,
            AudioAttributes.USAGE_VOICE_COMMUNICATION,
        )
        assertEquals(listOf(false), seen)
    }

    @Test
    fun `ein Signal waehrend der Musik aendert nichts`() = runTest {
        collect()
        play(AudioAttributes.USAGE_MEDIA)
        play(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_ALARM)
        play(AudioAttributes.USAGE_MEDIA)
        assertEquals(listOf(false, true), seen)
    }

    @Test
    fun `ohne Sammler hoert niemand zu`() = runTest {
        val job = collect(this)
        job.cancel()
        play(AudioAttributes.USAGE_MEDIA)
        assertEquals(listOf(false), seen)

        collect()
        assertEquals("Der nächste Sammler sieht den neuen Stand", listOf(false, true), seen)
    }
}
