package io.github.paixent.gymtracker.core.data

import android.content.Context
import io.github.paixent.gymtracker.core.data.backup.SafBackupStore
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.repository.BundledExercises
import io.github.paixent.gymtracker.core.data.repository.BundledGymDirectory
import io.github.paixent.gymtracker.core.data.repository.DataStoreSettingsRepository
import io.github.paixent.gymtracker.core.data.repository.JsonBackupRepository
import io.github.paixent.gymtracker.core.data.repository.PhotoFolder
import io.github.paixent.gymtracker.core.data.repository.RoomAchievementRepository
import io.github.paixent.gymtracker.core.data.repository.RoomActivityRepository
import io.github.paixent.gymtracker.core.data.repository.RoomBodyWeightRepository
import io.github.paixent.gymtracker.core.data.repository.RoomCoinRepository
import io.github.paixent.gymtracker.core.data.repository.RoomExerciseRepository
import io.github.paixent.gymtracker.core.data.repository.RoomGymRepository
import io.github.paixent.gymtracker.core.data.repository.RoomPlaceRepository
import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSickRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSupplementRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.WeeklyGoals
import io.github.paixent.gymtracker.core.model.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.File
import java.time.ZoneId

/**
 * Alle gespeicherten Daten der App. Davon darf es nur ein Objekt geben, am besten in der Application-Klasse. Jeder
 * Teil entsteht erst, wenn er gebraucht wird, und keiner wartet beim Anlegen auf den Speicher.
 */
class DataContainer(context: Context) {
    private val context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val database by lazy { GymDatabase.open(this.context) }
    private val photos by lazy { PhotoFolder(File(this.context.filesDir, "photos")) }
    private val goals by lazy { RoomWeeklyGoalRepository(database) }
    private val dataStoreSettings by lazy {
        DataStoreSettingsRepository(File(this.context.filesDir, "settings"), lazy { goals }, scope)
    }

    val settings: SettingsRepository get() = dataStoreSettings
    val exercises: ExerciseRepository by lazy { RoomExerciseRepository(database, BundledExercises(this.context.assets), photos) }
    val plans: PlanRepository by lazy { RoomPlanRepository(database) }
    val workouts: WorkoutRepository by lazy { RoomWorkoutRepository(database) }
    val weeklyGoals: WeeklyGoalRepository get() = goals
    val sick: SickRepository by lazy { RoomSickRepository(database) }
    val bodyWeights: BodyWeightRepository by lazy { RoomBodyWeightRepository(database) }
    val activities: ActivityRepository by lazy { RoomActivityRepository(database) }
    val supplements: SupplementRepository by lazy { RoomSupplementRepository(database) }
    val coins: CoinRepository by lazy {
        RoomCoinRepository(database, workouts, exercises, sick, goals) { settings.settings.first().weeklyGoal }
    }
    val gym: GymRepository by lazy { RoomGymRepository(database) { style -> settings.update { it.copy(gymStyle = style) } } }
    val places: PlaceRepository by lazy { RoomPlaceRepository(database) }
    val gymDirectory: GymDirectory by lazy { BundledGymDirectory(this.context.assets) }
    val achievements: AchievementRepository by lazy {
        RoomAchievementRepository(
            database, workouts, exercises, sick, goals, supplements, gym,
            settings.settings.map { it.weeklyGoal }.distinctUntilChanged(), finished.filterNotNull(), exerciseMap.filterNotNull(),
        )
    }

    /** Alle beendeten Trainings, einmal geladen für alle Bildschirme. Null, bis sie da sind. */
    val finished: StateFlow<List<Workout>?> by lazy { workouts.observeFinished().stateIn(scope, SharingStarted.Eagerly, null) }

    /** Alle Übungen nach Id, auch gelöschte eigene, die noch in Trainings vorkommen. Null, bis sie da sind. */
    val exerciseMap: StateFlow<Map<String, Exercise>?> by lazy { exercises.observeMap().stateIn(scope, SharingStarted.Eagerly, null) }

    /** Trainings, Läufe, Übungen und Kranktage zusammen, für Kalender, Serie und Statistik. Null, bis alles da ist. */
    val history: StateFlow<History?> by lazy {
        val goalFor = combine(goals.observeAll(), settings.settings.map { it.weeklyGoal }.distinctUntilChanged(), ::WeeklyGoals)
        combine(finished.filterNotNull(), exerciseMap.filterNotNull(), sick.observeAll(), goalFor, activities.observeAll()) { workouts, exercises, sick, goalFor, activities ->
            History(workouts, exercises, sick, goalFor, ZoneId.systemDefault(), activities = activities)
        }.stateIn(scope, SharingStarted.Eagerly, null)
    }

    /** Das laufende Training, für alle Bildschirme dasselbe. */
    val session: TrainingSession by lazy { TrainingSession(workouts, plans, exercises, bodyWeights, scope) }

    val backups: BackupRepository by lazy { JsonBackupRepository(database, dataStoreSettings, photos, appVersion()) }
    val backupStore: BackupStore by lazy { SafBackupStore(this.context, backups, settings) }

    private fun appVersion(): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "unbekannt"
}
