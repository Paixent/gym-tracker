package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.GymRepository
import io.github.paixent.gymtracker.core.data.PurchaseResult
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.GymItemRow
import io.github.paixent.gymtracker.core.data.db.GymStateRow
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinLedger
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.OwnedItem
import io.github.paixent.gymtracker.core.model.nextUpgradePrice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

internal class RoomGymRepository(private val db: GymDatabase, private val rules: GameRules = GameRules()) : GymRepository {
    private val dao = db.gymDao()
    private val coins = db.coinDao()

    override fun observe(): Flow<GymState> =
        combine(dao.observeItems(), dao.observeState()) { items, state -> items to (state ?: GymStateRow()) }
            .toDomain { (items, state) ->
                GymState(
                    items = items.mapNotNull { it.toOwnedItem() },
                    floorLevel = state.floorLevel,
                    wallId = state.wallId,
                    floorId = state.floorId,
                    ownedDecor = state.ownedDecor.toSet(),
                    savingsGoal = state.savingsGoal?.let(GymItem::byId),
                )
            }

    override suspend fun buyItem(item: GymItem, cell: GridCell?, rotation: Int, date: LocalDate) = db.withWriteTransaction {
        val ledger = ledger()
        if (ledger.canAfford(item.price)) {
            val id = dao.insert(GymItemRow(0, item.id, level = 1, cell?.x, cell?.y, rotation))
            coins.insert(checkNotNull(ledger.buy(OwnedItem(id, item), date)).toRow())
            PurchaseResult.Bought(id)
        } else {
            ledger.tooFewCoins(item.price)
        }
    }

    override suspend fun upgradeItem(id: Long, toLevel: Int, date: LocalDate) = db.withWriteTransaction {
        val owned = dao.item(id)?.toOwnedItem()
        val price = owned?.nextUpgradePrice
        if (price == null || toLevel != owned.level + 1) {
            PurchaseResult.NotAvailable
        } else {
            pay(price, { it.upgrade(owned, date) }) {
                dao.setLevel(id, toLevel)
                PurchaseResult.Bought(id)
            }
        }
    }

    override suspend fun buyFloor(toLevel: Int, date: LocalDate) = db.withWriteTransaction {
        val state = stateRow()
        val price = rules.floorPrices.getOrNull(state.floorLevel)
        if (price == null || toLevel != state.floorLevel + 1) {
            PurchaseResult.NotAvailable
        } else {
            pay(price, { it.buyFloor(state.floorLevel, date, rules) }) {
                dao.upsert(state.copy(floorLevel = toLevel))
                PurchaseResult.Bought()
            }
        }
    }

    override suspend fun buyDecor(id: String, price: Int, date: LocalDate) = db.withWriteTransaction {
        val state = stateRow()
        if (id in state.ownedDecor) {
            PurchaseResult.NotAvailable
        } else {
            pay(price, { it.buyDecor(id, price, date) }) {
                dao.upsert(state.copy(ownedDecor = state.ownedDecor + id))
                PurchaseResult.Bought()
            }
        }
    }

    override suspend fun sellItem(id: Long, date: LocalDate): Int? = db.withWriteTransaction {
        val owned = dao.item(id)?.toOwnedItem()
        if (owned == null) {
            null
        } else {
            val refund = ledger().sell(owned, date)
            dao.deleteItem(id)
            refund?.let { coins.insert(it.toRow()) }
            refund?.amount ?: 0
        }
    }

    override suspend fun placeItem(id: Long, cell: GridCell?, rotation: Int) = dao.place(id, cell?.x, cell?.y, rotation)

    override suspend fun setWall(id: String) = changeState { it.copy(wallId = id) }

    override suspend fun setFloor(id: String) = changeState { it.copy(floorId = id) }

    override suspend fun setSavingsGoal(item: GymItem?) = changeState { it.copy(savingsGoal = item?.id) }

    /**
     * Nur in einer Transaktion aufrufen: Kontostand prüfen, abbuchen und liefern gehören zusammen, sonst reicht das Geld
     * zweimal. [booking] liefert null, wenn es nicht reicht.
     */
    private suspend fun pay(price: Int, booking: (CoinLedger) -> CoinEntry?, deliver: suspend () -> PurchaseResult.Bought): PurchaseResult {
        val ledger = ledger()
        val entry = booking(ledger) ?: return ledger.tooFewCoins(price)
        coins.insert(entry.toRow())
        return deliver()
    }

    private suspend fun ledger() = CoinLedger(coins.all().map { it.toEntry() })

    private fun CoinLedger.tooFewCoins(price: Int) = PurchaseResult.TooFewCoins(missing = price - balance)

    private suspend fun stateRow() = dao.state() ?: GymStateRow()

    private suspend fun changeState(change: (GymStateRow) -> GymStateRow) = db.withWriteTransaction { dao.upsert(change(stateRow())) }
}

/** Null, wenn es das Gerät in dieser Version der App nicht mehr gibt. */
private fun GymItemRow.toOwnedItem(): OwnedItem? = GymItem.byId(itemId)?.let { item ->
    OwnedItem(id, item, level, if (cellX != null && cellY != null) GridCell(cellX, cellY) else null, rotation)
}
