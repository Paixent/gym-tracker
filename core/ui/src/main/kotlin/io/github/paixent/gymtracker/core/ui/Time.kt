package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.data.Rest
import io.github.paixent.gymtracker.core.model.formatTimer
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant

/** Die Uhrzeit, alle [everyMillis] neu. Möglichst erst beim Zeichnen oder in derivedStateOf lesen. */
@Composable
fun rememberNow(everyMillis: Long): State<Instant> = produceState(Instant.now(), everyMillis) {
    while (true) {
        value = Instant.now()
        delay(everyMillis)
    }
}

/** Was von einer Pause noch übrig ist: [text] wie „1:24“ und [share] von 1 bis 0. Null, wenn sie vorbei ist. */
class RestCountdown internal constructor(text: State<String?>, private val rest: Rest?, private val now: State<Instant>) {
    val text: String? by text

    /** Ändert sich mehrmals pro Sekunde, deshalb nur beim Zeichnen lesen. */
    val share: Float
        get() {
            val total = rest?.let { Duration.between(it.startedAt, it.endsAt).toMillis() } ?: return 0f
            return if (total <= 0) 0f else (Duration.between(now.value, rest.endsAt).toMillis().toFloat() / total).coerceIn(0f, 1f)
        }
}

@Composable
fun rememberRestCountdown(rest: Rest?): RestCountdown {
    val now = rememberNow(if (rest == null) 1_000 else 100)
    return remember(rest, now) {
        val text = derivedStateOf {
            val left = rest?.let { Duration.between(now.value, it.endsAt) }
            if (left == null || left <= Duration.ZERO) null else formatTimer(left)
        }
        RestCountdown(text, rest, now)
    }
}

/** Balken, der sich bis zum Ende der Pause leert. */
@Composable
fun RestBar(countdown: RestCountdown, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    Spacer(
        modifier.fillMaxWidth().height(6.dp).drawBehind {
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(colors.surfaceHigh, cornerRadius = radius)
            val share = countdown.share
            if (share > 0f) drawRoundRect(colors.accentEdge, size = Size(size.width * share, size.height), cornerRadius = radius)
        },
    )
}
