package io.github.paixent.gymtracker.core.updater

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.PendingIntentCompat
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal sealed interface InstallResult {
    data object Installed : InstallResult

    /** [detail] ist die Meldung von Android, nur für die Fehlersuche. */
    data class Failed(val problem: UpdateProblem, val detail: String? = null) : InstallResult
}

internal interface ApkInstaller {
    /** Ob diese App andere Apps, also auch sich selbst, installieren darf. */
    fun isAllowed(): Boolean

    /** Die Seite in den Android-Einstellungen, auf der man das erlaubt. */
    fun permissionSettings(): Intent

    /**
     * Installiert [file] über die laufende App. Klappt es, beendet Android die App meist, bevor diese Funktion
     * zurückkehrt. [onConfirmation] meldet, dass Android erst eine Bestätigung will. Das Fenster dafür geht von allein
     * auf, solange die App sichtbar ist.
     */
    suspend fun install(file: File, onConfirmation: (Intent) -> Unit): InstallResult

    /** Öffnet das Fenster von Android noch einmal. */
    fun openConfirmation(confirmation: Intent)
}

internal class SessionApkInstaller(private val context: Context) : ApkInstaller {
    private val packageInstaller get() = context.packageManager.packageInstaller

    override fun isAllowed(): Boolean = context.packageManager.canRequestPackageInstalls()

    override fun permissionSettings(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())

    override suspend fun install(file: File, onConfirmation: (Intent) -> Unit): InstallResult =
        withContext(Dispatchers.IO) {
            packageInstaller.mySessions.forEach { abandon(it.sessionId) }
            try {
                val sessionId = packageInstaller.createSession(sessionParams(file.length()))
                try {
                    commit(sessionId, file, onConfirmation)
                } finally {
                    // Nach einem Ergebnis gibt es die Sitzung nicht mehr, nach Abbruch oder Fehler belegt sie Speicher.
                    abandon(sessionId)
                }
            } catch (e: IOException) {
                InstallResult.Failed(UpdateProblem.STORAGE_FULL, e.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                // Android wirft hier je nach Version Verschiedenes, etwa bei zu vielen offenen Sitzungen.
                InstallResult.Failed(UpdateProblem.INSTALL_FAILED, e.message)
            }
        }

    private suspend fun commit(sessionId: Int, file: File, onConfirmation: (Intent) -> Unit): InstallResult {
        val session = packageInstaller.openSession(sessionId)
        session.use {
            it.openWrite("base.apk", 0, file.length()).use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
                it.fsync(output)
            }
        }
        return InstallStatusReceiver.statuses
            .onSubscription { packageInstaller.openSession(sessionId).use { it.commit(statusReceiver(sessionId)) } }
            .filter { it.sessionId == sessionId }
            .mapNotNull { status ->
                if (status.code == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    status.confirmation?.let(onConfirmation)
                    null
                } else {
                    status.toResult()
                }
            }
            .first()
    }

    override fun openConfirmation(confirmation: Intent) = context.startConfirmation(confirmation)

    internal fun sessionParams(sizeBytes: Long) =
        PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(sizeBytes)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Gilt nur, wenn eine App sich selbst aktualisiert und das Update für ein recht neues Android gebaut ist.
            // Android darf trotzdem nachfragen.
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }

    /** Android trägt das Ergebnis in den Intent ein, deshalb muss er veränderbar sein. */
    private fun statusReceiver(sessionId: Int): IntentSender {
        val intent = Intent(context, InstallStatusReceiver::class.java)
        return checkNotNull(PendingIntentCompat.getBroadcast(context, sessionId, intent, 0, true)).intentSender
    }

    private fun abandon(sessionId: Int) {
        try {
            packageInstaller.abandonSession(sessionId)
        } catch (_: SecurityException) {
            // Sitzung schon beendet
        }
    }
}
