package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query

/** Ganze Tabellen für die Sicherung. Die Reihenfolge bleibt erhalten, weil Buchungen vom selben Tag nur sie haben. */
@Dao
internal interface BackupDao {
    @Query("SELECT * FROM exercises ORDER BY rowid")
    suspend fun exercises(): List<ExerciseRow>

    @Query("SELECT * FROM plans ORDER BY id")
    suspend fun plans(): List<PlanRow>

    @Query("SELECT * FROM plan_days ORDER BY id")
    suspend fun planDays(): List<PlanDayRow>

    @Query("SELECT * FROM plan_exercises ORDER BY id")
    suspend fun planExercises(): List<PlanExerciseRow>

    @Query("SELECT * FROM places ORDER BY id")
    suspend fun places(): List<PlaceRow>

    @Query("SELECT * FROM workouts ORDER BY id")
    suspend fun workouts(): List<WorkoutRow>

    @Query("SELECT * FROM workout_entries ORDER BY id")
    suspend fun workoutEntries(): List<WorkoutEntryRow>

    @Query("SELECT * FROM workout_sets ORDER BY id")
    suspend fun workoutSets(): List<WorkoutSetRow>

    @Query("SELECT * FROM sick_periods ORDER BY id")
    suspend fun sickPeriods(): List<SickPeriodRow>

    @Query("SELECT * FROM body_weights ORDER BY date")
    suspend fun bodyWeights(): List<BodyWeightRow>

    @Query("SELECT * FROM activities ORDER BY id")
    suspend fun activities(): List<ActivityRow>

    @Query("SELECT * FROM supplements ORDER BY id")
    suspend fun supplements(): List<SupplementRow>

    @Query("SELECT * FROM intake_logs ORDER BY date, time, supplementId")
    suspend fun intakeLogs(): List<IntakeLogRow>

    @Query("SELECT * FROM intake_snoozes ORDER BY date, time, supplementId")
    suspend fun intakeSnoozes(): List<IntakeSnoozeRow>

    @Query("SELECT * FROM coin_entries ORDER BY rowid")
    suspend fun coinEntries(): List<CoinEntryRow>

    @Query("SELECT * FROM gym_items ORDER BY id")
    suspend fun gymItems(): List<GymItemRow>

    /** Höchste je vergebene Id, auch wenn das Gerät schon verkauft ist. */
    @Query("SELECT COALESCE(MAX(seq), 0) FROM sqlite_sequence WHERE name = 'gym_items'")
    suspend fun lastGymItemId(): Long

    @Query("SELECT * FROM gym_state")
    suspend fun gymState(): GymStateRow?

    @Query("SELECT * FROM achievements ORDER BY rowid")
    suspend fun achievements(): List<AchievementRow>

    @Query("SELECT * FROM weekly_goals ORDER BY fromWeek")
    suspend fun weeklyGoals(): List<WeeklyGoalRow>

    @Insert
    suspend fun insertExercises(rows: List<ExerciseRow>)

    @Insert
    suspend fun insertPlans(rows: List<PlanRow>)

    @Insert
    suspend fun insertPlanDays(rows: List<PlanDayRow>)

    @Insert
    suspend fun insertPlanExercises(rows: List<PlanExerciseRow>)

    @Insert
    suspend fun insertPlaces(rows: List<PlaceRow>)

    @Insert
    suspend fun insertWorkouts(rows: List<WorkoutRow>)

    @Insert
    suspend fun insertWorkoutEntries(rows: List<WorkoutEntryRow>)

    @Insert
    suspend fun insertWorkoutSets(rows: List<WorkoutSetRow>)

    @Insert
    suspend fun insertSickPeriods(rows: List<SickPeriodRow>)

    @Insert
    suspend fun insertBodyWeights(rows: List<BodyWeightRow>)

    @Insert
    suspend fun insertActivities(rows: List<ActivityRow>)

    @Insert
    suspend fun insertSupplements(rows: List<SupplementRow>)

    @Insert
    suspend fun insertIntakeLogs(rows: List<IntakeLogRow>)

    @Insert
    suspend fun insertIntakeSnoozes(rows: List<IntakeSnoozeRow>)

    @Insert
    suspend fun insertCoinEntries(rows: List<CoinEntryRow>)

    @Insert
    suspend fun insertGymItems(rows: List<GymItemRow>)

    @Insert
    suspend fun insertGymState(row: GymStateRow)

    @Insert
    suspend fun insertAchievements(rows: List<AchievementRow>)

    @Insert
    suspend fun insertWeeklyGoals(rows: List<WeeklyGoalRow>)
}
