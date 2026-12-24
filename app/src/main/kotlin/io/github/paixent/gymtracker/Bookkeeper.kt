package io.github.paixent.gymtracker

import io.github.paixent.gymtracker.core.data.BackupException
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.formatNumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Mehrere Änderungen kurz hintereinander werden zusammen verbucht. */
private const val SETTLE_MILLIS = 150L

/**
 * Führt im Hintergrund Buch: rechnet nach jeder Änderung Coins und Erfolge aus dem Verlauf nach und legt nach jedem
 * Training eine Sicherung an. Kein Bildschirm muss daran denken.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Bookkeeper(private val data: DataContainer, private val today: StateFlow<LocalDate>, private val scope: CoroutineScope) {
    private val news = Channel<String>(capacity = 8)

    /** Kurze Hinweise für den Nutzer. Sie warten, bis die App offen ist. */
    val messages: Flow<String> = news.receiveAsFlow()

    fun start() {
        scope.launch {
            val intakes = today.flatMapLatest { data.supplements.observeLogs(it.minusDays(1), it) }
            combine(data.history.filterNotNull(), intakes, data.gym.observe(), today) { _, _, _, today -> today }.conflate().collect { today ->
                delay(SETTLE_MILLIS)
                data.coins.sync(today = today)
                val earned = data.achievements.collect(today)
                if (earned.isNotEmpty()) news.trySend(earned.textDe())
            }
        }
        scope.launch {
            data.session.completed.collect {
                if (data.settings.settings.first().backupFolder == null) return@collect
                try {
                    data.backupStore.write()
                } catch (e: BackupException) {
                    news.trySend(e.message)
                }
            }
        }
    }
}

internal fun List<Achievement>.textDe(): String {
    val names = if (size <= 3) joinToString(", ") { it.nameDe } else take(2).joinToString(", ") { it.nameDe } + " und ${size - 2} weitere"
    return "Erfolg: $names, ${formatNumber(sumOf { it.coins })} Coins"
}
