@file:UseSerializers(InstantSerializer::class, LocalDateSerializer::class, LocalTimeSerializer::class)

package io.github.paixent.gymtracker.core.data.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Serializable
@Entity(tableName = "sick_periods", indices = [Index("fromDate")])
internal data class SickPeriodRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromDate: LocalDate,
    val toDate: LocalDate,
    val note: String,
)

@Serializable
@Entity(tableName = "body_weights")
internal data class BodyWeightRow(@PrimaryKey val date: LocalDate, val kg: Double)

internal enum class IntakeDays { TAEGLICH, WOCHENTAGE, TRAININGSTAGE }

@Serializable
@Entity(tableName = "supplements")
internal data class SupplementRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: String,
    val times: List<LocalTime>,
    val days: IntakeDays,
    /** Nur bei [IntakeDays.WOCHENTAGE] gefüllt. */
    val weekdays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val reminder: Boolean,
)

@Serializable
@Entity(
    tableName = "intake_logs",
    primaryKeys = ["supplementId", "date", "time"],
    foreignKeys = [ForeignKey(SupplementRow::class, ["id"], ["supplementId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("date", "time")],
)
internal data class IntakeLogRow(
    val supplementId: Long,
    val date: LocalDate,
    val time: LocalTime,
    val taken: Boolean,
    val loggedAt: Instant,
)

/** Verschobene Erinnerungen. */
@Serializable
@Entity(
    tableName = "intake_snoozes",
    primaryKeys = ["supplementId", "date", "time"],
    foreignKeys = [ForeignKey(SupplementRow::class, ["id"], ["supplementId"], onDelete = ForeignKey.CASCADE)],
)
internal data class IntakeSnoozeRow(
    val supplementId: Long,
    val date: LocalDate,
    val time: LocalTime,
    val until: Instant,
)

@Dao
internal interface SickDao {
    @Query("SELECT * FROM sick_periods ORDER BY fromDate")
    fun observeAll(): Flow<List<SickPeriodRow>>

    @Query("SELECT * FROM sick_periods WHERE id != :exceptId AND fromDate <= :to AND toDate >= :from ORDER BY fromDate")
    suspend fun overlapping(from: LocalDate, to: LocalDate, exceptId: Long): List<SickPeriodRow>

    @Insert
    suspend fun insert(row: SickPeriodRow): Long

    @Query("DELETE FROM sick_periods WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
internal interface BodyWeightDao {
    @Query("SELECT * FROM body_weights ORDER BY date")
    fun observeAll(): Flow<List<BodyWeightRow>>

    @Query("SELECT * FROM body_weights WHERE date <= :until ORDER BY date DESC LIMIT 1")
    suspend fun latest(until: LocalDate): BodyWeightRow?

    @Upsert
    suspend fun upsert(row: BodyWeightRow)

    @Query("DELETE FROM body_weights WHERE date = :date")
    suspend fun delete(date: LocalDate)
}

@Dao
internal interface SupplementDao {
    @Query("SELECT * FROM supplements ORDER BY id")
    fun observeAll(): Flow<List<SupplementRow>>

    @Query("SELECT * FROM supplements WHERE id = :id")
    suspend fun get(id: Long): SupplementRow?

    @Upsert
    suspend fun upsert(row: SupplementRow): Long

    @Query("DELETE FROM supplements WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM intake_logs WHERE date BETWEEN :from AND :to ORDER BY date, time, supplementId")
    fun observeLogs(from: LocalDate, to: LocalDate): Flow<List<IntakeLogRow>>

    @Upsert
    suspend fun upsertLog(row: IntakeLogRow)

    @Query("DELETE FROM intake_logs WHERE supplementId = :supplementId AND date = :date AND time = :time")
    suspend fun deleteLog(supplementId: Long, date: LocalDate, time: LocalTime)

    @Query("SELECT * FROM intake_snoozes")
    fun observeSnoozes(): Flow<List<IntakeSnoozeRow>>

    @Upsert
    suspend fun upsertSnooze(row: IntakeSnoozeRow)

    @Query("DELETE FROM intake_snoozes WHERE supplementId = :supplementId AND date = :date AND time = :time")
    suspend fun deleteSnooze(supplementId: Long, date: LocalDate, time: LocalTime)

    @Query("DELETE FROM intake_snoozes WHERE until < :before")
    suspend fun deleteSnoozesBefore(before: Instant)
}
