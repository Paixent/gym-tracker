package io.github.paixent.gymtracker.core.data.repository

import android.content.res.AssetManager
import io.github.paixent.gymtracker.core.model.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Die mitgelieferte Übungsliste, beim ersten Zugriff im Hintergrund geladen und dann im Speicher gehalten. */
internal class BundledExercises(private val assets: AssetManager) {
    @Serializable
    private class ExerciseFile(val version: Int, val exercises: List<Exercise>)

    private val mutex = Mutex()

    @Volatile
    private var loaded: List<Exercise>? = null

    suspend fun load(): List<Exercise> = loaded ?: mutex.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            val text = assets.open("exercises.json").use { it.readBytes().decodeToString() }
            json.decodeFromString<ExerciseFile>(text).exercises
        }.also { loaded = it }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
