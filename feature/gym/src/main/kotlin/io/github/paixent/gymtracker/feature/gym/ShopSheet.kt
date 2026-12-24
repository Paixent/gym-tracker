package io.github.paixent.gymtracker.feature.gym

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.gymengine.FloorKind
import io.github.paixent.gymtracker.core.gymengine.WallKind
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.OwnedItem
import io.github.paixent.gymtracker.core.model.Renovation
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Chips
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.IconButton
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Text

enum class ShopPage(val label: String) {
    RENOVATE("Renovieren"),
    EQUIPMENT("Geräte"),
    MUSIC("Musik"),
    SPACE("Fläche"),
    WALLS("Wände"),
    FLOORS("Boden"),
}

private val PAGES = ShopPage.entries.map { it to it.label }

@Composable
internal fun ShopSheet(state: GymScreenState, page: ShopPage, onPage: (ShopPage) -> Unit, viewModel: GymViewModel, onClose: () -> Unit) {
    GymSheet(onClose, "Laden", "Du hast ${formatNumber(state.balance)} Coins", fill = true, scroll = false) {
        Chips(PAGES, page, onPage, Modifier.padding(bottom = 4.dp))
        // Jede Seite fängt oben an.
        key(page) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
                when (page) {
                    ShopPage.RENOVATE -> Renovations(state, viewModel)
                    ShopPage.EQUIPMENT -> EquipmentPage(state, viewModel)
                    ShopPage.MUSIC -> MusicPage(state, viewModel)
                    ShopPage.SPACE -> SpacePage(state, viewModel)
                    ShopPage.WALLS -> DecorPage(state, viewModel, Decor.WALL)
                    ShopPage.FLOORS -> DecorPage(state, viewModel, Decor.FLOOR)
                }
            }
        }
    }
}

@Composable
private fun Intro(text: String) = Muted(text, Modifier.padding(top = 4.dp, bottom = 10.dp))

@Composable
private fun PriceButton(price: Int, name: String, onBuy: () -> Unit) = GymButton(
    formatNumber(price), onBuy,
    Modifier.widthIn(min = 104.dp).width(IntrinsicSize.Max).semantics { contentDescription = "$name für $price Coins kaufen" },
    icon = GymIcon.COIN, size = ButtonSize.SMALL,
)

/** Haken mit kurzem Wort, statt des Preises. */
@Composable
private fun Have(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(GymIcon.HAKEN, size = 20.dp, color = Gym.colors.accentText)
    Text(text, Modifier.padding(start = 6.dp), Gym.type.smallStrong, Gym.colors.accentText)
}

@Composable
private fun JobRow(state: GymScreenState, job: Renovation, viewModel: GymViewModel) = ListRow(job.nameDe, job.textDe) {
    if (job in state.gym.renovated) Have("Erledigt") else PriceButton(job.price, job.nameDe) { viewModel.renovate(job) }
}

@Composable
private fun ColumnScope.Renovations(state: GymScreenState, viewModel: GymViewModel) {
    Intro("Dein Gym fängt als räudiger Keller an. Jede Arbeit macht ein Stück davon ordentlich.")
    RowList { for (job in Renovation.entries.sortedBy { it in state.gym.renovated }) key(job) { JobRow(state, job, viewModel) } }
}

@Composable
private fun EquipmentPage(state: GymScreenState, viewModel: GymViewModel) = RowList {
    for (item in GymItem.entries) if (item != GymItem.MUSIKANLAGE) {
        val goal = state.gym.savingsGoal == item
        val count = state.gym.items.count { it.item == item }
        val sub = if (goal) "Dein Sparziel" else if (count > 0) "$count vorhanden" else if (item.upgradable) "Ausbaubar bis Stufe ${item.maxLevel}" else "Zum Hinstellen"
        ListRow(item.nameDe, sub) {
            IconButton(
                GymIcon.ZIEL, if (goal) "${item.nameDe} nicht mehr als Sparziel" else "${item.nameDe} als Sparziel", { viewModel.toggleGoal(item) },
                color = if (goal) Gym.colors.accentText else Gym.colors.muted,
            )
            PriceButton(item.price, item.nameDe) { viewModel.buyItem(item) }
        }
    }
}

@Composable
private fun ColumnScope.MusicPage(state: GymScreenState, viewModel: GymViewModel) {
    Intro("Hörst du beim Training Musik, zum Beispiel über Spotify, spielt die Anlage im Gym sichtbar mit.")
    val speaker = state.speaker
    val level = speaker?.level ?: 0
    val item = GymItem.MUSIKANLAGE
    RowList {
        for (stage in 1..item.maxLevel) {
            val name = item.nameAt(stage)
            val price = if (stage == 1) item.price else item.upgradePrice(stage)
            ListRow(name, if (stage == level) "Steht in deinem Gym" else null) {
                when {
                    stage == level -> Have("Aufgebaut")
                    stage < level -> Have("Ersetzt")
                    stage == level + 1 -> PriceButton(price, name) { if (speaker == null) viewModel.buyItem(item) else viewModel.upgrade(speaker) }
                    else -> Price(price)
                }
            }
        }
    }
}

@Composable
private fun Price(price: Int) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(GymIcon.COIN, size = 18.dp, color = Gym.colors.muted)
    Muted(formatNumber(price), Modifier.padding(start = 4.dp))
}

@Composable
private fun ColumnScope.SpacePage(state: GymScreenState, viewModel: GymViewModel) {
    val level = state.gym.floorLevel
    Text(floorText(level), Modifier.padding(top = 8.dp), Gym.type.number)
    Muted("Deine Fläche jetzt, Stufe $level von $LAST_FLOOR", Modifier.padding(bottom = 14.dp), Gym.type.body)
    val price = GameRules().floorPrices.getOrNull(level)
    if (price == null) Muted("Größer geht es nicht.", style = Gym.type.body)
    else RowList { ListRow(floorText(level + 1), "Stufe ${level + 1}") { PriceButton(price, "Mehr Fläche") { viewModel.buyFloor() } } }
}

private class Pattern(val id: String, val nameDe: String, val price: Int, val colors: List<Int>)

private fun patterns(decor: Decor, clean: Boolean) =
    if (decor == Decor.WALL) WallKind.entries.map { Pattern(it.id, it.nameDe, it.price, if (clean) it.cleanColors else it.kellerColors) }
    else FloorKind.entries.map { Pattern(it.id, it.nameDe, it.price, if (clean) it.cleanColors else it.kellerColors) }

@Composable
private fun ColumnScope.DecorPage(state: GymScreenState, viewModel: GymViewModel, decor: Decor) {
    if (decor.needs !in state.gym.renovated) {
        Intro("${decor.brokenDe} Erst renovieren, dann aussuchen.")
        RowList { JobRow(state, decor.needs, viewModel) }
        return
    }
    val used = if (decor == Decor.WALL) state.gym.wallId else state.gym.floorId
    RowList {
        for (pattern in patterns(decor, state.style == GymStyle.CLEAN)) {
            val use = { viewModel.useDecor(decor, pattern.id, pattern.price) }
            ListRow(pattern.nameDe, leading = { Swatch(pattern.colors, 48.dp) }) {
                when {
                    used == pattern.id -> Text("Benutzt", style = Gym.type.small, color = Gym.colors.accentText)
                    pattern.price == 0 || "${decor.prefix}:${pattern.id}" in state.gym.ownedDecor ->
                        GymButton("Nehmen", use, Modifier.width(IntrinsicSize.Max).widthIn(min = 104.dp), size = ButtonSize.SMALL)
                    else -> PriceButton(pattern.price, pattern.nameDe, use)
                }
            }
        }
    }
}

@Composable
private fun Swatch(colors: List<Int>, size: Dp) = Row(Modifier.size(size)) {
    for (color in colors) Spacer(Modifier.weight(1f).fillMaxHeight().background(Color(color or 0xFF000000.toInt())))
}

// ---------------------------------------------------------------- Kleine Blätter

@Composable
internal fun SellSheet(state: GymScreenState, owned: OwnedItem, onSell: () -> Unit, onClose: () -> Unit) {
    GymSheet(onClose, "Verkaufen?", foot = {
        ButtonPair {
            GymButton("Behalten", onClose, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Verkaufen", onSell, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) {
        Text("Du bekommst die vollen ${formatNumber(state.ledger.saleValue(owned))} Coins für ${owned.item.nameAt(owned.level)} zurück${if (owned.level > 1) ", auch für die Ausbaustufen" else ""}.")
    }
}

/** So viele Buchungen zeigt das Blatt, mehr liest niemand. */
private const val SHOWN_ENTRIES = 40

@Composable
internal fun CoinsSheet(state: GymScreenState, onClose: () -> Unit) {
    GymSheet(onClose, "Coins", "${formatNumber(state.balance)} auf dem Konto") {
        RowList {
            for (entry in state.coins.take(SHOWN_ENTRIES)) ListRow(entry.textIn(state.gym), formatDay(entry.date), minHeight = 56.dp) {
                val sign = if (entry.amount > 0) "+" else "−"
                Text(sign + formatNumber(kotlin.math.abs(entry.amount)), style = Gym.type.number, color = if (entry.amount < 0) Gym.colors.muted else Gym.colors.text)
            }
        }
    }
}
