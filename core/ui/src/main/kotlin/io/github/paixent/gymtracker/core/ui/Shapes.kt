package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Formen und Abstände eines Stils. Bildschirme nehmen [Gym.shapes] und fragen nie, welcher Stil gerade gilt. */
@Immutable
data class GymShapes(
    /** Listen stehen als gefüllte Gruppe auf dem Grund statt zwischen Linien. */
    val grouped: Boolean,
    /** Tasten, Eingabefelder und alles, was [frame] ohne eigene Ecke zeichnet. */
    val control: Dp,
    /** Das gewählte Feld in einer Reihe von Möglichkeiten. */
    val segment: Dp,
    val stepper: Dp,
    val card: Dp,
    /** Eine hervorgehobene Zeile. */
    val row: Dp,
    /** Kleine und größere Bilder. */
    val picture: Dp,
    val pictureLarge: Dp,
    val sheet: Dp,
    val toast: Dp,
    val side: Dp,
    val sideCompact: Dp,
    val cardPadding: Dp,
    /** Abstand der Zeilen zum Rand ihrer Gruppe. */
    val rowSide: Dp,
    val rowHeight: Dp,
    val choiceHeight: Dp,
    /** Luft über und unter dem Inhalt hoher Zeilen, damit lange Namen die Linien nicht berühren. */
    val rowAir: Dp,
    val sectionTop: Dp,
    val sectionGap: Dp,
    /** Kleinster Platz für die Zahl zwischen Minus und Plus. */
    val stepperValue: Dp,
    /** Das Männchen in den Einstellungen. */
    val figure: Dp,
    /** Abstand zwischen einem [Panel] und den Tasten, die dazu gehören. Klassisch steckt er schon im Inhalt. */
    val panelGap: Dp,
    /** Wenig Platz und große Schrift: was sonst neben einem Namen steht, kommt darunter. */
    val stacked: Boolean = false,
)

internal val ClassicShapes = GymShapes(
    grouped = false,
    control = 8.dp,
    segment = 6.dp,
    stepper = 8.dp,
    card = 12.dp,
    row = 10.dp,
    picture = 6.dp,
    pictureLarge = 8.dp,
    sheet = 16.dp,
    toast = 8.dp,
    side = 20.dp,
    sideCompact = 18.dp,
    cardPadding = 16.dp,
    rowSide = 0.dp,
    rowHeight = 64.dp,
    choiceHeight = 58.dp,
    rowAir = 0.dp,
    sectionTop = 28.dp,
    sectionGap = 8.dp,
    stepperValue = 56.dp,
    figure = 8.dp,
    panelGap = 0.dp,
)

internal val PlainShapes = GymShapes(
    grouped = true,
    control = 13.dp,
    segment = 10.dp,
    stepper = 24.dp,
    card = 18.dp,
    row = 14.dp,
    picture = 10.dp,
    pictureLarge = 14.dp,
    sheet = 24.dp,
    toast = 20.dp,
    side = 18.dp,
    sideCompact = 16.dp,
    cardPadding = 18.dp,
    rowSide = 16.dp,
    rowHeight = 58.dp,
    choiceHeight = 54.dp,
    rowAir = 8.dp,
    sectionTop = 32.dp,
    sectionGap = 10.dp,
    stepperValue = 46.dp,
    figure = 18.dp,
    panelGap = 12.dp,
)

internal val PlainShapesNarrow = PlainShapes.copy(cardPadding = 14.dp, rowSide = 13.dp, stepperValue = 44.dp, stacked = true)

/** Linie über einer Zeile, im schlichten Stil eingerückt wie der Text darin. */
@Composable
fun Modifier.rowLine(): Modifier {
    val line = Gym.colors.line
    if (!Gym.shapes.grouped) return lineAbove(line)
    val side = Gym.shapes.rowSide
    return drawBehind { drawRect(line, Offset(side.toPx(), 0f), Size(size.width - 2 * side.toPx(), 1.dp.toPx())) }
}

/**
 * Bühne für etwas Gezeichnetes, das sonst bis an die Ränder reicht, etwa das Gym oder die Karte. Im schlichten Stil eine
 * runde Karte, klassisch auf Wunsch zwischen zwei [lines].
 */
@Composable
fun Modifier.stage(lines: Boolean = false): Modifier {
    val colors = Gym.colors
    if (Gym.shapes.grouped) return padding(horizontal = Gym.side).clip(RoundedCornerShape(Gym.shapes.card)).background(colors.surface)
    return if (lines) lineAbove(colors.line).lineBelow(colors.line).padding(vertical = 1.dp) else this
}

/** Linie unter einer [stage]. Der schlichte Stil braucht keine, dort endet die Bühne mit ihrer eigenen Rundung. */
@Composable
fun Modifier.stageLine(): Modifier = if (Gym.shapes.grouped) this else lineAbove(Gym.colors.line)

/** Grund einer ganzen Liste. Die Linie der ersten Zeile fällt weg, denn dort endet schon die Fläche. */
@Composable
internal fun Modifier.groupGround(closed: Boolean): Modifier {
    val colors = Gym.colors
    if (!Gym.shapes.grouped) return if (closed) lineBelow(colors.line) else this
    return frame(colors.surface, corner = Gym.shapes.card).drawWithContent {
        clipRect(-size.width, 1.dp.toPx(), 2 * size.width, 2 * size.height) { this@drawWithContent.drawContent() }
    }
}

/**
 * Zeile einer langen Liste aus einer LazyColumn, in der es keine [RowList] geben kann. Zusammen sehen die Zeilen im
 * schlichten Stil aus wie eine Gruppe, klassisch stehen sie zwischen Linien.
 */
@Composable
fun Modifier.lazyRow(first: Boolean, last: Boolean): Modifier {
    if (!Gym.shapes.grouped) return rowLine()
    val fill = Gym.colors.surface
    val corner = Gym.shapes.card
    val ground = if (!first && !last) drawBehind { drawRect(fill) } else drawBehind {
        val round = CornerRadius(corner.toPx())
        val top = if (first) round else CornerRadius.Zero
        val bottom = if (last) round else CornerRadius.Zero
        drawPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, top, top, bottom, bottom)) }, fill)
    }
    return if (first) ground else ground.rowLine()
}
