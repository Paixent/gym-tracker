package io.github.paixent.gymtracker.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val SHOWN_FOR = 2600L

/** Kurzer Hinweis oben, damit er unten keine Knöpfe verdeckt. Verschwindet von selbst oder beim Antippen. */
@Composable
fun ToastHost(navigator: Navigator, modifier: Modifier = Modifier) {
    val toast = navigator.toast ?: return
    val shown = remember(toast) { Animatable(0f) }
    LaunchedEffect(toast) {
        shown.animateTo(1f, tween(180, easing = Ease))
        delay(SHOWN_FOR)
        shown.animateTo(0f, tween(140, easing = Ease))
        navigator.toast = null
    }
    Box(modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            toast.text,
            Modifier
                .graphicsLayer { alpha = shown.value; translationY = (shown.value - 1) * 16.dp.toPx() }
                .pointerInput(Unit) { detectTapGestures { navigator.toast = null } }
                .frame(Gym.colors.text)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            Gym.type.label,
            Gym.colors.bg,
        )
    }
}
