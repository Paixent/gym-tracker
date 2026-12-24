package io.github.paixent.gymtracker.core.data.repository

import androidx.room3.withWriteTransaction
import io.github.paixent.gymtracker.core.data.GymRepository
import io.github.paixent.gymtracker.core.data.PurchaseResult
import io.github.paixent.gymtracker.core.data.db.CoinEntryRow
import io.github.paixent.gymtracker.core.data.db.GymDatabase
import io.github.paixent.gymtracker.core.data.db.GymItemRow
import io.github.paixent.gymtracker.core.data.db.GymStateRow
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.GameRules
import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.OwnedItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.util.UUID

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

    override suspend fun buyItem(item: GymItem, cell: GridCell?, rotation: Int, date: LocalDate) =
        purchase(item.price, item.id, date) {
            PurchaseResult.Bought(dao.insert(GymItemRow(0, item.id, level = 1, cell?.x, cell?.y, rotation)))
        }

    override suspend fun upgradeItem(id: Long, toLevel: Int, date: LocalDate) = db.withWriteTransaction {
        val row = dao.item(id)
        val item = row?.let { GymItem.byId(it.itemId) }
        if (item == null || !item.upgradable || toLevel != row.level + 1 || toLevel > GymItem.MAX_LEVEL) {
            PurchaseResult.NotAvailable
        } else {
            purchase(item.upgradePrice(toLevel), "${item.id}:stufe$toLevel", date) {
                dao.setLevel(id, toLevel)
                PurchaseResult.Bought(id)
            }
        }
    }

    override suspend fun buyFloor(toLevel: Int, date: LocalDate) = db.withWriteTransaction {
        val state = stateRow()
        val price = rules.floorPrices.getOrNull(toLevel - 1)
        if (price == null || toLevel != state.floorLevel + 1) {
            PurchaseResult.NotAvailable
        } else {
            purchase(price, "flaeche:stufe$toLevel", date) {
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
            purchase(price, id, date) {
                dao.upsert(state.copy(ownedDecor = state.ownedDecor + id))
                PurchaseResult.Bought()
            }
        }
    }

    override suspend fun sellItem(id: Long, date: LocalDate): Int? = db.withWriteTransaction {
        val row = dao.item(id)
        val item = row?.let { GymItem.byId(it.itemId) }
        if (item == null) {
            null
        } else {
            val refund = item.price + (2..row.level).sumOf(item::upgradePrice)
            dao.deleteItem(id)
            book(refund, CoinReason.VERKAUF, "verkauf:${item.id}", date)
            refund
        }
    }

    override suspend fun placeItem(id: Long, cell: GridCell?, rotation: Int) = dao.place(id, cell?.x, cell?.y, rotation)

    override suspend fun setWall(id: String) = changeState { it.copy(wallId = id) }

    override suspend fun setFloor(id: String) = changeState { it.copy(floorId = id) }

    override suspend fun setSavingsGoal(item: GymItem?) = changeState { it.copy(savingsGoal = item?.id) }

    /** Kontostand prüfen, liefern und abbuchen gehören in dieselbe Transaktion, sonst reicht das Geld zweimal. */
    private suspend fun purchase(
        price: Int,
        what: String,
        date: LocalDate,
        deliver: suspend () -> PurchaseResult.Bought,
    ): PurchaseResult = db.withWriteTransaction {
        val missing = price - coins.balance()
        if (missing > 0) {
            PurchaseResult.TooFewCoins(missing)
        } else {
            book(-price, CoinReason.KAUF, "kauf:$what", date)
            deliver()
        }
    }

    private suspend fun book(amount: Int, reason: CoinReason, keyPrefix: String, date: LocalDate) =
        coins.insert(CoinEntryRow("$keyPrefix:${UUID.randomUUID()}", amount, reason, date))

    private suspend fun stateRow() = dao.state() ?: GymStateRow()

    private suspend fun changeState(change: (GymStateRow) -> GymStateRow) = db.withWriteTransaction { dao.upsert(change(stateRow())) }
}

/** Null, wenn es das Gerät in dieser Version der App nicht mehr gibt. */
private fun GymItemRow.toOwnedItem(): OwnedItem? = GymItem.byId(itemId)?.let { item ->
    OwnedItem(id, item, level, if (cellX != null && cellY != null) GridCell(cellX, cellY) else null, rotation)
}
