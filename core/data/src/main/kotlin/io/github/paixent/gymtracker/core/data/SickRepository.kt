package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.SickPeriod
import kotlinx.coroutines.flow.Flow

/** Kranktage als Zeiträume, zwischen denen immer mindestens ein gesunder Tag liegt. */
interface SickRepository {
    /** Der früheste zuerst. */
    fun observeAll(): Flow<List<SickPeriod>>

    /**
     * Speichert einen neuen oder geänderten Zeitraum. Überlappt er andere oder grenzt direkt an sie, verschmelzen
     * alle zu einem, und ihre Notizen werden aneinandergehängt. Das Ergebnis ist der Zeitraum, der jetzt gilt.
     */
    suspend fun save(period: SickPeriod): SickPeriod

    suspend fun delete(id: Long)
}
