package io.github.paixent.gymtracker.core.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import io.github.paixent.gymtracker.core.model.AppDesign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** Das Aussehen der App. [save] schreibt es weg, sobald es einen Moment gleich bleibt. */
@Stable
class DesignControl(start: AppDesign, private val scope: CoroutineScope, private val save: suspend (AppDesign) -> Unit) {
    var design by mutableStateOf(start)
        private set
    internal var wanted by mutableStateOf<AppDesign?>(null)
    private var saving: Job? = null

    /** Die neuen Farben breiten sich vom Finger aus über den Bildschirm aus. */
    fun change(to: AppDesign) {
        if (to != design) wanted = to
    }

    /** Sofort und ohne Bewegung, für den Farbmischer. */
    fun preview(to: AppDesign) {
        wanted = null
        apply(to)
    }

    /** Von außen geändert, etwa durch eine eingespielte Sicherung. */
    fun load(saved: AppDesign) {
        if (saving?.isActive != true && wanted == null) design = saved
    }

    internal fun apply(to: AppDesign) {
        design = to
        saving?.cancel()
        saving = scope.launch {
            delay(SAVE_AFTER_MILLIS)
            save(to)
        }
    }

    private companion object {
        const val SAVE_AFTER_MILLIS = 250L
    }
}

val LocalDesign = staticCompositionLocalOf<DesignControl> { error("DesignHost fehlt") }

private val Spread = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)

/** Setzt das Theme für [content] und zeichnet den Farbwechsel. Genau einmal, ganz außen in der App. */
@Composable
fun DesignHost(control: DesignControl, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    val finger = remember { arrayOf(Offset.Unspecified) }
    var capture by remember { mutableStateOf(false) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    val spread = remember { Animatable(0f) }
    val path = remember { Path() }
    val calm = rememberCalm()

    LaunchedEffect(control.wanted) {
        val to = control.wanted ?: return@LaunchedEffect
        if (!calm) {
            capture = true
            withFrameNanos {}
            withFrameNanos {}
            // Klappt das Bild nicht, wechseln die Farben eben ohne Bewegung.
            old = runCatching { layer.toImageBitmap() }.getOrNull()
            capture = false
            spread.snapTo(0f)
        }
        control.apply(to)
        if (old != null) {
            // Erst wenn die neuen Farben gezeichnet sind, geht die Welle los, sonst ruckelt ihr Anfang.
            withFrameNanos {}
            withFrameNanos {}
            spread.animateTo(1f, tween(400, easing = Spread))
            old = null
        }
        control.wanted = null
    }

    CompositionLocalProvider(LocalDesign provides control) {
        GymTheme(control.design) {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { finger[0] = it.position } }
                    }
                    .drawWithContent {
                        if (capture) {
                            layer.record { this@drawWithContent.drawContent() }
                            drawLayer(layer)
                        } else drawContent()
                        val before = old ?: return@drawWithContent
                        val from = finger[0].takeIf { it != Offset.Unspecified } ?: Offset(size.width / 2, size.height / 2)
                        val radius = hypot(maxOf(from.x, size.width - from.x), maxOf(from.y, size.height - from.y)) * spread.value
                        path.rewind()
                        path.addOval(Rect(from - Offset(radius, radius), Size(2 * radius, 2 * radius)))
                        clipPath(path, ClipOp.Difference) { drawImage(before) }
                    },
            ) { content() }
        }
    }
}

/** True, wenn Bewegungen in den Android-Einstellungen ausgeschaltet sind. */
@Composable
fun rememberCalm(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}
