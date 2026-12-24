package io.github.paixent.gymtracker

import android.content.Context
import android.net.Uri
import androidx.core.util.AtomicFile
import io.github.paixent.gymtracker.core.data.BackupException
import io.github.paixent.gymtracker.core.data.DataContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Sicherung direkt vor einem Update. Sie bleibt im Speicher der App, damit das Update auch ohne ausgesuchten Ordner nie
 * ohne Netz und doppelten Boden läuft. Gibt es einen Ordner, kommt zusätzlich eine dorthin.
 */
class UpdateBackup(private val context: Context, private val data: DataContainer) {
    /** @return false, wenn nichts gesichert ist */
    suspend fun write(): Boolean {
        val saved = withContext(Dispatchers.IO) {
            val file = AtomicFile(file(context))
            try {
                val export = data.backups.export()
                val output = file.startWrite()
                try {
                    export.writeTo(output)
                    file.finishWrite(output)
                    true
                } catch (e: IOException) {
                    file.failWrite(output)
                    false
                }
            } catch (e: IOException) {
                false
            } catch (e: BackupException) {
                false
            }
        }
        if (saved && data.settings.settings.first().backupFolder != null) try {
            data.backupStore.write()
        } catch (_: BackupException) {
            // Der Ordner ist weg. Das zeigt die Datensicherung in den Einstellungen, das Update hält es nicht auf.
        }
        return saved
    }

    companion object {
        private fun file(context: Context) = File(context.filesDir, "vor-dem-update")

        fun uri(context: Context): Uri? = file(context).takeIf { it.exists() }?.let(Uri::fromFile)
    }
}
