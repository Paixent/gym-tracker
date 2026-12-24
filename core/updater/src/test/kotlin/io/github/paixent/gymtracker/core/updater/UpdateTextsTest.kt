package io.github.paixent.gymtracker.core.updater

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.TimeZone

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UpdateTextsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val release = Release(AppVersion(1, 2, 0), "", "https://github.com/a.apk", 200, "a".repeat(64))
    private val zone = TimeZone.getDefault()

    @Before
    fun setUp() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))

    @After
    fun tearDown() = TimeZone.setDefault(zone)

    private fun textOf(state: UpdateState) = state.text(context)

    @Test
    fun `every problem has its own complete sentence`() {
        val texts = UpdateProblem.entries.map {
            textOf(UpdateState.CheckFailed(it, Instant.parse("2026-12-24T12:10:00Z")))
        }
        texts.forEach {
            assertTrue(it, it.endsWith("."))
            assertFalse(it, it.contains('%'))
        }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun `failed installation shows the problem and hides the message of android`() {
        val text = textOf(UpdateState.Failed(release, UpdateProblem.STORAGE_FULL, "INSTALL_FAILED_X"))
        assertEquals(textOf(UpdateState.CheckFailed(UpdateProblem.STORAGE_FULL)), text)
        assertFalse(text.contains("INSTALL"))
    }

    @Test
    fun `times are shown in local time`() {
        val limited = textOf(UpdateState.CheckFailed(UpdateProblem.RATE_LIMITED, Instant.parse("2026-12-24T12:10:00Z")))
        assertTrue(limited, limited.contains("13:10 Uhr"))
        val upToDate = textOf(UpdateState.UpToDate(Instant.parse("2026-12-24T23:30:00Z")))
        assertTrue(upToDate, upToDate.contains("25.12.") && upToDate.contains("00:30 Uhr"))
    }

    @Test
    fun `download shows the percentage`() {
        assertTrue(textOf(UpdateState.Downloading(release, 0, 200)).contains(" 0 %"))
        assertTrue(textOf(UpdateState.Downloading(release, 91, 200)).contains(" 45 %"))
        assertTrue(textOf(UpdateState.Downloading(release, 200, 200)).contains(" 100 %"))
    }

    @Test
    fun `states about a release name its version`() {
        listOf(
            UpdateState.Available(release), UpdateState.Downloading(release, 1, 2), UpdateState.Preparing(release),
            UpdateState.WaitingForWorkout(release), UpdateState.Installing(release),
            UpdateState.ConfirmationNeeded(release, Intent()),
        ).forEach { assertTrue(textOf(it), textOf(it).contains("1.2.0")) }
        listOf(UpdateState.Idle, UpdateState.Checking, UpdateState.PermissionNeeded(release, Intent()))
            .forEach { assertTrue(textOf(it).isNotBlank()) }
    }

    @Test
    fun `report names both versions`() {
        val text = UpdateReport(AppVersion(1, 1, 0), AppVersion(1, 2, 0), "").text(context)
        assertTrue(text, text.indexOf("1.1.0") in 0 until text.indexOf("1.2.0"))
    }
}
