package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.KnownGym

/** Die mitgelieferte Liste der Gyms in Deutschland, Österreich und der Schweiz. Gesucht wird auf dem Handy, ohne Netz. */
interface GymDirectory {
    /** Gyms im Umkreis, das nächste zuerst. */
    suspend fun nearest(lat: Double, lon: Double, withinMeters: Int = 150): List<KnownGym>
}
