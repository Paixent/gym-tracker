package io.github.paixent.gymtracker.core.model

import java.time.LocalDate

/** Wochen in Folge mit erreichtem Ziel und der Stand der laufenden Woche. */
data class Streak(
    val weeks: Int,
    val visitsThisWeek: Int,
    val goalThisWeek: Int,
    /** Krank in dieser Woche und das Ziel noch nicht erreicht. */
    val pausedThisWeek: Boolean,
) {
    val goalReached: Boolean get() = visitsThisWeek >= goalThisWeek
}

/**
 * Die laufende Woche bricht die Serie nie ab und zählt, sobald das Ziel erreicht ist. Eine Woche mit Kranktag
 * pausiert: Sie zählt nur, wenn das Ziel trotzdem erreicht wurde, und bricht nichts ab.
 *
 * [visitDays] enthält jeden Tag höchstens einmal, wie von der gleichnamigen Funktion geliefert. [goalFor] bekommt den Montag der Woche.
 */
fun streak(
    visitDays: Collection<LocalDate>,
    sickPeriods: List<SickPeriod>,
    today: LocalDate,
    goalFor: (weekStart: LocalDate) -> Int,
): Streak {
    val perWeek = visitsPerWeek(visitDays.filter { it <= today })
    val thisWeek = today.weekStart()
    val goal = goalFor(thisWeek).coerceAtLeast(1)
    val visits = perWeek[thisWeek] ?: 0

    var weeks = if (visits >= goal) 1 else 0
    val firstWeek = perWeek.keys.minOrNull() ?: thisWeek
    var week = thisWeek.minusWeeks(1)
    while (week >= firstWeek) {
        if ((perWeek[week] ?: 0) >= goalFor(week).coerceAtLeast(1)) weeks++ else if (!sickPeriods.touchWeek(week)) break
        week = week.minusWeeks(1)
    }
    return Streak(weeks, visits, goal, pausedThisWeek = visits < goal && sickPeriods.touchWeek(thisWeek))
}

/** Die längste Serie bis heute, nach denselben Regeln wie [streak]. */
fun longestStreak(
    visitDays: Collection<LocalDate>,
    sickPeriods: List<SickPeriod>,
    today: LocalDate,
    goalFor: (weekStart: LocalDate) -> Int,
): Int {
    val perWeek = visitsPerWeek(visitDays.filter { it <= today })
    var weeks = 0
    var longest = 0
    var week = perWeek.keys.minOrNull() ?: return 0
    while (week <= today) {
        if ((perWeek[week] ?: 0) >= goalFor(week).coerceAtLeast(1)) longest = maxOf(longest, ++weeks)
        else if (week < today.weekStart() && !sickPeriods.touchWeek(week)) weeks = 0
        week = week.plusWeeks(1)
    }
    return longest
}

private fun List<SickPeriod>.touchWeek(monday: LocalDate): Boolean {
    val sunday = monday.plusDays(6)
    return any { maxOf(it.from, monday) <= minOf(it.to, sunday) }
}

/** Ab der Woche, in der [date] liegt, gilt das neue Wochenziel. */
data class GoalChange(val date: LocalDate, val goal: Int)

/**
 * Wochenziel im Lauf der Zeit, passend als Parameter für [streak] und die Coins. So ändert ein neues Ziel
 * nichts an vergangenen Wochen. Vor der ersten Änderung gilt [initial].
 */
class WeeklyGoals(changes: List<GoalChange>, private val initial: Int) : (LocalDate) -> Int {
    private val changes = changes.sortedBy { it.date }

    override fun invoke(weekStart: LocalDate): Int {
        val sunday = weekStart.weekStart().plusDays(6)
        return changes.lastOrNull { it.date <= sunday }?.goal ?: initial
    }
}
