package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.Tracking
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** Nur eigene Übungen. Die mitgelieferten stehen in den Assets und dürfen sich mit jedem Update ändern. */
@Serializable
@Entity(tableName = "exercises")
internal data class ExerciseRow(
    @PrimaryKey val id: String,
    val nameDe: String,
    val nameEn: String,
    val aliases: List<String>,
    val equipment: Equipment,
    val tracking: Tracking,
    val primaryMuscles: List<Muscle>,
    val secondaryMuscles: List<Muscle>,
    val unilateral: Boolean,
    val steps: List<String>,
    val popularity: Int,
    /** Nur der Dateiname, weil sich der Ordner der App auf einem neuen Handy ändern kann. */
    val photoFile: String?,
    /** Gelöscht, aber noch in einem Plan oder Training gebraucht. */
    val hidden: Boolean,
)

@Dao
internal interface ExerciseDao {
    @Query("SELECT * FROM exercises")
    fun observeAll(): Flow<List<ExerciseRow>>

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observe(id: String): Flow<ExerciseRow?>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun get(id: String): ExerciseRow?

    @Query("SELECT * FROM exercises")
    suspend fun all(): List<ExerciseRow>

    @Upsert
    suspend fun upsert(row: ExerciseRow)

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM workout_entries WHERE exerciseId = :id)
            OR EXISTS(SELECT 1 FROM plan_exercises WHERE exerciseId = :id)
        """,
    )
    suspend fun isUsed(id: String): Boolean

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun delete(id: String)
}
