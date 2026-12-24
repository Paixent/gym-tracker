package io.github.paixent.gymtracker.core.data.backup

import android.net.Uri
import io.github.paixent.gymtracker.core.data.BackupException
import io.github.paixent.gymtracker.core.data.BackupException.Reason
import io.github.paixent.gymtracker.core.data.BackupRepository
import io.github.paixent.gymtracker.core.data.StoredBackup
import java.io.InputStream
import java.io.OutputStream
import java.time.DateTimeException
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/** Die wenigen Schritte, die der Android-Speicherzugriff kann. Alles darin darf eine Exception werfen. */
internal interface BackupFolder {
    fun list(): List<Document>

    fun create(name: String): Document

    /** Nach [rename] gilt das Objekt nicht mehr, weil Anbieter dabei die Adresse ändern dürfen. */
    interface Document {
        val name: String
        val uri: Uri
        val size: Long

        fun open(): InputStream

        suspend fun write(content: suspend (OutputStream) -> Unit)

        fun rename(name: String)

        fun delete()
    }
}

/**
 * Schreibt Sicherungen so, dass die App an jeder Stelle beendet werden darf: erst unter vorläufigem Namen
 * schreiben und zur Probe lesen, dann die alte von heute beiseitelegen, umbenennen und zuletzt aufräumen. Was
 * nach einem Abbruch liegen bleibt, bringt der nächste Aufruf in Ordnung.
 */
internal class RotatingBackups(private val folder: BackupFolder, private val backups: BackupRepository) {
    suspend fun write(date: LocalDate): StoredBackup = translateErrors {
        repair()
        val export = backups.export()
        val name = "$PREFIX$date.${export.extension}"
        val temporary = folder.create(name + TEMPORARY)
        try {
            temporary.write(export::writeTo)
            temporary.open().use { backups.inspect(it) }
            folder.list().filter { dateOf(it.name) == date }.forEach { it.rename(it.name + REPLACED) }
            temporary.rename(name)
        } catch (e: Exception) {
            try {
                repair()
            } catch (repairFailure: Exception) {
                e.addSuppressed(repairFailure)
            }
            throw e
        }
        repair()
        val all = stored()
        all.drop(KEEP).let { old -> folder.list().filter { file -> old.any { it.name == file.name } } }.forEach { it.delete() }
        all.first { it.date == date }
    }

    suspend fun list(): List<StoredBackup> = translateErrors {
        repair()
        stored()
    }

    private fun stored(): List<StoredBackup> = folder.list()
        .mapNotNull { file -> dateOf(file.name)?.let { StoredBackup(file.uri, file.name, it, file.size) } }
        .sortedByDescending { it.date }

    /** Räumt nach einem Abbruch auf. Eine beiseitegelegte Sicherung kommt zurück, wenn es keine andere von ihrem Tag gibt. */
    private fun repair() {
        val files = folder.list()
        val dates = files.mapNotNullTo(HashSet()) { dateOf(it.name) }
        for (file in files) {
            val replaced = file.name.removeSuffix(REPLACED)
            val date = dateOf(replaced)
            when {
                file.name.endsWith(TEMPORARY) && dateOf(file.name.removeSuffix(TEMPORARY)) != null -> file.delete()
                replaced == file.name || date == null -> Unit
                dates.add(date) -> file.rename(replaced)
                else -> file.delete()
            }
        }
    }

    private suspend fun <T> translateErrors(block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Anbieter melden dasselbe Problem mal als IOException, mal als SecurityException oder IllegalArgumentException.
        throw BackupException(
            Reason.FOLDER_NOT_WRITABLE,
            "Im Ordner für die Sicherung lässt sich nicht lesen oder schreiben. Wähle ihn in den Einstellungen neu aus.",
            e,
        )
    }

    companion object {
        private const val PREFIX = "gym-tracker-"
        private const val TEMPORARY = ".tmp"
        private const val REPLACED = ".old"
        private const val KEEP = 10
        private val NAME = Regex("gym-tracker-(\\d{4}-\\d{2}-\\d{2})\\.(json|zip)")

        /** Null bei allem, was nicht genau so heißt wie eine Sicherung dieser App. */
        private fun dateOf(name: String): LocalDate? = NAME.matchEntire(name)?.let {
            try {
                LocalDate.parse(it.groupValues[1])
            } catch (_: DateTimeException) {
                null
            }
        }
    }
}
