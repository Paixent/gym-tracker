package io.github.paixent.gymtracker.core.updater

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.updater.UpdateState.Available
import io.github.paixent.gymtracker.core.updater.UpdateState.CheckFailed
import io.github.paixent.gymtracker.core.updater.UpdateState.Checking
import io.github.paixent.gymtracker.core.updater.UpdateState.ConfirmationNeeded
import io.github.paixent.gymtracker.core.updater.UpdateState.Downloading
import io.github.paixent.gymtracker.core.updater.UpdateState.Failed
import io.github.paixent.gymtracker.core.updater.UpdateState.Idle
import io.github.paixent.gymtracker.core.updater.UpdateState.Installing
import io.github.paixent.gymtracker.core.updater.UpdateState.PermissionNeeded
import io.github.paixent.gymtracker.core.updater.UpdateState.Preparing
import io.github.paixent.gymtracker.core.updater.UpdateState.UpToDate
import io.github.paixent.gymtracker.core.updater.UpdateState.WaitingForWorkout
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class UpdateManagerTest {
    private val start = Instant.parse("2026-12-24T12:00:00Z")
    private var now = start
    private val clock = object : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }

    private val release = Release(AppVersion(1, 2, 0), "- Pausenuhr", "https://github.com/a.apk", 100, "a".repeat(64))
    private val nextRelease = release.copy(version = AppVersion(1, 3, 0), notes = "- Kalender")

    /** Reihenfolge der Schritte, die etwas bewirken. */
    private val steps = mutableListOf<String>()

    private var memory = UpdateMemory()
    private val store = object : UpdateStore {
        override suspend fun load() = memory
        override suspend fun save(memory: UpdateMemory) {
            this@UpdateManagerTest.memory = memory
        }
    }

    private var answer: suspend () -> ReleaseResult = { ReleaseResult.Available(release, "etag") }
    private val asked = mutableListOf<KnownAnswer?>()
    private val source = object : ReleaseSource {
        override suspend fun latest(installed: AppVersion, known: KnownAnswer?): ReleaseResult {
            asked += known
            return answer()
        }
    }

    private var download: Flow<DownloadEvent> = flow {
        emit(DownloadEvent.Progress(0, 100))
        emit(DownloadEvent.Progress(100, 100))
        emit(DownloadEvent.Finished(File("app.apk")))
    }
    private val downloader = object : ApkDownloader {
        override fun download(release: Release) = download.also { steps += "download ${release.version}" }
        override suspend fun clear() {
            steps += "clear"
        }
    }

    private var verification: UpdateProblem? = null
    private val verifier = object : ApkVerifier {
        override suspend fun verify(file: File, release: Release) = verification.also { steps += "verify" }
    }

    private val installer = object : ApkInstaller {
        var allowed = true
        var confirmation: Intent? = null
        var result = CompletableDeferred<InstallResult>()

        override fun isAllowed() = allowed
        override fun permissionSettings() = Intent("settings")
        override suspend fun install(file: File, onConfirmation: (Intent) -> Unit): InstallResult {
            steps += "install ${file.name}"
            confirmation?.let(onConfirmation)
            return result.await()
        }

        override fun openConfirmation(confirmation: Intent) {
            steps += "open ${confirmation.action}"
        }
    }

    private var busy = false
    private var backup: suspend () -> Boolean = { true }

    private fun TestScope.start(installed: AppVersion = AppVersion(1, 1, 0)): UpdateManager {
        // Als Hintergrundarbeit, damit runTest nicht auf das Ende eines Trainings wartet, das nie kommt.
        val scope = (backgroundScope + Job(backgroundScope.coroutineContext.job)).also { process = it }
        return UpdateManager(
            scope, installed, source, downloader, verifier, installer, store,
            isBusy = { busy },
            beforeInstall = {
                steps += "backup"
                backup()
            },
            clock,
        ).also { runCurrent() }
    }

    private var process: CoroutineScope? = null

    /** Beendet die App und startet sie neu. Übrig bleibt nur, was im [store] steht. */
    private fun TestScope.restart(installed: AppVersion = AppVersion(1, 1, 0)): UpdateManager {
        process!!.cancel()
        runCurrent()
        steps.clear()
        return start(installed)
    }

    private fun TestScope.recordStates(manager: UpdateManager): List<UpdateState> {
        val states = mutableListOf<UpdateState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { manager.state.collect(states::add) }
        return states
    }

    private fun TestScope.appVisible(manager: UpdateManager, autoCheck: Boolean = true) {
        manager.onAppVisible(autoCheck)
        runCurrent()
    }

    private fun TestScope.check(manager: UpdateManager) {
        manager.checkNow()
        runCurrent()
    }

    private fun TestScope.install(manager: UpdateManager) {
        manager.install()
        runCurrent()
    }

    private fun TestScope.managerWithUpdate() = start().also { check(it) }

    // Suchen

    @Test
    fun `asks nothing before the app is visible`() = runTest {
        val manager = start()
        assertEquals(Idle, manager.state.value)
        assertEquals(0, asked.size)
    }

    @Test
    fun `automatic check offers an update`() = runTest {
        val manager = start()
        appVisible(manager)
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `automatic check runs at most once in 24 hours, also after a restart`() = runTest {
        answer = { ReleaseResult.UpToDate("etag") }
        var manager = start()
        appVisible(manager)
        assertEquals(1, asked.size)

        now = start + Duration.ofHours(24).minusSeconds(1)
        appVisible(manager)
        manager = restart()
        appVisible(manager)
        assertEquals(1, asked.size)

        now = start + Duration.ofHours(24)
        appVisible(manager)
        assertEquals(2, asked.size)
    }

    @Test
    fun `automatic check can be switched off`() = runTest {
        val manager = start()
        appVisible(manager, autoCheck = false)
        assertEquals(0, asked.size)
    }

    @Test
    fun `user can check at any time`() = runTest {
        answer = { ReleaseResult.UpToDate("etag") }
        val manager = start()
        appVisible(manager)
        check(manager)
        check(manager)
        assertEquals(3, asked.size)
        assertEquals(UpToDate(start), manager.state.value)
    }

    @Test
    fun `clock set back does not block checks`() = runTest {
        val manager = start()
        appVisible(manager)
        now = start - Duration.ofDays(3)
        appVisible(manager)
        assertEquals(2, asked.size)
    }

    @Test
    fun `last answer is passed along`() = runTest {
        val manager = start()
        check(manager)
        answer = { ReleaseResult.UpToDate("etag2") }
        check(manager)
        check(manager)
        assertEquals(listOf(null, KnownAnswer("etag", release), KnownAnswer("etag2", null)), asked)
    }

    @Test
    fun `failed check is only shown when the user asked`() = runTest {
        mapOf(
            ReleaseResult.NoConnection to CheckFailed(UpdateProblem.NO_CONNECTION),
            ReleaseResult.NoRelease to CheckFailed(UpdateProblem.NO_RELEASE),
            ReleaseResult.BrokenAnswer("HTTP 500") to CheckFailed(UpdateProblem.BROKEN_ANSWER),
            ReleaseResult.RateLimited(start.plusSeconds(60)) to
                CheckFailed(UpdateProblem.RATE_LIMITED, start.plusSeconds(60)),
        ).forEach { (result, shown) ->
            memory = UpdateMemory()
            answer = { result }
            val silent = start()
            appVisible(silent)
            assertEquals(Idle, silent.state.value)
            memory = UpdateMemory()
            val loud = start()
            check(loud)
            assertEquals(shown, loud.state.value)
        }
    }

    @Test
    fun `failed automatic check keeps the offered update`() = runTest {
        val manager = managerWithUpdate()
        now = start + Duration.ofDays(2)
        answer = { ReleaseResult.BrokenAnswer("") }
        appVisible(manager)
        assertEquals(2, asked.size)
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `attempt without connection does not use up the daily check`() = runTest {
        answer = { ReleaseResult.NoConnection }
        val manager = start()
        appVisible(manager)
        answer = { ReleaseResult.Available(release, "etag") }
        appVisible(manager)
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `broken answer uses up the daily check`() = runTest {
        answer = { ReleaseResult.BrokenAnswer("") }
        val manager = start()
        appVisible(manager)
        appVisible(manager)
        assertEquals(1, asked.size)
    }

    @Test
    fun `rate limit is respected even when the user asks, also after a restart`() = runTest {
        val until = start.plusSeconds(600)
        answer = { ReleaseResult.RateLimited(until) }
        var manager = start()
        check(manager)
        manager = restart()
        now = until.minusSeconds(1)
        check(manager)
        assertEquals(1, asked.size)
        assertEquals(CheckFailed(UpdateProblem.RATE_LIMITED, until), manager.state.value)

        now = until
        answer = { ReleaseResult.UpToDate(null) }
        check(manager)
        assertEquals(UpToDate(until), manager.state.value)
    }

    @Test
    fun `user check takes over a running automatic check`() = runTest {
        answer = { awaitCancellation() }
        val manager = start()
        appVisible(manager)
        assertEquals("Automatisch heißt unauffällig", Idle, manager.state.value)
        check(manager)
        assertEquals(Checking, manager.state.value)
        assertEquals(2, asked.size)
        check(manager)
        assertEquals("Doppeltes Tippen fragt nicht doppelt", 2, asked.size)
    }

    @Test
    fun `dismissed version is not offered again on its own`() = runTest {
        var manager = managerWithUpdate()
        manager.dismiss()
        runCurrent()
        assertEquals(Idle, manager.state.value)

        manager = restart()
        assertEquals(Idle, manager.state.value)
        now = start + Duration.ofDays(1)
        appVisible(manager)
        assertEquals(2, asked.size)
        assertEquals(Idle, manager.state.value)
    }

    @Test
    fun `dismissed version is shown when the user asks`() = runTest {
        val manager = managerWithUpdate()
        manager.dismiss()
        check(manager)
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `version after a dismissed one is offered`() = runTest {
        val manager = managerWithUpdate()
        manager.dismiss()
        runCurrent()
        now = start + Duration.ofDays(1)
        answer = { ReleaseResult.Available(nextRelease, "etag") }
        appVisible(manager)
        assertEquals(Available(nextRelease), manager.state.value)
    }

    // Installieren

    @Test
    fun `installs after download, check and backup`() = runTest {
        val manager = managerWithUpdate()
        val states = recordStates(manager)
        install(manager)
        assertEquals(listOf("download 1.2.0", "verify", "backup", "install app.apk"), steps)
        assertEquals(
            listOf(
                Available(release), Downloading(release, 0, 100), Downloading(release, 100, 100),
                Preparing(release), Installing(release),
            ),
            states,
        )
    }

    @Test
    fun `nothing to install without an update`() = runTest {
        val manager = start()
        install(manager)
        assertEquals(emptyList<String>(), steps)
        assertEquals(Idle, manager.state.value)
    }

    @Test
    fun `never installs during a workout and offers it again afterwards`() = runTest {
        val manager = managerWithUpdate()
        busy = true
        install(manager)
        assertEquals(WaitingForWorkout(release), manager.state.value)
        advanceTimeBy(Duration.ofHours(2).toMillis())
        assertEquals(WaitingForWorkout(release), manager.state.value)
        assertEquals(listOf("download 1.2.0", "verify"), steps)

        busy = false
        advanceTimeBy(Duration.ofMinutes(1).toMillis())
        assertEquals(Available(release), manager.state.value)
        assertEquals(listOf("download 1.2.0", "verify"), steps)

        install(manager)
        assertEquals("install app.apk", steps.last())
    }

    @Test
    fun `workout started during the backup still prevents the installation`() = runTest {
        val manager = managerWithUpdate()
        backup = { true.also { busy = true } }
        install(manager)
        assertEquals(WaitingForWorkout(release), manager.state.value)
        assertEquals("backup", steps.last())
    }

    @Test
    fun `failed backup prevents the installation`() = runTest {
        listOf<suspend () -> Boolean>({ false }, { throw IOException("Ordner weg") }).forEach {
            backup = it
            memory = UpdateMemory()
            steps.clear()
            val manager = managerWithUpdate()
            install(manager)
            assertEquals(UpdateProblem.BACKUP_FAILED, (manager.state.value as Failed).problem)
            assertEquals("backup", steps.last())
        }
    }

    @Test
    fun `refused file is not installed`() = runTest {
        verification = UpdateProblem.WRONG_SIGNATURE
        val manager = managerWithUpdate()
        install(manager)
        assertEquals(Failed(release, UpdateProblem.WRONG_SIGNATURE), manager.state.value)
        assertEquals("verify", steps.last())
    }

    @Test
    fun `failed download can be repeated`() = runTest {
        val working = download
        download = flow {
            emit(DownloadEvent.Progress(40, 100))
            emit(DownloadEvent.Failed(UpdateProblem.DOWNLOAD_INTERRUPTED))
        }
        val manager = managerWithUpdate()
        install(manager)
        assertEquals(Failed(release, UpdateProblem.DOWNLOAD_INTERRUPTED), manager.state.value)

        download = working
        install(manager)
        assertEquals(Installing(release), manager.state.value)
    }

    @Test
    fun `failed installation reports the reason and keeps the message of android`() = runTest {
        val manager = managerWithUpdate()
        install(manager)
        installer.result.complete(InstallResult.Failed(UpdateProblem.INSTALL_BLOCKED, "INSTALL_X"))
        runCurrent()
        assertEquals(Failed(release, UpdateProblem.INSTALL_BLOCKED, "INSTALL_X"), manager.state.value)
        assertTrue("Datei bleibt für den nächsten Versuch", "clear" !in steps)
    }

    @Test
    fun `file refused by android is downloaded again next time`() = runTest {
        val manager = managerWithUpdate()
        install(manager)
        installer.result.complete(InstallResult.Failed(UpdateProblem.INSTALL_INVALID))
        runCurrent()
        assertEquals("clear", steps.last())
    }

    @Test
    fun `second tap and checks are ignored while installing`() = runTest {
        val manager = managerWithUpdate()
        install(manager)
        val before = steps.toList()
        install(manager)
        check(manager)
        now = start + Duration.ofDays(2)
        appVisible(manager)
        assertEquals(before, steps)
        assertEquals(1, asked.size)
        assertEquals(Installing(release), manager.state.value)
    }

    @Test
    fun `installation cannot be cancelled once android has it`() = runTest {
        val manager = managerWithUpdate()
        install(manager)
        manager.cancel()
        runCurrent()
        assertEquals(Installing(release), manager.state.value)
    }

    @Test
    fun `cancelling the download offers the update again`() = runTest {
        download = flow {
            emit(DownloadEvent.Progress(40, 100))
            awaitCancellation()
        }
        val manager = managerWithUpdate()
        install(manager)
        assertEquals(Downloading(release, 40, 100), manager.state.value)
        manager.cancel()
        runCurrent()
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `cancelling the wait for the workout offers the update again`() = runTest {
        val manager = managerWithUpdate()
        busy = true
        install(manager)
        manager.cancel()
        runCurrent()
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `dismissing after a failure hides the version and frees the space`() = runTest {
        verification = UpdateProblem.WRONG_VERSION
        val manager = managerWithUpdate()
        install(manager)
        manager.dismiss()
        runCurrent()
        assertEquals(Idle, manager.state.value)
        assertEquals("clear", steps.last())
        assertEquals(Idle, restart().state.value)
    }

    // Bestätigung und Erlaubnis

    @Test
    fun `confirmation can be opened again and cancelled`() = runTest {
        installer.confirmation = Intent("confirm")
        val manager = managerWithUpdate()
        install(manager)
        assertEquals(release, (manager.state.value as ConfirmationNeeded).release)
        manager.openConfirmation()
        runCurrent()
        assertEquals("open confirm", steps.last())

        manager.cancel()
        runCurrent()
        assertEquals(Available(release), manager.state.value)
    }

    @Test
    fun `confirmation is not opened during a workout`() = runTest {
        installer.confirmation = Intent("confirm")
        val manager = managerWithUpdate()
        install(manager)
        busy = true
        manager.openConfirmation()
        runCurrent()
        assertEquals("install app.apk", steps.last())
    }

    @Test
    fun `missing permission is asked for before downloading`() = runTest {
        installer.allowed = false
        val manager = managerWithUpdate()
        install(manager)
        val state = manager.state.value as PermissionNeeded
        assertEquals("settings", state.settings.action)
        assertEquals(emptyList<String>(), steps)
    }

    @Test
    fun `granted permission continues the installation`() = runTest {
        installer.allowed = false
        val manager = managerWithUpdate()
        install(manager)
        appVisible(manager)
        assertTrue(manager.state.value is PermissionNeeded)
        installer.allowed = true
        appVisible(manager, autoCheck = false)
        assertEquals(Installing(release), manager.state.value)
    }

    @Test
    fun `android killing the app when granting does not lose the installation`() = runTest {
        installer.allowed = false
        install(managerWithUpdate())
        now = start + Duration.ofMinutes(1)
        installer.allowed = true
        val manager = restart()
        assertTrue(manager.state.value is PermissionNeeded)
        assertEquals(emptyList<String>(), steps)
        appVisible(manager)
        assertEquals(Installing(release), manager.state.value)
    }

    @Test
    fun `permission granted much later does not install by surprise`() = runTest {
        installer.allowed = false
        install(managerWithUpdate())
        now = start + Duration.ofMinutes(11)
        installer.allowed = true
        val manager = restart()
        appVisible(manager)
        assertEquals(Available(release), manager.state.value)
        assertEquals(emptyList<String>(), steps)
    }

    @Test
    fun `declined permission can be cancelled for good`() = runTest {
        installer.allowed = false
        val manager = managerWithUpdate()
        install(manager)
        manager.cancel()
        runCurrent()
        assertEquals(Available(release), manager.state.value)
        assertEquals(Available(release), restart().state.value)
    }

    // Neustart und Hinweis nach dem Update

    @Test
    fun `found update survives a restart without asking again`() = runTest {
        managerWithUpdate()
        val manager = restart()
        assertEquals(Available(release), manager.state.value)
        assertEquals(1, asked.size)
    }

    @Test
    fun `interrupted download is offered again after a restart`() = runTest {
        download = flow { awaitCancellation() }
        install(managerWithUpdate())
        assertEquals(Available(release), restart().state.value)
        assertTrue("Der Anfang bleibt zum Fortsetzen liegen", "clear" !in steps)
    }

    @Test
    fun `last good check survives a restart`() = runTest {
        answer = { ReleaseResult.UpToDate("etag") }
        val first = start()
        check(first)
        now = start.plusSeconds(500)
        answer = { ReleaseResult.BrokenAnswer("") }
        check(first)
        assertEquals(UpToDate(start), restart().state.value)
    }

    @Test
    fun `successful update is reported until it was seen`() = runTest {
        install(managerWithUpdate())
        val expected = UpdateReport(AppVersion(1, 1, 0), AppVersion(1, 2, 0), "- Pausenuhr")

        var updated = restart(installed = AppVersion(1, 2, 0))
        assertEquals(expected, updated.report.value)
        assertEquals("Alte Datei ist weg", listOf("clear"), steps)
        assertTrue(updated.state.value is UpToDate)

        updated = restart(installed = AppVersion(1, 2, 0))
        assertEquals(expected, updated.report.value)
        updated.reportSeen()
        runCurrent()
        assertNull(updated.report.value)

        assertNull(restart(installed = AppVersion(1, 2, 0)).report.value)
    }

    @Test
    fun `update installed by hand is reported without notes`() = runTest {
        start()
        val manager = restart(installed = AppVersion(2, 0, 0))
        assertEquals(UpdateReport(AppVersion(1, 1, 0), AppVersion(2, 0, 0), ""), manager.report.value)
    }

    @Test
    fun `first start and normal starts report nothing`() = runTest {
        assertNull(start().report.value)
        assertNull(restart().report.value)
    }

    @Test
    fun `failed update reports nothing`() = runTest {
        val manager = managerWithUpdate()
        install(manager)
        installer.result.complete(InstallResult.Failed(UpdateProblem.INSTALL_CANCELLED))
        runCurrent()
        val next = restart()
        assertNull(next.report.value)
        assertEquals(Available(release), next.state.value)
    }
}
