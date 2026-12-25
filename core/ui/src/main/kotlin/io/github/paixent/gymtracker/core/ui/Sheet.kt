package io.github.paixent.gymtracker.core.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Blatt von unten. Es liegt im selben Fenster wie die App, deshalb öffnet es ohne Verzögerung. Zeichnen tut es der
 * [SheetHost], egal von wo es geöffnet wird.
 *
 * @param fill Höhe fest auf 92 %, damit das Blatt beim Filtern einer Liste nicht springt.
 * @param scroll false, wenn [content] selbst scrollt, zum Beispiel mit einer LazyColumn.
 */
@Composable
fun GymSheet(
    onClose: () -> Unit,
    title: String,
    sub: String? = null,
    fill: Boolean = false,
    scroll: Boolean = true,
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheets = LocalSheets.current
    val sheet = remember { Sheet() }
    SideEffect { sheet.show(title, sub, fill, scroll, onClose, foot, content) }
    DisposableEffect(sheets) {
        sheets.open += sheet
        onDispose { sheet.closing = true }
    }
}

@Stable
internal class Sheet {
    var title by mutableStateOf("")
    var sub by mutableStateOf<String?>(null)
    var fill by mutableStateOf(false)
    var scroll by mutableStateOf(true)
    var onClose by mutableStateOf({})
    var foot by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
    var content by mutableStateOf<@Composable ColumnScope.() -> Unit>({})
    var closing by mutableStateOf(false)

    fun show(title: String, sub: String?, fill: Boolean, scroll: Boolean, onClose: () -> Unit, foot: (@Composable ColumnScope.() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
        this.title = title
        this.sub = sub
        this.fill = fill
        this.scroll = scroll
        this.onClose = onClose
        this.foot = foot
        this.content = content
    }
}

@Stable
internal class Sheets {
    val open = mutableStateListOf<Sheet>()
    val anyOpen by derivedStateOf { open.any { !it.closing } }
}

internal val LocalSheets = staticCompositionLocalOf<Sheets> { error("SheetHost fehlt") }

private val Leave = CubicBezierEasing(0.4f, 0f, 1f, 1f)
private const val DIM = 0.6f

/** Zeigt [content] und darüber alle Blätter. Genau einmal, ganz außen in der App. */
@Composable
fun SheetHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val sheets = remember { Sheets() }
    CompositionLocalProvider(LocalSheets provides sheets) {
        Box(modifier.fillMaxSize()) {
            // Solange ein Blatt offen ist, liest TalkBack nur das Blatt vor.
            Box(if (sheets.anyOpen) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) { content() }
            for (sheet in sheets.open) key(sheet) { SheetLayer(sheet) { sheets.open -= sheet } }
        }
    }
}

@Composable
private fun SheetLayer(sheet: Sheet, onGone: () -> Unit) {
    val colors = Gym.colors
    val shapes = Gym.shapes
    // Klassisch hat das Blatt auf jedem Handy denselben Rand.
    val side = if (shapes.grouped) Gym.side else 20.dp
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    // 1 = ganz unten außerhalb, 0 = offen.
    val away = remember { Animatable(1f) }
    var height by remember { mutableFloatStateOf(1f) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val back = remember { Animatable(0f) }

    LaunchedEffect(sheet.closing) {
        if (sheet.closing) {
            away.snapTo((away.value + dragged / height).coerceAtMost(1f))
            dragged = 0f
            away.animateTo(1f, tween(170, easing = Leave))
            onGone()
        } else {
            away.animateTo(0f, tween(260, easing = Ease))
        }
    }
    if (!sheet.closing) PredictiveBackHandler { events ->
        try {
            events.collect { back.snapTo(it.progress) }
            sheet.onClose()
        } catch (e: CancellationException) {
            scope.launch { back.animateTo(0f, tween(160, easing = Ease)) }
            throw e
        }
    }

    fun release(velocity: Float) {
        val far = dragged > 110 * density || (dragged > 30 * density && velocity > 600 * density)
        if (far) sheet.onClose() else scope.launch {
            Animatable(dragged).animateTo(0f, tween(160, easing = Ease)) { dragged = value }
        }
    }

    Box(
        Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = DIM * (1f - away.value - dragged / height).coerceIn(0f, 1f)) }
            .then(if (sheet.closing) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { sheet.onClose() } }),
    )
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
        val tallest = maxHeight * 0.92f
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (sheet.fill) Modifier.fillMaxHeight(0.92f) else Modifier.heightIn(max = tallest))
                .onSizeChanged { height = it.height.toFloat().coerceAtLeast(1f) }
                .graphicsLayer { translationY = away.value * size.height + dragged + back.value * 0.08f * size.height }
                .clip(RoundedCornerShape(topStart = shapes.sheet, topEnd = shapes.sheet))
                .drawBehind {
                    drawRect(colors.sheet)
                    if (!shapes.grouped) drawRect(colors.lineStrong, size = size.copy(height = 1.dp.toPx()))
                    else drawRoundRect(colors.lineStrong, Offset((size.width - 36.dp.toPx()) / 2, 7.dp.toPx()), Size(36.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                }
                // Tippen auf das Blatt darf es nicht schließen.
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics {
                    paneTitle = sheet.title
                    dismiss { sheet.onClose(); true }
                },
        ) {
            val drag = rememberDraggableState { dragged = (dragged + it).coerceAtLeast(0f) }
            Row(
                Modifier.fillMaxWidth().draggable(drag, Orientation.Vertical, onDragStopped = { release(it) }).padding(start = side, top = if (shapes.grouped) 20.dp else 14.dp, end = 8.dp),
            ) {
                Column(Modifier.weight(1f).padding(top = 8.dp)) {
                    Text(sheet.title, Modifier.semantics { heading() }, Gym.type.sheetTitle)
                    sheet.sub?.let { Muted(it) }
                }
                if (shapes.grouped) IconButton(GymIcon.KREUZ, "Schließen", { sheet.onClose() }, Modifier.drawBehind { drawCircle(colors.surfaceHigh, 15.dp.toPx()) }, 18.dp, colors.muted)
                else IconButton(GymIcon.KREUZ, "Schließen", { sheet.onClose() })
            }
            val pull = remember(sheet) { PullDown({ dragged }, { dragged = it }, ::release) }
            val foot = sheet.foot
            Column(
                Modifier.weight(1f, fill = sheet.fill).fillMaxWidth().nestedScroll(pull)
                    .then(if (sheet.scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(start = side, top = if (shapes.grouped) 12.dp else 8.dp, end = side)
                    .then(if (foot == null && sheet.scroll) Modifier.navigationBarsPadding() else Modifier)
                    .padding(bottom = if (sheet.scroll) 20.dp else 0.dp),
            ) { OnGround(colors.sheet) { sheet.content(this) } }
            if (foot != null) {
                Column(Modifier.fillMaxWidth().lineAbove(colors.line).padding(side, 12.dp, side, 14.dp).navigationBarsPadding()) { foot() }
            }
        }
    }
}

/** Zieht das Blatt herunter, sobald sein Inhalt schon ganz oben ist. */
private class PullDown(private val get: () -> Float, private val set: (Float) -> Unit, private val release: (Float) -> Unit) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dragged = get()
        if (dragged <= 0f || available.y >= 0f) return Offset.Zero
        val used = available.y.coerceAtLeast(-dragged)
        set(dragged + used)
        return Offset(0f, used)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
        set(get() + available.y)
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (get() <= 0f) return Velocity.Zero
        release(available.y)
        return available
    }
}
