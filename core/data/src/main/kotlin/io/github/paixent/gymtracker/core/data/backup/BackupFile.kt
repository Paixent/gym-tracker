@file:UseSerializers(InstantSerializer::class)

package io.github.paixent.gymtracker.core.data.backup

import io.github.paixent.gymtracker.core.data.db.AchievementRow
import io.github.paixent.gymtracker.core.data.db.ActivityRow
import io.github.paixent.gymtracker.core.data.db.BodyWeightRow
import io.github.paixent.gymtracker.core.data.db.CoinEntryRow
import io.github.paixent.gymtracker.core.data.db.ExerciseRow
import io.github.paixent.gymtracker.core.data.db.GymItemRow
import io.github.paixent.gymtracker.core.data.db.GymStateRow
import io.github.paixent.gymtracker.core.data.db.InstantSerializer
import io.github.paixent.gymtracker.core.data.db.IntakeLogRow
import io.github.paixent.gymtracker.core.data.db.IntakeSnoozeRow
import io.github.paixent.gymtracker.core.data.db.PlaceRow
import io.github.paixent.gymtracker.core.data.db.PlanDayRow
import io.github.paixent.gymtracker.core.data.db.PlanExerciseRow
import io.github.paixent.gymtracker.core.data.db.PlanRow
import io.github.paixent.gymtracker.core.data.db.SickPeriodRow
import io.github.paixent.gymtracker.core.data.db.SupplementRow
import io.github.paixent.gymtracker.core.data.db.WeeklyGoalRow
import io.github.paixent.gymtracker.core.data.db.WorkoutEntryRow
import io.github.paixent.gymtracker.core.data.db.WorkoutRow
import io.github.paixent.gymtracker.core.data.db.WorkoutSetRow
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.Renovation
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement
import java.time.Instant

/**
 * Inhalt einer Sicherung. Die Zeilen sind genau die der Datenbank.
 *
 * Bei jeder Änderung an einer Tabelle steigt [VERSION], und das Einlesen muss alte Dateien weiter annehmen: neue
 * Spalten mit Voreinstellung, alles andere durch Umbau des JSON vor dem Einlesen.
 */
@Serializable
internal class BackupFile(
    val backupVersion: Int,
    val appVersion: String,
    val createdAt: Instant,
    val settings: JsonElement,
    val tables: BackupTables,
) {
    companion object {
        const val VERSION = 2
    }
}

@Serializable
internal data class BackupTables(
    val exercises: List<ExerciseRow>,
    val plans: List<PlanRow>,
    val planDays: List<PlanDayRow>,
    val planExercises: List<PlanExerciseRow>,
    val places: List<PlaceRow>,
    val workouts: List<WorkoutRow>,
    val workoutEntries: List<WorkoutEntryRow>,
    val workoutSets: List<WorkoutSetRow>,
    val sickPeriods: List<SickPeriodRow>,
    val bodyWeights: List<BodyWeightRow>,
    val supplements: List<SupplementRow>,
    val intakeLogs: List<IntakeLogRow>,
    val intakeSnoozes: List<IntakeSnoozeRow>,
    val coinEntries: List<CoinEntryRow>,
    val gymItems: List<GymItemRow>,
    /** Höchste je vergebene Id. Buchungen nennen auch verkaufte Geräte, deshalb darf keine wiederkommen. */
    val lastGymItemId: Long,
    val gymState: GymStateRow?,
    val achievements: List<AchievementRow>,
    val weeklyGoals: List<WeeklyGoalRow>,
    /** Seit Version 2 der Sicherung. */
    val activities: List<ActivityRow> = emptyList(),
)

/** Wirft [IllegalArgumentException] beim ersten Widerspruch, den die Datenbank ablehnen oder die App falsch rechnen würde. */
internal fun BackupTables.validate() {
    requireUnique("exercises", exercises) { it.id }
    require(exercises.all { it.id.startsWith(Exercise.CUSTOM_PREFIX) }) { "exercises: mitgelieferte Übung als eigene" }
    require(exercises.all { it.photoFile == null || PHOTO_NAME.matches(it.photoFile) }) { "exercises: ungültiger Fotoname" }

    val planIds = requireIds("plans", plans) { it.id }
    val dayIds = requireIds("planDays", planDays) { it.id }
    requireIds("planExercises", planExercises) { it.id }
    require(plans.count { it.active } <= 1) { "plans: mehrere aktive Pläne" }
    require(planDays.all { it.planId in planIds }) { "planDays: Tag ohne Plan" }
    val daysOfPlan = planDays.groupBy({ it.planId }, { it.id })
    require(plans.all { it.week.size == 7 && it.anchorIndex in 0..it.cycle.lastIndex.coerceAtLeast(0) }) { "plans: unmöglicher Rhythmus" }
    require(plans.all { plan -> daysOfPlan[plan.id].orEmpty().containsAll((plan.cycle + plan.week).filterNotNull()) }) { "plans: Rhythmus mit fremdem Tag" }
    require(planExercises.all { it.planDayId in dayIds }) { "planExercises: Übung ohne Tag" }
    require(planExercises.all { it.sets >= 0 && (it.seconds ?: 0) >= 0 && (it.meters ?: 0) >= 0 }) { "planExercises: negativer Wert" }

    val placeIds = requireIds("places", places) { it.id }
    requireUnique("places", places.filter { it.directoryId != null }) { it.directoryId }
    require(places.all { (it.lat == null) == (it.lon == null) }) { "places: halber Standort" }
    require(places.all { (it.lat ?: 0.0) in -90.0..90.0 && (it.lon ?: 0.0) in -180.0..180.0 }) { "places: unmöglicher Standort" }

    val workoutIds = requireIds("workouts", workouts) { it.id }
    val entryIds = requireIds("workoutEntries", workoutEntries) { it.id }
    requireIds("workoutSets", workoutSets) { it.id }
    require(workouts.count { it.endedAt == null } <= 1) { "workouts: mehrere laufende Trainings" }
    require(workouts.all { it.endedAt == null || it.endedAt >= it.startedAt }) { "workouts: Ende vor Beginn" }
    require(workouts.all { it.planDayId == null || it.planDayId in dayIds }) { "workouts: unbekannter Plantag" }
    require(workouts.all { it.placeId == null || it.placeId in placeIds }) { "workouts: unbekanntes Gym" }
    require(workoutEntries.all { it.workoutId in workoutIds }) { "workoutEntries: Übung ohne Training" }
    require(workoutSets.all { it.entryId in entryIds }) { "workoutSets: Satz ohne Übung" }
    require(workoutSets.all { (it.reps ?: 0) >= 0 && (it.seconds ?: 0) >= 0 && (it.meters ?: 0) >= 0 }) { "workoutSets: negativer Wert" }

    requireIds("sickPeriods", sickPeriods) { it.id }
    require(sickPeriods.all { it.fromDate <= it.toDate }) { "sickPeriods: Ende vor Anfang" }
    require(sickPeriods.sortedBy { it.fromDate }.zipWithNext().all { (a, b) -> a.toDate < b.fromDate }) { "sickPeriods: überlappen sich" }
    requireUnique("bodyWeights", bodyWeights) { it.date }
    require(bodyWeights.all { it.kg > 0 }) { "bodyWeights: unmögliches Gewicht" }

    val supplementIds = requireIds("supplements", supplements) { it.id }
    requireUnique("intakeLogs", intakeLogs) { Triple(it.supplementId, it.date, it.time) }
    require(intakeLogs.all { it.supplementId in supplementIds }) { "intakeLogs: Häkchen ohne Supplement" }
    requireUnique("intakeSnoozes", intakeSnoozes) { Triple(it.supplementId, it.date, it.time) }
    require(intakeSnoozes.all { it.supplementId in supplementIds }) { "intakeSnoozes: Verschiebung ohne Supplement" }

    requireUnique("coinEntries", coinEntries) { it.key }
    requireIds("gymItems", gymItems) { it.id }
    require(gymItems.all { it.level in 1..(GymItem.byId(it.itemId)?.maxLevel ?: Int.MAX_VALUE) && it.rotation in 0..3 }) { "gymItems: unmögliche Stufe oder Drehung" }
    require(lastGymItemId in 0..Int.MAX_VALUE && gymItems.all { it.id <= lastGymItemId }) { "lastGymItemId: passt nicht zu den Geräten" }
    require(gymState == null || gymState.id == 0 && gymState.floorLevel >= 0) { "gymState: ungültig" }
    require(gymState == null || gymState.owns("wand", gymState.wallId, Renovation.WAENDE)) { "gymState: Wand ohne Kauf" }
    require(gymState == null || gymState.owns("boden", gymState.floorId, Renovation.BODEN)) { "gymState: Boden ohne Kauf" }
    requireUnique("gymState", gymState?.renovated.orEmpty()) { it }
    requireUnique("achievements", achievements) { it.id }
    requireUnique("weeklyGoals", weeklyGoals) { it.fromWeek }

    requireIds("activities", activities) { it.id }
    require(activities.all { it.seconds > 0 && (it.meters ?: 0) >= 0 && (it.calories ?: 0) >= 0 }) { "activities: unmöglicher Wert" }
    requireUnique("activities", activities.filter { it.externalId != null }) { it.externalId }
}

/** Fotos heißen wie von PhotoFolder vergeben. Ein Pfad darin könnte sonst andere Dateien der App überschreiben. */
internal val PHOTO_NAME = Regex("[A-Za-z0-9-]+\\.[a-z0-9]+")

private inline fun <T> requireIds(table: String, rows: List<T>, id: (T) -> Long): Set<Long> {
    require(rows.all { id(it) > 0 }) { "$table: Zeile ohne Id" }
    return requireUnique(table, rows, id)
}

private inline fun <T, K> requireUnique(table: String, rows: List<T>, key: (T) -> K): Set<K> {
    val keys = rows.mapTo(HashSet(rows.size * 2), key)
    require(keys.size == rows.size) { "$table: doppelte Zeile" }
    return keys
}

private fun GymStateRow.owns(kind: String, id: String, renovation: Renovation) =
    id == "standard" || renovation.id in renovated && "$kind:$id" in ownedDecor
