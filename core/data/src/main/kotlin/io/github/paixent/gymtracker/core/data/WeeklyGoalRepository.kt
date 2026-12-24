package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.GoalChange
import io.github.paixent.gymtracker.core.model.WeeklyGoals
import kotlinx.coroutines.flow.Flow

/**
 * Welches Wochenziel ab wann galt, damit alte Wochen nach ihrem damaligen Ziel zählen. Geändert wird das Ziel
 * nur über [SettingsRepository.update], das hier mitschreibt.
 */
interface WeeklyGoalRepository {
    /**
     * Das älteste zuerst, für [WeeklyGoals] mit dem Ziel aus den Einstellungen als Anfangswert. Leer, solange es nie
     * geändert wurde.
     */
    fun observeAll(): Flow<List<GoalChange>>
}
