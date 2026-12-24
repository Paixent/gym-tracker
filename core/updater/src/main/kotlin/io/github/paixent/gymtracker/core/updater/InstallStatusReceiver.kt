package io.github.paixent.gymtracker.core.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal data class InstallStatus(
    val sessionId: Int,
    val code: Int,
    val message: String?,
    val verificationFailure: Int?,
    val confirmation: Intent?,
) {
    fun toResult(): InstallResult {
        if (code == PackageInstaller.STATUS_SUCCESS) return InstallResult.Installed
        return InstallResult.Failed(problem(), message)
    }

    private fun problem(): UpdateProblem = when {
        verificationFailure == PackageInstaller.DEVELOPER_VERIFICATION_FAILED_REASON_NETWORK_UNAVAILABLE ->
            UpdateProblem.VERIFICATION_OFFLINE
        verificationFailure == PackageInstaller.DEVELOPER_VERIFICATION_FAILED_REASON_DEVELOPER_BLOCKED ->
            UpdateProblem.DEVELOPER_NOT_VERIFIED
        // Lehnt Play Protect ab, kommt derselbe Status wie beim Abbrechen. Nur die Meldung verrät den Unterschied.
        verificationFailure != null || message.orEmpty().startsWith("INSTALL_FAILED_VERIFICATION") ->
            UpdateProblem.INSTALL_BLOCKED
        else -> when (code) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> UpdateProblem.INSTALL_CANCELLED
            PackageInstaller.STATUS_FAILURE_BLOCKED -> UpdateProblem.INSTALL_BLOCKED
            PackageInstaller.STATUS_FAILURE_CONFLICT -> UpdateProblem.INSTALL_SIGNATURE
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> UpdateProblem.INSTALL_INCOMPATIBLE
            PackageInstaller.STATUS_FAILURE_INVALID -> UpdateProblem.INSTALL_INVALID
            PackageInstaller.STATUS_FAILURE_STORAGE -> UpdateProblem.STORAGE_FULL
            PackageInstaller.STATUS_FAILURE_TIMEOUT -> UpdateProblem.INSTALL_TIMEOUT
            else -> UpdateProblem.INSTALL_FAILED
        }
    }
}

/** Nimmt die Rückmeldungen von Android zu einer Installation an. */
internal class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!intent.hasExtra(PackageInstaller.EXTRA_STATUS)) return
        val status = InstallStatus(
            sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1),
            code = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
            message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            verificationFailure = PackageInstaller.EXTRA_DEVELOPER_VERIFICATION_FAILURE_REASON
                .takeIf(intent::hasExtra)?.let { intent.getIntExtra(it, 0) },
            confirmation = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java),
        )
        if (status.code == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            status.confirmation?.let(context::startConfirmation)
        }
        mutableStatuses.tryEmit(status)
    }

    companion object {
        private val mutableStatuses = MutableSharedFlow<InstallStatus>(extraBufferCapacity = 16)
        val statuses = mutableStatuses.asSharedFlow()
    }
}

internal fun Context.startConfirmation(confirmation: Intent) {
    try {
        startActivity(confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: RuntimeException) {
        // Ohne Fenster bleibt der Zustand "Bestätigung nötig" stehen, und die App bietet es erneut an.
    }
}
