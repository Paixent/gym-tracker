package io.github.paixent.gymtracker.core.updater

import android.content.Intent
import kotlinx.serialization.Serializable
import java.time.Instant

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val checkedAt: Instant) : UpdateState

    /** Kommt nur, wenn der Nutzer selbst gesucht hat. [retryAt] steht nur bei [UpdateProblem.RATE_LIMITED]. */
    data class CheckFailed(val problem: UpdateProblem, val retryAt: Instant? = null) : UpdateState
    data class Available(val release: Release) : UpdateState

    /** Die Oberfläche öffnet [settings]. Danach geht es mit [UpdateManager.onAppVisible] von allein weiter. */
    data class PermissionNeeded(val release: Release, val settings: Intent) : UpdateState
    data class Downloading(val release: Release, val bytes: Long, val total: Long) : UpdateState

    /** Prüft die Datei und legt die Sicherung an. */
    data class Preparing(val release: Release) : UpdateState

    /** Danach folgt wieder [Available], damit sich die App nicht mitten in der Trainingsauswertung schließt. */
    data class WaitingForWorkout(val release: Release) : UpdateState

    /** Ab hier lässt sich nichts mehr abbrechen. Android beendet die App, sobald das Update drauf ist. */
    data class Installing(val release: Release) : UpdateState
    data class ConfirmationNeeded(val release: Release, internal val confirmation: Intent) : UpdateState

    /** [detail] ist die Meldung von Android, nur für die Fehlersuche. */
    data class Failed(val release: Release, val problem: UpdateProblem, val detail: String? = null) : UpdateState
}

/** Einmaliger Hinweis nach einem Update. */
@Serializable
data class UpdateReport(
    val from: AppVersion,
    val to: AppVersion,
    /** Markdown. Leer, wenn das Update nicht aus der App kam. */
    val notes: String,
)
