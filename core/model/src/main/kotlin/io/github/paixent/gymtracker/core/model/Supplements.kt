package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Tage, an denen ein Training begonnen wurde, auch ein laufendes oder kurzes. */
fun trainingDays(workouts: List<Workout>, zone: ZoneId): Set<LocalDate> = workouts.mapTo(HashSet()) { it.date(zone) }

private fun Supplement.isDueOn(day: LocalDate, trainingDays: Set<LocalDate>): Boolean =
    day >= startDate && (endDate == null || day < endDate) && when (days) {
        SupplementDays.Taeglich -> true
        is SupplementDays.Wochentage -> day.dayOfWeek in days.days
        SupplementDays.Trainingstage -> day in trainingDays
    }

private fun Supplement.dueKeys(day: LocalDate, trainingDays: Set<LocalDate>): List<IntakeKey> =
    if (isDueOn(day, trainingDays)) times.distinct().map { IntakeKey(id, day, it) } else emptyList()

/** Alles, was an diesem Tag fällig ist, nach Uhrzeit sortiert. [trainingDays] kommen aus der gleichnamigen Funktion. */
fun dueIntakes(supplements: List<Supplement>, day: LocalDate, trainingDays: Set<LocalDate>): List<IntakeKey> =
    supplements.flatMap { it.dueKeys(day, trainingDays) }.sortedBy { it.time }

/** Gibt es die Uhrzeit wegen der Zeitumstellung nicht, gilt sie eine Stunde später; gibt es sie zweimal, das erste Mal. */
private fun IntakeKey.dueAt(zone: ZoneId): Instant = date.atTime(time).atZone(zone).toInstant()

/** Was bis Mitternacht nicht abgehakt ist, gilt als vergessen. */
fun intakeStatus(key: IntakeKey, taken: Boolean, now: Instant, zone: ZoneId): IntakeStatus {
    val today = now.atZone(zone).toLocalDate()
    return when {
        taken -> IntakeStatus.GENOMMEN
        key.date < today -> IntakeStatus.VERGESSEN
        key.date > today || now < key.dueAt(zone) -> IntakeStatus.KOMMT_NOCH
        else -> IntakeStatus.OFFEN
    }
}

private fun takenKeys(logs: Collection<IntakeLog>): Set<IntakeKey> {
    val latest = HashMap<IntakeKey, IntakeLog>()
    for (log in logs) {
        val other = latest[log.key]
        if (other == null || log.loggedAt >= other.loggedAt) latest[log.key] = log
    }
    return latest.values.filter { it.taken }.mapTo(HashSet()) { it.key }
}

data class DueIntake(val supplement: Supplement, val key: IntakeKey, val status: IntakeStatus)

/** Fällige Einnahmen eines Tages mit ihrem Status, nach Uhrzeit sortiert. */
fun intakesOn(
    day: LocalDate,
    supplements: List<Supplement>,
    logs: Collection<IntakeLog>,
    trainingDays: Set<LocalDate>,
    now: Instant,
    zone: ZoneId,
): List<DueIntake> {
    val taken = takenKeys(logs)
    val byId = supplements.associateBy { it.id }
    return dueIntakes(supplements, day, trainingDays).map {
        DueIntake(byId.getValue(it.supplementId), it, intakeStatus(it, it in taken, now, zone))
    }
}

/** [OFFEN] gibt es nur heute, solange noch etwas fehlt. */
enum class SupplementDayState { GENOMMEN, TEILWEISE, VERGESSEN, OFFEN, NICHT_FAELLIG, ZUKUNFT }

data class SupplementDay(val date: LocalDate, val state: SupplementDayState)

data class SupplementOverview(val days: List<SupplementDay>) {
    val takenDays: Int get() = count(SupplementDayState.GENOMMEN)
    val partlyTakenDays: Int get() = count(SupplementDayState.TEILWEISE)
    val missedDays: Int get() = count(SupplementDayState.VERGESSEN)

    private fun count(state: SupplementDayState) = days.count { it.state == state }
}

fun supplementOverview(
    supplement: Supplement,
    month: YearMonth,
    logs: Collection<IntakeLog>,
    trainingDays: Set<LocalDate>,
    now: Instant,
    zone: ZoneId,
): SupplementOverview = supplementOverview(supplement, month.atDay(1), month.atEndOfMonth(), logs, trainingDays, now, zone)

/**
 * Ein Zustand je Tag von [from] bis [to] einschließlich. [logs] dürfen auch andere Supplements und Tage enthalten.
 *
 * Gezählt werden die Häkchen des Tages und nicht ihre Uhrzeiten, damit eine geänderte Uhrzeit alte Tage nicht auf
 * vergessen setzt.
 */
fun supplementOverview(
    supplement: Supplement,
    from: LocalDate,
    to: LocalDate,
    logs: Collection<IntakeLog>,
    trainingDays: Set<LocalDate>,
    now: Instant,
    zone: ZoneId,
): SupplementOverview {
    val taken = takenKeys(logs.filter { it.key.supplementId == supplement.id && it.key.date in from..to })
        .groupingBy { it.date }.eachCount()
    val today = now.atZone(zone).toLocalDate()
    val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { day ->
        SupplementDay(day, supplement.stateOf(day, taken[day] ?: 0, today, trainingDays))
    }
    return SupplementOverview(days.toList())
}

private fun Supplement.stateOf(day: LocalDate, taken: Int, today: LocalDate, trainingDays: Set<LocalDate>): SupplementDayState {
    // Ob an einem künftigen Tag trainiert wird, weiß noch niemand.
    val mayBeDue = if (day > today && days == SupplementDays.Trainingstage) setOf(day) else trainingDays
    val due = dueKeys(day, mayBeDue).size
    return when {
        taken > 0 && taken >= due -> SupplementDayState.GENOMMEN
        due == 0 -> SupplementDayState.NICHT_FAELLIG
        day > today -> SupplementDayState.ZUKUNFT
        day == today -> SupplementDayState.OFFEN
        taken > 0 -> SupplementDayState.TEILWEISE
        else -> SupplementDayState.VERGESSEN
    }
}

/**
 * Tage in Folge bis heute, an denen alles Fällige genommen wurde. Heute unterbricht nichts, solange noch Zeit ist. Tage,
 * an denen nichts fällig war, zählen nicht und unterbrechen auch nichts. Wie in [supplementOverview] zählt die Anzahl der
 * Häkchen und nicht ihre Uhrzeit.
 */
fun daysWithAllTaken(supplements: List<Supplement>, logs: Collection<IntakeLog>, trainingDays: Set<LocalDate>, today: LocalDate): Int {
    val taken = takenKeys(logs).groupingBy { it.supplementId to it.date }.eachCount()
    val first = supplements.minOfOrNull { it.startDate } ?: return 0
    var count = 0
    var day = today
    while (day >= first) {
        val due = supplements.filter { it.dueKeys(day, trainingDays).isNotEmpty() }
        val all = due.all { (taken[it.id to day] ?: 0) >= it.dueKeys(day, trainingDays).size }
        if (!all && day < today) break
        if (all && due.isNotEmpty()) count++
        day = day.minusDays(1)
    }
    return count
}

private val SNOOZE: Duration = Duration.ofMinutes(30)

fun snoozedUntil(now: Instant): Instant = now + SNOOZE

/** Nächste Erinnerung; mehrere Einnahmen zur selben Zeit kommen zusammen. */
data class Reminder(val at: Instant, val keys: List<IntakeKey>)

/** So weit wird nach der nächsten offenen Einnahme gesucht. Mehr als eine Woche braucht es nur bei Häkchen im Voraus. */
private const val LOOK_AHEAD_DAYS = 31L

/**
 * Die erste Erinnerung nach [now] über alle Supplements. [snoozed] sind verschobene Einnahmen mit ihrer neuen Zeit.
 *
 * Nach jeder Erinnerung, jedem Häkchen, jeder Änderung und jedem begonnenen Training neu berechnen, denn erst dann
 * werden Supplements für Trainingstage fällig.
 */
fun nextReminder(
    supplements: List<Supplement>,
    logs: Collection<IntakeLog>,
    snoozed: Map<IntakeKey, Instant>,
    trainingDays: Set<LocalDate>,
    now: Instant,
    zone: ZoneId,
): Reminder? {
    val taken = takenKeys(logs)
    val today = now.atZone(zone).toLocalDate()
    val byTime = HashMap<Instant, MutableSet<IntakeKey>>()

    for (supplement in supplements) {
        if (!supplement.reminder) continue
        for ((key, until) in snoozed) {
            if (key.supplementId == supplement.id && until > now && key !in taken) byTime.getOrPut(until, ::LinkedHashSet) += key
        }
        val first = maxOf(today, supplement.startDate)
        for (offset in 0..LOOK_AHEAD_DAYS) {
            val open = supplement.dueKeys(first.plusDays(offset), trainingDays).filter { it !in taken && it.dueAt(zone) > now }
            for (key in open) byTime.getOrPut(key.dueAt(zone), ::LinkedHashSet) += key
            if (open.isNotEmpty()) break
        }
    }
    return byTime.minByOrNull { it.key }?.let { (at, keys) -> Reminder(at, keys.toList()) }
}
