package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.CoinEntry
import kotlinx.coroutines.flow.Flow

interface CoinRepository {
    /**
     * Kontostand. Er kann negativ werden, wenn ein altes Training gelöscht wird, dessen Coins schon ausgegeben
     * sind.
     */
    fun observeBalance(): Flow<Int>

    /** Alle Buchungen, die neueste zuerst. */
    fun observeAll(): Flow<List<CoinEntry>>

    /**
     * Gleicht die verdienten Coins mit dem berechneten Stand ab: Fehlendes kommt dazu, geänderte Beträge werden
     * angepasst, und was nicht mehr gilt, verschwindet. Käufe, Verkäufe und das Startguthaben bleiben immer.
     *
     * @param earned alles, was laut Verlauf verdient ist, nicht nur das Neue
     * @return die neu dazugekommenen Buchungen
     */
    suspend fun syncEarned(earned: Collection<CoinEntry>): List<CoinEntry>
}
