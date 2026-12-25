package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.DayState

/** Zeichen für einen Tag im Kalender: Hantelscheiben von vorne. Größe und Farbe zeigen beide, wie schwer es war. [AKTIV] ist eine Laufbahn von oben. */
enum class Plate(internal val radius: Float) { LEICHT(10f), MITTEL(14f), SCHWER(18f), RUHETAG(2f), KRANK(10f), AKTIV(11f) }

/** Null für Tage, die noch kommen. */
fun DayState.toPlate(): Plate? = when (this) {
    DayState.LIGHT -> Plate.LEICHT
    DayState.MEDIUM -> Plate.MITTEL
    DayState.HARD -> Plate.SCHWER
    DayState.REST -> Plate.RUHETAG
    DayState.ACTIVE -> Plate.AKTIV
    DayState.SICK -> Plate.KRANK
    DayState.FUTURE -> null
}

/** Ganze Zelle mit 48 dp. */
@Composable
fun PlateCell(plate: Plate, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    Spacer(modifier.size(48.dp).drawBehind { drawPlate(plate, colors, center) })
}

/** Knapp beschnitten, für Legende und Zeilen. */
@Composable
fun PlateMark(plate: Plate, modifier: Modifier = Modifier, scale: Float = 1f) {
    val colors = Gym.colors
    Spacer(modifier.size((2 * plate.radius * scale).dp).drawBehind { drawPlate(plate, colors, center, scale) })
}

fun DrawScope.drawPlate(plate: Plate, colors: GymColors, center: Offset, scale: Float = 1f) {
    val unit = scale * density
    when (plate) {
        Plate.RUHETAG -> drawCircle(colors.lineStrong, 2 * unit, center)
        Plate.KRANK -> {
            drawCircle(colors.muted, 9.25f * unit, center, style = Stroke(1.5f * unit))
            val arm = 4.5f * unit
            drawLine(colors.muted, center.copy(y = center.y - arm), center.copy(y = center.y + arm), 1.75f * unit, StrokeCap.Round)
            drawLine(colors.muted, center.copy(x = center.x - arm), center.copy(x = center.x + arm), 1.75f * unit, StrokeCap.Round)
        }
        Plate.AKTIV -> {
            val track = Size(20 * unit, 12.5f * unit)
            drawRoundRect(colors.level2, Offset(center.x - track.width / 2, center.y - track.height / 2), track, CornerRadius(track.height / 2), Stroke(3 * unit))
        }
        else -> {
            val color = if (plate == Plate.LEICHT) colors.level1 else if (plate == Plate.MITTEL) colors.level2 else colors.level3
            drawCircle(color, plate.radius * unit, center)
            if (plate != Plate.LEICHT) drawCircle(colors.bg, plate.radius * 0.64f * unit, center, alpha = 0.55f, style = Stroke(1.25f * unit))
            drawCircle(colors.bg, (if (plate == Plate.LEICHT) 2.4f else if (plate == Plate.MITTEL) 2.8f else 3.2f) * unit, center)
        }
    }
}

/** Ein Feld je Besuch, der diese Woche geplant ist. */
@Composable
fun GoalBar(done: Int, goal: Int, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        repeat(goal) { i ->
            Spacer(Modifier.weight(1f).height(8.dp).drawBehind { drawRoundRect(if (i < done) colors.accentLine else colors.surfaceHigh, cornerRadius = CornerRadius(4.dp.toPx())) })
        }
    }
}

/** Waagerechter Balken, [share] von 0 bis 1. Liest den Wert erst beim Zeichnen, darf sich also bei jedem Bild ändern. */
@Composable
fun ProgressBar(share: () -> Float, modifier: Modifier = Modifier) {
    val colors = Gym.colors
    Spacer(
        modifier.fillMaxWidth().height(6.dp).drawBehind {
            val radius = CornerRadius(size.height / 2)
            drawRoundRect(colors.surfaceHigh, cornerRadius = radius)
            val width = size.width * share().coerceIn(0f, 1f)
            if (width > 0f) drawRoundRect(colors.accentLine, size = Size(width, size.height), cornerRadius = radius)
        },
    )
}
