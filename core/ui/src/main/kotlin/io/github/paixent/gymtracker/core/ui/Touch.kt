package io.github.paixent.gymtracker.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Bewegungen starten zügig und laufen weich aus. */
val Ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Antippbar. Statt einer Welle wie bei Android üblich gibt das Feld unter dem Finger leicht nach. */
fun Modifier.tap(
    label: String? = null,
    role: Role? = Role.Button,
    enabled: Boolean = true,
    shrinkTo: Float = 0.97f,
    onTap: () -> Unit,
): Modifier = clickable(
    interactionSource = null,
    indication = PressIndication(shrinkTo),
    enabled = enabled,
    onClickLabel = label,
    role = role,
    onClick = onTap,
)

/** Wie [tap], läuft aber beim Halten immer schneller weiter. Für Plus und Minus. */
@Composable
fun Modifier.tapOrHold(onStep: () -> Unit): Modifier {
    val step by rememberUpdatedState(onStep)
    val interactions = remember { MutableInteractionSource() }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(interactions) {
        interactions.interactions.collectLatest { interaction ->
            if (interaction !is PressInteraction.Press) return@collectLatest
            held = false
            delay(HOLD_AFTER)
            held = true
            var pause = HOLD_FIRST_PAUSE
            while (true) {
                step()
                delay(pause)
                pause = (pause * 6 / 10).coerceAtLeast(HOLD_SHORTEST_PAUSE)
            }
        }
    }
    return clickable(interactions, PressIndication(0.97f), role = Role.Button) {
        if (held) held = false else step()
    }
}

private const val HOLD_AFTER = 420L
private const val HOLD_FIRST_PAUSE = 230L
private const val HOLD_SHORTEST_PAUSE = 60L

private data class PressIndication(private val shrinkTo: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, shrinkTo)
}

/** Skaliert nur beim Zeichnen, ohne neues Layout, und zeigt mit Tastatur, wo man ist. */
private class PressNode(private val source: InteractionSource, private val shrinkTo: Float) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val pressed = Animatable(1f)
    private var focused = false

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> launch { pressed.animateTo(shrinkTo, tween(50, easing = Ease)) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> launch { pressed.animateTo(1f, tween(120, easing = Ease)) }
                    is FocusInteraction.Focus -> setFocused(true)
                    is FocusInteraction.Unfocus -> setFocused(false)
                }
            }
        }
    }

    private fun setFocused(value: Boolean) {
        focused = value
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val scale = pressed.value
        if (scale == 1f) drawContent() else scale(scale) { this@draw.drawContent() }
        if (focused) {
            val width = 2.dp.toPx()
            drawRoundRect(
                currentValueOf(LocalFocusColor),
                topLeft = Offset(-width, -width),
                size = Size(size.width + 2 * width, size.height + 2 * width),
                cornerRadius = CornerRadius(currentValueOf(LocalShapes).control.toPx() + width),
                style = Stroke(width),
            )
        }
    }
}

// ---------------------------------------------------------------- Flächen

/**
 * Fläche mit feiner Linie innen am Rand, die Grundform fast aller Felder. Ohne [corner] gilt die Rundung des Stils, ohne
 * [line] gibt es keinen Rand.
 */
fun Modifier.frame(fill: Color, line: Color = Color.Unspecified, corner: Dp = Dp.Unspecified, width: Dp = 1.dp): Modifier = this then FrameElement(fill, line, corner, width)

private data class FrameElement(val fill: Color, val line: Color, val corner: Dp, val width: Dp) : ModifierNodeElement<FrameNode>() {
    override fun create() = FrameNode(this)

    override fun update(node: FrameNode) {
        node.look = this
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "frame"
    }
}

private class FrameNode(var look: FrameElement) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    override fun ContentDrawScope.draw() {
        val radius = look.corner.takeOrElse { currentValueOf(LocalShapes).control }.toPx()
        if (look.fill.alpha > 0f) drawRoundRect(look.fill, cornerRadius = CornerRadius(radius))
        if (look.line != Color.Unspecified) drawOutline(look.line, radius, look.width.toPx())
        drawContent()
    }
}

/** Linie innen am Rand, die über dem Inhalt liegt. */
fun Modifier.outline(line: Color, corner: Dp, width: Dp = 1.dp): Modifier = if (line == Color.Unspecified) this else drawWithContent {
    drawContent()
    drawOutline(line, corner.toPx(), width.toPx())
}

private fun DrawScope.drawOutline(line: Color, radius: Float, stroke: Float) = drawRoundRect(
    line,
    topLeft = Offset(stroke / 2, stroke / 2),
    size = Size(size.width - stroke, size.height - stroke),
    cornerRadius = CornerRadius((radius - stroke / 2).coerceAtLeast(0f)),
    style = Stroke(stroke),
)

/** Trennlinie am oberen Rand. */
fun Modifier.lineAbove(color: Color): Modifier = drawBehind { drawRect(color, size = Size(size.width, 1.dp.toPx())) }

/** Trennlinie am unteren Rand. */
fun Modifier.lineBelow(color: Color): Modifier = drawBehind {
    val width = 1.dp.toPx()
    drawRect(color, topLeft = Offset(0f, size.height - width), size = Size(size.width, width))
}
