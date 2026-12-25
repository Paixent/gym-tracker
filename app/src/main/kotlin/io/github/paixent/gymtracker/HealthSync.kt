package io.github.paixent.gymtracker

import android.content.Context
import androidx.activity.result.contract.ActivityResultContract
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.device.HealthReader
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import io.github.paixent.gymtracker.core.model.textDe
import io.github.paixent.gymtracker.core.ui.Health
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/** Weiter zurück lässt Health Connect ohne eigene Berechtigung nicht lesen. */
private val BACK = Duration.ofDays(30)

/** So oft sieht die App von selbst nach, wenn man sie öffnet. */
private val PAUSE = Duration.ofMinutes(5)

/** Holt beim Öffnen der App neue Läufe aus Health Connect, wenn das eingeschaltet ist. */
class HealthSync(context: Context, private val data: DataContainer, private val visible: StateFlow<Boolean>, private val scope: CoroutineScope) : Health {
    private val reader by lazy { HealthReader(context) }
    private val news = Channel<String>(capacity = 4)
    private val busy = Mutex()
    private var last = Instant.EPOCH

    /** Kurze Hinweise, wenn von selbst etwas dazukam. */
    val messages: Flow<String> = news.receiveAsFlow()

    override val available: Boolean get() = reader.available
    override val request: ActivityResultContract<Set<String>, Set<String>> get() = reader.request
    override val permissions: Set<String> get() = reader.permissions

    override suspend fun allowed(): Boolean = reader.allowed()

    override fun openSettings() = reader.openSettings()

    fun start() {
        scope.launch {
            val on = data.settings.settings.map { it.healthSync }
            combine(visible, on) { visible, on -> visible && on }.distinctUntilChanged().collect { now ->
                if (!now || Duration.between(last, Instant.now()) < PAUSE) return@collect
                val new = import() ?: return@collect
                if (new.isNotEmpty()) news.trySend(new.newsText())
            }
        }
    }

    override suspend fun sync(): Int? = import()?.size

    private suspend fun import(): List<Activity>? = busy.withLock {
        val now = Instant.now()
        val walks = data.settings.settings.first().healthWalks
        val found = reader.read(now - BACK, now) ?: return null
        last = now
        data.activities.import(found.filter { walks || it.kind != ActivityKind.GEHEN })
    }
}

/** „Neu aus Strava: Laufen, 5,2 km in 28:10, 5:25 min/km“ */
internal fun List<Activity>.newsText(): String =
    singleOrNull()?.let { "Neu aus ${it.source ?: "Health Connect"}: ${it.kind.nameDe}, ${it.textDe}" } ?: "$size neue Einträge bei Ausdauer"
