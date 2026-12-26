package io.github.paixent.gymtracker.feature.gym

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.gymengine.Music
import io.github.paixent.gymtracker.core.gymengine.PlaceCheck
import io.github.paixent.gymtracker.core.gymengine.SceneEvent
import io.github.paixent.gymtracker.core.gymengine.SceneMode
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.OwnedItem
import io.github.paixent.gymtracker.core.model.Renovation
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.model.nextUpgradePrice
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Ease
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.ScreenTitle
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.bleed
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.stage
import io.github.paixent.gymtracker.core.ui.stageLine
import io.github.paixent.gymtracker.core.ui.tap

@Composable
fun GymScreen(viewModel: GymViewModel = gymViewModel { GymViewModel(it) }) {
    val navigator = LocalNavigator.current
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val music by viewModel.music.collectAsStateWithLifecycle()
    var building by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var shop by rememberSaveable { mutableStateOf<ShopPage?>(null) }
    var page by rememberSaveable { mutableStateOf(ShopPage.RENOVATE) }
    var coins by rememberSaveable { mutableStateOf(false) }
    var selling by rememberSaveable { mutableStateOf(false) }
    var station by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is GymNews.Hint -> navigator.toast(news.text)
                is GymNews.Done -> {
                    shop = null
                    navigator.toast(news.text)
                }
                is GymNews.NewItem -> {
                    shop = null
                    building = true
                    selected = news.id
                    navigator.toast(news.text)
                }
            }
        }
    }
    if (state == null) return
    if (state.running == null) station = null
    val chosen = state.owned(selected)
    fun openShop(at: ShopPage) {
        page = at
        shop = at
    }
    BackHandler(building) {
        building = false
        selected = null
    }

    Column(Modifier.fillMaxSize()) {
        Header(state, if (building) "Umbauen" else state.status(station)) { coins = true }
        Box(Modifier.weight(1f).fillMaxWidth().stage()) {
            val accent = Gym.colors.accentLine.toArgb() and 0xFFFFFF
            GymCanvas(
                viewModel.scene, state.layout, state.style.toRoomStyle(), remember(state.figure, accent) { state.figure.toLook(accent) }, accent, remember(state.running) { state.running?.toTraining() },
                if (music) MUSIC else null, if (building) SceneMode.BUILD else SceneMode.VIEW, chosen?.id,
                Modifier.fillMaxSize().semantics { contentDescription = "Dein Gym mit ${plural(state.gym.items.size, "Gerät", "Geräten")}" },
            ) { event ->
                when (event) {
                    is SceneEvent.Selected -> selected = event.id
                    is SceneEvent.Moved -> viewModel.move(event.id, event.cell, event.rotation)
                    is SceneEvent.ItemTapped -> state.owned(event.id)?.let { if (state.running == null) navigator.toast(it.label) }
                    is SceneEvent.StationChanged -> station = event.exerciseName
                    is SceneEvent.Refused -> navigator.toast(event.reason.textDe)
                }
            }
            if (music && !building) MusicNote(state.speaker, Modifier.align(Alignment.BottomCenter)) { openShop(ShopPage.MUSIC) }
        }
        Column(Modifier.fillMaxWidth().background(Gym.colors.bg).stageLine().padding(start = Gym.side, end = Gym.side, top = if (Gym.compact) 10.dp else 12.dp, bottom = if (Gym.compact) 12.dp else 14.dp)) {
            if (building) BuildPanel(state, chosen, viewModel, { selected = it }, { selling = true }) {
                building = false
                selected = null
            } else {
                GoalRow(state) { goal -> openShop(if (goal.item == null) ShopPage.RENOVATE else ShopPage.EQUIPMENT) }
                ButtonPair {
                    GymButton("Laden", { openShop(page) }, Modifier.weight(1f), accent = true)
                    GymButton("Umbauen", {
                        building = true
                        selected = state.gym.items.find { it.cell == null }?.id
                    }, Modifier.weight(1f))
                }
                if (state.stored > 0) Muted("${plural(state.stored, "Gerät steht", "Geräte stehen")} im Lager.", Modifier.padding(top = 8.dp))
            }
        }
    }
    if (shop != null) ShopSheet(state, page, { page = it }, viewModel) { shop = null }
    if (coins) CoinsSheet(state) { coins = false }
    if (selling && chosen != null) SellSheet(state, chosen, {
        viewModel.sell(chosen.id)
        selling = false
        selected = null
    }) { selling = false }
}

private val MUSIC = Music()

private val PlaceCheck.textDe: String
    get() = when (this) {
        PlaceCheck.OUTSIDE -> "Da ist die Wand"
        PlaceCheck.OCCUPIED -> "Da steht schon etwas"
        PlaceCheck.DOOR -> "Die Tür muss frei bleiben"
        PlaceCheck.BLOCKED_WAY -> "Sonst kommt man nicht mehr an alle Geräte"
        PlaceCheck.OK -> ""
    }

private val OwnedItem.label: String get() = item.nameAt(level) + if (item.upgradable) ", Stufe $level" else ""

private fun GymScreenState.status(station: String?): String = when {
    running != null -> if (station == null) "Dein Männchen trainiert" else "Trainiert: $station"
    style == GymStyle.CLEAN -> "Modern umgebaut"
    renovatedBasics == Renovation.BASIC.size -> "Fertig renoviert"
    else -> "$renovatedBasics von ${Renovation.BASIC.size} Arbeiten renoviert"
}

@Composable
private fun Header(state: GymScreenState, status: String, onCoins: () -> Unit) {
    val balance = state.balance
    val scale = remember { Animatable(1f) }
    var before by remember { mutableStateOf(balance) }
    LaunchedEffect(balance) {
        if (balance == before) return@LaunchedEffect
        before = balance
        scale.snapTo(1.25f)
        scale.animateTo(1f, tween(260, easing = Ease))
    }
    Row(Modifier.fillMaxWidth().padding(start = Gym.side, end = Gym.side, top = if (Gym.compact) 16.dp else 20.dp, bottom = 8.dp), Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            ScreenTitle("Mein Gym")
            Muted(status, maxLines = 1)
        }
        Row(
            Modifier.tap(onTap = onCoins).heightIn(min = 48.dp).clearAndSetSemantics { contentDescription = "${formatNumber(balance)} Coins, Verlauf zeigen" },
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Icon(GymIcon.COIN, size = 26.dp, color = Gym.colors.accentLine)
            Text(formatNumber(balance), Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }, Gym.type.sheetTitle)
        }
    }
}

@Composable
private fun MusicNote(speaker: OwnedItem?, modifier: Modifier, onTap: () -> Unit) {
    val text = if (speaker == null) "Musik läuft, aber hier steht noch keine Box"
    else "${speaker.item.nameAt(speaker.level)} ${if (speaker.level == 3) "spielen" else "spielt"} mit"
    Row(
        modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp).tap(onTap = onTap).frame(Gym.colors.surfaceHigh, Gym.colors.edgeStrong, 24.dp)
            .heightIn(min = 48.dp).padding(start = 10.dp, end = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Icon(GymIcon.MUSIK, size = 18.dp, color = Gym.colors.accentLine)
        Text(text, style = Gym.type.smallStrong, maxLines = 1)
    }
}

@Composable
private fun GoalRow(state: GymScreenState, onTap: (Goal) -> Unit) {
    val goal = state.goal() ?: return
    val colors = Gym.colors
    val share = (state.balance.toFloat() / goal.price).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().tap(shrinkTo = 0.985f) { onTap(goal) }.heightIn(min = 50.dp).padding(bottom = 10.dp), Arrangement.Center) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(goal.name, Modifier.weight(1f), Gym.type.item)
            Muted(state.goalText(goal))
        }
        Spacer(
            Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).drawBehind {
                val corner = CornerRadius(size.height / 2)
                drawRoundRect(colors.surfaceHigh, cornerRadius = corner)
                drawRoundRect(colors.accentLine, size = Size(size.width * share, size.height), cornerRadius = corner)
            },
        )
    }
}

@Composable
private fun BuildPanel(state: GymScreenState, chosen: OwnedItem?, viewModel: GymViewModel, onSelect: (Long) -> Unit, onSell: () -> Unit, onDone: () -> Unit) {
    val colors = Gym.colors
    val side = Gym.side
    Row(Modifier.bleed(side).horizontalScroll(rememberScrollState()).padding(horizontal = side).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        for (owned in state.gym.items.sortedBy { it.cell != null }) {
            val on = owned.id == chosen?.id
            Column(
                Modifier.tap { onSelect(owned.id) }.semantics { selected = on }
                    .frame(colors.surface, if (on) colors.accentLine else colors.edge, width = if (on) 2.dp else 1.dp)
                    .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                Arrangement.Center,
            ) {
                Text(owned.item.nameAt(owned.level), style = Gym.type.label)
                Muted(if (owned.cell == null) "im Lager" else "Stufe ${owned.level}", style = Gym.type.tiny)
            }
        }
    }
    if (chosen == null) {
        Muted(if (state.gym.items.isEmpty()) "Noch leer. Geräte gibt es im Laden." else "Tipp ein Gerät an und zieh es an seinen Platz.", Modifier.padding(bottom = 10.dp))
        GymButton("Fertig", onDone, accent = true, size = ButtonSize.SMALL)
        return
    }
    val placed = chosen.cell != null
    val upgrade = chosen.nextUpgradePrice
    ButtonPair(Modifier.padding(bottom = 8.dp)) {
        if (placed) GymButton("Drehen", { viewModel.rotate(chosen) }, Modifier.weight(1f), size = ButtonSize.SMALL, icon = GymIcon.DREHEN)
        else GymButton("Aufstellen", { viewModel.putUp(chosen) }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        if (upgrade != null) GymButton("Stufe ${chosen.level + 1}", { viewModel.upgrade(chosen) }, Modifier.weight(1f), size = ButtonSize.SMALL) {
            Icon(GymIcon.COIN, size = 22.dp)
            Text(formatNumber(upgrade), style = Gym.type.button)
        } else GymButton(if (chosen.item.upgradable) "Voll ausgebaut" else "Ohne Stufen", {}, Modifier.weight(1f), size = ButtonSize.SMALL, enabled = false)
    }
    ButtonPair {
        GymButton("Verkaufen", onSell, Modifier.weight(1f), size = ButtonSize.SMALL)
        GymButton("Fertig", onDone, Modifier.weight(1f), accent = placed, size = ButtonSize.SMALL)
    }
}
