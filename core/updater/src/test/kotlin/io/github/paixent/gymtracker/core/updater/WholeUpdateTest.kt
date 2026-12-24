package io.github.paixent.gymtracker.core.updater

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

private const val LATEST = "https://api.github.com/repos/Paixent/gym-tracker/releases/latest"
private const val APK = "https://github.com/Paixent/gym-tracker/releases/download/v1.2.0/gym-tracker-1.2.0.apk"
private const val STORED = "https://objects.githubusercontent.com/file"

/** Der ganze Weg mit allen echten Bausteinen. Ersetzt sind nur das Netz und Android selbst. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [RecordingSession::class])
class WholeUpdateTest {
    @get:Rule val gitHub = FakeGitHub()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val content = Random(3).nextBytes(200_000)
    private val file = File(context.cacheDir, "updates/gym-tracker-1.2.0.apk")
    private var scope = CoroutineScope(Job())
    private var backups = 0

    @Before
    fun setUp() {
        RecordingSession.reset()
        shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        installedVersion(1_001_000)
        val digest = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
        gitHub.on(LATEST) {
            it.answer(
                200,
                """{"tag_name":"v1.2.0","draft":false,"prerelease":false,"body":"- Pausenuhr","assets":[
                {"name":"gym-tracker-1.2.0.apk","state":"uploaded","size":${content.size},"digest":"sha256:$digest",
                "browser_download_url":"$APK"}]}""",
                "ETag" to "\"1\"",
            )
        }
        gitHub.on(APK) { it.answer(302, "", "Location" to STORED) }
        gitHub.on(STORED) { it.answer(200, content) }
        shadowOf(context.packageManager).setPackageArchiveInfo(
            file.path,
            PackageInfo().apply {
                packageName = context.packageName
                longVersionCode = 1_002_000
                signingInfo = signedBy("a1b2")
            },
        )
    }

    @After
    fun tearDown() = scope.cancel()

    private fun signedBy(certificate: String): SigningInfo = Shadow.newInstanceOf(SigningInfo::class.java)
        .also { shadowOf(it).setSignatures(arrayOf(Signature(certificate))) }

    private fun installedVersion(code: Long) {
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).apply {
            longVersionCode = code
            signingInfo = signedBy("a1b2")
        }
    }

    private fun startApp(): UpdateManager {
        scope.cancel()
        scope = CoroutineScope(Job() + Dispatchers.Default)
        return UpdateManager.create(
            context, scope,
            isBusy = { false },
            beforeInstall = { true.also { backups++ } },
            http = GitHubHttp(gitHub.connector),
        )
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            check(System.nanoTime() < end) { "Wartet vergeblich auf: $what" }
            Thread.sleep(5)
        }
    }

    @Test
    fun `from the search to the note after the update`() {
        var manager = startApp()
        manager.onAppVisible(autoCheck = true)
        waitFor("Update gefunden") { manager.state.value is UpdateState.Available }

        manager.install()
        waitFor("Übergabe an Android") { RecordingSession.committed != null }
        assertArrayEquals(content, RecordingSession.written)
        assertEquals(1, backups)

        val session = context.packageManager.packageInstaller.mySessions.single().sessionId
        RecordingSession.report(session, PackageInstaller.STATUS_PENDING_USER_ACTION) {
            putExtra(Intent.EXTRA_INTENT, Intent("system.CONFIRM"))
        }
        waitFor("Rückfrage") { manager.state.value is UpdateState.ConfirmationNeeded }
        assertEquals("system.CONFIRM", shadowOf(context).nextStartedActivity.action)

        installedVersion(1_002_000)
        manager = startApp()
        waitFor("Hinweis") { manager.report.value != null }
        assertEquals(UpdateReport(AppVersion(1, 1, 0), AppVersion(1, 2, 0), "- Pausenuhr"), manager.report.value)
        assertFalse(file.exists())
        manager.onAppVisible(autoCheck = true)
        waitFor("fertig") { true }
        assertEquals("Heute wurde schon gesucht", 1, gitHub.requestsTo(LATEST).size)
    }

    @Test
    fun `app signed by someone else is never handed to android`() {
        shadowOf(context.packageManager).setPackageArchiveInfo(
            file.path,
            PackageInfo().apply {
                packageName = context.packageName
                longVersionCode = 1_002_000
                signingInfo = signedBy("ffff")
            },
        )
        val manager = startApp()
        manager.checkNow()
        waitFor("Update gefunden") { manager.state.value is UpdateState.Available }
        manager.install()
        waitFor("Ablehnung") { manager.state.value is UpdateState.Failed }
        assertEquals(UpdateProblem.WRONG_SIGNATURE, (manager.state.value as UpdateState.Failed).problem)
        assertTrue(RecordingSession.committed == null && backups == 0 && !file.exists())
    }
}
