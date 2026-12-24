package io.github.paixent.gymtracker.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.nextReminder
import io.github.paixent.gymtracker.core.model.snoozedUntil
import io.github.paixent.gymtracker.core.model.trainingDays
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Alles, wovon die nächste Erinnerung abhängt. */
internal class ReminderInput(
    val supplements: List<Supplement>,
    val logs: List<IntakeLog>,
    val snoozed: Map<IntakeKey, Instant>,
    val trainingDays: Set<LocalDate>,
) {
    fun next(after: Instant, zone: ZoneId) = nextReminder(supplements, logs, snoozed, trainingDays, after, zone)

    /** Was seit dem geplanten Wecken [planned] fällig wurde. Von gestern ist nichts mehr dabei, das gilt als vergessen. */
    fun dueSince(planned: Instant, now: Instant, zone: ZoneId): List<IntakeKey> {
        val today = now.atZone(zone).toLocalDate()
        return generateSequence(next(planned.minusMillis(1), zone)) { next(it.at, zone) }.takeWhile { it.at <= now }
            .flatMap { it.keys }.filter { it.date == today }.toSet().toList()
    }
}

/**
 * Erinnert an Supplements. Geplant ist immer nur die nächste Erinnerung; nach jeder Änderung und jedem Wecken wird sie neu
 * berechnet. Ihre Zeit steht auch auf dem Handy, damit eine verpasste nach dem Einschalten noch kommt.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SupplementReminder(private val context: Context, private val data: DataContainer, private val today: StateFlow<LocalDate>, private val scope: CoroutineScope) {
    private val alarm by lazy { PendingIntent.getBroadcast(context, 1, Intent(context, SupplementReceiver::class.java), FIXED) }
    private val memory by lazy { context.getSharedPreferences("erinnerungen", Context.MODE_PRIVATE) }
    private val checking = Mutex()
    private val checks = Channel<Unit>(Channel.CONFLATED)

    fun start() {
        scope.launch { input().collect { checks.trySend(Unit) } }
        scope.launch { for (check in checks) check() }
    }

    /** Null, wenn Erinnerungen ausgeschaltet sind. */
    private fun input(): Flow<ReminderInput?> {
        val zone = ZoneId.systemDefault()
        val days = combine(data.finished.filterNotNull(), data.session.workout) { finished, running -> trainingDays(finished + listOfNotNull(running), zone) }
            .distinctUntilChanged()
        val on = data.settings.settings.map { it.supplementReminders }.distinctUntilChanged()
        val logs = today.flatMapLatest { data.supplements.observeLogs(it.minusDays(1), it.plusDays(1)) }
        return combine(data.supplements.observeAll(), logs, data.supplements.observeSnoozed(), days, on) { supplements, logs, snoozed, trainingDays, on ->
            if (on) ReminderInput(supplements, logs, snoozed, trainingDays) else null
        }
    }

    /** Zeigt, was fällig ist, und stellt den nächsten Wecker. */
    internal suspend fun check() = checking.withLock {
        val input = input().first()
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val planned = memory.getLong(PLANNED, Long.MAX_VALUE)
        if (input == null) {
            context.dontWake(alarm)
            memory.edit { remove(PLANNED) }
            return@withLock
        }
        if (planned <= now.toEpochMilli()) for (key in input.dueSince(Instant.ofEpochMilli(planned), now, zone)) {
            input.supplements.find { it.id == key.supplementId }?.let { show(it, key) }
        }
        for (log in input.logs) if (log.taken) context.withdraw(log.key.tag)
        val next = input.next(now, zone)
        if (next == null) {
            context.dontWake(alarm)
            memory.edit { remove(PLANNED) }
        } else {
            memory.edit { putLong(PLANNED, next.at.toEpochMilli()) }
            context.wakeAt(next.at, alarm)
        }
    }

    private fun show(supplement: Supplement, key: IntakeKey) = context.post(
        key.tag,
        context.notification(SUPPLEMENTS, "Zeit für ${supplement.name}", supplement.amount)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, "Genommen", action(SupplementReceiver.TAKEN, key))
            .addAction(0, "In 30 Minuten", action(SupplementReceiver.LATER, key)),
    )

    private fun action(name: String, key: IntakeKey): PendingIntent =
        PendingIntent.getBroadcast(context, 0, Intent(name, Uri.fromParts("einnahme", key.tag, null), context, SupplementReceiver::class.java), FIXED)

    internal suspend fun taken(key: IntakeKey) {
        context.withdraw(key.tag)
        data.supplements.log(IntakeLog(key, taken = true, loggedAt = Instant.now()))
    }

    internal suspend fun later(key: IntakeKey) {
        context.withdraw(key.tag)
        data.supplements.snooze(key, snoozedUntil(Instant.now()))
        check()
    }

    private companion object {
        const val PLANNED = "naechste"
    }
}

internal val IntakeKey.tag: String get() = "$supplementId|$date|$time"

internal fun intakeKey(tag: String): IntakeKey? {
    val (id, date, time) = tag.split('|').takeIf { it.size == 3 } ?: return null
    return runCatching { IntakeKey(id.toLong(), LocalDate.parse(date), LocalTime.parse(time)) }.getOrNull()
}
