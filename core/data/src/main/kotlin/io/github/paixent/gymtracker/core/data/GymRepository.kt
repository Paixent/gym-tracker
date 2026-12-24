package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.GridCell
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.GymState
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.Renovation
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * Das eigene Gym. Jeder Kauf prüft den Kontostand, bucht die Coins ab und ändert das Gym in einem Schritt, auch
 * wenn zwei Käufe gleichzeitig kommen.
 */
interface GymRepository {
    fun observe(): Flow<GymState>

    /** Ohne [cell] kommt das Gerät ins Lager. Von jedem Gerät darf man mehrere besitzen. */
    suspend fun buyItem(item: GymItem, cell: GridCell? = null, rotation: Int = 0, date: LocalDate = LocalDate.now()): PurchaseResult

    /** [toLevel] nennt die gewünschte Stufe, damit ein doppelter Tipp nicht gleich zwei Stufen kauft. */
    suspend fun upgradeItem(id: Long, toLevel: Int, date: LocalDate = LocalDate.now()): PurchaseResult

    /** Die nächste Flächenstufe. Preise stehen in [io.github.paixent.gymtracker.core.model.GameRules.floorPrices]. */
    suspend fun buyFloor(toLevel: Int, date: LocalDate = LocalDate.now()): PurchaseResult

    /** Jede Renovierung gibt es einmal. Der moderne Umbau ist danach gleich eingeschaltet. */
    suspend fun renovate(renovation: Renovation, date: LocalDate = LocalDate.now()): PurchaseResult

    /** Ohne den gekauften Umbau ([Renovation.CLEAN]) passiert bei [GymStyle.CLEAN] nichts. */
    suspend fun setStyle(style: GymStyle)

    /**
     * Wand als „wand:ziegel“ oder Boden als „boden:holz“, zu haben erst nach [Renovation.WAENDE] oder [Renovation.BODEN].
     * Zum Benutzen danach [setWall] oder [setFloor] aufrufen.
     */
    suspend fun buyDecor(id: String, price: Int, date: LocalDate = LocalDate.now()): PurchaseResult

    /** Verkauft samt Ausbauten zum vollen Preis und liefert ihn. Null, wenn es das Gerät nicht mehr gibt. */
    suspend fun sellItem(id: Long, date: LocalDate = LocalDate.now()): Int?

    /** Umstellen ist kostenlos. Ohne [cell] kommt das Gerät ins Lager. */
    suspend fun placeItem(id: Long, cell: GridCell?, rotation: Int)

    /** Kurze Id wie „ziegel“. „standard“ geht immer, alles andere nur gekauft; sonst passiert nichts. */
    suspend fun setWall(id: String)

    /** Wie [setWall], etwa „holz“. */
    suspend fun setFloor(id: String)

    /** Ist mit dem Kauf des Geräts erreicht und dann wieder leer. */
    suspend fun setSavingsGoal(item: GymItem?)
}

sealed interface PurchaseResult {
    /** [itemId] ist nur bei Geräten gesetzt. */
    data class Bought(val itemId: Long? = null) : PurchaseResult

    data class TooFewCoins(val missing: Int) : PurchaseResult

    /** Gehört einem schon, ist nicht die nächste Stufe, existiert nicht mehr oder braucht erst eine Renovierung. */
    data object NotAvailable : PurchaseResult
}
