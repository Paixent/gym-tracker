package io.github.paixent.gymtracker.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ButtonSize { MAIN, NORMAL, SMALL }

/** Taste mit Text. [accent] hebt sie als Haupttaste hervor, davon gibt es höchstens eine je Bereich. */
@Composable
fun GymButton(
    label: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    size: ButtonSize = ButtonSize.NORMAL,
    icon: GymIcon? = null,
    enabled: Boolean = true,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = Gym.colors
    val ink = if (!enabled) colors.steel else if (accent) colors.onButton else colors.text
    val compact = Gym.compact
    val height = when (size) {
        ButtonSize.MAIN -> if (compact) 52.dp else 56.dp
        ButtonSize.NORMAL -> if (compact) 48.dp else 52.dp
        ButtonSize.SMALL -> 48.dp
    }
    CompositionLocalProvider(LocalInk provides ink) {
        Row(
            modifier
                .fillMaxWidth()
                .tap(enabled = enabled, onTap = onTap)
                .frame(if (accent && enabled) colors.button else colors.surfaceHigh, if (accent && enabled) colors.buttonEdge else colors.edge)
                .heightIn(min = height)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, size = 22.dp)
            Text(label, style = if (size == ButtonSize.MAIN) Gym.type.buttonLarge else Gym.type.button, align = TextAlign.Center)
            trailing?.invoke(this)
        }
    }
}

/** Zwei Tasten nebeneinander, die gleich breit sind. */
@Composable
fun ButtonPair(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** Nur ein Symbol ohne Rahmen, Tippfläche 48 dp. [label] liest TalkBack vor. */
@Composable
fun IconButton(icon: GymIcon, label: String, onTap: () -> Unit, modifier: Modifier = Modifier, size: Dp = 24.dp, color: Color = Color.Unspecified) {
    Box(modifier.size(48.dp).tap(shrinkTo = 0.9f, onTap = onTap).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, size = size, stroke = 2f, color = color)
    }
}

/** Plus oder Minus im Rahmen. Beim Halten zählt es weiter. */
@Composable
fun StepButton(icon: GymIcon, label: String, onStep: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    Box(
        modifier.size(48.dp).tapOrHold(onStep).semantics { contentDescription = label }.frame(colors.surfaceHigh, colors.edge, Gym.shapes.stepper),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, size = 22.dp) }
}

/** Minus, Wert, Plus. */
@Composable
fun Stepper(value: String, label: String, onStep: (Int) -> Unit, modifier: Modifier = Modifier, wide: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        StepButton(GymIcon.MINUS, "$label weniger", { onStep(-1) })
        Text(
            value,
            Modifier.widthIn(min = if (wide) 74.dp else Gym.shapes.stepperValue).padding(horizontal = 4.dp),
            if (wide) Gym.type.number(24, 36) else Gym.type.number(28, 36),
            align = TextAlign.Center,
        )
        StepButton(GymIcon.PLUS, "$label mehr", { onStep(1) })
    }
}

/** Rundes Häkchen. Beim Abhaken schlägt es auf wie eine Scheibe, der Haken zeichnet sich, und das Handy tippt kurz an. */
@Composable
fun CheckButton(checked: Boolean, label: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    val framed = !Gym.shapes.grouped
    val haptic = LocalHapticFeedback.current
    val scale = remember { Animatable(1f) }
    val drawn = remember { Animatable(if (checked) 1f else 0f) }
    var before by remember { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (checked == before) return@LaunchedEffect
        before = checked
        if (!checked) {
            drawn.snapTo(0f)
            return@LaunchedEffect
        }
        drawn.snapTo(0f)
        scale.snapTo(1.22f)
        scale.animateTo(1f, keyframes { durationMillis = 230; 1.22f at 0 using Ease; 0.95f at 126 using Ease })
    }
    LaunchedEffect(checked) { if (checked && drawn.value < 1f) drawn.animateTo(1f, tween(170, 50)) }
    Box(
        modifier
            .size(48.dp)
            .toggleable(checked, null, null, role = Role.Checkbox) {
                if (it) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onChange(it)
            }
            .semantics { contentDescription = label }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .drawWithCache {
                val radius = 16.dp.toPx()
                val edge = 1.5.dp.toPx()
                val unit = 20.dp.toPx() / 24
                val corner = Offset(size.width / 2 - 12 * unit, size.height / 2 - 12 * unit)
                val tick = Path().apply {
                    moveTo(corner.x + 4.5f * unit, corner.y + 12.5f * unit)
                    lineTo(corner.x + 9.5f * unit, corner.y + 17.5f * unit)
                    lineTo(corner.x + 20f * unit, corner.y + 6.5f * unit)
                }
                val measure = PathMeasure().apply { setPath(tick, false) }
                val part = Path()
                val pen = Stroke(2.75f * unit)
                onDrawBehind {
                    if (checked) drawCircle(colors.accent, radius)
                    if (!checked || framed) drawCircle(if (checked) colors.accentEdge else colors.steel, radius - edge / 2, style = Stroke(edge))
                    if (checked) {
                        part.rewind()
                        measure.getSegment(0f, measure.length * drawn.value, part)
                        drawPath(part, colors.onAccent, style = pen)
                    }
                }
            },
    )
}

/** Schalter für an und aus. */
@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    val position = animateFloatAsState(if (on) 1f else 0f, tween(160, easing = Ease), label = "Schalter")
    Box(
        modifier.size(52.dp, 48.dp).toggleable(on, null, null, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier.size(48.dp, 28.dp)
                .frame(if (on) colors.accent else colors.switchOff, if (on && colors.edgeStrong != Color.Unspecified) colors.accentEdge else colors.edgeStrong, 14.dp)
                .drawBehind {
                    drawCircle(
                        if (on) colors.knobOn else colors.knob,
                        10.dp.toPx(),
                        Offset(14.dp.toPx() + 20.dp.toPx() * position.value, size.height / 2),
                    )
                },
        )
    }
}

/** Zwei bis vier Möglichkeiten nebeneinander. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    val corner = Gym.shapes.segment
    // Bricht ein Text um, sind im schlichten Stil trotzdem alle Felder gleich hoch.
    val even = Gym.shapes.grouped
    Row(modifier.fillMaxWidth().then(if (even) Modifier.height(IntrinsicSize.Min) else Modifier).selectableGroup().frame(colors.track, colors.edge).padding(horizontal = 3.dp)) {
        for ((option, label) in options) {
            val chosen = option == value
            Box(
                Modifier.weight(1f).then(if (even) Modifier.fillMaxHeight() else Modifier)
                    .selectable(chosen, null, null, role = Role.RadioButton) { if (!chosen) onChange(option) }
                    .drawBehind {
                        if (chosen) {
                            val gap = 3.dp.toPx()
                            drawRoundRect(colors.thumb, Offset(0f, gap), Size(size.width, size.height - 2 * gap), CornerRadius(corner.toPx()))
                        }
                    }
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = if (chosen) Gym.type.labelStrong else Gym.type.label,
                    color = if (chosen) colors.onThumb else colors.muted,
                    align = TextAlign.Center,
                )
            }
        }
    }
}

/** Filter in einer Reihe, die man zur Seite schieben kann. Reicht bis an die Ränder des Bildschirms. */
@Composable
fun <T> Chips(options: List<Pair<T, String>>, value: T, onChange: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    val side = Gym.side
    Row(
        modifier.bleed(side).horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = side),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((option, label) in options) {
            val chosen = option == value
            Box(
                Modifier.selectable(chosen, null, null, role = Role.RadioButton) { onChange(option) }
                    .padding(vertical = 6.dp)
                    .frame(if (chosen) colors.button else colors.chip, if (chosen) colors.buttonEdge else colors.edge, 18.dp)
                    .heightIn(min = 36.dp)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = Gym.type.label, color = if (chosen) colors.onButton else colors.text, maxLines = 1) }
        }
    }
}

/** Kleine Taste nur aus Text in der Akzentfarbe. */
@Composable
fun TextButton(label: String, onTap: () -> Unit, modifier: Modifier = Modifier, spoken: String? = null, style: TextStyle = Gym.type.button) {
    Box(
        modifier.tap(onTap = onTap).then(if (spoken == null) Modifier else Modifier.semantics { contentDescription = spoken })
            .heightIn(min = 48.dp).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = style, color = Gym.colors.accentText, align = TextAlign.Center) }
}
