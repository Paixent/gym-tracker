package io.github.paixent.gymtracker.core.data.repository

import java.io.File
import java.util.UUID

/** Eigene Fotos zu Übungen im privaten Speicher der App. */
internal class PhotoFolder(private val directory: File) {
    fun file(name: String) = File(directory, name)

    /** Kopiert die Datei hierher, falls sie nicht schon hier liegt, und liefert ihren Namen. Null, wenn sie fehlt. */
    fun adopt(path: String): String? {
        val source = File(path)
        if (!source.isFile) return null
        if (source.parentFile == directory) return source.name
        val extension = source.extension.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "jpg" }
        val name = "${UUID.randomUUID()}.$extension"
        source.copyTo(file(name).also { directory.mkdirs() })
        return name
    }

    fun delete(name: String) {
        file(name).delete()
    }

    fun put(name: String, source: File) {
        directory.mkdirs()
        source.copyTo(file(name))
    }

    fun deleteAllExcept(names: Set<String>) {
        directory.listFiles().orEmpty().filter { it.name !in names }.forEach { it.delete() }
    }

    /** Leerer Ordner neben den Fotos. Wer ihn anlegt, löscht ihn auch wieder. */
    fun createTemporaryDirectory(): File = File(directory.parentFile, "photos-${UUID.randomUUID()}").apply { mkdirs() }
}
