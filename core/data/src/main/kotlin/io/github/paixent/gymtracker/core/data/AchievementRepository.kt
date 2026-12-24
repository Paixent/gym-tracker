package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.AchievementState
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface AchievementRepository {
    /** Alle Erfolge in fester Reihenfolge mit ihrem Fortschritt und, wenn geschafft, dem Tag. */
    fun observe(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Flow<List<AchievementState>>

    /**
     * Trägt neu Geschafftes mit dem Tag [today] ein, bucht die Coins dafür und liefert es. Einmal Geschafftes bleibt, auch
     * wenn später das Training dazu gelöscht wird.
     *
     * Aufrufen nach jedem beendeten Training, jeder Einnahme, jedem Kauf im Gym und jedem Start der App.
     */
    suspend fun collect(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): List<Achievement>
}
