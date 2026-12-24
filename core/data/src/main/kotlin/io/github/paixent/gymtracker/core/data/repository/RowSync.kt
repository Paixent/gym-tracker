package io.github.paixent.gymtracker.core.data.repository

/**
 * Gleicht eine Liste mit den Zeilen in der Datenbank ab und schreibt nur, was sich geändert hat.
 *
 * Eine Id bleibt, wenn sie zu [old] gehört oder noch nirgends vergeben ist. Sonst entsteht eine neue
 * Zeile, etwa bei Kopien, doppelt übergebenen Einträgen oder einer vorläufigen negativen Id.
 */
internal class RowSync<R>(
    private val old: Map<Long, R>,
    private val exists: suspend (Long) -> Boolean,
    private val insert: suspend (R) -> Long,
    private val update: suspend (R) -> Unit,
) {
    private val kept = HashSet<Long>()

    /** Liefert die Id, unter der die Zeile jetzt steht. */
    suspend fun put(id: Long, row: (Long) -> R): Long {
        val before = old[id]
        if (before != null && kept.add(id)) {
            val after = row(id)
            if (after != before) update(after)
            return id
        }
        val free = id > 0L && !exists(id)
        return insert(row(if (free) id else 0)).also(kept::add)
    }

    fun removed(): List<Long> = old.keys.filter { it !in kept }
}
