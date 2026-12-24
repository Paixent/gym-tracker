@file:UseSerializers(LocalDateSerializer::class)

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
import io.github.paixent.gymtracker.core.model.MissedRule
import io.github.paixent.gymtracker.core.model.PlanMode
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.LocalDate

@Serializable
@Entity(tableName = "plans")
internal data class PlanRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
    val active: Boolean,
    val mode: PlanMode,
    val missed: MissedRule,
    /** Ids aus plan_days, null ist Pause. */
    val cycle: List<Long?>,
    val week: List<Long?>,
    val anchorDate: LocalDate,
    val anchorIndex: Int,
)

@Serializable
@Entity(
    tableName = "plan_days",
    foreignKeys = [ForeignKey(PlanRow::class, ["id"], ["planId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("planId")],
)
internal data class PlanDayRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val position: Int,
    val name: String,
)

@Serializable
@Entity(
    tableName = "plan_exercises",
    foreignKeys = [ForeignKey(PlanDayRow::class, ["id"], ["planDayId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("planDayId"), Index("exerciseId")],
)
internal data class PlanExerciseRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planDayId: Long,
    val position: Int,
    val exerciseId: String,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int,
    val supersetGroup: Int?,
    val note: String,
    val seconds: Int?,
    val meters: Int?,
)

internal data class PlanDayTree(
    @Embedded val day: PlanDayRow,
    @Relation(parentColumns = ["id"], entityColumns = ["planDayId"])
    val exercises: List<PlanExerciseRow>,
)

internal data class PlanTree(
    @Embedded val plan: PlanRow,
    @Relation(entity = PlanDayRow::class, parentColumns = ["id"], entityColumns = ["planId"])
    val days: List<PlanDayTree>,
)

@Dao
internal interface PlanDao {
    @Transaction
    @Query("SELECT * FROM plans ORDER BY position, id")
    fun observeAll(): Flow<List<PlanTree>>

    @Transaction
    @Query("SELECT * FROM plans WHERE id = :id")
    fun observe(id: Long): Flow<PlanTree?>

    @Transaction
    @Query("SELECT * FROM plans WHERE active = 1 LIMIT 1")
    fun observeActive(): Flow<PlanTree?>

    @Transaction
    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun get(id: Long): PlanTree?

    @Query("SELECT id FROM plans ORDER BY position, id")
    suspend fun ids(): List<Long>

    @Query("SELECT id FROM plans WHERE active = 1")
    suspend fun activeId(): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM plans WHERE id = :id)")
    suspend fun planExists(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM plan_days WHERE id = :id)")
    suspend fun dayExists(id: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM plan_exercises WHERE id = :id)")
    suspend fun exerciseExists(id: Long): Boolean

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM plans")
    suspend fun nextPosition(): Int

    @Insert
    suspend fun insert(row: PlanRow): Long

    @Insert
    suspend fun insert(row: PlanDayRow): Long

    @Insert
    suspend fun insert(row: PlanExerciseRow): Long

    @Update
    suspend fun update(row: PlanRow)

    @Update
    suspend fun update(row: PlanDayRow)

    @Update
    suspend fun update(row: PlanExerciseRow)

    @Query("UPDATE plans SET active = (id = :id) WHERE active != (id = :id)")
    suspend fun activateOnly(id: Long)

    @Query("UPDATE plans SET position = :position WHERE id = :id AND position != :position")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM plans WHERE id = :id")
    suspend fun deletePlan(id: Long)

    @Query("DELETE FROM plan_days WHERE id IN (:ids)")
    suspend fun deleteDays(ids: List<Long>)

    @Query("DELETE FROM plan_exercises WHERE id IN (:ids)")
    suspend fun deleteExercises(ids: List<Long>)
}
