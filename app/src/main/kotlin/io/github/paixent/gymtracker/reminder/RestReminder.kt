package io.github.paixent.gymtracker.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.data.Rest
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

private const val OVER = "pause-vorbei"
private const val RUNNING = "pause-laeuft"

/**
 * Meldet das Ende der Pause, wenn die App nicht offen ist. Bis dahin läuft sie auf dem Sperrbildschirm herunter. In der
 * offenen App macht das der Bildschirm selbst.
 */
class RestReminder(private val context: Context, private val data: DataContainer, private val visible: StateFlow<Boolean>, private val scope: CoroutineScope) {
    private val alarm by lazy { PendingIntent.getBroadcast(context, 0, Intent(context, RestOverReceiver::class.java), FIXED) }

    fun start() {
        scope.launch {
            val wanted = data.settings.settings.map { it.restReminder }.distinctUntilChanged()
            combine(data.session.rest, wanted, visible, ::Triple).collect { (rest, on, visible) -> update(rest.takeIf { on }, visible) }
        }
    }

    private fun update(rest: Rest?, visible: Boolean) {
        val left = rest?.let { Duration.between(Instant.now(), it.endsAt) }
        if (rest == null || left == null || left <= Duration.ZERO) {
            context.dontWake(alarm)
            context.withdraw(RUNNING)
        } else {
            context.wakeAt(rest.endsAt, alarm)
            if (visible) context.withdraw(RUNNING) else context.post(RUNNING, running(rest, left))
        }
        if (visible) context.withdraw(OVER)
    }

    private fun running(rest: Rest, left: Duration) = context.notification(REST_RUNNING, "Pause", "Gleich geht es weiter", toTraining = true)
        .setWhen(rest.endsAt.toEpochMilli())
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setTimeoutAfter(left.toMillis())
        .setOngoing(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    internal suspend fun restIsOver() {
        context.withdraw(RUNNING)
        if (visible.value) return
        data.session.loaded.first { it }
        val workout = data.session.workout.value ?: return
        val text = nextSetText(workout, data.exercises.get(workout.entries.map { it.exerciseId }))
        context.post(
            OVER,
            context.notification(REST_OVER, "Pause vorbei", text, toTraining = true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setTimeoutAfter(Duration.ofMinutes(15).toMillis()),
        )
    }
}

/** „Bankdrücken, Satz 3 von 4“ */
internal fun nextSetText(workout: Workout, exercises: Map<String, Exercise>): String {
    val lastTicked = workout.entries.indices.maxByOrNull { i -> workout.entries[i].sets.mapNotNull { it.doneAt }.maxOrNull() ?: Instant.MIN } ?: 0
    // Erst die Übung von eben zu Ende, dann die nächste offene.
    val order = listOf(lastTicked) + workout.entries.indices
    val entry = order.mapNotNull(workout.entries::getOrNull).find { entry -> entry.sets.any { !it.done } } ?: return "Weiter geht es"
    val name = exercises[entry.exerciseId]?.nameDe ?: "Weiter"
    return "$name, Satz ${entry.sets.indexOfFirst { !it.done } + 1} von ${entry.sets.size}"
}
