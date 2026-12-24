package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.PlanRepository
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.PlanDayRow
import io.github.paixent.gymtracker.core.data.db.PlanDayTree
import io.github.paixent.gymtracker.core.data.db.PlanExerciseRow
import io.github.paixent.gymtracker.core.data.db.PlanRow
import io.github.paixent.gymtracker.core.data.db.PlanTree
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class RoomPlanRepository(private val db: GymDatabase) : PlanRepository {
    private val dao = db.planDao()

    override fun observeAll(): Flow<List<Plan>> =
        dao.observeAll().map { trees -> trees.map { it.toPlan() } }.distinctUntilChanged()

    override fun observe(id: Long): Flow<Plan?> = dao.observe(id).map { it?.toPlan() }.distinctUntilChanged()

    override fun observeActive(): Flow<Plan?> = dao.observeActive().map { it?.toPlan() }.distinctUntilChanged()

    override suspend fun save(plan: Plan): Plan = db.withWriteTransaction {
        val old = dao.get(plan.id)
        val activeId = dao.activeId()
        val row = PlanRow(
            id = plan.id,
            name = plan.name,
            position = old?.plan?.position ?: dao.nextPosition(),
            active = plan.active || activeId == null || activeId == old?.plan?.id,
        )
        val planId = if (old == null) dao.insert(row) else plan.id.also { if (row != old.plan) dao.update(row) }
        if (row.active) dao.activateOnly(planId)

        val days = RowSync(old?.days.orEmpty().map { it.day }.associateBy { it.id }, dao::dayExists, dao::insert, dao::update)
        val exercises = RowSync(
            old?.days.orEmpty().flatMap { it.exercises }.associateBy { it.id },
            dao::exerciseExists,
            dao::insert,
            dao::update,
        )
        val savedDays = plan.days.mapIndexed { dayPosition, day ->
            val dayId = days.put(day.id) { PlanDayRow(it, planId, dayPosition, day.name) }
            day.copy(
                id = dayId,
                exercises = day.exercises.mapIndexed { position, exercise ->
                    exercise.copy(id = exercises.put(exercise.id) { exercise.toRow(it, dayId, position) })
                },
            )
        }
        // Erst jetzt löschen: Übungen können aus einem entfernten Tag in einen anderen gewandert sein.
        dao.deleteExercises(exercises.removed())
        dao.deleteDays(days.removed())
        plan.copy(id = planId, days = savedDays, active = row.active)
    }

    override suspend fun delete(id: Long) = db.withWriteTransaction {
        dao.deletePlan(id)
        if (dao.activeId() == null) dao.ids().firstOrNull()?.let { dao.activateOnly(it) }
    }

    override suspend fun setActive(id: Long) = db.withWriteTransaction {
        if (dao.planExists(id)) dao.activateOnly(id)
    }

    override suspend fun reorder(ids: List<Long>) = db.withWriteTransaction {
        val rest = dao.ids() - ids.toSet()
        (ids + rest).forEachIndexed { position, id -> dao.setPosition(id, position) }
    }
}

private fun PlanTree.toPlan() = Plan(
    id = plan.id,
    name = plan.name,
    days = days.sortedBy { it.day.position }.map { it.toPlanDay() },
    active = plan.active,
)

private fun PlanDayTree.toPlanDay() = PlanDay(
    id = day.id,
    name = day.name,
    exercises = exercises.sortedBy { it.position }.map {
        PlanExercise(it.id, it.exerciseId, it.sets, it.repsMin, it.repsMax, it.restSeconds, it.supersetGroup, it.note)
    },
)

private fun PlanExercise.toRow(id: Long, planDayId: Long, position: Int) =
    PlanExerciseRow(id, planDayId, position, exerciseId, sets, repsMin, repsMax, restSeconds, supersetGroup, note)
