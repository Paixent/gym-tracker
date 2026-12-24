package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.HistoryCursor
import io.github.paixent.gymtracker.core.data.HistoryPage
import io.github.paixent.gymtracker.core.data.LastPerformance
import io.github.paixent.gymtracker.core.data.WorkoutRepository
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.WorkoutEntryRow
import io.github.paixent.gymtracker.core.data.db.WorkoutRow
import io.github.paixent.gymtracker.core.data.db.WorkoutSetRow
import io.github.paixent.gymtracker.core.data.db.WorkoutTree
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.time.Instant

internal class RoomWorkoutRepository(private val db: GymDatabase) : WorkoutRepository {
    private val dao = db.workoutDao()

    override fun observeRunning(): Flow<Workout?> =
        dao.observeRunning().toDomain { it?.toWorkout() }

    override suspend fun start(workout: Workout): Workout {
        require(workout.running) { "Ein beendetes Training kann nicht beginnen" }
        return db.withWriteTransaction { dao.running()?.toWorkout() ?: write(workout, old = null) }
    }

    override suspend fun saveRunning(workout: Workout): Workout? {
        require(workout.running) { "Beenden geht nur mit finish()" }
        return db.withWriteTransaction {
            val old = dao.running()?.takeIf { it.workout.id == workout.id }
            if (old == null) null else write(workout, old)
        }
    }

    override suspend fun finish(id: Long, endedAt: Instant): Workout? = db.withWriteTransaction {
        if (dao.finish(id, endedAt) == 0) {
            null
        } else {
            dao.bumpRevision()
            dao.get(id)?.toWorkout()
        }
    }

    override suspend fun discard(id: Long) = db.withWriteTransaction { dao.deleteRunning(id) }

    override fun observe(id: Long): Flow<Workout?> = dao.observe(id).toDomain { it?.toWorkout() }

    override suspend fun history(after: HistoryCursor?, limit: Int): HistoryPage = withContext(Dispatchers.Default) {
        // Eine Zeile mehr verrät, ob es noch eine Seite gibt.
        val rows = if (after == null) dao.newest(limit + 1) else dao.olderThan(after.startedAt, after.id, limit + 1)
        val workouts = rows.take(limit).map { it.toWorkout() }
        val next = if (rows.size > limit) workouts.last().let { HistoryCursor(it.startedAt, it.id) } else null
        HistoryPage(workouts, next)
    }

    override fun observeFinished(): Flow<List<Workout>> =
        dao.observeRevision().distinctUntilChanged().toDomain { loadFinished() }

    override suspend fun saveFinished(workout: Workout): Workout {
        require(!workout.running) { "Ein laufendes Training speichert saveRunning()" }
        return db.withWriteTransaction {
            write(workout, dao.get(workout.id)).also { dao.bumpRevision() }
        }
    }

    override suspend fun delete(id: Long) = db.withWriteTransaction {
        dao.delete(id)
        dao.bumpRevision()
    }

    override suspend fun lastPerformances(exerciseIds: Collection<String>, before: Instant?): Map<String, LastPerformance> =
        db.withReadTransaction {
            buildMap {
                for (exerciseId in exerciseIds.toSet()) {
                    val last = dao.lastEntry(exerciseId, before) ?: continue
                    put(exerciseId, LastPerformance(last.entry.workoutId, last.startedAt, last.entry.toEntry(dao.doneSets(last.entry.id))))
                }
            }
        }

    /** Drei flache Abfragen statt eines Joins, damit Übungsnamen und Titel nicht für jeden Satz neu entstehen. */
    private suspend fun loadFinished(): List<Workout> {
        lateinit var workouts: List<WorkoutRow>
        lateinit var entries: List<WorkoutEntryRow>
        lateinit var sets: List<WorkoutSetRow>
        db.withReadTransaction {
            workouts = dao.finishedWorkouts()
            entries = dao.allEntries()
            sets = dao.allDoneSets()
        }
        val setsByEntry = sets.groupBy { it.entryId }
        val entriesByWorkout = entries.groupBy { it.workoutId }
        return workouts.map { workout ->
            workout.toWorkout(
                entriesByWorkout[workout.id].orEmpty()
                    .filter { it.id in setsByEntry }
                    .sortedBy { it.position }
                    .map { it.toEntry(setsByEntry.getValue(it.id)) },
            )
        }
    }

    private suspend fun write(workout: Workout, old: WorkoutTree?): Workout {
        // Der Plantag kann inzwischen gelöscht sein, während die Oberfläche noch seine Id kennt.
        val planDayId = workout.planDayId?.takeIf { it == old?.workout?.planDayId || db.planDao().dayExists(it) }
        val row = WorkoutRow(
            id = if (old == null && dao.workoutExists(workout.id)) 0 else workout.id,
            title = workout.title,
            startedAt = workout.startedAt.toMillisPrecision(),
            endedAt = workout.endedAt?.toMillisPrecision(),
            planDayId = planDayId,
            note = workout.note,
            bodyWeightKg = workout.bodyWeightKg,
        )
        val workoutId = if (old == null) dao.insert(row) else row.id.also { if (row != old.workout) dao.update(row) }

        val entries = RowSync(old?.entries.orEmpty().map { it.entry }.associateBy { it.id }, dao::entryExists, dao::insert, dao::update)
        val sets = RowSync(old?.entries.orEmpty().flatMap { it.sets }.associateBy { it.id }, dao::setExists, dao::insert, dao::update)
        val savedEntries = workout.entries.mapIndexed { entryPosition, entry ->
            val entryId = entries.put(entry.id) { entry.toRow(it, workoutId, entryPosition) }
            entry.copy(
                id = entryId,
                sets = entry.sets.mapIndexed { position, set ->
                    val done = set.copy(doneAt = set.doneAt?.toMillisPrecision())
                    done.copy(id = sets.put(set.id) { done.toRow(it, entryId, position) })
                },
            )
        }
        // Erst jetzt löschen: Sätze können aus einer entfernten Übung in eine andere gewandert sein.
        sets.removed().let { if (it.isNotEmpty()) dao.deleteSets(it) }
        entries.removed().let { if (it.isNotEmpty()) dao.deleteEntries(it) }
        return row.copy(id = workoutId).toWorkout(savedEntries)
    }
}

private fun Instant.toMillisPrecision(): Instant = Instant.ofEpochMilli(toEpochMilli())

private fun WorkoutTree.toWorkout() =
    workout.toWorkout(entries.sortedBy { it.entry.position }.map { it.entry.toEntry(it.sets) })

private fun WorkoutRow.toWorkout(entries: List<WorkoutEntry>) =
    Workout(id, title, startedAt, endedAt, planDayId, entries, note, bodyWeightKg)

private fun WorkoutEntryRow.toEntry(sets: List<WorkoutSetRow>) = WorkoutEntry(
    id = id,
    exerciseId = exerciseId,
    sets = sets.sortedBy { it.position }.map { WorkoutSet(it.id, it.kind, it.weightKg, it.reps, it.seconds, it.meters, it.doneAt) },
    restSeconds = restSeconds,
    supersetGroup = supersetGroup,
    note = note,
)

private fun WorkoutEntry.toRow(id: Long, workoutId: Long, position: Int) =
    WorkoutEntryRow(id, workoutId, position, exerciseId, restSeconds, supersetGroup, note)

private fun WorkoutSet.toRow(id: Long, entryId: Long, position: Int) =
    WorkoutSetRow(id, entryId, position, kind, weightKg, reps, seconds, meters, doneAt)
