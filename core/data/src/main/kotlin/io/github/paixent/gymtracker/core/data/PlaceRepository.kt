package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Place
import kotlinx.coroutines.flow.Flow

/** Die Gyms, in denen trainiert wird. Sie bleiben auf dem Handy. */
interface PlaceRepository {
    /** Alle in der Reihenfolge, in der sie dazukamen. */
    fun observeAll(): Flow<List<Place>>

    /**
     * Legt an oder ändert und liefert das Gym mit seiner Id. Ein Gym aus der mitgelieferten Liste gibt es nur einmal: Ist es
     * schon da, kommt das vorhandene unverändert zurück.
     */
    suspend fun save(place: Place): Place

    suspend fun rename(id: Long, name: String)

    /** Trainings verlieren nur den Ort. */
    suspend fun delete(id: Long)
}
