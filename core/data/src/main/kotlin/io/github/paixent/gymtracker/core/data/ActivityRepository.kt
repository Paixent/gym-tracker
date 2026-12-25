package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Activity
import kotlinx.coroutines.flow.Flow

/** Läufe, Radtouren und andere Ausdauer außerhalb des Trainings. */
interface ActivityRepository {
    /** Das älteste zuerst. */
    fun observeAll(): Flow<List<Activity>>

    /** Legt an oder ändert, je nach [Activity.id]. */
    suspend fun save(activity: Activity): Activity

    /** Löscht. Was aus Health Connect kam, wird nur versteckt, damit es beim nächsten Abgleich nicht wiederkommt. */
    suspend fun delete(id: Long)

    /** Übernimmt, was noch nicht da ist, siehe [io.github.paixent.gymtracker.core.model.newActivities]. Liefert nur das Neue. */
    suspend fun import(found: List<Activity>): List<Activity>
}
