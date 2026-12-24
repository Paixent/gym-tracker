package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.AchievementRepository
import io.github.paixent.gymtracker.core.data.ExerciseRepository
import io.github.paixent.gymtracker.core.data.GymRepository
import io.github.paixent.gymtracker.core.data.SickRepository
import io.github.paixent.gymtracker.core.data.SupplementRepository
import io.github.paixent.gymtracker.core.data.WeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.WorkoutRepository
import io.github.paixent.gymtracker.core.data.db.AchievementRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.AchievementInput
import io.github.paixent.gymtracker.core.model.AchievementState
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.WeeklyGoals
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.achievementProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

internal class RoomAchievementRepository(
    private val db: GymDatabase,
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val sick: SickRepository,
    private val goals: WeeklyGoalRepository,
    private val supplements: SupplementRepository,
    private val gym: GymRepository,
    private val weeklyGoal: Flow<Int>,
    /** Schon geladene Trainings und Übungen für [observe], damit sie nicht noch einmal im Speicher liegen. */
    private val sharedWorkouts: Flow<List<Workout>>,
    private val sharedExercises: Flow<Map<String, Exercise>>,
) : AchievementRepository {
    private val dao = db.achievementDao()

    override fun observe(today: LocalDate, zone: ZoneId): Flow<List<AchievementState>> {
        val progress = input(sharedWorkouts, sharedExercises, today, zone).toDomain(::achievementProgress)
        return combine(progress, dao.observeAll(), ::Pair).toDomain { (progress, rows) ->
            val earned = rows.associate { it.id to it.date }
            Achievement.entries.map { AchievementState(it, progress.getValue(it), earned[it.id]) }
        }
    }

    override suspend fun collect(today: LocalDate, zone: ZoneId): List<Achievement> {
        // Frisch gelesen: Der gemeinsame Stand hinkt einem eben beendeten Training einen Moment hinterher.
        val progress = withContext(Dispatchers.Default) {
            achievementProgress(input(workouts.observeFinished(), exercises.observeMap(), today, zone).first())
        }
        return db.withWriteTransaction {
            val earned = dao.all().mapTo(HashSet()) { it.id }
            val fresh = Achievement.entries.filter { it.id !in earned && progress.getValue(it) >= it.goal }
            for (achievement in fresh) {
                dao.insert(AchievementRow(achievement.id, today))
                db.coinDao().upsert(CoinEntry("erfolg:${achievement.id}", achievement.coins, CoinReason.ERFOLG, today).toRow())
            }
            fresh
        }
    }

    private fun input(workouts: Flow<List<Workout>>, exercises: Flow<Map<String, Exercise>>, today: LocalDate, zone: ZoneId): Flow<AchievementInput> {
        val goalFor = combine(goals.observeAll(), weeklyGoal, ::WeeklyGoals)
        val rest = combine(supplements.observeAll(), supplements.observeLogs(FIRST_DAY, today), gym.observe(), ::Triple)
        return combine(workouts, exercises, sick.observeAll(), goalFor, rest) { finished, exerciseMap, periods, goal, (supplements, logs, gym) ->
            AchievementInput(finished, periods, exerciseMap, goal, supplements, logs, gym, today, zone)
        }
    }

    private companion object {
        /** Vor jedem denkbaren Häkchen. */
        val FIRST_DAY: LocalDate = LocalDate.of(1970, 1, 1)
    }
}
