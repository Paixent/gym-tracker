package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.CoinRepository
import io.github.paixent.gymtracker.core.data.db.CoinEntryRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import kotlinx.coroutines.flow.Flow

internal class RoomCoinRepository(private val db: GymDatabase) : CoinRepository {
    private val dao = db.coinDao()

    override fun observeBalance(): Flow<Int> = dao.observeBalance().toDomain { it }

    override fun observeAll(): Flow<List<CoinEntry>> =
        dao.observeAll().toDomain { rows -> rows.map { CoinEntry(it.key, it.amount, it.reason, it.date) } }

    override suspend fun syncEarned(earned: Collection<CoinEntry>): List<CoinEntry> {
        require(earned.none { it.reason in PURCHASES }) { "Käufe und Verkäufe bucht nur das GymRepository" }
        return db.withWriteTransaction {
            val booked = dao.all().filter { it.reason !in PURCHASES }.associateBy { it.key }
            val valid = earned.associateBy { it.key }
            for (row in booked.values) {
                if (row.key !in valid && row.reason != CoinReason.START) dao.delete(row.key)
            }
            valid.values.filter { entry ->
                val row = CoinEntryRow(entry.key, entry.amount, entry.reason, entry.date)
                if (row != booked[entry.key]) dao.upsert(row)
                entry.key !in booked
            }
        }
    }

    private companion object {
        val PURCHASES = setOf(CoinReason.KAUF, CoinReason.VERKAUF)
    }
}
