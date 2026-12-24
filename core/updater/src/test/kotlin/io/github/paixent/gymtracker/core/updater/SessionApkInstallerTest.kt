package io.github.paixent.gymtracker.core.updater

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.updater.InstallResult.Failed
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 36], shadows = [RecordingSession::class])
class SessionApkInstallerTest {
    @get:Rule val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val sessions get() = context.packageManager.packageInstaller
    private val installer = SessionApkInstaller(context)
    private val content = ByteArray(150_000) { it.toByte() }
    private lateinit var file: File

    @Before
    fun setUp() {
        RecordingSession.reset()
        file = temporary.newFile("app.apk").apply { writeBytes(content) }
    }

    /** Startet die Installation und wartet, bis die Datei bei Android liegt. */
    private suspend fun CoroutineScope.commit(onConfirmation: (Intent) -> Unit = {}): Deferred<InstallResult> {
        val result = async(Dispatchers.Default) { installer.install(file, onConfirmation) }
        withTimeout(5_000) { while (RecordingSession.committed == null && !result.isCompleted) delay(5) }
        return result
    }

    private val sessionId get() = sessions.mySessions.single().sessionId

    private fun resultFor(status: Int, message: String? = null, extras: Intent.() -> Unit = {}) = runBlocking {
        val result = commit()
        RecordingSession.report(sessionId, status, message, extras)
        withTimeout(5_000) { result.await() }.also { RecordingSession.reset() }
    }

    @Test
    fun `whole file is handed over for our own package`() = runBlocking {
        val result = commit()
        assertArrayEquals(content, RecordingSession.written)
        assertEquals(150_000L, RecordingSession.announcedLength)
        assertEquals(context.packageName, sessions.mySessions.single().appPackageName)
        RecordingSession.report(sessionId, PackageInstaller.STATUS_SUCCESS)
        assertEquals(InstallResult.Installed, withTimeout(5_000) { result.await() })
    }

    @Test
    @Config(sdk = [36])
    fun `asks android to skip the question since android 12`() {
        val params = installer.sessionParams(150_000)
        assertEquals(
            PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED,
            ReflectionHelpers.getField<Int>(params, "requireUserAction"),
        )
        assertEquals(150_000L, ReflectionHelpers.getField<Long>(params, "sizeBytes"))
    }

    @Test
    fun `needed confirmation is opened and reported`() = runBlocking {
        val asked = CompletableDeferred<Intent>()
        val result = commit { asked.complete(it) }
        RecordingSession.report(sessionId, PackageInstaller.STATUS_PENDING_USER_ACTION) {
            putExtra(Intent.EXTRA_INTENT, Intent("system.CONFIRM"))
        }
        val opened = shadowOf(context).nextStartedActivity
        assertEquals("system.CONFIRM", opened.action)
        assertTrue(opened.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertEquals("system.CONFIRM", withTimeout(5_000) { asked.await() }.action)
        assertFalse(result.isCompleted)

        installer.openConfirmation(asked.await())
        assertEquals("system.CONFIRM", shadowOf(context).nextStartedActivity.action)

        RecordingSession.report(sessionId, PackageInstaller.STATUS_SUCCESS)
        assertEquals(InstallResult.Installed, withTimeout(5_000) { result.await() })
    }

    @Test
    fun `result of another session is ignored`() = runBlocking {
        val result = commit()
        RecordingSession.report(sessionId + 1, PackageInstaller.STATUS_FAILURE)
        delay(50)
        assertFalse(result.isCompleted)
        result.cancelAndJoin()
    }

    @Test
    fun `status of android becomes an understandable problem`() {
        mapOf(
            PackageInstaller.STATUS_FAILURE to UpdateProblem.INSTALL_FAILED,
            PackageInstaller.STATUS_FAILURE_BLOCKED to UpdateProblem.INSTALL_BLOCKED,
            PackageInstaller.STATUS_FAILURE_ABORTED to UpdateProblem.INSTALL_CANCELLED,
            PackageInstaller.STATUS_FAILURE_INVALID to UpdateProblem.INSTALL_INVALID,
            PackageInstaller.STATUS_FAILURE_CONFLICT to UpdateProblem.INSTALL_SIGNATURE,
            PackageInstaller.STATUS_FAILURE_STORAGE to UpdateProblem.STORAGE_FULL,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE to UpdateProblem.INSTALL_INCOMPATIBLE,
            8 to UpdateProblem.INSTALL_TIMEOUT,
            4711 to UpdateProblem.INSTALL_FAILED,
        ).forEach { (status, problem) ->
            assertEquals(Failed(problem, "INSTALL_X: Text"), resultFor(status, "INSTALL_X: Text"))
        }
    }

    @Test
    fun `message tells a refused check apart from a cancelled installation`() {
        val message = "INSTALL_FAILED_VERIFICATION_FAILURE: Install not allowed"
        assertEquals(
            Failed(UpdateProblem.INSTALL_BLOCKED, message),
            resultFor(PackageInstaller.STATUS_FAILURE_ABORTED, message),
        )
        assertEquals(
            UpdateProblem.INSTALL_CANCELLED,
            (resultFor(PackageInstaller.STATUS_FAILURE_ABORTED, "INSTALL_FAILED_ABORTED: User rejected permissions") as Failed).problem,
        )
    }

    @Test
    fun `developer verification has its own reasons`() {
        // Werte aus PackageInstaller.DEVELOPER_VERIFICATION_FAILED_REASON_*, seit Android 16 QPR2.
        mapOf(
            0 to UpdateProblem.INSTALL_BLOCKED,
            1 to UpdateProblem.VERIFICATION_OFFLINE,
            2 to UpdateProblem.DEVELOPER_NOT_VERIFIED,
        ).forEach { (reason, problem) ->
            val result = resultFor(PackageInstaller.STATUS_FAILURE_ABORTED) {
                putExtra("android.content.pm.extra.DEVELOPER_VERIFICATION_FAILURE_REASON", reason)
            }
            assertEquals(problem, (result as Failed).problem)
        }
    }

    @Test
    fun `full storage while copying is reported and leaves no session`() = runBlocking {
        RecordingSession.writeFails = true
        val result = withTimeout(5_000) { installer.install(file) {} }
        assertEquals(UpdateProblem.STORAGE_FULL, (result as Failed).problem)
        assertTrue(sessions.mySessions.isEmpty())
    }

    @Test
    fun `android refusing the session does not crash the app`() = runBlocking {
        RecordingSession.commitFails = true
        val result = withTimeout(5_000) { installer.install(file) {} }
        assertEquals(Failed(UpdateProblem.INSTALL_FAILED, "Session is restricted"), result)
        assertTrue(sessions.mySessions.isEmpty())
    }

    @Test
    fun `cancelling gives up the session`() = runBlocking {
        val result = commit()
        result.cancelAndJoin()
        assertTrue(sessions.mySessions.isEmpty())
    }

    @Test
    fun `leftover sessions are cleaned up`() = runBlocking {
        val old = sessions.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        val result = commit()
        assertNull(sessions.getSessionInfo(old))
        result.cancelAndJoin()
    }

    @Test
    fun `permission is asked for on the page of our app`() {
        assertFalse(installer.isAllowed())
        shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        assertTrue(installer.isAllowed())
        val settings = installer.permissionSettings()
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, settings.action)
        assertEquals(Uri.parse("package:${context.packageName}"), settings.data)
    }

    @Test
    fun `manifest declares what android requires`() {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_RECEIVERS,
        )
        assertTrue(
            info.requestedPermissions!!.toList().containsAll(
                listOf(
                    "android.permission.INTERNET",
                    "android.permission.REQUEST_INSTALL_PACKAGES",
                    "android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION",
                ),
            ),
        )
        assertFalse(info.receivers!!.single { it.name.endsWith("InstallStatusReceiver") }.exported)
    }
}
