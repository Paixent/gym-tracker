package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.WeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.WeeklyGoalRow
import io.github.paixent.gymtracker.core.model.GoalChange
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

internal class RoomWeeklyGoalRepository(private val db: GymDatabase) : WeeklyGoalRepository {
    private val dao = db.weeklyGoalDao()

    override fun observeAll(): Flow<List<GoalChange>> =
        dao.observeAll().toDomain { rows -> rows.map { GoalChange(it.fromWeek, it.visits) } }

    /** Das neue Ziel gilt schon für die Woche, in der [day] liegt. */
    suspend fun change(from: Int, to: Int, day: LocalDate) = db.withWriteTransaction {
        if (dao.isEmpty()) dao.upsert(WeeklyGoalRow(FIRST_WEEK, from))
        dao.upsert(WeeklyGoalRow(day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), to))
    }

    private companion object {
        /** Ein Montag vor jedem denkbaren Training. */
        val FIRST_WEEK: LocalDate = LocalDate.of(1970, 1, 5)
    }
}
