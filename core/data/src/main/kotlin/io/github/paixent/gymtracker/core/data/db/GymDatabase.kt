package io.github.paixent.gymtracker.core.data.db

import android.content.Context
import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

@Database(
    version = 1,
    entities = [
        ExerciseRow::class,
        PlanRow::class,
        PlanDayRow::class,
        PlanExerciseRow::class,
        WorkoutRow::class,
        WorkoutEntryRow::class,
        WorkoutSetRow::class,
        HistoryRevisionRow::class,
    ],
)
@ColumnTypeConverters(Converters::class)
internal abstract class GymDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao

    companion object {
        const val FILE_NAME = "gym-tracker.db"

        fun open(context: Context, name: String = FILE_NAME): GymDatabase =
            Room.databaseBuilder<GymDatabase>(context, name)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
    }
}
