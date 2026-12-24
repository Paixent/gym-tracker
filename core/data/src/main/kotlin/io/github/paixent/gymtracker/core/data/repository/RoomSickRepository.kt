package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.SickRepository
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.SickPeriodRow
import io.github.paixent.gymtracker.core.model.SickPeriod
import kotlinx.coroutines.flow.Flow

internal class RoomSickRepository(private val db: GymDatabase) : SickRepository {
    private val dao = db.sickDao()

    override fun observeAll(): Flow<List<SickPeriod>> = dao.observeAll().toDomain { rows -> rows.map { it.toPeriod() } }

    override suspend fun save(period: SickPeriod): SickPeriod {
        require(period.from <= period.to) { "Der letzte Kranktag liegt vor dem ersten" }
        return db.withWriteTransaction {
            // Die gespeicherten Zeiträume berühren sich nie, deshalb kann das Verschmelzen keine weiteren erreichen.
            val merged = dao.overlapping(period.from.minusDays(1), period.to.plusDays(1), exceptId = period.id)
            val all = (merged.map { it.toPeriod() } + period).sortedBy { it.from }
            val row = SickPeriodRow(
                id = if (period.id != 0L) period.id else merged.firstOrNull()?.id ?: 0,
                fromDate = all.first().from,
                toDate = all.maxOf { it.to },
                note = all.map { it.note.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("; "),
            )
            (merged.map { it.id } + period.id).forEach { dao.delete(it) }
            row.copy(id = dao.insert(row)).toPeriod()
        }
    }

    override suspend fun delete(id: Long) = dao.delete(id)
}

private fun SickPeriodRow.toPeriod() = SickPeriod(id, fromDate, toDate, note)
