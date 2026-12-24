package io.github.paixent.gymtracker.feature.supplements

import io.github.paixent.gymtracker.core.model.DueIntake
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.IntakeStatus
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.SupplementDay
import io.github.paixent.gymtracker.core.model.SupplementDays
import io.github.paixent.gymtracker.core.model.WEEKDAYS_SHORT
import io.github.paixent.gymtracker.core.model.formatTime
import io.github.paixent.gymtracker.core.model.intakesOn
import io.github.paixent.gymtracker.core.model.supplementOverview
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Eine Zeile unter „Heute“. Ohne [intake] ist heute nichts fällig. */
data class TodayRow(val supplement: Supplement, val sub: String, val intake: DueIntake?)

class SupplementsState(
    val today: LocalDate,
    val rows: List<TodayRow>,
    val supplements: List<Supplement>,
    val chosen: Supplement?,
    val month: YearMonth,
    val days: List<SupplementDay>,
    val taken: Int,
    val missed: Int,
) {
    val canGoBack: Boolean get() = chosen != null && month > YearMonth.from(chosen.startDate)
    val canGoForward: Boolean get() = month < YearMonth.from(today)
}

/** [logs] vom ersten bis zum letzten Tag von [month] und von heute. */
fun supplementsState(
    all: List<Supplement>,
    logs: List<IntakeLog>,
    chosenId: Long?,
    month: YearMonth,
    trainingDays: Set<LocalDate>,
    now: Instant,
    zone: ZoneId,
): SupplementsState {
    val today = now.atZone(zone).toLocalDate()
    val active = all.filter { it.endDate == null || it.endDate!! > today }
    val chosen = active.find { it.id == chosenId } ?: active.firstOrNull()
    val shown = if (chosen == null) month else maxOf(month, YearMonth.from(chosen.startDate))
    val overview = chosen?.let { supplementOverview(it, shown, logs, trainingDays, now, zone) }
    val due = intakesOn(today, active, logs, trainingDays, now, zone).groupBy { it.supplement.id }
    val loggedAt = logs.associate { it.key to it.loggedAt }
    return SupplementsState(
        today = today,
        rows = active.flatMap { supplement ->
            due[supplement.id]?.map { TodayRow(supplement, "${supplement.amount}, ${it.sub(loggedAt[it.key], zone)}", it) }
                ?: listOf(TodayRow(supplement, "${supplement.amount}, heute nicht, ${supplement.days.textDe}", null))
        },
        supplements = active,
        chosen = chosen,
        month = shown,
        days = overview?.days.orEmpty(),
        taken = overview?.takenDays ?: 0,
        missed = overview?.let { it.missedDays + it.partlyTakenDays } ?: 0,
    )
}

private fun DueIntake.sub(loggedAt: Instant?, zone: ZoneId): String =
    if (status == IntakeStatus.GENOMMEN && loggedAt != null) "genommen um ${formatTime(loggedAt.atZone(zone).toLocalTime())}"
    else "${if (supplement.reminder) "Erinnerung" else "geplant"} um ${formatTime(key.time)}"

/** „jeden Tag“, „an Trainingstagen“ oder „Mo, Mi, Fr“ */
internal val SupplementDays.textDe: String
    get() = when (this) {
        SupplementDays.Taeglich -> "jeden Tag"
        SupplementDays.Trainingstage -> "an Trainingstagen"
        is SupplementDays.Wochentage -> days.sorted().joinToString(", ") { WEEKDAYS_SHORT[it.value - 1] }
    }

/** Ein Tipp auf einen Tag im Kalender: War alles genommen, geht alles zurück, sonst gilt alles als genommen. */
internal class DayToggle(val take: List<IntakeKey>, val clear: List<IntakeKey>)

internal fun dayToggle(supplement: Supplement, date: LocalDate, logs: List<IntakeLog>): DayToggle {
    val taken = logs.filter { it.taken && it.key.supplementId == supplement.id && it.key.date == date }.map { it.key }
    val times = supplement.times.distinct()
    if (taken.size >= times.size) return DayToggle(emptyList(), taken)
    return DayToggle(times.map { IntakeKey(supplement.id, date, it) } - taken.toSet(), emptyList())
}

/** Was im Blatt „Neu“ oder „Ändern“ gerade eingetragen ist. */
data class SupplementDraft(
    val original: Supplement? = null,
    val name: String = "",
    val amount: String = "",
    val times: List<LocalTime> = listOf(LocalTime.of(8, 0)),
    val days: SupplementDays = SupplementDays.Taeglich,
    val reminder: Boolean = true,
) {
    constructor(supplement: Supplement) : this(supplement, supplement.name, supplement.amount, supplement.times, supplement.days, supplement.reminder)

    fun moveTime(index: Int, steps: Int): SupplementDraft = copy(times = times.mapIndexed { i, time -> if (i == index) time.plusMinutes(15L * steps) else time })

    fun toggle(day: DayOfWeek): SupplementDraft {
        val chosen = (days as? SupplementDays.Wochentage)?.days ?: return this
        val new = if (day in chosen) chosen - day else chosen + day
        return if (new.isEmpty()) this else copy(days = SupplementDays.Wochentage(new))
    }

    /** Null, solange der Name fehlt. */
    fun toSupplement(today: LocalDate): Supplement? {
        if (name.isBlank()) return null
        val base = original ?: Supplement(name = "", amount = "", times = emptyList(), startDate = today)
        return base.copy(name = name.trim(), amount = amount.trim().ifEmpty { "1 Portion" }, times = times.distinct().sorted(), days = days, reminder = reminder)
    }
}
