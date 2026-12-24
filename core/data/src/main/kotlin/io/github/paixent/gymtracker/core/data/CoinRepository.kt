package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.entriesFor
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface CoinRepository {
    /**
     * Kontostand. Er kann negativ werden, wenn ein altes Training gelöscht wird, dessen Coins schon ausgegeben
     * sind.
     */
    fun observeBalance(): Flow<Int>

    /** Alle Buchungen, die neueste zuerst. */
    fun observeAll(): Flow<List<CoinEntry>>

    /**
     * Rechnet die verdienten Coins mit [entriesFor] aus dem ganzen Verlauf neu und gleicht die Buchungen ab: Fehlendes
     * kommt dazu, und was nicht mehr gilt, verschwindet. Käufe, Verkäufe, Renovierungen, Erfolge und das Startguthaben
     * bleiben immer.
     *
     * Aufrufen nach jedem Start der App und jeder Änderung an beendeten Trainings, Krankheitstagen oder Wochenziel. Der
     * erste Aufruf bucht das Startguthaben; sein Datum bleibt der Tag der ersten Nutzung.
     *
     * @return die neu dazugekommenen Buchungen
     */
    suspend fun sync(zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): List<CoinEntry>
}
