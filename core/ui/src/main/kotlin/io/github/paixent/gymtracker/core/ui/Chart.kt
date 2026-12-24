package io.github.paixent.gymtracker.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.DatedValue
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.formatDecimal
import io.github.paixent.gymtracker.core.model.shortNameDe
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Achse von [min] bis [max] mit runden Schritten. */
internal class Axis(val min: Double, val max: Double, val step: Double) {
    val ticks: List<Double> = generateSequence(min) { it + step }.takeWhile { it <= max + step / 1000 }.toList()
}

internal fun axisFor(values: List<Double>): Axis {
    val low = values.min()
    val high = values.max()
    val step = niceStep(maxOf((high - low) / 2.6, high * 0.01, 0.5))
    val min = floor(low / step) * step
    return Axis(min, maxOf(min + step, ceil(high / step) * step), step)
}

private fun niceStep(x: Double): Double {
    val power = 10.0.pow(floor(log10(x)))
    val f = x / power
    return power * when {
        f <= 1 -> 1.0
        f <= 2 -> 2.0
        f <= 2.5 -> 2.5
        f <= 5 -> 5.0
        else -> 10.0
    }
}

internal fun axisLabel(value: Double): String = if (value >= 1000) formatDecimal(value / 1000) + "t" else formatDecimal(value)

private val Left = 36.dp
private val Right = 12.dp
private val Top = 26.dp
private val Bottom = 26.dp
private const val NONE = -1

/** Nach dem Loslassen bleibt der abgelesene Wert noch kurz stehen. */
private const val READ_AFTER_MILLIS = 1600L

/**
 * Liniengraph mit Kranktagen. Mit dem Finger lässt sich jeder Punkt ablesen: [onRead] bekommt ihn, null danach. Hoch und
 * runter wischen scrollt weiter die Seite.
 */
@Composable
fun LineChart(
    points: List<DatedValue>,
    sick: List<SickPeriod>,
    from: LocalDate,
    to: LocalDate,
    unit: String,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 226.dp,
    onRead: ((DatedValue?) -> Unit)? = null,
) {
    if (points.isEmpty()) return
    val colors = Gym.colors
    val measurer = rememberTextMeasurer(64)
    val label = Gym.type.tiny.copy(color = colors.muted)
    var read by remember(points) { mutableIntStateOf(NONE) }
    var touching by remember { mutableIntStateOf(0) }
    val report by rememberUpdatedState(onRead)
    LaunchedEffect(read) { report?.invoke(points.getOrNull(read)) }
    LaunchedEffect(touching) {
        if (touching == 0) return@LaunchedEffect
        delay(READ_AFTER_MILLIS)
        read = NONE
    }
    val drawn = remember(points) { Animatable(0f) }
    LaunchedEffect(points) { drawn.animateTo(1f, tween(480, easing = Ease)) }
    val days = maxOf(1L, ChronoUnit.DAYS.between(from, to))

    Spacer(
        modifier.fillMaxWidth().height(height).semantics { contentDescription = description }
            .then(
                if (onRead == null) Modifier else Modifier.pointerInput(points, from, to) {
                    val left = Left.toPx()
                    val width = size.width - left - Right.toPx()
                    val xs = points.map { left + ChronoUnit.DAYS.between(from, it.date) * width / days }
                    fun nearest(x: Float) = xs.indices.minBy { abs(xs[it] - x) }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        read = nearest(down.position.x)
                        touching = 0
                        var sideways = false
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Main).changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed && !sideways || !change.pressed) break
                            val move = change.positionChange()
                            if (abs(move.x) > abs(move.y)) sideways = true
                            if (sideways) change.consume()
                            read = nearest(change.position.x)
                        }
                        touching++
                    }
                },
            )
            .drawWithCache {
                val left = Left.toPx()
                val top = Top.toPx()
                val floor = size.height - Bottom.toPx()
                val width = size.width - left - Right.toPx()
                val axis = axisFor(points.map { it.value })
                fun x(date: LocalDate) = left + ChronoUnit.DAYS.between(from, date) * width / days
                fun y(value: Double) = (top + (axis.max - value) / (axis.max - axis.min) * (floor - top)).toFloat()
                val spots = points.map { Offset(x(it.date), y(it.value)) }
                val line = Path().apply { spots.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                val measure = PathMeasure().apply { setPath(line, false) }
                val part = Path()
                val unitText = measurer.measure(unit, label)
                val ticks = axis.ticks.map { it to measurer.measure(axisLabel(it), label) }
                val months = monthLabels(from, to, ::x, 22.dp.toPx()).map { (at, name) -> at to measurer.measure(name, label) }
                val sickText = measurer.measure("krank", label)
                val ill = sick.filter { it.to >= from && it.from <= to }.map { x(maxOf(it.from, from)).let { a -> a to maxOf(a + 4.dp.toPx(), x(minOf(it.to, to).plusDays(1))) } }
                onDrawBehind {
                    drawText(unitText, topLeft = Offset(0f, 0f))
                    for ((a, b) in ill) {
                        hatch(Offset(a, top - 6.dp.toPx()), Size(b - a, floor - top + 6.dp.toPx()), colors.muted)
                        centered(sickText, (a + b) / 2, 0f)
                    }
                    for ((value, text) in ticks) {
                        val at = y(value)
                        drawLine(colors.line, Offset(left, at), Offset(size.width, at), (if (value == axis.min) 2.dp else 1.dp).toPx())
                        drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width, at - text.size.height / 2f))
                    }
                    for ((at, text) in months) centered(text, at, size.height - text.size.height)
                    part.rewind()
                    measure.getSegment(0f, measure.length * drawn.value, part)
                    drawPath(part, colors.accentEdge, style = Stroke(3.dp.toPx()))
                    val spot = spots[if (read in spots.indices) read else spots.lastIndex]
                    if (read != NONE) drawLine(colors.text, Offset(spot.x, top - 6.dp.toPx()), Offset(spot.x, floor), 1.5.dp.toPx())
                    if (drawn.value == 1f || read != NONE) {
                        drawCircle(colors.bg, 9.5.dp.toPx(), spot)
                        drawCircle(colors.accentEdge, 7.5.dp.toPx(), spot)
                        drawCircle(colors.bg, 2.5.dp.toPx(), spot)
                    }
                }
            },
    )
}

/** Monatsnamen in der Mitte ihres Abschnitts, höchstens sieben und keiner auf zu engem Raum. */
private fun monthLabels(from: LocalDate, to: LocalDate, x: (LocalDate) -> Float, narrow: Float): List<Pair<Float, String>> {
    val months = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(to) }.toList()
    val every = ceil(months.size / 7.0).toInt()
    return months.filterIndexed { i, _ -> i % every == 0 }.mapNotNull { month ->
        val start = x(maxOf(from, month.atDay(1)))
        val end = x(minOf(to, month.plusMonths(1).atDay(1)))
        if (months.size > 1 && end - start < narrow) null else (start + end) / 2 to month.shortNameDe
    }
}

private fun DrawScope.centered(text: TextLayoutResult, x: Float, y: Float) =
    drawText(text, topLeft = Offset((x - text.size.width / 2f).coerceIn(0f, maxOf(0f, size.width - text.size.width)), y))

/** Schräg gestreifte Fläche für Kranktage. */
fun DrawScope.hatch(topLeft: Offset, area: Size, color: Color, alpha: Float = 0.45f) {
    val gap = 7.dp.toPx()
    clipRect(topLeft.x, topLeft.y, topLeft.x + area.width, topLeft.y + area.height) {
        var x = topLeft.x - area.height
        while (x < topLeft.x + area.width) {
            drawLine(color, Offset(x, topLeft.y + area.height), Offset(x + area.height, topLeft.y), 2.dp.toPx(), alpha = alpha)
            x += gap
        }
    }
}
