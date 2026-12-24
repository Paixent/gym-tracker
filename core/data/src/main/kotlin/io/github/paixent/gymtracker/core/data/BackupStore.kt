package io.github.paixent.gymtracker.core.data

import android.net.Uri
import java.time.LocalDate

/**
 * Sicherungen in dem Ordner, den der Nutzer mit `ACTION_OPEN_DOCUMENT_TREE` ausgesucht hat. Alle Funktionen
 * werfen [BackupException] mit einem Text für den Nutzer.
 */
interface BackupStore {
    /** Merkt sich den Ordner samt dauerhafter Erlaubnis. Muss direkt nach der Auswahl aufgerufen werden. */
    suspend fun useFolder(tree: Uri)

    /**
     * Schreibt die Sicherung von heute und behält die letzten zehn Tage. Eine frühere von heute wird erst
     * ersetzt, wenn die neue vollständig geschrieben und zur Probe wieder gelesen ist.
     */
    suspend fun write(): StoredBackup

    /** Die neueste zuerst. */
    suspend fun list(): List<StoredBackup>

    /** Prüft eine Datei aus [list] oder eine einzeln ausgesuchte, siehe [BackupRepository.inspect]. */
    suspend fun inspect(file: Uri): BackupSummary

    /** Ersetzt alle Daten, siehe [BackupRepository.import]. */
    suspend fun restore(file: Uri): BackupSummary
}

data class StoredBackup(val uri: Uri, val name: String, val date: LocalDate, val sizeBytes: Long)
