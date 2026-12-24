@file:UseSerializers(LocalDateSerializer::class)

package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import io.github.paixent.gymtracker.core.model.CoinReason
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.LocalDate

@Serializable
@Entity(tableName = "coin_entries", indices = [Index("date")])
internal data class CoinEntryRow(
    @PrimaryKey val key: String,
    val amount: Int,
    val reason: CoinReason,
    val date: LocalDate,
)

@Serializable
@Entity(tableName = "gym_items")
internal data class GymItemRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Id aus [io.github.paixent.gymtracker.core.model.GymItem]. */
    val itemId: String,
    val level: Int,
    val cellX: Int?,
    val cellY: Int?,
    val rotation: Int,
)

/** Höchstens eine Zeile mit [id] 0. */
@Serializable
@Entity(tableName = "gym_state")
internal data class GymStateRow(
    @PrimaryKey val id: Int = 0,
    val floorLevel: Int = 0,
    val wallId: String = "standard",
    val floorId: String = "standard",
    val ownedDecor: List<String> = emptyList(),
    val savingsGoal: String? = null,
    /** Ids aus [io.github.paixent.gymtracker.core.model.Renovation]. */
    val renovated: List<String> = emptyList(),
)

/** Geschaffte Erfolge. [id] aus [io.github.paixent.gymtracker.core.model.Achievement]. */
@Serializable
@Entity(tableName = "achievements")
internal data class AchievementRow(@PrimaryKey val id: String, val date: LocalDate)

@Serializable
@Entity(tableName = "weekly_goals")
internal data class WeeklyGoalRow(@PrimaryKey val fromWeek: LocalDate, val visits: Int)

@Dao
internal interface CoinDao {
    @Query("SELECT COALESCE(SUM(amount), 0) FROM coin_entries")
    fun observeBalance(): Flow<Int>

    @Query("SELECT date FROM coin_entries WHERE reason = :reason ORDER BY date LIMIT 1")
    suspend fun date(reason: CoinReason): LocalDate?

    @Query("SELECT * FROM coin_entries ORDER BY date DESC, rowid DESC")
    fun observeAll(): Flow<List<CoinEntryRow>>

    @Query("SELECT * FROM coin_entries")
    suspend fun all(): List<CoinEntryRow>

    @Insert
    suspend fun insert(row: CoinEntryRow)

    @Upsert
    suspend fun upsert(row: CoinEntryRow)

    @Query("DELETE FROM coin_entries WHERE `key` = :key")
    suspend fun delete(key: String)
}

@Dao
internal interface GymDao {
    @Query("SELECT * FROM gym_items ORDER BY id")
    fun observeItems(): Flow<List<GymItemRow>>

    @Query("SELECT * FROM gym_state WHERE id = 0")
    fun observeState(): Flow<GymStateRow?>

    @Query("SELECT * FROM gym_items WHERE id = :id")
    suspend fun item(id: Long): GymItemRow?

    @Query("SELECT * FROM gym_state WHERE id = 0")
    suspend fun state(): GymStateRow?

    @Upsert
    suspend fun upsert(row: GymStateRow)

    @Insert
    suspend fun insert(row: GymItemRow): Long

    @Query("UPDATE gym_items SET level = :level WHERE id = :id")
    suspend fun setLevel(id: Long, level: Int)

    @Query("UPDATE gym_items SET cellX = :x, cellY = :y, rotation = :rotation WHERE id = :id")
    suspend fun place(id: Long, x: Int?, y: Int?, rotation: Int)

    @Query("DELETE FROM gym_items WHERE id = :id")
    suspend fun deleteItem(id: Long)
}

@Dao
internal interface AchievementDao {
    @Query("SELECT * FROM achievements")
    fun observeAll(): Flow<List<AchievementRow>>

    @Query("SELECT * FROM achievements")
    suspend fun all(): List<AchievementRow>

    @Insert
    suspend fun insert(row: AchievementRow)
}

@Dao
internal interface WeeklyGoalDao {
    @Query("SELECT * FROM weekly_goals ORDER BY fromWeek")
    fun observeAll(): Flow<List<WeeklyGoalRow>>

    @Query("SELECT NOT EXISTS(SELECT 1 FROM weekly_goals)")
    suspend fun isEmpty(): Boolean

    @Upsert
    suspend fun upsert(row: WeeklyGoalRow)
}
