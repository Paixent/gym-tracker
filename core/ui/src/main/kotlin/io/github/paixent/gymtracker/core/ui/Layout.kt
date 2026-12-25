package io.github.paixent.gymtracker.core.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** Ragt links und rechts um [by] über den Platz des Elternteils hinaus. */
fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * extra))
    layout(constraints.constrainWidth(placeable.width - 2 * extra), placeable.height) { placeable.place(-extra, 0) }
}

/** Abstände im Inneren eines Bildschirms, auch für Listen mit LazyColumn. */
@Composable
fun screenPadding(): PaddingValues =
    if (Gym.compact) PaddingValues(Gym.side, 16.dp, Gym.side, 20.dp) else PaddingValues(Gym.side, 20.dp, Gym.side, 24.dp)

/** Bildschirm, der als Ganzes scrollt. [foot] bleibt unten stehen. */
@Composable
fun Screen(
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(screenPadding()), content = content)
        if (foot != null) Foot(content = foot)
    }
}

/** Fester Bereich am unteren Rand. */
@Composable
fun Foot(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(if (Gym.compact) PaddingValues(Gym.side, 8.dp, Gym.side, 10.dp) else PaddingValues(Gym.side, 12.dp, Gym.side, 14.dp)),
        content = content,
    )
}

/** Titel eines Bereichs, rechts Platz für Symbole. */
@Composable
fun TabHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().offset(y = (-4).dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        ScreenTitle(title, Modifier.weight(1f))
        Row(Modifier.offset(x = 12.dp), content = actions)
    }
}

/** Zurückpfeil und Titel. */
@Composable
fun BackHeader(title: String, modifier: Modifier = Modifier, onBack: () -> Unit = LocalNavigator.current::back, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().offset(x = (-14).dp, y = (-4).dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(GymIcon.LINKS, "Zurück", onBack, size = 26.dp)
        ScreenTitle(title, Modifier.weight(1f))
        Row(Modifier.offset(x = 26.dp), content = actions)
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, Gym.type.title)

/** Abschnitt mit Abstand nach oben. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, aside: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = Gym.shapes.sectionTop)) {
        SplitRow(Modifier.padding(bottom = Gym.shapes.sectionGap)) {
            SectionTitle(title)
            if (aside != null) Muted(aside)
        }
        content()
    }
}

/** Abgesetzte Fläche für das Wichtigste auf einem Bildschirm. */
@Composable
fun Card(modifier: Modifier = Modifier, onTap: (() -> Unit)? = null, padding: Dp = Gym.shapes.cardPadding, content: @Composable ColumnScope.() -> Unit) {
    val colors = Gym.colors
    Column(
        modifier.fillMaxWidth().then(if (onTap == null) Modifier else Modifier.tap(shrinkTo = 0.985f, onTap = onTap))
            .frame(colors.surface, colors.edge, Gym.shapes.card).padding(padding),
    ) { OnGround(colors.surface) { content() } }
}

/**
 * Hinterlegt lose Inhalte wie einen Kalender oder Graphen im schlichten Stil mit einer Karte. Klassisch stehen sie frei
 * auf dem Grund.
 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = Gym.colors
    val shapes = Gym.shapes
    Column(modifier.fillMaxWidth().then(if (shapes.grouped) Modifier.frame(colors.surface, corner = shapes.card).padding(shapes.rowSide) else Modifier)) {
        OnGround(colors.surface) { content() }
    }
}

/** Titel links, etwas Kleines rechts. */
@Composable
fun SplitRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically, content)

// ---------------------------------------------------------------- Zeilen

/** Liste aus [ListRow]. Klassisch schließt sie mit einer Linie ab, außer ohne [closed], im schlichten Stil ist sie eine gefüllte Gruppe. */
@Composable
fun RowList(modifier: Modifier = Modifier, closed: Boolean = true, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().groupGround(closed)) { OnGround(Gym.colors.surface) { content() } }

/** Leere Zeile mit Linie darüber, für alles, was [ListRow] nicht kann. */
@Composable
fun PlainRow(modifier: Modifier = Modifier, onTap: (() -> Unit)? = null, minHeight: Dp = Gym.shapes.rowHeight, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().rowLine().then(if (onTap == null) Modifier else Modifier.tap(shrinkTo = 0.985f, onTap = onTap))
            .heightIn(min = minHeight).padding(horizontal = Gym.shapes.rowSide, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Titel, darunter klein eine Erklärung, rechts ein Wert oder Schalter. Mit [onTap] zeigt ein Pfeil, dass es weitergeht. */
@Composable
fun ListRow(
    title: String,
    sub: String? = null,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
    arrow: Boolean = onTap != null,
    titleColor: Color = Color.Unspecified,
    minHeight: Dp = Gym.shapes.rowHeight,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) = PlainRow(modifier, onTap, minHeight) {
    leading?.invoke(this)
    TitleAndSub(title, sub, Modifier.weight(1f), titleColor)
    trailing?.invoke(this)
    if (arrow) Icon(GymIcon.RECHTS, Modifier.offset(x = 6.dp), stroke = 2f, color = Gym.colors.steel)
}

@Composable
fun TitleAndSub(title: String, sub: String?, modifier: Modifier = Modifier, titleColor: Color = Color.Unspecified) {
    Column(modifier) {
        Text(title, style = Gym.type.item, color = titleColor)
        if (!sub.isNullOrEmpty()) Muted(sub)
    }
}

/** Zeile zum Auswählen mit Haken an der gewählten. */
@Composable
fun ChoiceRow(title: String, chosen: Boolean, onTap: () -> Unit, sub: String? = null, leading: (@Composable RowScope.() -> Unit)? = null) =
    ListRow(title, sub, onTap = onTap, arrow = false, minHeight = Gym.shapes.choiceHeight, leading = leading) {
        Box { if (chosen) Icon(GymIcon.HAKEN, size = 26.dp, color = Gym.colors.accentText, label = "ausgewählt") }
    }
