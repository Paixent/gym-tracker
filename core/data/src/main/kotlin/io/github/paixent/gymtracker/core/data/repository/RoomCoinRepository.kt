package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.CoinRepository
import io.github.paixent.gymtracker.core.data.ExerciseRepository
import io.github.paixent.gymtracker.core.data.SickRepository
import io.github.paixent.gymtracker.core.data.WeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.WorkoutRepository
import io.github.paixent.gymtracker.core.data.db.CoinEntryRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinHistory
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.WeeklyGoals
import io.github.paixent.gymtracker.core.model.entriesFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

internal class RoomCoinRepository(
    private val db: GymDatabase,
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val sick: SickRepository,
    private val goals: WeeklyGoalRepository,
    private val weeklyGoal: suspend () -> Int,
) : CoinRepository {
    private val dao = db.coinDao()
    private val syncing = Mutex()

    override fun observeBalance(): Flow<Int> = dao.observeBalance().toDomain { it }

    override fun observeAll(): Flow<List<CoinEntry>> = dao.observeAll().toDomain { rows -> rows.map { it.toEntry() } }

    /** Immer nur einer auf einmal, sonst könnte ein älterer Stand nach dem neueren ankommen. */
    override suspend fun sync(zone: ZoneId, today: LocalDate): List<CoinEntry> = syncing.withLock {
        withContext(Dispatchers.Default) {
            val finished = workouts.observeFinished().first()
            val history = CoinHistory(
                firstUse = dao.date(CoinReason.START) ?: today,
                workouts = finished,
                sickPeriods = sick.observeAll().first(),
                exercises = exercises.get(finished.flatMapTo(HashSet()) { workout -> workout.entries.map { it.exerciseId } }),
                goalFor = WeeklyGoals(goals.observeAll().first(), weeklyGoal()),
                zone = zone,
            )
            syncEarned(entriesFor(history))
        }
    }

    /** [earned] ist alles, was laut Verlauf verdient ist, nicht nur das Neue. */
    suspend fun syncEarned(earned: Collection<CoinEntry>): List<CoinEntry> {
        require(earned.none { it.reason in PERMANENT }) { "Käufe und Erfolge buchen nur das Gym- und das AchievementRepository" }
        return db.withWriteTransaction {
            val booked = dao.all().filter { it.reason !in PERMANENT }.associateBy { it.key }
            val valid = earned.associateBy { it.key }
            for (row in booked.values) {
                if (row.key !in valid && row.reason != CoinReason.START) dao.delete(row.key)
            }
            valid.values.filter { entry ->
                val row = entry.toRow()
                if (row != booked[entry.key]) dao.upsert(row)
                entry.key !in booked
            }
        }
    }

    private companion object {
        /** Ergeben sich nicht aus dem Verlauf und bleiben deshalb, wie sie gebucht wurden. */
        val PERMANENT = setOf(CoinReason.KAUF, CoinReason.VERKAUF, CoinReason.RENOVIERUNG, CoinReason.ERFOLG)
    }
}

internal fun CoinEntryRow.toEntry() = CoinEntry(key, amount, reason, date)

internal fun CoinEntry.toRow() = CoinEntryRow(key, amount, reason, date)
