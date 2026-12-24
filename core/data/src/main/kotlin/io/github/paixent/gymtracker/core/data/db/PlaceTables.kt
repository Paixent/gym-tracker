package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "places", indices = [Index("directoryId", unique = true)])
internal data class PlaceRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val lat: Double?,
    val lon: Double?,
    val directoryId: String?,
)

@Dao
internal interface PlaceDao {
    @Query("SELECT * FROM places ORDER BY id")
    fun observeAll(): Flow<List<PlaceRow>>

    @Query("SELECT * FROM places WHERE directoryId = :directoryId")
    suspend fun byDirectoryId(directoryId: String): PlaceRow?

    @Query("SELECT EXISTS(SELECT 1 FROM places WHERE id = :id)")
    suspend fun exists(id: Long): Boolean

    @Upsert
    suspend fun upsert(row: PlaceRow): Long

    @Query("UPDATE places SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun delete(id: Long)
}
