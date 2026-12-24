package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.BodyWeight
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface BodyWeightRepository {
    /** Höchstens ein Wert pro Tag, der älteste zuerst. */
    fun observeAll(): Flow<List<BodyWeight>>

    /** Der letzte Wert bis einschließlich [until], etwa für ein Training an diesem Tag. */
    suspend fun latest(until: LocalDate): BodyWeight?

    /** Ersetzt den Wert dieses Tages. */
    suspend fun save(weight: BodyWeight)

    suspend fun delete(date: LocalDate)
}
