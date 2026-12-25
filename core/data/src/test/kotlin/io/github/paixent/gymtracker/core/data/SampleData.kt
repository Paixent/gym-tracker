package io.github.paixent.gymtracker.core.data

import android.app.Application
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.repository.BundledExercises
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
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.BodyWeight
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.FigureBody
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.MissedRule
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.PlanMode
import io.github.paixent.gymtracker.core.model.Renovation
import io.github.paixent.gymtracker.core.model.SetKind
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.SupplementDays
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

internal fun plan(name: String, days: List<PlanDay> = emptyList()) = Plan(name = name, days = days, anchorDate = LocalDate.of(2026, 12, 24))

/** Ein Handy mit eigener Datenbank, eigenen Einstellungen und eigenen Fotos. */
internal class Phone(context: Application, val directory: File) {
    private val job = Job()
    val today: LocalDate = LocalDate.of(2026, 12, 24)
    val photoDirectory = File(directory, "photos")
    val db = GymDatabase.open(context, File(directory, "phone.db").path)
    private val photos = PhotoFolder(photoDirectory)
    private val goals = RoomWeeklyGoalRepository(db)
    val exercises: ExerciseRepository = RoomExerciseRepository(db, BundledExercises(context.assets), photos)
    val plans: PlanRepository = RoomPlanRepository(db)
    val places: PlaceRepository = RoomPlaceRepository(db)
    val workouts: WorkoutRepository = RoomWorkoutRepository(db)
    val sick: SickRepository = RoomSickRepository(db)
    val bodyWeights: BodyWeightRepository = RoomBodyWeightRepository(db)
    val activities: ActivityRepository = RoomActivityRepository(db)
    val supplements: SupplementRepository = RoomSupplementRepository(db)
    val weeklyGoals: WeeklyGoalRepository = goals
    val settings = DataStoreSettingsRepository(directory, lazyOf(goals), CoroutineScope(Dispatchers.IO + job)) { today }
    val coins = RoomCoinRepository(db, workouts, exercises, sick, goals) { settings.settings.first().weeklyGoal }
    val gym: GymRepository = RoomGymRepository(db) { style -> settings.update { it.copy(gymStyle = style) } }
    val achievements: AchievementRepository = RoomAchievementRepository(
        db, workouts, exercises, sick, goals, supplements, gym, settings.settings.map { it.weeklyGoal },
        workouts.observeFinished(), exercises.observeMap(),
    )
    val backups: BackupRepository = JsonBackupRepository(db, settings, photos, appVersion = "1.2.3") { Instant.parse("2026-12-24T20:00:00Z") }

    suspend fun close() {
        db.close()
        job.cancelAndJoin()
    }

    /** Alles, was der Nutzer sieht, ohne den Weg über Export oder Datenbankzeilen. */
    suspend fun everything(): List<Any?> = listOf(
        exercises.observeAll().first().filter { it.isCustom }.map { it.copy(photoPath = it.photoPath?.let { path -> File(path).readText() }) },
        plans.observeAll().first(),
        places.observeAll().first(),
        workouts.observeRunning().first(),
        workouts.history(limit = 100).workouts,
        sick.observeAll().first(),
        bodyWeights.observeAll().first(),
        activities.observeAll().first(),
        supplements.observeAll().first(),
        supplements.observeLogs(LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)).first(),
        supplements.observeSnoozed().first(),
        workouts.lastInputAt(),
        gym.observe().first(),
        achievements.observe(today, ZoneOffset.UTC).first(),
        coins.observeAll().first(),
        weeklyGoals.observeAll().first(),
        settings.settings.first(),
    )

    /** Füllt jede Tabelle und dabei jede Spalte mindestens einmal mit etwas anderem als der Voreinstellung. */
    suspend fun fill(withPhoto: Boolean = false) {
        val now = Instant.parse("2026-12-24T17:00:00.123Z")
        val photo = if (withPhoto) File(directory, "kamera.jpg").apply { writeText("ein Foto") }.path else null
        val own = exercises.add(
            Exercise(
                "", "Eigene \"Übung\"", "Own", listOf("Ü"), Equipment.BAND, Tracking.STRECKE, listOf(Muscle.WADEN), listOf(Muscle.BAUCH),
                unilateral = true, stepsDe = listOf("Los.\nWeiter."), popularity = 1, photoPath = photo,
            ),
        )
        val hidden = exercises.add(Exercise("", "Alt", equipment = Equipment.SONSTIGES, tracking = Tracking.ZEIT, primary = listOf(Muscle.BRUST)))
        plans.save(plan("Alter Plan"))
        val plan = plans.save(
            Plan(
                name = "Push/Pull",
                active = true,
                days = listOf(
                    PlanDay(-1, "Tag A", exercises = listOf(PlanExercise(0, own.id, 5, 3, 5, 200, 1, "Notiz", 40, 250), PlanExercise(exerciseId = hidden.id))),
                    PlanDay(-2, "Leer"),
                ),
                mode = PlanMode.WOCHE,
                missed = MissedRule.WEITER,
                cycle = listOf(null, -2, -1),
                week = listOf(-1, null, -2, null, null, null, -1),
                anchorDate = today.minusDays(3),
                anchorIndex = 1,
            ),
        )
        exercises.delete(hidden.id)
        val park = places.save(Place(name = "Gym am Park", lat = 52.5106, lon = 13.3625, directoryId = "park"))
        places.save(Place(name = "Gym im Urlaub", lat = null, lon = null))
        workouts.saveFinished(
            Workout(
                title = "Tag A", startedAt = now.minusSeconds(200_000), endedAt = now.minusSeconds(196_000), planDayId = plan.days[0].id,
                note = "Gut", bodyWeightKg = 81.4, placeId = park.id,
                entries = listOf(
                    WorkoutEntry(
                        exerciseId = own.id, restSeconds = 60, supersetGroup = 3, note = "schwer",
                        sets = listOf(
                            WorkoutSet(kind = SetKind.DROPSATZ, weightKg = -2.5, reps = 8, doneAt = now.minusSeconds(199_000)),
                            WorkoutSet(seconds = 30, meters = 100),
                        ) + List(7) { WorkoutSet(meters = 200 + it, doneAt = now.minusSeconds(198_000)) },
                    ),
                ),
            ),
        )
        workouts.start(Workout(title = "Läuft", startedAt = now, entries = listOf(WorkoutEntry(exerciseId = "squat", sets = listOf(WorkoutSet(reps = 5))))))
        sick.save(SickPeriod(from = today.minusDays(40), to = today.minusDays(35), note = "Grippe"))
        bodyWeights.save(BodyWeight(today, 81.4))
        activities.save(Activity(kind = ActivityKind.RADFAHREN, startedAt = now, seconds = 3600, meters = 20_000, calories = 500, note = "Feldweg"))
        activities.import(listOf(Activity(kind = ActivityKind.LAUFEN, startedAt = now.minusSeconds(90_000), seconds = 1800, meters = 5000, externalId = "x1", source = "Strava")))
            .forEach { activities.delete(it.id) }
        val magnesium = supplements.save(
            Supplement(
                name = "Magnesium", amount = "2 Kapseln", times = listOf(LocalTime.of(21, 30), LocalTime.of(8, 0)),
                days = SupplementDays.Wochentage(setOf(DayOfWeek.FRIDAY)), startDate = today.minusDays(9), endDate = today, reminder = false,
            ),
        )
        supplements.log(IntakeLog(IntakeKey(magnesium.id, today, LocalTime.of(21, 30)), true, now))
        supplements.snooze(IntakeKey(magnesium.id, today, LocalTime.of(8, 0)), now.plusSeconds(1800))
        coins.syncEarned(listOf(CoinEntry("start", 5_000, CoinReason.START, today)))
        val plant = gym.buyItem(GymItem.PFLANZE, GridCell(1, 2), 3, today) as PurchaseResult.Bought
        gym.sellItem(plant.itemId!!, today)
        val press = gym.buyItem(GymItem.KETTLEBELLS, GridCell(1, 2), 3, today) as PurchaseResult.Bought
        gym.upgradeItem(press.itemId!!, 2, today)
        gym.buyFloor(1, today)
        listOf(Renovation.WAENDE, Renovation.BODEN, Renovation.CLEAN).forEach { gym.renovate(it, today) }
        gym.buyDecor("wand:ziegel", 150, today)
        gym.setWall("ziegel")
        gym.buyDecor("boden:holz", 300, today)
        gym.setFloor("holz")
        gym.setStyle(GymStyle.CLEAN)
        gym.setSavingsGoal(GymItem.BOXRING)
        achievements.collect(today, ZoneOffset.UTC)
        settings.update {
            it.copy(
                design = AppDesign(0xB3261E, AppBackground.SCHWARZ),
                figure = FigureLook(FigureBody.FRAU, shirtColor = 0x112233),
                weeklyGoal = 4,
                setupDone = true,
                musicInGym = false,
                locateGym = false,
                healthSync = true,
                healthWalks = true,
                barKg = 15.0,
            )
        }
    }
}
