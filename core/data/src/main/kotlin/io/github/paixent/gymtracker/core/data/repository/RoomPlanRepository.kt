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

internal class RoomPlanRepository(private val db: GymDatabase) : PlanRepository {
    private val dao = db.planDao()

    override fun observeAll(): Flow<List<Plan>> =
        dao.observeAll().toDomain { trees -> trees.map { it.toPlan() } }

    override fun observe(id: Long): Flow<Plan?> = dao.observe(id).toDomain { it?.toPlan() }

    override fun observeActive(): Flow<Plan?> = dao.observeActive().toDomain { it?.toPlan() }

    override suspend fun save(plan: Plan): Plan = db.withWriteTransaction {
        val old = dao.get(plan.id)
        val activeId = dao.activeId()
        val row = PlanRow(
            id = plan.id,
            name = plan.name,
            position = old?.plan?.position ?: dao.nextPosition(),
            active = plan.active || activeId == null || activeId == old?.plan?.id,
            mode = plan.mode,
            missed = plan.missed,
            cycle = emptyList(),
            week = emptyList(),
            anchorDate = plan.anchorDate,
            anchorIndex = 0,
        )
        val planId = if (old == null) dao.insert(row) else plan.id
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

        // Der Rhythmus verweist auf Tage, deren Ids erst jetzt feststehen. Bei doppelten Ids zählt der erste Tag.
        val savedIds = plan.days.map { it.id }.zip(savedDays.map { it.id }).asReversed().toMap() - 0L
        val saved = plan.copy(id = planId, days = savedDays, active = row.active).withDayIds(savedIds)
        val complete = row.copy(id = planId, cycle = saved.cycle, week = saved.week, anchorIndex = saved.anchorIndex)
        if (complete != old?.plan) dao.update(complete)
        saved
    }

    override suspend fun update(id: Long, change: (Plan) -> Plan): Plan? = db.withWriteTransaction {
        val old = dao.get(id)?.toPlan() ?: return@withWriteTransaction null
        val new = change(old)
        if (new == old) old else save(new)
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

/** Ersetzt die Tages-Ids im Rhythmus. Verweise auf Tage, die es nicht mehr gibt, fallen heraus, ohne dass sich das Heute verschiebt. */
private fun Plan.withDayIds(savedIds: Map<Long, Long>): Plan {
    fun known(id: Long?) = id == null || id in savedIds
    val kept = cycle.filter(::known).map { it?.let(savedIds::getValue) }
    return copy(
        cycle = kept,
        week = week.map { it?.let(savedIds::get) },
        anchorIndex = cycle.take(anchorIndex).count(::known).coerceAtMost(kept.lastIndex.coerceAtLeast(0)),
    )
}

private fun PlanTree.toPlan() = Plan(
    id = plan.id,
    name = plan.name,
    days = days.sortedBy { it.day.position }.map { it.toPlanDay() },
    active = plan.active,
    mode = plan.mode,
    missed = plan.missed,
    cycle = plan.cycle,
    week = plan.week,
    anchorDate = plan.anchorDate,
    anchorIndex = plan.anchorIndex,
)

private fun PlanDayTree.toPlanDay() = PlanDay(
    id = day.id,
    name = day.name,
    exercises = exercises.sortedBy { it.position }.map {
        PlanExercise(it.id, it.exerciseId, it.sets, it.repsMin, it.repsMax, it.restSeconds, it.supersetGroup, it.note, it.seconds, it.meters)
    },
)

private fun PlanExercise.toRow(id: Long, planDayId: Long, position: Int) =
    PlanExerciseRow(id, planDayId, position, exerciseId, sets, repsMin, repsMax, restSeconds, supersetGroup, note, seconds, meters)
