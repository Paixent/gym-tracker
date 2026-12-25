package io.github.paixent.gymtracker.core.data

import androidx.room3.PooledConnection
import androidx.room3.useReaderConnection
import androidx.room3.useWriterConnection
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** Fragt an den Repositories vorbei, damit Tests auch sehen, was diese nicht zeigen. */
internal suspend fun GymDatabase.count(table: String): Int = scalar("SELECT COUNT(*) FROM $table").toInt()

internal suspend fun GymDatabase.scalar(sql: String, writer: Boolean = false): String {
    val read: suspend (PooledConnection) -> String = { connection ->
        connection.usePrepared(sql) { it.step(); if (it.isNull(0)) "null" else it.getText(0) }
    }
    return if (writer) useWriterConnection(read) else useReaderConnection(read)
}

/** Sammelt einen Flow in echter Zeit mit; die virtuelle Uhr von runTest kennt die Threads von Room nicht. */
internal class Observed<T>(private val values: Channel<T>) {
    suspend fun next(): T = withContext(Dispatchers.Default) { withTimeout(5_000) { values.receive() } }

    suspend fun hasNextWithin(millis: Long): Boolean =
        withContext(Dispatchers.Default) { withTimeoutOrNull(millis) { values.receive() } != null }
}

/** Laufende Beobachter. Die Datenbank darf erst schließen, wenn sie wirklich zu Ende sind. */
internal val observers = java.util.concurrent.ConcurrentLinkedQueue<Job>()

internal suspend fun stopObservers() {
    while (true) (observers.poll() ?: return).cancelAndJoin()
}

internal fun <T> TestScope.observe(flow: Flow<T>): Observed<T> {
    val values = Channel<T>(Channel.UNLIMITED)
    observers += (backgroundScope + Dispatchers.Default).launch { flow.collect(values::send) }
    return Observed(values)
}
