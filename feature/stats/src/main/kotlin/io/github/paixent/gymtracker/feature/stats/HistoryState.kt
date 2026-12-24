package io.github.paixent.gymtracker.feature.stats

import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.AchievementState
import io.github.paixent.gymtracker.core.model.CalendarMonth
import io.github.paixent.gymtracker.core.model.DayState
import io.github.paixent.gymtracker.core.model.formatMonth
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.model.formatRelativeDate
import io.github.paixent.gymtracker.core.model.nameDe
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.sickDays
import io.github.paixent.gymtracker.core.model.volumeKg
import java.time.LocalDate
import java.time.YearMonth

class HistoryState(
    val today: LocalDate,
    val title: String,
    val month: CalendarMonth,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val visits: Int,
    val weeksInRow: Int,
    val sickDays: Int,
    val earned: Int,
    val achievements: Int,
    val gyms: Int,
    val recent: List<RecentWorkout>,
    val hasMore: Boolean,
)

data class RecentWorkout(val id: Long, val date: LocalDate, val title: String, val sub: String, val state: DayState)

/** Der Monat [month] und die letzten [recentCount] Trainings. */
fun historyState(history: History, month: YearMonth, today: LocalDate, achievements: List<AchievementState>, recentCount: Int): HistoryState {
    val first = history.workouts.firstOrNull()?.let { YearMonth.from(it.date(history.zone)) } ?: month
    return HistoryState(
        today = today,
        title = if (month.year == today.year) month.nameDe else formatMonth(month),
        month = history.calendar.month(month, today),
        canGoBack = month > first,
        canGoForward = month < YearMonth.from(today),
        visits = history.visitDays.count { YearMonth.from(it) == month },
        weeksInRow = history.streak(today).weeks,
        sickDays = sickDays(history.sick, month.atDay(1), month.atEndOfMonth()),
        earned = achievements.count { it.earnedOn != null },
        achievements = Achievement.entries.size,
        gyms = history.workouts.mapNotNullTo(HashSet()) { it.placeId }.size,
        recent = history.workouts.takeLast(recentCount).asReversed().map { workout ->
            val date = workout.date(history.zone)
            RecentWorkout(
                id = workout.id,
                date = date,
                title = workout.title,
                sub = "${formatRelativeDate(date, today)}, ${plural(workout.doneSets, "Satz", "Sätze")}, ${formatNumber(Math.round(workout.volumeKg(history.exercises)))} kg",
                state = history.calendar.stateOf(date, today),
            )
        },
        hasMore = history.workouts.size > recentCount,
    )
}
