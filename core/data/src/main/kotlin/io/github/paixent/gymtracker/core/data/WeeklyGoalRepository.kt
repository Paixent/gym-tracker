package io.github.paixent.gymtracker.core.data

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Ab der Woche, die am Montag [fromWeek] beginnt, waren [visits] Besuche das Ziel. */
data class WeeklyGoal(val fromWeek: LocalDate, val visits: Int)

/**
 * Welches Wochenziel ab wann galt, damit alte Wochen nach ihrem damaligen Ziel zählen. Geändert wird das Ziel
 * nur über [SettingsRepository.update], das hier mitschreibt.
 */
interface WeeklyGoalRepository {
    /** Das älteste zuerst. Leer, solange das Ziel nie geändert wurde; dann gilt das aus den Einstellungen immer. */
    fun observeAll(): Flow<List<WeeklyGoal>>
}
