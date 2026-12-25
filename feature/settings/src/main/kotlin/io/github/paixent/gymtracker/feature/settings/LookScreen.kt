package io.github.paixent.gymtracker.feature.settings

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppStyle
import io.github.paixent.gymtracker.core.model.ColorMix
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.Renovation
import io.github.paixent.gymtracker.core.model.colorMix
import io.github.paixent.gymtracker.core.model.colors
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymColors
import io.github.paixent.gymtracker.core.ui.GymField
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymTheme
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.LocalDesign
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Plate
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.SectionTitle
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.Swatches
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.drawPlate
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.toCompose
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal const val OPAQUE = 0xFF000000.toInt()

private val COLORS = listOf(
    "Moos" to 0x364F29, "Stahlblau" to 0x29414F, "Violett" to 0x43345A, "Ochsenblut" to 0x572018,
    "Rost" to 0x74391F, "Senf" to 0x6E5A1C, "Knochen" to 0xC9C6AE,
)

/** Kräftigere Farben. Im schlichten Stil steht die Farbe nur auf kleinen Stellen und darf dort leuchten. */
private val BRIGHT_COLORS = listOf(
    "Blatt" to 0x3E8E4E, "Türkis" to 0x178A8A, "Himmel" to 0x2F74D0, "Lila" to 0x7A5CC8,
    "Beere" to 0xB8437A, "Koralle" to 0xD0503C, "Orange" to 0xC9762B,
)

internal fun colorName(color: Int): String = (COLORS + BRIGHT_COLORS).find { it.second == color }?.first ?: "Eigene Farbe"

internal val AppBackground.nameDe: String
    get() = when (this) {
        AppBackground.DUNKEL -> "Dunkel"
        AppBackground.SCHWARZ -> "Schwarz"
        AppBackground.HELL -> "Hell"
    }

internal val AppStyle.nameDe: String
    get() = when (this) {
        AppStyle.KLASSISCH -> "Klassisch"
        AppStyle.SCHLICHT -> "Schlicht"
    }

private val CLASSIC_PRESETS = listOf(
    "Schwarz-Grün" to AppDesign(0x364F29, AppBackground.DUNKEL),
    "Schwarz-Blau" to AppDesign(0x29414F, AppBackground.DUNKEL),
    "Schwarz-Rot" to AppDesign(0x572018, AppBackground.DUNKEL),
    "Hell" to AppDesign(0x364F29, AppBackground.HELL),
)

private val PLAIN_PRESETS = listOf(
    "Papier" to AppDesign(0x3E8E4E, AppBackground.HELL, AppStyle.SCHLICHT),
    "Wolke" to AppDesign(0x2F74D0, AppBackground.HELL, AppStyle.SCHLICHT),
    "Schiefer" to AppDesign(0x3E8E4E, AppBackground.DUNKEL, AppStyle.SCHLICHT),
    "Nacht" to AppDesign(0xC9762B, AppBackground.SCHWARZ, AppStyle.SCHLICHT),
)

class LookViewModel(services: AppServices) : ViewModel() {
    class State(val style: GymStyle, val modernBought: Boolean)

    private val gym = services.data.gym

    val state: StateFlow<State?> = combine(services.data.settings.settings, gym.observe()) { settings, gym -> State(settings.gymStyle, Renovation.CLEAN in gym.renovated) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setStyle(style: GymStyle) {
        viewModelScope.launch { gym.setStyle(style) }
    }
}

@Composable
fun LookScreen(viewModel: LookViewModel = gymViewModel { LookViewModel(it) }) {
    val control = LocalDesign.current
    val navigator = LocalNavigator.current
    val design = control.design
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val own = (COLORS + BRIGHT_COLORS).none { it.second == design.color }
    var mixing by rememberSaveable { mutableStateOf(own) }
    Screen {
        BackHeader("Aussehen")
        Column(Modifier.padding(top = 12.dp)) {
            SectionTitle("Stil", Modifier.padding(bottom = Gym.shapes.sectionGap))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (style in AppStyle.entries) StylePreview(design.copy(style = style), style == design.style) { control.change(control.design.copy(style = style)) }
            }
            Muted(
                if (design.style == AppStyle.KLASSISCH) "Feine Linien und deine Farbe auf jeder Haupttaste." else "Ruhige Flächen ohne Rahmen, deine Farbe nur dort, wo es zählt.",
                Modifier.padding(top = 10.dp),
            )
        }
        Section("Fertige Designs") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (presets in listOf(CLASSIC_PRESETS, PLAIN_PRESETS)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((name, preset) in presets) Choice(name, preset == design, { control.change(preset) }, 112) { colors -> preview(colors, preset.style) }.invoke(this, preset)
                }
            }
        }
        Section("Farbe", aside = colorName(design.color)) {
            for (colors in listOf(COLORS, BRIGHT_COLORS)) Swatches(colors, design.color) { color ->
                mixing = false
                control.change(design.copy(color = color))
            }
            GymButton("Eigene Farbe", { mixing = !mixing }, Modifier.padding(top = 8.dp), size = ButtonSize.SMALL) { Icon(if (mixing) GymIcon.HOCH else GymIcon.RUNTER, size = 22.dp) }
            if (mixing) Mixer(design.color) { control.preview(control.design.copy(color = it)) }
        }
        Section("Hintergrund") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (background in AppBackground.entries) {
                    val look = design.copy(background = background)
                    Choice(background.nameDe, background == design.background, { control.change(look) }, 88) { colors -> smallPreview(colors, look.style) }.invoke(this, look)
                }
            }
        }
        if (state != null) Section("Gym-Stil") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StyleChoice("Keller", state.style == GymStyle.KELLER, DrawScope::cellar) { viewModel.setStyle(GymStyle.KELLER) }
                StyleChoice("Modern", state.style == GymStyle.CLEAN, DrawScope::modern) {
                    if (state.modernBought) viewModel.setStyle(GymStyle.CLEAN) else navigator.toast("Erst im Laden „Modern umbauen“ kaufen")
                }
            }
            if (!state.modernBought) Muted("Modern schaltest du im Laden mit „Modern umbauen“ frei.", Modifier.padding(top = 8.dp))
        }
    }
}

/** Kleines Bild der App in anderen Farben mit Namen darunter. */
private fun Choice(name: String, chosen: Boolean, onTap: () -> Unit, height: Int, draw: DrawScope.(GymColors) -> Unit): @Composable RowScope.(AppDesign) -> Unit = { design ->
    val colors = remember(design) { design.colors().toCompose() }
    PictureChoice(name, chosen, onTap, height) { draw(colors) }
}

@Composable
private fun RowScope.StyleChoice(name: String, chosen: Boolean, draw: DrawScope.() -> Unit, onTap: () -> Unit) = PictureChoice(name, chosen, onTap, 88, draw)

@Composable
private fun RowScope.PictureChoice(name: String, chosen: Boolean, onTap: () -> Unit, height: Int, draw: DrawScope.() -> Unit) {
    val colors = Gym.colors
    Column(Modifier.weight(1f).selectable(chosen, null, null, role = Role.RadioButton, onClick = onTap)) {
        Spacer(
            Modifier.fillMaxWidth().height(height.dp)
                .frame(colors.surface, if (chosen) colors.accentLine else colors.edge, width = if (chosen) 2.dp else 1.dp)
                .padding(5.dp).drawBehind { clipRect { draw() } },
        )
        Text(name, Modifier.fillMaxWidth().padding(top = 5.dp), Gym.type.tinyStrong, if (chosen) colors.text else colors.muted, TextAlign.Center)
    }
}

private fun DrawScope.bar(color: Color, y: Float, share: Float, height: Float, inset: Float = 7f) =
    drawRoundRect(color, Offset(inset.dp.toPx(), y.dp.toPx()), Size((size.width - 2 * inset.dp.toPx()) * share, height.dp.toPx()), CornerRadius(minOf(height / 2, 4f).dp.toPx()))

private fun DrawScope.ground(colors: GymColors, plain: Boolean) = drawRoundRect(colors.bg, cornerRadius = CornerRadius((if (plain) 8 else 5).dp.toPx()))

/** Karte über fast die ganze Breite, klassisch mit Rand. */
private fun DrawScope.card(colors: GymColors, y: Float, height: Float, corner: Float) {
    val topLeft = Offset(6.dp.toPx(), y.dp.toPx())
    val area = Size(size.width - 12.dp.toPx(), height.dp.toPx())
    drawRoundRect(colors.surface, topLeft, area, CornerRadius(corner.dp.toPx()))
    if (colors.edge != Color.Unspecified) drawRoundRect(colors.edge, topLeft, area, CornerRadius(corner.dp.toPx()), Stroke(1.dp.toPx()))
}

private fun DrawScope.plates(colors: GymColors, x: Float, y: Float) {
    var at = x.dp.toPx()
    val scale = minOf(0.4f, (size.width / density - 2 * x - 6) / 84)
    for (plate in listOf(Plate.SCHWER to 18f, Plate.MITTEL to 14f, Plate.LEICHT to 10f)) {
        val radius = plate.second * scale * density
        drawPlate(plate.first, colors, Offset(at + radius, y.dp.toPx()), scale)
        at += 2 * radius + 3.dp.toPx()
    }
}

private fun DrawScope.preview(colors: GymColors, style: AppStyle) {
    if (style == AppStyle.SCHLICHT) {
        ground(colors, plain = true)
        bar(colors.text, 8f, 0.6f, 7f, 8f)
        card(colors, 21f, 48f, 7f)
        plates(colors.copy(bg = colors.surface), 11f, 34f)
        bar(colors.accentLine, 48f, 0.8f, 4f, 11f)
        bar(colors.steel, 57f, 0.6f, 3f, 11f)
        card(colors.copy(surface = colors.button), 76f, 17f, 6f)
        return
    }
    ground(colors, plain = false)
    bar(colors.text, 8f, 0.7f, 8f)
    plates(colors, 7f, 32f)
    bar(colors.accentLine, 46f, 0.8f, 4f)
    bar(colors.steel, 55f, 1f, 3f)
    bar(colors.steel, 62f, 0.6f, 3f)
    bar(colors.accent, 76f, 1f, 17f)
}

private fun DrawScope.smallPreview(colors: GymColors, style: AppStyle) {
    val plain = style == AppStyle.SCHLICHT
    ground(colors, plain)
    if (plain) card(colors, 6f, 40f, 7f)
    val inset = if (plain) 12f else 7f
    bar(colors.text, if (plain) 13f else 8f, 0.55f, 7f, inset)
    bar(colors.accentLine, if (plain) 27f else 25f, 0.8f, 4f, inset)
    bar(colors.steel, if (plain) 36f else 35f, 0.64f, 3f, inset)
}

/** Ein kleiner Ausschnitt der App im echten Theme, also mit Schrift und Formen des Stils. */
@Composable
private fun RowScope.StylePreview(design: AppDesign, chosen: Boolean, onTap: () -> Unit) {
    val outside = Gym.colors
    val shapes = Gym.shapes
    Column(Modifier.weight(1f).selectable(chosen, null, null, role = Role.RadioButton, onClick = onTap)) {
        Box(
            Modifier.fillMaxWidth().frame(outside.surface, if (chosen) outside.accentLine else outside.edge, shapes.card, if (chosen) 2.dp else 1.dp)
                .padding(5.dp).clearAndSetSemantics { },
        ) { GymTheme(design) { StyleSample() } }
        Text(design.style.nameDe, Modifier.fillMaxWidth().padding(top = 8.dp), Gym.type.label, if (chosen) outside.text else outside.muted, TextAlign.Center)
    }
}

@Composable
private fun StyleSample() {
    val colors = Gym.colors
    val shapes = Gym.shapes
    // Die Vorschau zeigt Formen, sie muss nicht mit der Schrift des Handys wachsen.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density)) {
        Column(Modifier.fillMaxWidth().frame(colors.bg, corner = shapes.card - 4.dp).padding(10.dp), Arrangement.spacedBy(8.dp)) {
            Text("Heute", style = Gym.type.section, maxLines = 1)
            Column(Modifier.fillMaxWidth().frame(colors.surface, colors.edge, shapes.card * 0.6f).padding(9.dp), Arrangement.spacedBy(7.dp)) {
                SplitRow {
                    Text("Torso", style = Gym.type.smallStrong, maxLines = 1)
                    Spacer(Modifier.size(15.dp).drawBehind { drawPlate(Plate.MITTEL, if (shapes.grouped) colors.copy(bg = colors.surface) else colors, center, 0.5f) })
                }
                Spacer(
                    Modifier.fillMaxWidth().height(5.dp).drawBehind {
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(colors.surfaceHigh, cornerRadius = round)
                        drawRoundRect(colors.accentLine, size = Size(size.width * 0.65f, size.height), cornerRadius = round)
                    },
                )
            }
            Box(Modifier.fillMaxWidth().height(28.dp).frame(colors.button, colors.buttonEdge, shapes.control * 0.7f), Alignment.Center) {
                Text("Los", style = Gym.type.tinyStrong, color = colors.onButton, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- Räume, gezeichnet auf 171 × 86

private fun DrawScope.room(draw: DrawScope.() -> Unit) {
    val factor = maxOf(size.width / 171, size.height / 86)
    translate((size.width - 171 * factor) / 2, (size.height - 86 * factor) / 2) { scale(factor, Offset.Zero, draw) }
}

private fun DrawScope.block(color: Long, x: Float, y: Float, width: Float, height: Float) = drawRect(Color(color), Offset(x, y), Size(width, height))

private val BRICKS = longArrayOf(0xFF33302A, 0xFF2C2A25, 0xFF383429, 0xFF27251F, 0xFF302E28, 0xFF2A2B24, 0xFF3B362C, 0xFF252420, 0xFF312F27)

private fun DrawScope.cellar() = room {
    block(0xFF181713, 0f, 0f, 171f, 86f)
    for (row in 0 until 8) for (column in -1 until 9)
        block(BRICKS[(row * 7 + column * 13 + 40) % 9], column * 22 + row % 2 * 11 + 0.7f, row * 8 + 0.7f, 20.6f, 6.6f)
    block(0xFF59615B, 0f, 6.5f, 171f, 5f)
    block(0xFF3A403B, 32f, 5f, 4f, 8f)
    block(0xFF3A403B, 120f, 5f, 4f, 8f)
    block(0xFF0B0C0B, 0f, 64f, 171f, 22f)
    block(0xFF0B0C0B, 47f, 0f, 2f, 20f)
    shape(Color(0xFF0B0C0B), 42f, 20f, 54f, 20f, 58f, 27f, 38f, 27f)
    shape(Color(0x24FFE9B0), 40f, 27f, 56f, 27f, 82f, 64f, 14f, 64f)
    rack(0xFF6F7871, 0xFF111311, 0xFFBFC6BF)
}

private fun DrawScope.modern() = room {
    block(0xFFDDE1DE, 0f, 0f, 171f, 86f)
    block(0xFFEEF2F0, 12f, 12f, 48f, 36f)
    drawRect(Color(0xFFB5BCB8), Offset(12f, 12f), Size(48f, 36f), style = Stroke(2f))
    block(0xFFB3BAB6, 0f, 64f, 171f, 22f)
    block(0xFFF6F8F7, 0f, 60f, 171f, 4f)
    rack(0xFF8B9590, 0xFF3B4340, 0xFF6A736E)
}

private fun DrawScope.shape(color: Color, vararg points: Float) = drawPath(
    Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    },
    color,
)

private fun DrawScope.rack(steel: Long, plate: Long, bar: Long) {
    block(steel, 94f, 22f, 4f, 50f)
    block(steel, 130f, 22f, 4f, 50f)
    block(steel, 90f, 70f, 12f, 4f)
    block(steel, 126f, 70f, 12f, 4f)
    block(bar, 78f, 34.75f, 72f, 2.5f)
    block(plate, 84f, 24f, 5f, 24f)
    block(plate, 139f, 24f, 5f, 24f)
    block(plate, 79f, 28f, 4f, 16f)
    block(plate, 145f, 28f, 4f, 16f)
}

// ---------------------------------------------------------------- Farben

private enum class Knob(val label: String, val ends: String, val max: Int) {
    HUE("Farbton", "", 360),
    STRENGTH("Kraft", "schlicht bis kräftig", 100),
    LIGHTNESS("Helligkeit", "dunkel bis hell", 100),
    ;

    fun of(mix: ColorMix) = when (this) {
        HUE -> mix.hue
        STRENGTH -> mix.strength
        LIGHTNESS -> mix.lightness
    }

    fun set(mix: ColorMix, value: Int) = when (this) {
        HUE -> mix.copy(hue = value)
        STRENGTH -> mix.copy(strength = value)
        LIGHTNESS -> mix.copy(lightness = value)
    }

    /** Farben der Schiene. Beim Farbton nie zu blass, sonst sähe man keinen Unterschied. */
    fun track(mix: ColorMix): List<Color> {
        val base = if (this == HUE) mix.copy(lightness = mix.lightness.coerceIn(35, 75), strength = maxOf(35, mix.strength)) else mix
        val steps = if (this == HUE) 12 else 6
        return List(steps + 1) { Color(set(base, it * max / steps).color or OPAQUE) }
    }
}

private fun hex(color: Int) = "#%06X".format(Locale.ROOT, color)

@Composable
private fun Mixer(color: Int, onChange: (Int) -> Unit) {
    var mix by remember { mutableStateOf(colorMix(color)) }
    if (mix.color != color) mix = colorMix(color, mix)
    fun set(new: ColorMix) {
        mix = new
        onChange(new.color)
    }
    for (knob in Knob.entries) {
        SplitRow(Modifier.padding(top = 12.dp)) {
            Muted(knob.label)
            Muted(knob.ends)
        }
        ColorSlider(knob.of(mix), knob.max, knob.label, remember(mix) { knob.track(mix) }) { set(knob.set(mix, it)) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(14.dp), Alignment.Bottom) {
        Spacer(Modifier.width(64.dp).height(48.dp).frame(Color(color or OPAQUE), Gym.colors.lineStrong))
        GymField(
            hex(color), { text -> text.trim().removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)?.let { if (it != color) onChange(it) } }, "Farbcode",
            Modifier.weight(1f), maxLength = 7,
            keyboard = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
    }
}

@Composable
private fun ColorSlider(value: Int, max: Int, label: String, track: List<Color>, onChange: (Int) -> Unit) {
    val colors = Gym.colors
    val change by rememberUpdatedState(onChange)
    Spacer(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..max.toFloat())
                setProgress { change(it.toInt().coerceIn(0, max)); true }
            }
            .pointerInput(max) {
                val knob = 14.dp.toPx()
                fun set(x: Float) = change(((x - knob) / (size.width - 2 * knob) * max).toInt().coerceIn(0, max))
                detectHorizontalDragGestures(onDragStart = { set(it.x) }) { pointer, _ ->
                    pointer.consume()
                    set(pointer.position.x)
                }
            }
            .pointerInput(max) {
                val knob = 14.dp.toPx()
                detectTapGestures { change(((it.x - knob) / (size.width - 2 * knob) * max).toInt().coerceIn(0, max)) }
            }
            .drawBehind {
                val height = 14.dp.toPx()
                drawRoundRect(Brush.horizontalGradient(track), Offset(0f, (size.height - height) / 2), Size(size.width, height), CornerRadius(height / 2))
                val radius = 14.dp.toPx()
                val at = Offset(radius + (size.width - 2 * radius) * value / max, size.height / 2)
                drawCircle(colors.steel, radius + 1.dp.toPx(), at)
                drawCircle(colors.bg, radius, at)
                drawCircle(colors.text, radius - 3.dp.toPx(), at)
            },
    )
}
