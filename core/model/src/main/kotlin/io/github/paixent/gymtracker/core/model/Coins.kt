package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Alles, woraus sich verdiente Coins ergeben. Die Reihenfolge der Trainings ist egal. */
class CoinHistory(
    /** Tag der Startcoins. */
    val firstUse: LocalDate,
    val workouts: List<Workout>,
    val sickPeriods: List<SickPeriod>,
    val exercises: Map<String, Exercise>,
    /** Wochenziel zum Montag einer Woche, siehe [WeeklyGoals]. */
    val goalFor: (weekStart: LocalDate) -> Int,
    val zone: ZoneId,
)

/**
 * Alle verdienten Coins, die ältesten zuerst. Derselbe Verlauf ergibt immer dieselben Einträge mit denselben Keys.
 *
 * Rekorde zählen nur in Trainings, die ein Besuch sind, und je Übung einmal am Tag.
 */
fun entriesFor(history: CoinHistory, rules: GameRules = GameRules()): List<CoinEntry> {
    val entries = arrayListOf(CoinEntry("start", rules.startCoins, CoinReason.START, history.firstUse))
    val records = RecordBook(history.exercises)
    var week = LocalDate.MIN
    var goal = 0
    var visitsInWeek = 0
    var recordsInWeek = 0
    var lastVisit: LocalDate? = null
    var lastComeback: LocalDate? = null

    for (workout in history.workouts.sortedBy { it.startedAt }) {
        if (workout.isVisit(rules)) {
            val day = workout.date(history.zone)
            if (day.weekStart() != week) {
                week = day.weekStart()
                goal = history.goalFor(week).coerceAtLeast(1)
                visitsInWeek = 0
                recordsInWeek = 0
            }
            if (day != lastVisit) {
                visitsInWeek++
                if (visitsInWeek <= goal + rules.extraVisitsPerWeek) {
                    entries += CoinEntry("besuch:$day", rules.visitCoins, CoinReason.BESUCH, day)
                }
                val rewarded = lastComeback?.let { ChronoUnit.DAYS.between(it, day) < rules.comebackAfterDays } ?: false
                if (lastVisit != null && !rewarded && isComeback(lastVisit, day, history.sickPeriods, rules)) {
                    lastComeback = day
                    entries += CoinEntry("comeback:$day", rules.comebackCoins, CoinReason.COMEBACK, day)
                }
                if (visitsInWeek == goal) entries += CoinEntry("ziel:$week", rules.weeklyGoalCoins, CoinReason.WOCHENZIEL, day)
                lastVisit = day
            }
            for (exerciseId in records.brokenBy(workout).mapTo(LinkedHashSet()) { it.exerciseId }) {
                if (recordsInWeek >= rules.maxRecordsPerWeek) break
                val key = "rekord:$day:$exerciseId"
                if (entries.recent(day).any { it.key == key }) continue
                recordsInWeek++
                entries += CoinEntry(key, rules.recordCoins, CoinReason.REKORD, day)
            }
        }
        records.add(workout)
    }
    return entries
}

private fun List<CoinEntry>.recent(day: LocalDate): List<CoinEntry> = takeLastWhile { it.date == day }

/** Seit dem letzten Besuch ging eine Krankheit zu Ende, oder er ist mindestens [GameRules.comebackAfterDays] Tage her. */
private fun isComeback(lastVisit: LocalDate, day: LocalDate, sickPeriods: List<SickPeriod>, rules: GameRules): Boolean {
    if (ChronoUnit.DAYS.between(lastVisit, day) >= rules.comebackAfterDays) return true
    return sickPeriods.any { it.from <= it.to && it.to >= lastVisit && it.to < day } && sickPeriods.none { day in it }
}

/** Preis der nächsten Ausbaustufe, null am Ende. */
val OwnedItem.nextUpgradePrice: Int?
    get() = if (level < item.maxLevel) item.upgradePrice(level + 1) else null

/**
 * Kontobuch mit verdienten und ausgegebenen Coins. Käufe und Verkäufe liefern den Eintrag, der gespeichert werden
 * muss, oder null, wenn sie nicht möglich sind.
 *
 * Geräte werden an ihrer [OwnedItem.id] erkannt. Sie muss also vergeben sein und darf nach einem Verkauf nie wieder
 * vorkommen.
 */
class CoinLedger(val entries: List<CoinEntry>) {
    /** Kann nach dem Löschen alter Trainings negativ sein. */
    val balance: Int = entries.sumOf { it.amount }

    fun canAfford(price: Int): Boolean = price <= balance

    /** Besuche, die bis [price] noch fehlen, ohne Bonus für Wochenziel und Rekorde gerechnet. */
    fun visitsMissing(price: Int, rules: GameRules = GameRules()): Int {
        val missing = (price - balance).coerceAtLeast(0)
        return (missing + rules.visitCoins - 1) / rules.visitCoins
    }

    fun buy(owned: OwnedItem, date: LocalDate): CoinEntry? =
        if (paidFor(owned.thing) > 0) null else pay(owned.thing, owned.item.price, date)

    /** Von [OwnedItem.level] auf die nächste Stufe. */
    fun upgrade(owned: OwnedItem, date: LocalDate): CoinEntry? = owned.nextUpgradePrice?.let { pay(owned.thing, it, date) }

    fun sell(owned: OwnedItem, date: LocalDate): CoinEntry? = refund(owned.thing, date)

    /** Was ein Verkauf bringt: alles, was für das Gerät samt Stufen bezahlt wurde. */
    fun saleValue(owned: OwnedItem): Int = paidFor(owned.thing)

    /** Nächste Fläche nach [currentLevel] (0 = Startfläche). */
    fun buyFloor(currentLevel: Int, date: LocalDate, rules: GameRules = GameRules()): CoinEntry? =
        rules.floorPrices.getOrNull(currentLevel)?.let { pay(floor(currentLevel + 1), it, date) }

    fun sellFloor(currentLevel: Int, date: LocalDate): CoinEntry? = refund(floor(currentLevel), date)

    fun buyDecor(decorId: String, price: Int, date: LocalDate): CoinEntry? =
        if (paidFor(decor(decorId)) > 0) null else pay(decor(decorId), price, date)

    fun sellDecor(decorId: String, date: LocalDate): CoinEntry? = refund(decor(decorId), date)

    /** Jede Arbeit gibt es einmal, verkaufen lässt sie sich nicht. */
    fun renovate(renovation: Renovation, date: LocalDate): CoinEntry? {
        val key = "reno:${renovation.id}"
        return if (canAfford(renovation.price) && entries.none { it.key == key }) CoinEntry(key, -renovation.price, CoinReason.RENOVIERUNG, date) else null
    }

    private val OwnedItem.thing: String get() = "geraet:$id".also { require(id > 0) { "Gerät ohne Id" } }

    private fun floor(level: Int) = "flaeche:$level"

    private fun decor(id: String) = "deko:$id"

    private fun pay(thing: String, price: Int, date: LocalDate): CoinEntry? =
        if (canAfford(price)) CoinEntry(nextKey("kauf:$thing:"), -price, CoinReason.KAUF, date) else null

    private fun refund(thing: String, date: LocalDate): CoinEntry? {
        val paid = paidFor(thing)
        return if (paid > 0) CoinEntry(nextKey("verkauf:$thing:"), paid, CoinReason.VERKAUF, date) else null
    }

    /** Aus dem Kontobuch statt aus der Preisliste, damit auch nach einer Preisänderung der gezahlte Preis zurückkommt. */
    private fun paidFor(thing: String): Int =
        -entries.sumOf { if (it.key.startsWith("kauf:$thing:") || it.key.startsWith("verkauf:$thing:")) it.amount else 0 }

    private fun nextKey(prefix: String): String = prefix + (entries.count { it.key.startsWith(prefix) } + 1)
}

/** Wofür es diese Coins gab oder was sie gekostet hat. Käufe nennt nur das Gym beim Namen. */
val CoinEntry.textDe: String
    get() = when (reason) {
        CoinReason.START -> "Startguthaben"
        CoinReason.BESUCH -> "Gym-Besuch"
        CoinReason.WOCHENZIEL -> "Wochenziel erreicht"
        CoinReason.REKORD -> "Neuer Rekord"
        CoinReason.COMEBACK -> "Zurück nach der Pause"
        CoinReason.KAUF -> "Kauf im Laden"
        CoinReason.VERKAUF -> "Verkauf"
        CoinReason.ERFOLG -> Achievement.byId(key.substringAfter(':'))?.let { "Erfolg: ${it.nameDe}" } ?: "Erfolg"
        CoinReason.RENOVIERUNG -> Renovation.entries.find { it.id == key.substringAfter(':') }?.nameDe ?: "Renovierung"
    }
