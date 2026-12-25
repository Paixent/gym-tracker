package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.ActivityRepository
import io.github.paixent.gymtracker.core.data.db.ActivityRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.newActivities
import kotlinx.coroutines.flow.Flow

internal class RoomActivityRepository(private val db: GymDatabase) : ActivityRepository {
    private val dao = db.activityDao()

    override fun observeAll(): Flow<List<Activity>> = dao.observeVisible().toDomain { rows -> rows.map { it.toActivity() } }

    override suspend fun save(activity: Activity): Activity {
        require(activity.seconds > 0 && (activity.meters ?: 0) >= 0 && (activity.calories ?: 0) >= 0) { "Unmögliche Werte: $activity" }
        val id = dao.upsert(activity.toRow())
        return if (activity.id == 0L) activity.copy(id = id) else activity
    }

    override suspend fun delete(id: Long) = db.withWriteTransaction {
        if (dao.get(id)?.externalId == null) dao.delete(id) else dao.hide(id)
    }

    override suspend fun import(found: List<Activity>): List<Activity> = db.withWriteTransaction {
        val known = dao.all().map { it.toActivity() }
        newActivities(found.filter { it.seconds > 0 }, known).map { it.copy(id = dao.insert(it.toRow())) }
    }
}

private fun ActivityRow.toActivity() = Activity(id, kind, startedAt, seconds, meters, calories, note, externalId, source)

private fun Activity.toRow() = ActivityRow(id, kind, startedAt, seconds, meters, calories, note.trim(), externalId, source)
