@file:UseSerializers(InstantSerializer::class)

package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import io.github.paixent.gymtracker.core.model.ActivityKind
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.Instant

@Serializable
@Entity(tableName = "activities", indices = [Index("startedAt"), Index("externalId", unique = true)])
internal data class ActivityRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ActivityKind,
    val startedAt: Instant,
    val seconds: Int,
    val meters: Int?,
    val calories: Int?,
    val note: String,
    val externalId: String?,
    val source: String?,
    /** Gelöscht, aber noch gemerkt, damit der Abgleich es nicht wieder holt. */
    val hidden: Boolean = false,
)

@Dao
internal interface ActivityDao {
    @Query("SELECT * FROM activities WHERE hidden = 0 ORDER BY startedAt, id")
    fun observeVisible(): Flow<List<ActivityRow>>

    @Query("SELECT * FROM activities ORDER BY startedAt, id")
    suspend fun all(): List<ActivityRow>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun get(id: Long): ActivityRow?

    @Upsert
    suspend fun upsert(row: ActivityRow): Long

    @Insert
    suspend fun insert(row: ActivityRow): Long

    @Query("DELETE FROM activities WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE activities SET hidden = 1 WHERE id = :id")
    suspend fun hide(id: Long)
}
