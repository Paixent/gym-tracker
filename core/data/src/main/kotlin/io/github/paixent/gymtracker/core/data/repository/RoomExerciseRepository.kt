package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.ExerciseRepository
import io.github.paixent.gymtracker.core.data.db.ExerciseRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.ExerciseSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.UUID

internal class RoomExerciseRepository(
    private val db: GymDatabase,
    private val bundled: BundledExercises,
    private val photos: PhotoFolder,
) : ExerciseRepository {
    private val dao = db.exerciseDao()

    override fun observeAll(): Flow<List<Exercise>> = dao.observeAll().toDomain { rows ->
        val own = rows.filter { !it.hidden }.map { it.toExercise() }
        val collator = Collator.getInstance(Locale.GERMAN)
        (bundled.load() + own).sortedWith(compareBy(collator) { it.nameDe })
    }

    override fun observeMap(): Flow<Map<String, Exercise>> =
        dao.observeAll().toDomain { rows -> (bundled.load() + rows.map { it.toExercise() }).associateBy { it.id } }

    override fun observeSearch(): Flow<ExerciseSearch> = observeAll().map(::ExerciseSearch).flowOn(Dispatchers.Default)

    override fun observe(id: String): Flow<Exercise?> =
        dao.observe(id).toDomain { row -> row?.toExercise() ?: bundled.load().find { it.id == id } }

    override suspend fun get(ids: Collection<String>): Map<String, Exercise> = withContext(Dispatchers.Default) {
        val wanted = ids.toSet()
        val own = if (wanted.any(::isCustom)) dao.all().map { it.toExercise() } else emptyList()
        (bundled.load() + own).filter { it.id in wanted }.associateBy { it.id }
    }

    override suspend fun add(exercise: Exercise): Exercise = withContext(Dispatchers.IO) {
        val photo = exercise.photoPath?.let(photos::adopt)
        db.withWriteTransaction {
            val reusable = isCustom(exercise.id) && dao.get(exercise.id)?.hidden != false
            val id = if (reusable) exercise.id else Exercise.CUSTOM_PREFIX + UUID.randomUUID()
            exercise.toRow(id, photo, hidden = false).also { dao.upsert(it) }.toExercise()
        }
    }

    override suspend fun update(exercise: Exercise): Exercise = withContext(Dispatchers.IO) {
        require(isCustom(exercise.id)) { "Mitgelieferte Übungen lassen sich nicht ändern" }
        val photo = exercise.photoPath?.let(photos::adopt)
        val old = db.withWriteTransaction {
            dao.get(exercise.id).also { dao.upsert(exercise.toRow(exercise.id, photo, hidden = it?.hidden ?: false)) }
        }
        old?.photoFile?.takeIf { it != photo }?.let(photos::delete)
        exercise.copy(photoPath = photo?.let { photos.file(it).path })
    }

    override suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        require(isCustom(id)) { "Mitgelieferte Übungen lassen sich nicht löschen" }
        val unusedPhoto = db.withWriteTransaction {
            val row = dao.get(id)
            when {
                row == null -> null
                dao.isUsed(id) -> null.also { dao.upsert(row.copy(hidden = true)) }
                else -> row.photoFile.also { dao.delete(id) }
            }
        }
        unusedPhoto?.let(photos::delete)
        Unit
    }

    private fun isCustom(id: String) = id.startsWith(Exercise.CUSTOM_PREFIX)

    private fun ExerciseRow.toExercise() = Exercise(
        id = id,
        nameDe = nameDe,
        nameEn = nameEn,
        aliases = aliases,
        equipment = equipment,
        tracking = tracking,
        primary = primaryMuscles,
        secondary = secondaryMuscles,
        unilateral = unilateral,
        stepsDe = steps,
        popularity = popularity,
        photoPath = photoFile?.let { photos.file(it).path },
    )

    private fun Exercise.toRow(id: String, photoFile: String?, hidden: Boolean) = ExerciseRow(
        id = id,
        nameDe = nameDe,
        nameEn = nameEn,
        aliases = aliases,
        equipment = equipment,
        tracking = tracking,
        primaryMuscles = primary,
        secondaryMuscles = secondary,
        unilateral = unilateral,
        steps = stepsDe,
        popularity = popularity,
        photoFile = photoFile,
        hidden = hidden,
    )
}
