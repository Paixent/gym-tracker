package io.github.paixent.gymtracker.feature.gym

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.data.PurchaseResult
import io.github.paixent.gymtracker.core.gymengine.Cell
import io.github.paixent.gymtracker.core.gymengine.FloorKind
import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.WallKind
import io.github.paixent.gymtracker.core.gymengine.findPlace
import io.github.paixent.gymtracker.core.gymengine.growRoom
import io.github.paixent.gymtracker.core.gymengine.roomSize
import io.github.paixent.gymtracker.core.gymengine.rotatedPlace
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinLedger
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.OwnedItem
import io.github.paixent.gymtracker.core.model.Renovation
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.model.nextUpgradePrice
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.textDe
import io.github.paixent.gymtracker.core.ui.AppServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [exercise] ist die Übung im laufenden Training. */
data class Running(val exercise: Exercise?)

class GymScreenState(
    val gym: GymState,
    val coins: List<CoinEntry>,
    val style: GymStyle,
    val figure: FigureLook,
    /** Null, wenn man nicht im Gym ist. */
    val running: Running?,
) {
    val ledger = CoinLedger(coins)
    val balance: Int get() = ledger.balance
    val layout: GymLayout = gym.toLayout()
    val speaker: OwnedItem? = gym.items.find { it.item == GymItem.MUSIKANLAGE }
    val stored: Int = gym.items.count { it.cell == null }
    val renovatedBasics: Int = Renovation.BASIC.count { it in gym.renovated }

    fun owned(id: Long?): OwnedItem? = gym.items.find { it.id == id }
}

/** Worauf man spart: das gewählte Gerät, sonst die nächste Arbeit am Keller. */
internal class Goal(val name: String, val price: Int, val item: GymItem?)

internal fun GymScreenState.goal(): Goal? {
    gym.savingsGoal?.let { return Goal(it.nameAt(1), it.price, it) }
    return Renovation.entries.find { it !in gym.renovated }?.let { Goal("Als Nächstes: ${it.nameDe}", it.price, null) }
}

internal fun GymScreenState.goalText(goal: Goal): String {
    if (ledger.canAfford(goal.price)) return "${formatNumber(goal.price)} Coins, reicht"
    val visits = ledger.visitsMissing(goal.price)
    return "noch ${formatNumber(goal.price - balance)} Coins, ${plural(visits, "Besuch", "Besuche")}"
}

/** Käufe nennt das Kontobuch nur mit einer Nummer. Solange das Gerät da ist, steht hier sein Name. */
internal fun CoinEntry.textIn(gym: GymState): String {
    if (reason != CoinReason.KAUF) return textDe
    val parts = key.split(':')
    val id = parts.getOrNull(3).orEmpty()
    return when (parts.getOrNull(1)) {
        "geraet" -> gym.items.find { it.id == parts.getOrNull(2)?.toLongOrNull() }?.let { it.item.nameAt(it.level) }
        "flaeche" -> "Mehr Fläche"
        "deko" -> if (parts.getOrNull(2) == "wand") "Wand: ${WallKind.byId(id).nameDe}" else "Boden: ${FloorKind.byId(id).nameDe}"
        else -> null
    } ?: textDe
}

/** Wände oder Böden im Laden. */
internal enum class Decor(val prefix: String, val needs: Renovation, val brokenDe: String) {
    WALL("wand", Renovation.WAENDE, "Die alten Wände bröckeln noch."),
    FLOOR("boden", Renovation.BODEN, "Der alte Boden ist noch voller Löcher."),
}

private data class Spot(val cell: GridCell?, val rotation: Int)

/** Was der Bildschirm nach einem Kauf tun soll. */
internal sealed interface GymNews {
    /** Laden schließen und [text] zeigen. */
    data class Done(val text: String) : GymNews

    /** Gleich in den Umbau, damit man das neue Gerät hinstellen kann. */
    data class NewItem(val id: Long, val text: String) : GymNews

    data class Hint(val text: String) : GymNews
}

@OptIn(ExperimentalCoroutinesApi::class)
class GymViewModel(private val services: AppServices) : ViewModel() {
    private val data = services.data
    private val repository = data.gym
    internal val scene = SceneKeeper().also(::addCloseable)

    /** Gerade verschobene Geräte, bis die Datenbank sie auch dort hat. Sonst spränge das Gerät kurz zurück. */
    private val moved = MutableStateFlow<Map<Long, Spot>>(emptyMap())

    private val gym = combine(repository.observe(), moved) { gym, spots ->
        if (spots.isEmpty()) return@combine gym
        val arrived = spots.filter { (id, spot) -> gym.items.find { it.id == id }.let { it == null || Spot(it.cell, it.rotation) == spot } }
        if (arrived.isNotEmpty()) moved.update { now -> now.filterNot { (id, spot) -> arrived[id] == spot } }
        gym.copy(items = gym.items.map { item -> spots[item.id]?.let { item.copy(cell = it.cell, rotation = it.rotation) } ?: item })
    }
    private val running = combine(data.session.workout, data.session.entry, data.exerciseMap) { workout, entry, exercises ->
        workout?.let { Running(exercises?.get(it.entries.getOrNull(entry)?.exerciseId)) }
    }.distinctUntilChanged()

    val state: StateFlow<GymScreenState?> = combine(gym, data.coins.observeAll(), data.settings.settings, running) { gym, coins, settings, running ->
        GymScreenState(gym, coins, settings.gymStyle, settings.figure, running)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Ob auf dem Handy Musik läuft und sie hier mitspielen soll. Fragt Android nur, solange das Gym zu sehen ist. */
    val music: StateFlow<Boolean> = data.settings.settings.map { it.musicInGym }.distinctUntilChanged()
        .flatMapLatest { if (it) services.musicPlaying else flowOf(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(1_000), false)

    private val _news = Channel<GymNews>(Channel.BUFFERED)
    internal val news: Flow<GymNews> = _news.receiveAsFlow()

    /** Ein Kauf nach dem anderen, ein doppelter Tipp zählt nur einmal. */
    private var buying = false

    private fun buy(action: suspend (GymScreenState) -> Unit) {
        val state = state.value ?: return
        if (buying) return
        buying = true
        viewModelScope.launch {
            try {
                action(state)
            } finally {
                buying = false
            }
        }
    }

    /** Bei zu wenig Coins kommt ein Hinweis statt [done]. */
    private inline fun PurchaseResult.then(done: (PurchaseResult.Bought) -> Unit) {
        when (this) {
            is PurchaseResult.Bought -> done(this)
            is PurchaseResult.TooFewCoins -> _news.trySend(GymNews.Hint("Dir fehlen noch ${formatNumber(missing)} Coins"))
            PurchaseResult.NotAvailable -> Unit
        }
    }

    fun buyItem(item: GymItem) = buy { state ->
        val place = withContext(Dispatchers.Default) { findPlace(state.layout, item.toEquipment()) }
        repository.buyItem(item, place?.cell?.toGrid(), place?.rotation ?: 0, services.today.value).then { bought ->
            val text = if (place != null) "${item.nameAt(1)} steht. Zum Verschieben ziehen." else "Kein Platz, es steht im Lager"
            bought.itemId?.let { _news.trySend(GymNews.NewItem(it, text)) }
        }
    }

    fun upgrade(owned: OwnedItem) = buy {
        val level = owned.level + 1
        if (owned.nextUpgradePrice == null) return@buy
        repository.upgradeItem(owned.id, level, services.today.value).then {
            val name = owned.item.nameAt(level)
            val text = if (name != owned.item.nameAt(owned.level)) "Jetzt steht hier: $name" else "$name ist jetzt auf Stufe $level"
            _news.trySend(GymNews.Hint(text))
        }
    }

    fun renovate(job: Renovation) = buy {
        repository.renovate(job, services.today.value).then { _news.trySend(GymNews.Done("${job.nameDe}: erledigt")) }
    }

    /** Die Tür wandert mit der Fläche, deshalb können ein paar Geräte umziehen müssen. */
    fun buyFloor() = buy { state ->
        val level = state.gym.floorLevel + 1
        repository.buyFloor(level, services.today.value).then {
            val grown = withContext(Dispatchers.Default) { growRoom(state.layout, level) }
            val before = state.layout.items.associateBy { it.id }
            for (item in grown.items) if (item != before[item.id]) move(item.id, item.cell, item.rotation)
            _news.trySend(GymNews.Done("Dein Gym ist größer geworden"))
        }
    }

    internal fun useDecor(decor: Decor, id: String, price: Int) = buy { state ->
        val full = "${decor.prefix}:$id"
        suspend fun use() = if (decor == Decor.WALL) repository.setWall(id) else repository.setFloor(id)
        if (price == 0 || full in state.gym.ownedDecor) use() else repository.buyDecor(full, price, services.today.value).then { use() }
    }

    fun toggleGoal(item: GymItem) {
        val goal = if (state.value?.gym?.savingsGoal == item) null else item
        viewModelScope.launch { repository.setSavingsGoal(goal) }
    }

    fun sell(id: Long) {
        services.scope.launch { repository.sellItem(id, services.today.value) }
    }

    /** Holt ein Gerät aus dem Lager. */
    fun putUp(owned: OwnedItem) {
        val layout = state.value?.layout ?: return
        viewModelScope.launch {
            val place = withContext(Dispatchers.Default) { findPlace(layout, owned.item.toEquipment()) }
            if (place == null) _news.trySend(GymNews.Hint("Kein Platz mehr. Mehr Fläche gibt es im Laden.")) else move(owned.id, place.cell, place.rotation)
        }
    }

    fun rotate(owned: OwnedItem) {
        val layout = state.value?.layout ?: return
        viewModelScope.launch {
            val place = withContext(Dispatchers.Default) { rotatedPlace(layout, owned.id) }
            if (place == null) _news.trySend(GymNews.Hint("Zum Drehen ist hier kein Platz")) else move(owned.id, place.cell, place.rotation)
        }
    }

    fun move(id: Long, cell: Cell?, rotation: Int) {
        val spot = Spot(cell?.toGrid(), rotation)
        moved.update { it + (id to spot) }
        services.scope.launch { repository.placeItem(id, spot.cell, rotation) }
    }
}

internal fun floorText(level: Int): String = roomSize(level).let { "${it.width} × ${it.depth} Felder" }

internal val LAST_FLOOR = GameRules().floorPrices.size
