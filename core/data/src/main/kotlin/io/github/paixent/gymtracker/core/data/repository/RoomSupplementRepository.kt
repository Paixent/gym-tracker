package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.SupplementRepository
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.IntakeDays
import io.github.paixent.gymtracker.core.data.db.IntakeLogRow
import io.github.paixent.gymtracker.core.data.db.IntakeSnoozeRow
import io.github.paixent.gymtracker.core.data.db.SupplementRow
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.SupplementDays
import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

internal class RoomSupplementRepository(private val db: GymDatabase) : SupplementRepository {
    private val dao = db.supplementDao()

    override fun observeAll(): Flow<List<Supplement>> = dao.observeAll().toDomain { rows -> rows.map { it.toSupplement() } }

    override suspend fun get(id: Long): Supplement? = dao.get(id)?.toSupplement()

    override suspend fun save(supplement: Supplement): Supplement {
        // Upsert liefert -1, wenn es die Zeile schon gab.
        val inserted = dao.upsert(supplement.toRow())
        return if (inserted == -1L) supplement else supplement.copy(id = inserted)
    }

    override suspend fun delete(id: Long) = dao.delete(id)

    override fun observeLogs(from: LocalDate, to: LocalDate): Flow<List<IntakeLog>> = dao.observeLogs(from, to).toDomain { rows ->
        rows.map { IntakeLog(IntakeKey(it.supplementId, it.date, it.time), it.taken, it.loggedAt) }
    }

    override suspend fun log(entry: IntakeLog): Boolean = db.withWriteTransaction {
        val exists = dao.get(entry.key.supplementId) != null
        if (exists) {
            with(entry) { dao.upsertLog(IntakeLogRow(key.supplementId, key.date, key.time, taken, loggedAt)) }
            dao.deleteSnooze(entry.key.supplementId, entry.key.date, entry.key.time)
        }
        exists
    }

    override suspend fun clearLog(key: IntakeKey) = dao.deleteLog(key.supplementId, key.date, key.time)

    override fun observeSnoozed(): Flow<Map<IntakeKey, Instant>> = dao.observeSnoozes().toDomain { rows ->
        rows.associate { IntakeKey(it.supplementId, it.date, it.time) to it.until }
    }

    override suspend fun snooze(key: IntakeKey, until: Instant): Boolean = db.withWriteTransaction {
        dao.deleteSnoozesBefore(until - Duration.ofDays(1))
        val exists = dao.get(key.supplementId) != null
        if (exists) dao.upsertSnooze(IntakeSnoozeRow(key.supplementId, key.date, key.time, until))
        exists
    }
}

private fun SupplementRow.toSupplement() = Supplement(
    id = id,
    name = name,
    amount = amount,
    times = times,
    days = when (days) {
        IntakeDays.TAEGLICH -> SupplementDays.Taeglich
        IntakeDays.WOCHENTAGE -> SupplementDays.Wochentage(weekdays)
        IntakeDays.TRAININGSTAGE -> SupplementDays.Trainingstage
    },
    startDate = startDate,
    endDate = endDate,
    reminder = reminder,
)

private fun Supplement.toRow() = SupplementRow(
    id = id,
    name = name,
    amount = amount,
    times = times,
    days = when (days) {
        SupplementDays.Taeglich -> IntakeDays.TAEGLICH
        is SupplementDays.Wochentage -> IntakeDays.WOCHENTAGE
        SupplementDays.Trainingstage -> IntakeDays.TRAININGSTAGE
    },
    weekdays = (days as? SupplementDays.Wochentage)?.days.orEmpty(),
    startDate = startDate,
    endDate = endDate,
    reminder = reminder,
)
