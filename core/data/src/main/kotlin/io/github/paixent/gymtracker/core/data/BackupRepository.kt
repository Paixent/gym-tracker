package io.github.paixent.gymtracker.core.data

import java.io.InputStream
import java.io.OutputStream
import java.time.Instant

/** Alle Daten der App in einer Datei. Wo sie liegt, regelt [BackupStore]. */
interface BackupRepository {
    /** Hält den jetzigen Stand fest. Geschrieben wird er erst mit [BackupExport.writeTo]. */
    suspend fun export(): BackupExport

    /**
     * Prüft eine Sicherung vollständig, ohne etwas zu ändern. Gedacht für die Rückfrage vor dem Einspielen.
     *
     * @throws BackupException mit einem Text für den Nutzer
     */
    suspend fun inspect(input: InputStream): BackupSummary

    /**
     * Ersetzt alle Daten durch die Sicherung. Bei jedem Fehler bleiben die vorhandenen Daten unverändert. Der
     * Ordner für die Sicherung bleibt der dieses Handys, weil die Erlaubnis dafür nicht mitwandert.
     *
     * @throws BackupException mit einem Text für den Nutzer
     */
    suspend fun import(input: InputStream): BackupSummary
}

interface BackupExport {
    /** `json`, oder `zip`, wenn es eigene Fotos gibt. */
    val extension: String

    suspend fun writeTo(output: OutputStream)
}

/** [missingPhotos] zählt Übungen, deren eigenes Foto in der Datei fehlt. Sie verlieren nur das Foto. */
data class BackupSummary(val createdAt: Instant, val appVersion: String, val workouts: Int, val missingPhotos: Int)

/** [message] ist ein fertiger Text für den Nutzer. */
class BackupException internal constructor(
    val reason: Reason,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    enum class Reason { NOT_A_BACKUP, NEWER_VERSION, DAMAGED, NO_FOLDER, FOLDER_NOT_WRITABLE }
}
