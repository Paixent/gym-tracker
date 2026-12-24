package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.ExerciseSearch
import kotlinx.coroutines.flow.Flow

/** Mitgelieferte und eigene Übungen. Die Zeichnungen liegen in den Assets unter `exercises/img` und `exercises/thumb`. */
interface ExerciseRepository {
    /** Alle auswählbaren Übungen nach Namen. */
    fun observeAll(): Flow<List<Exercise>>

    /** Suche über [observeAll], im Hintergrund vorbereitet und bei jeder Änderung neu. */
    fun observeSearch(): Flow<ExerciseSearch>

    /** Alle nach Id, auch gelöschte eigene, die noch in einem Plan oder Training stehen. Für Statistik und Anzeige alter Trainings. */
    fun observeMap(): Flow<Map<String, Exercise>>

    /** Findet auch gelöschte eigene Übungen, solange sie noch in einem Plan oder Training stehen. */
    fun observe(id: String): Flow<Exercise?>

    /** Wie [observe] für mehrere auf einmal; unbekannte Ids fehlen im Ergebnis. */
    suspend fun get(ids: Collection<String>): Map<String, Exercise>

    /**
     * Legt eine eigene Übung an und vergibt ihre Id. Mit der Id einer gerade gelöschten Übung macht der Aufruf
     * das Löschen rückgängig, nur ihr Foto kommt nicht zurück.
     *
     * [Exercise.photoPath] darf auf jede lesbare Datei zeigen, etwa ein frisches Foto im Cache. Sie wird in den
     * Speicher der App kopiert, das Ergebnis enthält den neuen Pfad.
     */
    suspend fun add(exercise: Exercise): Exercise

    /** Ändert eine eigene Übung. Ein ausgetauschtes Foto wird wie bei [add] übernommen und das alte gelöscht. */
    suspend fun update(exercise: Exercise): Exercise

    /** Löscht eine eigene Übung. Steht sie in einem Plan oder Training, verschwindet sie nur aus der Auswahl. */
    suspend fun delete(id: String)
}
