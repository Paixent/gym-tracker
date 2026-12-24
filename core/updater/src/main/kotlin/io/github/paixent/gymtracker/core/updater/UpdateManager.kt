package io.github.paixent.gymtracker.core.updater

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Sucht, lädt und installiert Updates. Einmal pro App anlegen. Alle Aufrufe kehren sofort zurück, das Ergebnis steht
 * in [state].
 */
class UpdateManager internal constructor(
    /** Muss auf einem einzigen Thread laufen, dann braucht hier nichts eine Sperre. */
    private val scope: CoroutineScope,
    private val installed: AppVersion,
    private val source: ReleaseSource,
    private val downloader: ApkDownloader,
    private val verifier: ApkVerifier,
    private val installer: ApkInstaller,
    private val store: UpdateStore,
    private val isBusy: suspend () -> Boolean,
    private val beforeInstall: suspend () -> Boolean,
    private val clock: Clock,
) {
    private val _state = MutableStateFlow<UpdateState>(Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _report = MutableStateFlow<UpdateReport?>(null)

    /** Steht nach einem Update hier, bis die Oberfläche [reportSeen] aufruft. */
    val report: StateFlow<UpdateReport?> = _report.asStateFlow()

    private var memory = UpdateMemory()
    private val restored = scope.launch { restore() }
    private val commands = Mutex()

    /** Die eine laufende Aufgabe: suchen oder installieren. */
    private var job: Job? = null
    private var jobIsAutomatic = false

    /**
     * Bei jedem Öffnen der App aufrufen, am besten in `onStart`. Sucht höchstens einmal in 24 Stunden und macht nach
     * dem Ausflug in die Android-Einstellungen mit der Installation weiter.
     */
    fun onAppVisible(autoCheck: Boolean) = command {
        val current = _state.value
        when {
            job?.isActive == true -> Unit
            current is PermissionNeeded -> if (installer.isAllowed()) work { installNow(current.release) }
            current is Failed -> Unit
            autoCheck && isCheckDue() -> work(automatic = true) { check(userAsked = false) }
        }
    }

    fun checkNow() = command {
        if (job?.isActive != true || jobIsAutomatic) work { check(userAsked = true) }
    }

    /** Lädt und installiert das angebotene Update. Nach einem Fehler startet derselbe Aufruf den nächsten Versuch. */
    fun install() = command {
        if (job?.isActive == true && !jobIsAutomatic) return@command
        val release = when (val current = _state.value) {
            is Available -> current.release
            is Failed -> current.release
            is PermissionNeeded -> current.release
            else -> return@command
        }
        work { installNow(release) }
    }

    /** Zeigt das Fenster von Android noch einmal, falls es im Hintergrund nicht aufging oder verschwunden ist. */
    fun openConfirmation() = command {
        val current = _state.value
        if (current is ConfirmationNeeded && !isBusy()) installer.openConfirmation(current.confirmation)
    }

    /** Bricht ab und bietet das Update wieder an. Während [Installing] wirkungslos. */
    fun cancel() = command {
        val release = when (val current = _state.value) {
            is PermissionNeeded -> current.release
            is Downloading -> current.release
            is Preparing -> current.release
            is WaitingForWorkout -> current.release
            is ConfirmationNeeded -> current.release
            else -> return@command
        }
        job?.cancelAndJoin()
        remember { copy(permissionAskedAt = null) }
        _state.value = Available(release)
    }

    /** Blendet diese Version aus. Die nächste erscheint wieder, und selbst suchen zeigt auch diese. */
    fun dismiss() = command {
        val release = when (val current = _state.value) {
            is Available -> current.release
            is Failed -> current.release
            else -> return@command
        }
        job?.cancelAndJoin()
        _state.value = Idle
        remember { copy(dismissedCode = release.version.code) }
        downloader.clear()
    }

    fun reportSeen() = command {
        _report.value = null
        remember { copy(report = null) }
    }

    /** Erledigt Aufrufe nacheinander, damit keiner dem vorigen in die Quere kommt oder verloren geht. */
    private fun command(action: suspend () -> Unit) {
        scope.launch {
            restored.join()
            commands.withLock { action() }
        }
    }

    private suspend fun work(automatic: Boolean = false, action: suspend () -> Unit) {
        job?.cancelAndJoin()
        jobIsAutomatic = automatic
        job = scope.launch { action() }
    }

    private suspend fun remember(change: UpdateMemory.() -> UpdateMemory) {
        memory = memory.change()
        store.save(memory)
    }

    private suspend fun restore() {
        memory = store.load()
        val lastRun = memory.lastRunCode
        if (lastRun != installed.code) {
            val finished = memory.known?.release?.takeIf { it.version == installed }
            val report = lastRun?.takeIf { it < installed.code }
                ?.let { UpdateReport(AppVersion.fromCode(it.toLong()), installed, finished?.notes.orEmpty()) }
            remember { copy(lastRunCode = installed.code, report = report, permissionAskedAt = null) }
            if (report != null) downloader.clear()
        }
        _report.value = memory.report
        _state.value = restoredState()
    }

    private fun restoredState(): UpdateState {
        val release = memory.known?.release?.takeIf { it.version > installed }
        val knownAt = memory.knownAt
        val justAskedForPermission = memory.permissionAskedAt?.let { clock.millis() - it in 0..PERMISSION_TRIP_MILLIS }
        return when {
            // Android beendet die App oft in dem Moment, in dem man ihr das Installieren erlaubt.
            release != null && justAskedForPermission == true -> PermissionNeeded(release, installer.permissionSettings())
            release != null -> if (release.version.code == memory.dismissedCode) Idle else Available(release)
            knownAt != null -> UpToDate(Instant.ofEpochMilli(knownAt))
            else -> Idle
        }
    }

    private fun isCheckDue(): Boolean {
        val last = memory.lastCheckAt ?: return true
        // Liegt die letzte Suche in der Zukunft, wurde die Uhr verstellt.
        return clock.millis() - last !in 0 until CHECK_INTERVAL_MILLIS
    }

    private suspend fun check(userAsked: Boolean) {
        val now = clock.instant()
        val blockedUntil = memory.blockedUntil?.let(Instant::ofEpochMilli)
        if (blockedUntil != null && now < blockedUntil) {
            if (userAsked) _state.value = CheckFailed(UpdateProblem.RATE_LIMITED, blockedUntil)
            return
        }
        if (userAsked) _state.value = Checking

        val result = source.latest(installed, memory.known)
        // Ohne Verbindung hat niemand nachgesehen, also zählt der Versuch nicht als Suche des Tages.
        if (result != ReleaseResult.NoConnection) remember { copy(lastCheckAt = now.toEpochMilli(), blockedUntil = null) }
        when (result) {
            is ReleaseResult.Available -> {
                remember { copy(known = KnownAnswer(result.etag, result.release), knownAt = now.toEpochMilli()) }
                val dismissed = result.release.version.code == memory.dismissedCode
                if (userAsked || !dismissed) _state.value = Available(result.release)
            }
            is ReleaseResult.UpToDate -> {
                remember { copy(known = KnownAnswer(result.etag, null), knownAt = now.toEpochMilli()) }
                _state.value = UpToDate(now)
            }
            is ReleaseResult.RateLimited -> {
                remember { copy(blockedUntil = result.retryAt.toEpochMilli()) }
                if (userAsked) _state.value = CheckFailed(UpdateProblem.RATE_LIMITED, result.retryAt)
            }
            ReleaseResult.NoConnection -> if (userAsked) _state.value = CheckFailed(UpdateProblem.NO_CONNECTION)
            ReleaseResult.NoRelease -> if (userAsked) _state.value = CheckFailed(UpdateProblem.NO_RELEASE)
            is ReleaseResult.BrokenAnswer -> if (userAsked) _state.value = CheckFailed(UpdateProblem.BROKEN_ANSWER)
        }
    }

    private suspend fun installNow(release: Release) {
        if (!installer.isAllowed()) {
            remember { copy(permissionAskedAt = clock.millis()) }
            _state.value = PermissionNeeded(release, installer.permissionSettings())
            return
        }
        if (memory.permissionAskedAt != null) remember { copy(permissionAskedAt = null) }

        val file = download(release) ?: return
        _state.value = Preparing(release)
        verifier.verify(file, release)?.let { problem ->
            _state.value = Failed(release, problem)
            return
        }
        if (waitedForWorkout(release)) return
        if (!backupWorked()) {
            _state.value = Failed(release, UpdateProblem.BACKUP_FAILED)
            return
        }
        // Während der Sicherung kann ein Training begonnen haben.
        if (waitedForWorkout(release)) return

        _state.value = Installing(release)
        when (val result = installer.install(file) { _state.value = ConfirmationNeeded(release, it) }) {
            InstallResult.Installed -> _state.value = Idle
            is InstallResult.Failed -> {
                if (result.problem == UpdateProblem.INSTALL_INVALID) downloader.clear()
                _state.value = Failed(release, result.problem, result.detail)
            }
        }
    }

    private suspend fun download(release: Release): File? {
        var file: File? = null
        downloader.download(release).collect { event ->
            when (event) {
                is DownloadEvent.Progress -> _state.value = Downloading(release, event.bytes, event.total)
                is DownloadEvent.Failed -> _state.value = Failed(release, event.problem)
                is DownloadEvent.Finished -> file = event.file
            }
        }
        return file
    }

    private suspend fun waitedForWorkout(release: Release): Boolean {
        if (!isBusy()) return false
        _state.value = WaitingForWorkout(release)
        while (isBusy()) delay(BUSY_POLL_MILLIS)
        _state.value = Available(release)
        return true
    }

    private suspend fun backupWorked(): Boolean = try {
        beforeInstall()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    companion object {
        private val CHECK_INTERVAL_MILLIS = Duration.ofHours(24).toMillis()
        private val PERMISSION_TRIP_MILLIS = Duration.ofMinutes(10).toMillis()
        private const val BUSY_POLL_MILLIS = 30_000L

        /**
         * [isBusy] sagt, ob gerade ein Training läuft. [beforeInstall] legt die Sicherung an und liefert `true`, wenn
         * sie geklappt hat. Alles andere, auch eine Exception, verhindert die Installation.
         */
        fun create(
            context: Context,
            scope: CoroutineScope,
            isBusy: suspend () -> Boolean,
            beforeInstall: suspend () -> Boolean,
        ): UpdateManager = create(context, scope, isBusy, beforeInstall, GitHubHttp())

        internal fun create(
            context: Context,
            scope: CoroutineScope,
            isBusy: suspend () -> Boolean,
            beforeInstall: suspend () -> Boolean,
            http: GitHubHttp,
        ): UpdateManager {
            val app = context.applicationContext
            val installed = PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName, 0))
            return UpdateManager(
                scope = scope + Dispatchers.Main.immediate,
                installed = AppVersion.fromCode(installed),
                source = GitHubReleaseSource(http, Clock.systemUTC()),
                downloader = GitHubApkDownloader(http, File(app.cacheDir, "updates")) { app.cacheDir.usableSpace },
                verifier = PackageApkVerifier(app),
                installer = SessionApkInstaller(app),
                // Gehört zu diesem Handy und soll nicht über die Android-Sicherung auf ein neues wandern.
                store = FileUpdateStore(File(app.noBackupFilesDir, "updater.json")),
                isBusy = isBusy,
                beforeInstall = beforeInstall,
                clock = Clock.systemUTC(),
            )
        }
    }
}
