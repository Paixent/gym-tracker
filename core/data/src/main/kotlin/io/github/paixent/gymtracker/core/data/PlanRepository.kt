package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.Plan
import kotlinx.coroutines.flow.Flow

interface PlanRepository {
    /** Alle Pläne in der Reihenfolge des Nutzers. */
    fun observeAll(): Flow<List<Plan>>

    fun observe(id: Long): Flow<Plan?>

    /** Der aktive Plan; null nur, wenn es keinen Plan gibt. */
    fun observeActive(): Flow<Plan?>

    /**
     * Speichert den ganzen Plan und liefert ihn mit allen vergebenen Ids zurück.
     *
     * Tage und Übungen behalten ihre Id, solange sie im selben Plan bleiben. Zeilen ohne Id und solche,
     * deren Id zu einem anderen Plan gehört, werden neu angelegt; eine Kopie ist also `plan.copy(id = 0)`.
     * Ein gelöschter Plan lässt sich mit seinen alten Ids wieder speichern.
     *
     * Neue Tage können vorläufige negative Ids tragen, damit [Plan.cycle] und [Plan.week] schon auf sie verweisen; beide
     * bekommen dann die echten Ids. Verweise auf Tage, die es im Plan nicht gibt, fallen weg.
     *
     * Der erste Plan wird von selbst aktiv. Ausschalten geht nur, indem ein anderer aktiv wird.
     */
    suspend fun save(plan: Plan): Plan

    /** Liest den Plan, ändert ihn und speichert ihn in einem Zug, damit schnelle Tipps sich nicht gegenseitig überschreiben. Null, wenn es ihn nicht mehr gibt. */
    suspend fun update(id: Long, change: (Plan) -> Plan): Plan?

    /** War der Plan aktiv, wird der erste übrige aktiv. */
    suspend fun delete(id: Long)

    suspend fun setActive(id: Long)

    /** Bringt die Pläne in diese Reihenfolge; nicht genannte folgen dahinter. */
    suspend fun reorder(ids: List<Long>)
}
