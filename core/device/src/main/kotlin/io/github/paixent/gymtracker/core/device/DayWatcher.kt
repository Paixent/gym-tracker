package io.github.paixent.gymtracker.core.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/**
 * Welcher Tag heute ist. Wechselt um Mitternacht, in einer anderen Zeitzone und wenn die Uhr gestellt wird. War das Handy um
 * Mitternacht aus oder die App im Hintergrund eingefroren, kommt der Wechsel beim Aufwachen.
 *
 * Bleibt angemeldet, solange die App läuft. Davon genügt also ein Objekt.
 */
class DayWatcher(context: Context) {
    private val day = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = day.asStateFlow()

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                day.value = LocalDate.now()
            }
        }
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        // Alle drei darf nur Android selbst senden, deshalb braucht es keine Angabe, ob der Empfänger exportiert ist.
        context.applicationContext.registerReceiver(receiver, changes)
    }
}
