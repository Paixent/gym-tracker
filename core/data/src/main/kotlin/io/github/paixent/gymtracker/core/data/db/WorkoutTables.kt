@file:UseSerializers(InstantSerializer::class)

package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Relation
import androidx.room3.Transaction
import androidx.room3.Update
import io.github.paixent.gymtracker.core.model.SetKind
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
@Entity(
    tableName = "workouts",
    foreignKeys = [
        ForeignKey(PlanDayRow::class, ["id"], ["planDayId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(PlaceRow::class, ["id"], ["placeId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("planDayId"), Index("placeId"), Index("startedAt"), Index("endedAt")],
)
internal data class WorkoutRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startedAt: Instant,
    /** Null, solange das Training läuft. */
    val endedAt: Instant?,
    val planDayId: Long?,
    val note: String,
    val bodyWeightKg: Double?,
    val placeId: Long?,
    /** Nur im laufenden Training gesetzt. */
    val lastInputAt: Instant?,
)

@Serializable
@Entity(
    tableName = "workout_entries",
    foreignKeys = [ForeignKey(WorkoutRow::class, ["id"], ["workoutId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutId"), Index("exerciseId")],
)
internal data class WorkoutEntryRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val position: Int,
    val exerciseId: String,
    val restSeconds: Int,
    val supersetGroup: Int?,
    val note: String,
)

@Serializable
@Entity(
    tableName = "workout_sets",
    foreignKeys = [ForeignKey(WorkoutEntryRow::class, ["id"], ["entryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("entryId", "position")],
)
internal data class WorkoutSetRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    val position: Int,
    val kind: SetKind,
    val weightKg: Double?,
    val reps: Int?,
    val seconds: Int?,
    val meters: Int?,
    val doneAt: Instant?,
)

/**
 * Eine Zeile mit einem Zähler, der bei jeder Änderung an beendeten Trainings steigt.
 *
 * Room meldet Änderungen nur pro Tabelle. Ohne diesen Zähler würde jedes Häkchen im laufenden Training
 * die ganze Statistik neu laden.
 */
@Entity(tableName = "history_revision")
internal data class HistoryRevisionRow(@PrimaryKey val id: Int, val revision: Long)

internal data class WorkoutEntryTree(
    @Embedded val entry: WorkoutEntryRow,
    @Relation(parentColumns = ["id"], entityColumns = ["entryId"])
    val sets: List<WorkoutSetRow>,
)

internal data class WorkoutTree(
    @Embedded val workout: WorkoutRow,
    @Relation(entity = WorkoutEntryRow::class, parentColumns = ["id"], entityColumns = ["workoutId"])
    val entries: List<WorkoutEntryTree>,
)

internal data class LastEntry(@Embedded val entry: WorkoutEntryRow, val startedAt: Instant)

@Dao
internal interface WorkoutDao {
    @Transaction
    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY id LIMIT 1")
    fun observeRunning(): Flow<WorkoutTree?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE endedAt IS NULL ORDER BY id LIMIT 1")
    suspend fun running(): WorkoutTree?

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observe(id: Long): Flow<WorkoutTree?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun get(id: Long): WorkoutTree?

    @Transaction
    @Query("SELECT * FROM workouts WHERE endedAt IS NOT NULL ORDER BY startedAt DESC, id DESC LIMIT :limit")
    suspend fun newest(limit: Int): List<WorkoutTree>

    @Transaction
    @Query(
        """
        SELECT * FROM workouts
        WHERE endedAt IS NOT NULL AND startedAt <= :startedAt AND (startedAt < :startedAt OR id < :id)
        ORDER BY startedAt DESC, id DESC LIMIT :limit
        """,
    )
    suspend fun olderThan(startedAt: Instant, id: Long, limit: Int): List<WorkoutTree>

    @Query("SELECT * FROM workouts WHERE endedAt IS NOT NULL ORDER BY startedAt, id")
    suspend fun finishedWorkouts(): List<WorkoutRow>

    @Query("SELECT * FROM workout_entries")
    suspend fun allEntries(): List<WorkoutEntryRow>

    @Query(
        """
        SELECT e.*, w.startedAt AS startedAt FROM workout_entries e
        JOIN workouts w ON w.id = e.workoutId
        WHERE e.exerciseId = :exerciseId AND w.endedAt IS NOT NULL AND (:before IS NULL OR w.startedAt < :before)
            AND EXISTS (SELECT 1 FROM workout_sets s WHERE s.entryId = e.id AND s.doneAt IS NOT NULL)
        ORDER BY w.startedAt DESC, w.id DESC, e.position LIMIT 1
        """,
    )
    suspend fun lastEntry(exerciseId: String, before: Instant?): LastEntry?

    @Query("SELECT * FROM workout_sets WHERE entryId = :entryId AND doneAt IS NOT NULL")
    suspend fun doneSets(entryId: Long): List<WorkoutSetRow>

    @Query("SELECT revision FROM history_revision")
    fun observeRevision(): Flow<Long?>

    @Query("INSERT INTO history_revision (id, revision) VALUES (0, 1) ON CONFLICT (id) DO UPDATE SET revision = revision + 1")
    suspend fun bumpRevision()

    @Query("SELECT EXISTS(SELECT 1 FROM workouts WHERE id = :id)")
    suspend fun workoutExists(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM workout_entries WHERE id = :id)")
    suspend fun entryExists(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM workout_sets WHERE id = :id)")
    suspend fun setExists(id: Long): Boolean

    @Insert
    suspend fun insert(row: WorkoutRow): Long

    @Insert
    suspend fun insert(row: WorkoutEntryRow): Long

    @Insert
    suspend fun insert(row: WorkoutSetRow): Long

    @Update
    suspend fun update(row: WorkoutRow)

    @Update
    suspend fun update(row: WorkoutEntryRow)

    @Update
    suspend fun update(row: WorkoutSetRow)

    @Query("SELECT lastInputAt FROM workouts WHERE endedAt IS NULL ORDER BY id LIMIT 1")
    suspend fun lastInputAt(): Instant?

    @Query("UPDATE workouts SET lastInputAt = :at WHERE id = :id")
    suspend fun setLastInputAt(id: Long, at: Instant)

    @Query("DELETE FROM workouts WHERE id = :id AND endedAt IS NULL")
    suspend fun deleteRunning(id: Long)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM workout_entries WHERE id IN (:ids)")
    suspend fun deleteEntries(ids: List<Long>)

    @Query("DELETE FROM workout_sets WHERE id IN (:ids)")
    suspend fun deleteSets(ids: List<Long>)
}
