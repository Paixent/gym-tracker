package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.nextReminder
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

interface SupplementRepository {
    /** Alle in der Reihenfolge, in der sie angelegt wurden, auch schon beendete. */
    fun observeAll(): Flow<List<Supplement>>

    suspend fun get(id: Long): Supplement?

    /** Legt an oder ändert. Zum Absetzen [Supplement.endDate] setzen, dann bleibt der Verlauf. */
    suspend fun save(supplement: Supplement): Supplement

    /** Löscht das Supplement mitsamt seinem Verlauf. */
    suspend fun delete(id: Long)

    /** Häkchen aller Supplements vom ersten bis einschließlich zum letzten Tag, nach Tag und Uhrzeit. */
    fun observeLogs(from: LocalDate, to: LocalDate): Flow<List<IntakeLog>>

    /** Setzt oder ändert ein Häkchen und beendet damit [snooze]. False, wenn es das Supplement nicht mehr gibt, etwa bei alten Benachrichtigungen. */
    suspend fun log(entry: IntakeLog): Boolean

    /** Nimmt ein Häkchen ganz zurück, als wäre nie getippt worden. */
    suspend fun clearLog(key: IntakeKey)

    /** Verschobene Erinnerungen mit ihrer neuen Zeit, auch gerade abgelaufene, passend für [nextReminder]. */
    fun observeSnoozed(): Flow<Map<IntakeKey, Instant>>

    /** Verschiebt eine Erinnerung, auch mehrmals. False, wenn es das Supplement nicht mehr gibt. */
    suspend fun snooze(key: IntakeKey, until: Instant): Boolean
}
