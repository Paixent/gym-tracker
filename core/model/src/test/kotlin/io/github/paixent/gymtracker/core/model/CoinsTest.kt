package io.github.paixent.gymtracker.core.model

import io.github.paixent.gymtracker.core.model.CoinReason.BESUCH
import io.github.paixent.gymtracker.core.model.CoinReason.COMEBACK
import io.github.paixent.gymtracker.core.model.CoinReason.KAUF
import io.github.paixent.gymtracker.core.model.CoinReason.REKORD
import io.github.paixent.gymtracker.core.model.CoinReason.START
import io.github.paixent.gymtracker.core.model.CoinReason.VERKAUF
import io.github.paixent.gymtracker.core.model.CoinReason.WOCHENZIEL
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinsTest {
    private val firstUse = date("2026-11-30")

    private fun history(
        workouts: List<Workout>,
        sick: List<SickPeriod> = emptyList(),
        goal: (LocalDate) -> Int = { 3 },
    ) = CoinHistory(firstUse, workouts, sick, EXERCISES, goal, BERLIN)

    private fun visits(vararg days: String): List<Workout> = days.map { workoutWithSets(it, 8) }

    private fun earned(workouts: List<Workout>, reason: CoinReason, sick: List<SickPeriod> = emptyList(), goal: (LocalDate) -> Int = { 3 }) =
        entriesFor(history(workouts, sick, goal)).filter { it.reason == reason }

    private fun List<CoinEntry>.days(): List<String> = map { it.date.toString() }

    // Verdienen

    @Test
    fun `everybody starts with coins`() {
        assertEquals(listOf(CoinEntry("start", 300, START, firstUse)), entriesFor(history(emptyList())))
    }

    @Test
    fun `a visit earns coins once a day`() {
        val workouts = visits("2026-12-01T08:00", "2026-12-01T19:00") + workoutWithSets("2026-12-02", 7)
        assertEquals(listOf(CoinEntry("besuch:2026-12-01", 100, BESUCH, date("2026-12-01"))), earned(workouts, BESUCH))
    }

    @Test
    fun `a running workout earns nothing yet`() {
        assertEquals(1, entriesFor(history(listOf(workoutWithSets("2026-12-01", 20, minutes = null)))).size)
    }

    @Test
    fun `at most one visit above the weekly goal earns coins`() {
        val workouts = visits("2026-12-05", "2026-12-04", "2026-12-03", "2026-12-02", "2026-12-01", "2026-12-07")
        assertEquals(
            listOf("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-07"),
            earned(workouts, BESUCH).days(),
        )
    }

    @Test
    fun `the weekly goal pays once, on the day it was reached`() {
        val workouts = visits("2026-12-01", "2026-12-02", "2026-12-04", "2026-12-05")
        assertEquals(
            listOf(CoinEntry("ziel:2026-11-30", 60, WOCHENZIEL, date("2026-12-04"))),
            earned(workouts, WOCHENZIEL),
        )
        assertTrue(earned(visits("2026-12-01", "2026-12-02"), WOCHENZIEL).isEmpty())
    }

    @Test
    fun `goal and visit limit follow the goal of each week`() {
        val goal: (LocalDate) -> Int = { if (it < date("2026-12-07")) 1 else 2 }
        val workouts = visits("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-07", "2026-12-08", "2026-12-09", "2026-12-10")
        assertEquals(listOf("2026-12-01", "2026-12-08"), earned(workouts, WOCHENZIEL, goal = goal).days())
        assertEquals(
            listOf("2026-12-01", "2026-12-02", "2026-12-07", "2026-12-08", "2026-12-09"),
            earned(workouts, BESUCH, goal = goal).days(),
        )
    }

    @Test
    fun `a week across the year is one week`() {
        val workouts = visits("2026-12-29", "2026-12-31", "2027-01-02")
        assertEquals(listOf("ziel:2026-12-28"), earned(workouts, WOCHENZIEL).map { it.key })
    }

    private fun benchVisit(start: String, weight: Double) =
        workout(start, entry(BENCH, set(weight, 5), set(weight, 5), set(weight, 5), set(weight, 5)), entry(SQUAT, *Array(4) { set(weight, 5) }))

    @Test
    fun `each exercise with a record earns coins`() {
        val workouts = listOf(benchVisit("2026-12-01", 80.0), benchVisit("2026-12-03", 82.5))
        assertEquals(
            listOf(
                CoinEntry("rekord:2026-12-03:bench", 20, REKORD, date("2026-12-03")),
                CoinEntry("rekord:2026-12-03:squat", 20, REKORD, date("2026-12-03")),
            ),
            earned(workouts, REKORD),
        )
    }

    @Test
    fun `at most three records a week earn coins`() {
        val workouts = listOf(80.0, 82.5, 85.0, 87.5).mapIndexed { i, kg -> benchVisit("2026-12-0${i + 1}", kg) } +
            benchVisit("2026-12-07", 90.0)
        assertEquals(
            listOf("rekord:2026-12-02:bench", "rekord:2026-12-02:squat", "rekord:2026-12-03:bench", "rekord:2026-12-07:bench", "rekord:2026-12-07:squat"),
            earned(workouts, REKORD).map { it.key },
        )
    }

    @Test
    fun `the same exercise twice a day earns one record`() {
        val workouts = listOf(benchVisit("2026-12-01", 80.0), benchVisit("2026-12-03T08:00", 82.5), benchVisit("2026-12-03T19:00", 85.0))
        assertEquals(2, earned(workouts, REKORD).size)
    }

    @Test
    fun `records in a workout below the visit limit earn nothing but still set the bar`() {
        val short = workout("2026-12-02", entry(BENCH, set(100.0, 5)))
        val first = workout("2026-12-01", entry(BENCH, *Array(8) { set(80.0, 5) }))
        val later = workout("2026-12-03", entry(BENCH, *Array(8) { set(90.0, 5) }))
        assertTrue(earned(listOf(first, short, later), REKORD).isEmpty())
    }

    @Test
    fun `the first visit ever is no comeback`() {
        val sick = listOf(SickPeriod(from = date("2026-11-30"), to = date("2026-12-01")))
        assertTrue(earned(visits("2026-12-03"), COMEBACK, sick).isEmpty())
    }

    @Test
    fun `the first visit after a sickness is a comeback`() {
        val sick = listOf(SickPeriod(from = date("2026-12-03"), to = date("2026-12-04")))
        assertEquals(
            listOf(CoinEntry("comeback:2026-12-05", 40, COMEBACK, date("2026-12-05"))),
            earned(visits("2026-12-01", "2026-12-05", "2026-12-07"), COMEBACK, sick),
        )
    }

    @Test
    fun `getting sick on a training day still gives a comeback`() {
        val sick = listOf(SickPeriod(from = date("2026-12-01"), to = date("2026-12-03")))
        assertEquals(listOf("2026-12-05"), earned(visits("2026-12-01", "2026-12-05"), COMEBACK, sick).days())
        val oneDay = listOf(SickPeriod(from = date("2026-12-01"), to = date("2026-12-01")))
        assertEquals(listOf("2026-12-05"), earned(visits("2026-12-01", "2026-12-05"), COMEBACK, oneDay).days())
    }

    @Test
    fun `a visit during a sickness is no comeback, the one after it is`() {
        val sick = listOf(SickPeriod(from = date("2026-12-03"), to = date("2026-12-08")))
        assertEquals(
            listOf("2026-12-10"),
            earned(visits("2026-12-01", "2026-12-05", "2026-12-10"), COMEBACK, sick).days(),
        )
    }

    @Test
    fun `falling sick again before training postpones the comeback`() {
        val sick = listOf(
            SickPeriod(from = date("2026-12-02"), to = date("2026-12-03")),
            SickPeriod(from = date("2026-12-05"), to = date("2026-12-08")),
        )
        assertEquals(
            listOf("2026-12-10"),
            earned(visits("2026-12-01", "2026-12-06", "2026-12-10"), COMEBACK, sick).days(),
        )
    }

    @Test
    fun `two sick periods before one visit give one comeback`() {
        val sick = listOf(
            SickPeriod(from = date("2026-12-02"), to = date("2026-12-03")),
            SickPeriod(from = date("2026-12-05"), to = date("2026-12-06")),
        )
        assertEquals(listOf("2026-12-07"), earned(visits("2026-12-01", "2026-12-07"), COMEBACK, sick).days())
    }

    @Test
    fun `two weeks without a visit give a comeback without sickness`() {
        assertEquals(listOf("2026-12-15"), earned(visits("2026-12-01", "2026-12-15"), COMEBACK).days())
        assertTrue(earned(visits("2026-12-01", "2026-12-14"), COMEBACK).isEmpty())
    }

    @Test
    fun `single sick days give at most one comeback in two weeks`() {
        val sick = listOf("2026-12-02", "2026-12-05", "2026-12-15").map { SickPeriod(from = date(it), to = date(it)) }
        val visits = visits("2026-12-01", "2026-12-03", "2026-12-06", "2026-12-16", "2026-12-17")
        assertEquals(listOf("2026-12-03"), earned(visits, COMEBACK, sick).days())

        val later = visits("2026-12-01", "2026-12-03", "2026-12-06", "2026-12-14", "2026-12-17")
        assertEquals(listOf("2026-12-03", "2026-12-17"), earned(later, COMEBACK, sick).days())
    }

    @Test
    fun `short workouts do not end a break`() {
        val workouts = visits("2026-12-01", "2026-12-16") + workoutWithSets("2026-12-10", 3)
        assertEquals(listOf("2026-12-16"), earned(workouts, COMEBACK).days())
    }

    @Test
    fun `entries have unique keys and do not depend on the order of the history`() {
        val workouts = (0L until 60).map { benchVisit(date("2026-12-01").plusDays(it).toString(), 80.0 + it) }
        val sick = listOf(SickPeriod(from = date("2026-12-10"), to = date("2026-12-10")))

        val entries = entriesFor(history(workouts, sick))

        assertEquals(entries.size, entries.map { it.key }.toSet().size)
        assertEquals(entries, entriesFor(history(workouts.reversed(), sick)))
        assertEquals(entries.sortedBy { it.date }, entries)
    }

    @Test
    fun `a new workout leaves all earlier entries unchanged`() {
        val workouts = listOf(benchVisit("2026-12-01", 80.0), benchVisit("2026-12-03", 82.5))
        val before = entriesFor(history(workouts))
        assertEquals(before, entriesFor(history(workouts + benchVisit("2026-12-04", 85.0))).take(before.size))
    }

    @Test
    fun `other rules give other coins`() {
        val rules = GameRules(startCoins = 0, visitCoins = 10, minSetsForVisit = 1, extraVisitsPerWeek = 0)
        val workouts = listOf(workoutWithSets("2026-12-01", 1), workoutWithSets("2026-12-02", 1))
        assertEquals(10, entriesFor(history(workouts) { 1 }, rules).filter { it.reason == BESUCH }.sumOf { it.amount })
    }

    // Kaufen und Verkaufen

    private val today = date("2026-12-24")
    private val dumbbells = OwnedItem(id = 7, item = GymItem.KURZHANTELN)

    private fun ledger(coins: Int, vararg entries: CoinEntry?) =
        CoinLedger(listOf(CoinEntry("start", coins, START, firstUse)) + entries.map { it!! })

    @Test
    fun `balance adds all entries`() {
        val ledger = ledger(300, CoinEntry("besuch:2026-12-01", 100, BESUCH, today), CoinEntry("kauf:geraet:1:1", -150, KAUF, today))
        assertEquals(250, ledger.balance)
        assertTrue(ledger.canAfford(250))
        assertFalse(ledger.canAfford(251))
        assertEquals(0, CoinLedger(emptyList()).balance)
    }

    @Test
    fun `buying costs the price of the item`() {
        assertEquals(CoinEntry("kauf:geraet:7:1", -200, KAUF, today), ledger(200).buy(dumbbells, today))
    }

    @Test
    fun `nothing can be bought without enough coins`() {
        assertNull(ledger(199).buy(dumbbells, today))
        assertNull(ledger(299).buyFloor(currentLevel = 0, today))
        assertNull(ledger(149).buyDecor("wand_ziegel", 150, today))
    }

    @Test
    fun `the same owned item is paid only once`() {
        val bought = ledger(1000).buy(dumbbells, today)
        assertNull(ledger(1000, bought).buy(dumbbells, today))
        assertEquals("kauf:geraet:8:1", ledger(1000, bought).buy(dumbbells.copy(id = 8), today)!!.key)
    }

    @Test
    fun `upgrades cost half and four fifths of the price`() {
        val bought = ledger(1000).buy(dumbbells, today)
        val second = ledger(1000, bought).upgrade(dumbbells, today)
        assertEquals(CoinEntry("kauf:geraet:7:2", -100, KAUF, today), second)
        val third = ledger(1000, bought, second).upgrade(dumbbells.copy(level = 2), today)
        assertEquals(CoinEntry("kauf:geraet:7:3", -160, KAUF, today), third)
    }

    @Test
    fun `an upgrade ends at the highest level and needs an upgradable item`() {
        assertNull(ledger(5000).upgrade(dumbbells.copy(level = 3), today))
        assertNull(dumbbells.copy(level = 3).nextUpgradePrice)
        assertNull(ledger(5000).upgrade(OwnedItem(id = 9, item = GymItem.PFLANZE), today))
        assertNull(ledger(99).upgrade(dumbbells, today))
        assertEquals(100, dumbbells.nextUpgradePrice)
    }

    @Test
    fun `selling returns everything that was paid`() {
        val bought = ledger(1000).buy(dumbbells, today)
        val upgraded = ledger(1000, bought).upgrade(dumbbells, today)
        val ledger = ledger(1000, bought, upgraded)

        val sale = ledger.sell(dumbbells.copy(level = 2), today)

        assertEquals(CoinEntry("verkauf:geraet:7:1", 300, VERKAUF, today), sale)
        assertEquals(300, ledger.saleValue(dumbbells))
        assertEquals(1000, CoinLedger(ledger.entries + sale!!).balance)
    }

    @Test
    fun `selling returns the price of that time, not the one of today`() {
        val cheaper = CoinEntry("kauf:geraet:7:1", -120, KAUF, today)
        assertEquals(120, ledger(500, cheaper).sell(dumbbells, today)!!.amount)
    }

    @Test
    fun `nothing can be sold twice or without having been bought`() {
        assertNull(ledger(500).sell(dumbbells, today))
        val bought = ledger(500).buy(dumbbells, today)
        val sold = ledger(500, bought).sell(dumbbells, today)
        assertNull(ledger(500, bought, sold).sell(dumbbells, today))
    }

    @Test
    fun `items with similar ids are kept apart`() {
        val seven = ledger(1000).buy(dumbbells, today)
        val seventy = ledger(1000).buy(OwnedItem(id = 70, item = GymItem.LANGHANTEL), today)
        assertEquals(200, ledger(1000, seven, seventy).saleValue(dumbbells))
    }

    @Test
    fun `floor levels are bought one after the other`() {
        assertEquals(CoinEntry("kauf:flaeche:1:1", -300, KAUF, today), ledger(5000).buyFloor(0, today))
        assertEquals(-2000, ledger(5000).buyFloor(4, today)!!.amount)
        assertNull(ledger(5000).buyFloor(5, today))
    }

    @Test
    fun `floor and decor can be sold and bought again`() {
        val bought = ledger(1000).buyDecor("wand_ziegel", 150, today)
        assertEquals(CoinEntry("kauf:deko:wand_ziegel:1", -150, KAUF, today), bought)
        val sold = ledger(1000, bought).sellDecor("wand_ziegel", today)
        assertEquals(CoinEntry("verkauf:deko:wand_ziegel:1", 150, VERKAUF, today), sold)
        val again = ledger(1000, bought, sold).buyDecor("wand_ziegel", 180, today)
        assertEquals(CoinEntry("kauf:deko:wand_ziegel:2", -180, KAUF, today), again)
        assertEquals(180, ledger(1000, bought, sold, again).sellDecor("wand_ziegel", today)!!.amount)

        val floor = ledger(1000).buyFloor(0, today)
        assertEquals(CoinEntry("verkauf:flaeche:1:1", 300, VERKAUF, today), ledger(1000, floor).sellFloor(currentLevel = 1, today))
    }

    @Test
    fun `shows how many visits are missing for a goal`() {
        assertEquals(0, ledger(500).visitsMissing(500))
        assertEquals(1, ledger(500).visitsMissing(501))
        assertEquals(2, ledger(500).visitsMissing(700))
        assertEquals(3, ledger(500).visitsMissing(701))
    }

    @Test
    fun `purchases survive when earned coins shrink`() {
        // Ein gelöschtes Training nimmt seine Coins mit, der Kauf bleibt.
        val ledger = ledger(100, CoinEntry("kauf:geraet:7:1", -200, KAUF, today))
        assertEquals(-100, ledger.balance)
        assertFalse(ledger.canAfford(1))
        assertEquals(2, ledger.visitsMissing(100))
    }
}
