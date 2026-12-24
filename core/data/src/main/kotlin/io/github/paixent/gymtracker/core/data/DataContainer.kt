package io.github.paixent.gymtracker.core.data

import android.content.Context
import io.github.paixent.gymtracker.core.data.backup.SafBackupStore
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.repository.BundledExercises
import io.github.paixent.gymtracker.core.data.repository.DataStoreSettingsRepository
import io.github.paixent.gymtracker.core.data.repository.JsonBackupRepository
import io.github.paixent.gymtracker.core.data.repository.PhotoFolder
import io.github.paixent.gymtracker.core.data.repository.RoomBodyWeightRepository
import io.github.paixent.gymtracker.core.data.repository.RoomCoinRepository
import io.github.paixent.gymtracker.core.data.repository.RoomExerciseRepository
import io.github.paixent.gymtracker.core.data.repository.RoomGymRepository
import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSickRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSupplementRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Alle gespeicherten Daten der App. Davon darf es nur ein Objekt geben, am besten in der Application-Klasse. Jeder
 * Teil entsteht erst, wenn er gebraucht wird, und keiner wartet beim Anlegen auf den Speicher.
 */
class DataContainer(context: Context) {
    private val context = context.applicationContext
    private val database by lazy { GymDatabase.open(this.context) }
    private val photos by lazy { PhotoFolder(File(this.context.filesDir, "photos")) }
    private val goals by lazy { RoomWeeklyGoalRepository(database) }
    private val dataStoreSettings by lazy {
        DataStoreSettingsRepository(File(this.context.filesDir, "settings"), lazy { goals }, CoroutineScope(SupervisorJob() + Dispatchers.IO))
    }

    val settings: SettingsRepository get() = dataStoreSettings
    val exercises: ExerciseRepository by lazy { RoomExerciseRepository(database, BundledExercises(this.context.assets), photos) }
    val plans: PlanRepository by lazy { RoomPlanRepository(database) }
    val workouts: WorkoutRepository by lazy { RoomWorkoutRepository(database) }
    val weeklyGoals: WeeklyGoalRepository get() = goals
    val sick: SickRepository by lazy { RoomSickRepository(database) }
    val bodyWeights: BodyWeightRepository by lazy { RoomBodyWeightRepository(database) }
    val supplements: SupplementRepository by lazy { RoomSupplementRepository(database) }
    val coins: CoinRepository by lazy {
        RoomCoinRepository(database, workouts, exercises, sick, goals) { settings.settings.first().weeklyGoal }
    }
    val gym: GymRepository by lazy { RoomGymRepository(database) }
    val backups: BackupRepository by lazy { JsonBackupRepository(database, dataStoreSettings, photos, appVersion()) }
    val backupStore: BackupStore by lazy { SafBackupStore(this.context, backups, settings) }

    private fun appVersion(): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unbekannt"
}
