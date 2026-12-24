package io.github.paixent.gymtracker.core.data.repository

import io.github.paixent.gymtracker.core.data.BodyWeightRepository
import io.github.paixent.gymtracker.core.data.db.BodyWeightRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.model.BodyWeight
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

internal class RoomBodyWeightRepository(db: GymDatabase) : BodyWeightRepository {
    private val dao = db.bodyWeightDao()

    override fun observeAll(): Flow<List<BodyWeight>> = dao.observeAll().toDomain { rows -> rows.map { it.toWeight() } }

    override suspend fun latest(until: LocalDate): BodyWeight? = dao.latest(until)?.toWeight()

    override suspend fun save(weight: BodyWeight) {
        require(weight.kg.isFinite() && weight.kg > 0) { "Kein mögliches Körpergewicht: ${weight.kg}" }
        dao.upsert(BodyWeightRow(weight.date, weight.kg))
    }

    override suspend fun delete(date: LocalDate) = dao.delete(date)
}

private fun BodyWeightRow.toWeight() = BodyWeight(date, kg)
