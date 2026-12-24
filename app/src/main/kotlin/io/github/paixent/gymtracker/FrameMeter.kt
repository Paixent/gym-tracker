package io.github.paixent.gymtracker

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.frame
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt

private const val WINDOW_NANOS = 500_000_000L

/** Zeigt Bilder pro Sekunde und das längste Bild der letzten halben Sekunde. In den Einstellungen zu finden. */
@Composable
fun FrameMeter(app: GymApp, modifier: Modifier = Modifier) {
    val on by remember { app.data.settings.settings.map { it.showFrameMeter }.distinctUntilChanged() }.collectAsStateWithLifecycle(false)
    if (!on) return
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        var start = withFrameNanos { it }
        var last = start
        var frames = 0
        var longest = 0L
        while (true) withFrameNanos { now ->
            frames++
            longest = maxOf(longest, now - last)
            last = now
            if (now - start >= WINDOW_NANOS) {
                text = "${(frames * 1e9 / (now - start)).roundToInt()} Bilder/s, längstes ${(longest / 1e6).roundToInt()} ms"
                start = now
                frames = 0
                longest = 0
            }
        }
    }
    Text(text, modifier.padding(8.dp).frame(Gym.colors.surfaceHigh, corner = 6.dp).padding(horizontal = 8.dp, vertical = 4.dp), Gym.type.tinyStrong)
}
