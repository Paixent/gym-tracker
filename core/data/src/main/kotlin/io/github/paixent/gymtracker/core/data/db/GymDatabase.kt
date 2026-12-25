package io.github.paixent.gymtracker.core.data.db

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * Für neue Tabellen und Spalten genügt eine höhere Version mit `AutoMigration`. Neue Spalten müssen dafür null erlauben
 * oder einen `@ColumnInfo(defaultValue)` haben. In die Sicherung kommen sie über BackupFile.
 */
@Database(
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
    entities = [
        ExerciseRow::class,
        PlanRow::class,
        PlanDayRow::class,
        PlanExerciseRow::class,
        PlaceRow::class,
        WorkoutRow::class,
        WorkoutEntryRow::class,
        WorkoutSetRow::class,
        HistoryRevisionRow::class,
        SickPeriodRow::class,
        BodyWeightRow::class,
        ActivityRow::class,
        SupplementRow::class,
        IntakeLogRow::class,
        IntakeSnoozeRow::class,
        CoinEntryRow::class,
        GymItemRow::class,
        GymStateRow::class,
        AchievementRow::class,
        WeeklyGoalRow::class,
    ],
)
@ColumnTypeConverters(Converters::class)
internal abstract class GymDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun planDao(): PlanDao
    abstract fun placeDao(): PlaceDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun sickDao(): SickDao
    abstract fun bodyWeightDao(): BodyWeightDao
    abstract fun activityDao(): ActivityDao
    abstract fun supplementDao(): SupplementDao
    abstract fun coinDao(): CoinDao
    abstract fun gymDao(): GymDao
    abstract fun achievementDao(): AchievementDao
    abstract fun weeklyGoalDao(): WeeklyGoalDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val FILE_NAME = "gym-tracker.db"

        fun open(context: Context, name: String = FILE_NAME): GymDatabase =
            Room.databaseBuilder<GymDatabase>(context, name)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
