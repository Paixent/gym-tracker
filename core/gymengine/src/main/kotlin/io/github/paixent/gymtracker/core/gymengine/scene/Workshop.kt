package io.github.paixent.gymtracker.core.gymengine.scene

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor

/** Lässt Arbeit im Hintergrund erledigen, immer eins nach dem anderen, und übergibt das Ergebnis dem Thread, der zeichnet. */
internal class Workshop(private val background: Executor, private val onDone: () -> Unit) {
    private val done = ConcurrentLinkedQueue<() -> Unit>()

    fun <T> order(make: () -> T, use: (T) -> Unit) = background.execute {
        val result = make()
        done += { use(result) }
        onDone()
    }

    /** Nimmt alles entgegen, was fertig ist. Gehört an den Anfang eines Bilds. */
    fun deliver() {
        while (true) (done.poll() ?: return)()
    }
}
