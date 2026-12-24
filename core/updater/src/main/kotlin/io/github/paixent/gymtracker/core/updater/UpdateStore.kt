package io.github.paixent.gymtracker.core.updater

import android.util.AtomicFile
import androidx.core.util.tryWrite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** Was der [UpdateManager] über das Ende der App hinaus wissen muss. Zeiten in Millisekunden seit 1970. */
@Serializable
internal data class UpdateMemory(
    /** Letzte Suche, bei der GitHub geantwortet hat, egal was. */
    val lastCheckAt: Long? = null,
    val known: KnownAnswer? = null,
    /** Zeitpunkt, zu dem [known] zuletzt gestimmt hat. */
    val knownAt: Long? = null,
    val blockedUntil: Long? = null,
    val dismissedCode: Int? = null,
    val lastRunCode: Int? = null,
    val report: UpdateReport? = null,
    val permissionAskedAt: Long? = null,
)

internal interface UpdateStore {
    suspend fun load(): UpdateMemory

    suspend fun save(memory: UpdateMemory)
}

/** Geht etwas schief, sucht die App schlimmstenfalls einmal zu oft nach Updates. Deshalb stört hier kein Fehler. */
internal class FileUpdateStore(file: File) : UpdateStore {
    private val file = AtomicFile(file)
    private val writing = Mutex()

    override suspend fun load(): UpdateMemory = withContext(Dispatchers.IO) {
        try {
            JSON.decodeFromString(file.readFully().decodeToString())
        } catch (_: IOException) {
            UpdateMemory()
        } catch (_: SerializationException) {
            UpdateMemory()
        }
    }

    override suspend fun save(memory: UpdateMemory) = writing.withLock {
        withContext(Dispatchers.IO) {
            try {
                file.tryWrite { it.write(JSON.encodeToString(memory).encodeToByteArray()) }
            } catch (_: IOException) {
                // siehe oben
            }
        }
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
