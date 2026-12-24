package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.isForgotten
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Zeitpunkte werden auf Millisekunden gekürzt gespeichert. */
interface WorkoutRepository {
    /** Das laufende Training, auch nachdem die App mittendrin beendet wurde. */
    fun observeRunning(): Flow<Workout?>

    /**
     * Beginnt ein Training und liefert es mit allen vergebenen Ids zurück. Läuft schon eines, ändert sich
     * nichts und das laufende kommt zurück.
     */
    suspend fun start(workout: Workout): Workout

    /**
     * Bringt das laufende Training auf den übergebenen Stand und schreibt nur geänderte Zeilen. Gedacht für
     * jeden einzelnen Tipp; Aufrufe müssen in der Reihenfolge der Änderungen kommen.
     *
     * Das Ergebnis enthält die Ids neuer Übungen und Sätze. Es ist null, wenn das Training inzwischen beendet
     * oder verworfen wurde. Dann wurde nichts gespeichert.
     */
    suspend fun saveRunning(workout: Workout, now: Instant = Instant.now()): Workout?

    /**
     * Wann im laufenden Training zuletzt etwas geändert wurde, für [isForgotten] und das Beenden danach. Null, wenn
     * keines läuft.
     */
    suspend fun lastInputAt(): Instant?

    /**
     * Beendet das Training und lässt nicht abgehakte Sätze weg. Null, wenn es nicht mehr läuft oder kein einziger
     * Satz abgehakt war; ein solches Training wird verworfen.
     */
    suspend fun finish(id: Long, endedAt: Instant): Workout?

    /** Löscht ein laufendes Training. Beendete bleiben unberührt, dafür gibt es [delete]. */
    suspend fun discard(id: Long)

    fun observe(id: Long): Flow<Workout?>

    /** Beendete Trainings, das neueste zuerst. Für die nächste Seite [HistoryPage.next] übergeben. */
    suspend fun history(after: HistoryCursor? = null, limit: Int = 30): HistoryPage

    /**
     * Alle beendeten Trainings für Statistik, Kalender, Serie und Coins, das älteste zuerst und nur mit
     * abgehakten Sätzen. Lädt neu, wenn sich ein beendetes Training ändert, nicht bei Häkchen im laufenden.
     */
    fun observeFinished(): Flow<List<Workout>>

    /** Ändert ein beendetes Training oder trägt eines nach. Auch zum Rückgängigmachen von [delete]. */
    suspend fun saveFinished(workout: Workout): Workout

    suspend fun delete(id: Long)

    /**
     * Was bei diesen Übungen zuletzt in einem beendeten Training geschafft wurde, nur abgehakte Sätze.
     * Übungen ohne Verlauf fehlen im Ergebnis. Mit [before] zählen nur Trainings, die davor begonnen haben.
     */
    suspend fun lastPerformances(exerciseIds: Collection<String>, before: Instant? = null): Map<String, LastPerformance>
}

data class HistoryCursor(val startedAt: Instant, val id: Long)

data class HistoryPage(val workouts: List<Workout>, val next: HistoryCursor?)

data class LastPerformance(val workoutId: Long, val startedAt: Instant, val entry: WorkoutEntry)
