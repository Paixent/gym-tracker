package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.PlaceRepository
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.PlaceRow
import io.github.paixent.gymtracker.core.model.Place
import kotlinx.coroutines.flow.Flow

internal class RoomPlaceRepository(private val db: GymDatabase) : PlaceRepository {
    private val dao = db.placeDao()

    override fun observeAll(): Flow<List<Place>> = dao.observeAll().toDomain { rows -> rows.map { it.toPlace() } }

    override suspend fun save(place: Place): Place = db.withWriteTransaction {
        val known = place.directoryId?.let { dao.byDirectoryId(it) }
        if (known != null && known.id != place.id) {
            known.toPlace()
        } else {
            // Upsert liefert -1, wenn es die Zeile schon gab.
            val inserted = dao.upsert(with(place) { PlaceRow(id, name, lat, lon, directoryId) })
            if (inserted == -1L) place else place.copy(id = inserted)
        }
    }

    override suspend fun rename(id: Long, name: String) = dao.rename(id, name)

    override suspend fun delete(id: Long) = db.withWriteTransaction {
        dao.delete(id)
        // Der Ort steht auch in beendeten Trainings.
        db.workoutDao().bumpRevision()
    }
}

private fun PlaceRow.toPlace() = Place(id, name, lat, lon, directoryId)
