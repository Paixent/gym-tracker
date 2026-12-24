package io.github.paixent.gymtracker.core.data.backup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import io.github.paixent.gymtracker.core.data.BackupException
import io.github.paixent.gymtracker.core.data.BackupException.Reason
import io.github.paixent.gymtracker.core.data.BackupRepository
import io.github.paixent.gymtracker.core.data.BackupStore
import io.github.paixent.gymtracker.core.data.BackupSummary
import io.github.paixent.gymtracker.core.data.SettingsRepository
import io.github.paixent.gymtracker.core.data.StoredBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.SyncFailedException
import java.time.LocalDate

internal class SafBackupStore(
    context: Context,
    private val backups: BackupRepository,
    private val settings: SettingsRepository,
    private val today: () -> LocalDate = LocalDate::now,
) : BackupStore {
    private val resolver = context.contentResolver
    private val mutex = Mutex()

    override suspend fun useFolder(tree: Uri) = withContext(Dispatchers.IO) {
        resolver.takePersistableUriPermission(tree, ACCESS)
        val old = settings.settings.first().backupFolder
        settings.update { it.copy(backupFolder = tree.toString()) }
        if (old != null && old != tree.toString()) {
            try {
                resolver.releasePersistableUriPermission(Uri.parse(old), ACCESS)
            } catch (_: SecurityException) {
                // Die Erlaubnis gab es schon nicht mehr.
            }
        }
    }

    override suspend fun write(): StoredBackup = inFolder { it.write(today()) }

    override suspend fun list(): List<StoredBackup> = inFolder { it.list() }

    override suspend fun inspect(file: Uri): BackupSummary = reading(file) { backups.inspect(it) }

    override suspend fun restore(file: Uri): BackupSummary = reading(file) { backups.import(it) }

    private suspend fun <T> inFolder(block: suspend (RotatingBackups) -> T): T = withContext(Dispatchers.IO) {
        val tree = settings.settings.first().backupFolder
            ?: throw BackupException(Reason.NO_FOLDER, "Es ist noch kein Ordner für die Sicherung ausgesucht. Das geht in den Einstellungen.")
        mutex.withLock { block(RotatingBackups(SafFolder(resolver, Uri.parse(tree)), backups)) }
    }

    private suspend fun <T> reading(file: Uri, block: suspend (InputStream) -> T): T = withContext(Dispatchers.IO) {
        val input = try {
            resolver.openInputStream(file) ?: throw IOException("Kein Inhalt")
        } catch (e: IOException) {
            throw unreadable(e)
        } catch (e: SecurityException) {
            throw unreadable(e)
        }
        input.use { block(it) }
    }

    private fun unreadable(cause: Exception) =
        BackupException(Reason.DAMAGED, "Diese Sicherung lässt sich nicht öffnen. Vielleicht wurde sie gelöscht oder verschoben.", cause)

    private companion object {
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

/** Spricht den Anbieter direkt an, weil DocumentFile für jeden Dateinamen einzeln nachfragt. */
private class SafFolder(private val resolver: ContentResolver, private val tree: Uri) : BackupFolder {
    private val folderId = DocumentsContract.getTreeDocumentId(tree)

    override fun list(): List<BackupFolder.Document> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId)
        val cursor = resolver.query(children, COLUMNS, null, null) ?: throw IOException("Ordner nicht erreichbar")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                    add(SafDocument(uri, name = it.getString(1).orEmpty(), size = it.getLong(2)))
                }
            }
        }
    }

    override fun create(name: String): BackupFolder.Document {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, folderId)
        // Bei genauerem Typ hängen manche Anbieter von sich aus eine Endung an.
        val uri = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
        return SafDocument(uri ?: throw IOException("Datei nicht angelegt"), name, size = 0)
    }

    private inner class SafDocument(override val uri: Uri, override val name: String, override val size: Long) : BackupFolder.Document {
        override fun open(): InputStream = resolver.openInputStream(uri) ?: throw IOException("Kein Inhalt")

        override suspend fun write(content: suspend (OutputStream) -> Unit) {
            val descriptor = resolver.openFileDescriptor(uri, "w") ?: throw IOException("Datei nicht beschreibbar")
            descriptor.use {
                FileOutputStream(it.fileDescriptor).use { output ->
                    content(output)
                    try {
                        output.fd.sync()
                    } catch (_: SyncFailedException) {
                        // Manche Anbieter reichen die Daten nur durch. Das Probelesen danach prüft trotzdem.
                    }
                }
            }
        }

        override fun rename(name: String) {
            DocumentsContract.renameDocument(resolver, uri, name) ?: throw IOException("Datei nicht umbenannt")
        }

        override fun delete() {
            if (!DocumentsContract.deleteDocument(resolver, uri)) throw IOException("Datei nicht gelöscht")
        }
    }

    private companion object {
        val COLUMNS = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_SIZE,
        )
    }
}
