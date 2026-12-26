package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.AppColors
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppStyle
import io.github.paixent.gymtracker.core.model.colors

/** [AppColors] als Farben für Compose. */
@Immutable
data class GymColors(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val line: Color,
    val lineStrong: Color,
    val steel: Color,
    val muted: Color,
    val text: Color,
    val accent: Color,
    val onAccent: Color,
    val accentEdge: Color,
    val accentLine: Color,
    val accentText: Color,
    val accentDim: Color,
    val level1: Color,
    val level2: Color,
    val level3: Color,
    val danger: Color,
    val button: Color,
    val onButton: Color,
    val buttonEdge: Color,
    val thumb: Color,
    val onThumb: Color,
    val track: Color,
    /** Ränder. [Color.Unspecified] im schlichten Stil, [frame] zeichnet dann keinen. */
    val edge: Color,
    val edgeStrong: Color,
    val chip: Color,
    val tile: Color,
    val sheet: Color,
    val onSheet: Color,
    val switchOff: Color,
    val knob: Color,
    val knobOn: Color,
    val tabMark: Color,
    val tabLabel: Color,
)

private fun rgb(color: Int) = Color(color or 0xFF000000.toInt())

fun AppColors.toCompose() = GymColors(
    bg = rgb(bg),
    surface = rgb(surface),
    surfaceHigh = rgb(surfaceHigh),
    line = rgb(line),
    lineStrong = rgb(lineStrong),
    steel = rgb(steel),
    muted = rgb(muted),
    text = rgb(text),
    accent = rgb(accent),
    onAccent = rgb(onAccent),
    accentEdge = rgb(accentEdge),
    accentLine = rgb(accentLine),
    accentText = rgb(accentText),
    accentDim = rgb(accentDim),
    level1 = rgb(level1),
    level2 = rgb(level2),
    level3 = rgb(level3),
    danger = rgb(danger),
    button = rgb(button),
    onButton = rgb(onButton),
    buttonEdge = buttonEdge?.let(::rgb) ?: Color.Unspecified,
    thumb = rgb(thumb),
    onThumb = rgb(onThumb),
    track = rgb(track),
    edge = edge?.let(::rgb) ?: Color.Unspecified,
    edgeStrong = edgeStrong?.let(::rgb) ?: Color.Unspecified,
    chip = chip?.let(::rgb) ?: Color.Transparent,
    tile = rgb(tile),
    sheet = rgb(sheet),
    onSheet = rgb(onSheet),
    switchOff = rgb(switchOff),
    knob = rgb(knob),
    knobOn = rgb(knobOn),
    tabMark = tabMark?.let(::rgb) ?: Color.Transparent,
    tabLabel = rgb(tabLabel),
)

private val LocalColors = compositionLocalOf<GymColors> { error("GymTheme fehlt") }

/** Farbe von Text und Symbolen, die keine eigene angeben. */
val LocalInk = compositionLocalOf<Color> { error("GymTheme fehlt") }

internal val LocalFocusColor = compositionLocalOf<Color> { error("GymTheme fehlt") }

private val LocalCompact = staticCompositionLocalOf { false }

private val LocalType = staticCompositionLocalOf { ClassicType }

/** Dynamisch, weil [frame] die Formen erst beim Zeichnen liest. */
internal val LocalShapes = compositionLocalOf { ClassicShapes }

object Gym {
    val colors: GymColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: GymType @Composable @ReadOnlyComposable get() = LocalType.current
    val shapes: GymShapes @Composable @ReadOnlyComposable get() = LocalShapes.current

    /** Handys mit wenig Höhe bekommen etwas kleinere Tasten und Abstände. */
    val compact: Boolean @Composable @ReadOnlyComposable get() = LocalCompact.current

    /** Abstand zum linken und rechten Rand. */
    val side: Dp @Composable @ReadOnlyComposable get() = LocalShapes.current.run { if (LocalCompact.current) sideCompact else side }
}

private val COMPACT_HEIGHT = 800.dp

/** Breite, geteilt durch die Vergrößerung der Schrift. */
private val NARROW_WIDTH = 300.dp

@Composable
fun GymTheme(design: AppDesign = AppDesign(), content: @Composable () -> Unit) {
    val colors = remember(design) { design.colors().toCompose() }
    val plain = design.style == AppStyle.SCHLICHT
    val narrow = LocalWindowInfo.current.containerDpSize.width / LocalDensity.current.fontScale < NARROW_WIDTH
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalShapes provides if (!plain) ClassicShapes else if (narrow) PlainShapesNarrow else PlainShapes,
        LocalType provides if (!plain) ClassicType else if (narrow) PlainTypeNarrow else PlainType,
        LocalInk provides colors.text,
        LocalFocusColor provides colors.accentLine,
        LocalCompact provides (LocalWindowInfo.current.containerDpSize.height <= COMPACT_HEIGHT),
        LocalTextSelectionColors provides remember(colors) { TextSelectionColors(colors.accentLine, colors.accentLine.copy(alpha = 0.4f)) },
        content = content,
    )
}

/**
 * Für alles auf einer Karte oder in einer Gruppe: Im schlichten Stil ist dort die Karte der Hintergrund, etwa für die
 * Löcher der Hantelscheiben. Klassisch bleibt [GymColors.bg], wie es ist.
 */
@Composable
internal fun OnGround(ground: Color, content: @Composable () -> Unit) {
    val colors = LocalColors.current
    val here = if (LocalShapes.current.grouped) remember(colors, ground) { colors.copy(bg = ground) } else colors
    CompositionLocalProvider(LocalColors provides here, content = content)
}
