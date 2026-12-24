package io.github.paixent.gymtracker.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.paixent.gymtracker.GymApp
import kotlinx.coroutines.launch

/** Hält die App wach, bis [work] fertig ist. */
private fun BroadcastReceiver.finishLater(context: Context, work: suspend (GymApp) -> Unit) {
    val app = context.applicationContext as GymApp
    val pending = goAsync()
    app.services.scope.launch {
        try {
            work(app)
        } finally {
            pending.finish()
        }
    }
}

class RestOverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = finishLater(context) { it.restReminder.restIsOver() }
}

/** Wecker und Tasten der Supplement-Erinnerung. */
class SupplementReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.data?.schemeSpecificPart?.let(::intakeKey)
        finishLater(context) { app ->
            when {
                intent.action == TAKEN && key != null -> app.supplementReminder.taken(key)
                intent.action == LATER && key != null -> app.supplementReminder.later(key)
                else -> app.supplementReminder.check()
            }
        }
    }

    companion object {
        const val TAKEN = "genommen"
        const val LATER = "spaeter"
    }
}

/** Nach dem Einschalten, einem Update oder einer neuen Uhrzeit hat Android alle Wecker vergessen. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in ACTIONS) finishLater(context) { it.supplementReminder.check() }
    }

    private companion object {
        val ACTIONS = setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }
}
