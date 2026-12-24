package io.github.paixent.gymtracker.core.model

import io.github.paixent.gymtracker.core.model.IntakeStatus.GENOMMEN
import io.github.paixent.gymtracker.core.model.IntakeStatus.KOMMT_NOCH
import io.github.paixent.gymtracker.core.model.IntakeStatus.OFFEN
import io.github.paixent.gymtracker.core.model.IntakeStatus.VERGESSEN
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupplementsTest {
    private val morning = LocalTime.of(8, 0)
    private val evening = LocalTime.of(21, 30)

    private val creatine = Supplement(id = 1, name = "Kreatin", amount = "5 g", times = listOf(morning), startDate = date("2026-01-01"))
    private val magnesium = Supplement(
        id = 2,
        name = "Magnesium",
        amount = "2 Kapseln",
        times = listOf(evening, morning),
        days = SupplementDays.Wochentage(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)),
        startDate = date("2026-01-01"),
    )
    private val shake = Supplement(
        id = 3,
        name = "Eiweiß",
        amount = "1 Shake",
        times = listOf(LocalTime.of(20, 0)),
        days = SupplementDays.Trainingstage,
        startDate = date("2026-01-01"),
    )

    private fun key(supplement: Supplement, day: String, time: LocalTime = supplement.times.first()) = IntakeKey(supplement.id, date(day), time)

    private fun taken(vararg keys: IntakeKey) = keys.map { IntakeLog(it, taken = true, loggedAt = TICKED) }

    // Fällige Einnahmen

    @Test
    fun `daily supplements are due every day`() {
        assertEquals(listOf(key(creatine, "2026-12-24")), dueIntakes(listOf(creatine), date("2026-12-24"), emptySet()))
    }

    @Test
    fun `weekdays decide and intakes are sorted by time`() {
        val thursday = dueIntakes(listOf(magnesium, creatine), date("2026-12-24"), emptySet())
        assertEquals(
            listOf(key(creatine, "2026-12-24"), key(magnesium, "2026-12-24", morning), key(magnesium, "2026-12-24", evening)).toSet(),
            thursday.toSet(),
        )
        assertEquals(listOf(morning, morning, evening), thursday.map { it.time })
        assertEquals(listOf(key(creatine, "2026-12-25")), dueIntakes(listOf(magnesium, creatine), date("2026-12-25"), emptySet()))
    }

    @Test
    fun `training day supplements need a started workout`() {
        val days = trainingDays(listOf(workoutWithSets("2026-12-24T23:30", 0, minutes = null), workoutWithSets("2026-12-22", 8)), BERLIN)
        assertEquals(1, dueIntakes(listOf(shake), date("2026-12-24"), days).size)
        assertEquals(1, dueIntakes(listOf(shake), date("2026-12-22"), days).size)
        assertTrue(dueIntakes(listOf(shake), date("2026-12-25"), days).isEmpty())
    }

    @Test
    fun `the start day is due, the end day is not`() {
        val limited = creatine.copy(startDate = date("2026-12-10"), endDate = date("2026-12-12"))
        val due = (9..13).filter { dueIntakes(listOf(limited), date("2026-12-%02d".format(it)), emptySet()).isNotEmpty() }
        assertEquals(listOf(10, 11), due)
    }

    @Test
    fun `the same time entered twice is due once`() {
        assertEquals(1, dueIntakes(listOf(creatine.copy(times = listOf(morning, morning))), date("2026-12-24"), emptySet()).size)
    }

    // Status

    private fun status(now: String, taken: Boolean = false, day: String = "2026-12-24") =
        intakeStatus(key(creatine, day), taken, at(now), BERLIN)

    @Test
    fun `an intake is open from its time until midnight`() {
        assertEquals(KOMMT_NOCH, status("2026-12-24T07:59"))
        assertEquals(OFFEN, status("2026-12-24T08:00"))
        assertEquals(OFFEN, status("2026-12-24T23:59"))
        assertEquals(VERGESSEN, status("2026-12-25T00:00"))
        assertEquals(KOMMT_NOCH, status("2026-12-23T12:00"))
    }

    @Test
    fun `a taken intake stays taken, also when ticked later or earlier`() {
        assertEquals(GENOMMEN, status("2026-12-24T07:00", taken = true))
        assertEquals(GENOMMEN, status("2026-12-30T12:00", taken = true))
    }

    @Test
    fun `an intake stays open when the clock is set back an hour`() {
        // Am 25. Oktober 2026 gibt es 2 bis 3 Uhr zweimal. Um 2:30 fällig, beim zweiten 2:10 schon vorbei.
        val key = IntakeKey(1, date("2026-10-25"), LocalTime.of(2, 30))
        val secondTime = Instant.parse("2026-10-25T01:10:00Z")
        assertEquals(LocalTime.of(2, 10), secondTime.atZone(BERLIN).toLocalTime())
        assertEquals(OFFEN, intakeStatus(key, false, secondTime, BERLIN))
    }

    @Test
    fun `lists the intakes of a day with their status`() {
        val logs = taken(key(magnesium, "2026-12-24", morning)) + IntakeLog(key(creatine, "2026-12-24"), taken = false, loggedAt = TICKED)
        val list = intakesOn(date("2026-12-24"), listOf(creatine, magnesium), logs, emptySet(), at("2026-12-24T12:00"), BERLIN)
        assertEquals(
            listOf("Kreatin" to OFFEN, "Magnesium" to GENOMMEN, "Magnesium" to KOMMT_NOCH),
            list.map { it.supplement.name to it.status },
        )
    }

    @Test
    fun `the last tick decides when there are several`() {
        val key = key(creatine, "2026-12-24")
        val logs = listOf(
            IntakeLog(key, taken = false, loggedAt = at("2026-12-24T10:00")),
            IntakeLog(key, taken = true, loggedAt = at("2026-12-24T09:00")),
        )
        assertEquals(OFFEN, intakesOn(key.date, listOf(creatine), logs, emptySet(), at("2026-12-24T12:00"), BERLIN).single().status)
    }

    // Übersicht

    private fun overview(supplement: Supplement, logs: List<IntakeLog>, now: String, month: YearMonth = YearMonth.of(2026, 12), training: Set<LocalDate> = emptySet()) =
        supplementOverview(supplement, month, logs, training, at(now), BERLIN)

    private fun SupplementOverview.state(day: Int) = days[day - 1].state

    @Test
    fun `month overview shows taken, missed, open and future days`() {
        val supplement = creatine.copy(startDate = date("2026-12-03"))
        val overview = overview(supplement, taken(key(creatine, "2026-12-03"), key(creatine, "2026-12-05")), "2026-12-06T12:00")

        assertEquals(31, overview.days.size)
        assertEquals(SupplementDayState.NICHT_FAELLIG, overview.state(2))
        assertEquals(SupplementDayState.GENOMMEN, overview.state(3))
        assertEquals(SupplementDayState.VERGESSEN, overview.state(4))
        assertEquals(SupplementDayState.GENOMMEN, overview.state(5))
        assertEquals(SupplementDayState.OFFEN, overview.state(6))
        assertEquals(SupplementDayState.ZUKUNFT, overview.state(7))
        assertEquals(2, overview.takenDays)
        assertEquals(1, overview.missedDays)
        assertEquals(0, overview.partlyTakenDays)
    }

    @Test
    fun `several intakes a day can be partly taken`() {
        val logs = taken(key(magnesium, "2026-12-03", morning), key(magnesium, "2026-12-07", morning), key(magnesium, "2026-12-07", evening))
        val overview = overview(magnesium, logs, "2026-12-10T22:00")
        assertEquals(SupplementDayState.TEILWEISE, overview.state(3))
        assertEquals(SupplementDayState.NICHT_FAELLIG, overview.state(4))
        assertEquals(SupplementDayState.GENOMMEN, overview.state(7))
        assertEquals(SupplementDayState.OFFEN, overview.state(10))
        assertEquals(1, overview.partlyTakenDays)
    }

    @Test
    fun `today counts as taken once everything is ticked`() {
        assertEquals(SupplementDayState.GENOMMEN, overview(creatine, taken(key(creatine, "2026-12-24")), "2026-12-24T09:00").state(24))
    }

    @Test
    fun `past days without workout are not due for training day supplements`() {
        val overview = overview(shake, emptyList(), "2026-12-10T12:00", training = setOf(date("2026-12-02")))
        assertEquals(SupplementDayState.NICHT_FAELLIG, overview.state(1))
        assertEquals(SupplementDayState.VERGESSEN, overview.state(2))
        assertEquals(SupplementDayState.NICHT_FAELLIG, overview.state(10))
        assertEquals(SupplementDayState.ZUKUNFT, overview.state(11))
    }

    @Test
    fun `a changed time of day keeps earlier days taken`() {
        val before = taken(IntakeKey(creatine.id, date("2026-12-03"), LocalTime.of(7, 0)))
        assertEquals(SupplementDayState.GENOMMEN, overview(creatine, before, "2026-12-10T12:00").state(3))
    }

    @Test
    fun `the overview works for any period`() {
        val logs = taken(key(creatine, "2026-12-31"), key(creatine, "2027-01-01"), key(magnesium, "2026-12-31", morning))
        val overview = supplementOverview(creatine, date("2026-12-30"), date("2027-01-02"), logs, emptySet(), at("2027-01-05T12:00"), BERLIN)
        assertEquals(2, overview.takenDays)
        assertEquals(2, overview.missedDays)
    }

    // Erinnerung

    private fun next(
        now: Instant,
        vararg supplements: Supplement,
        logs: List<IntakeLog> = emptyList(),
        snoozed: Map<IntakeKey, Instant> = emptyMap(),
        training: Set<LocalDate> = emptySet(),
        zone: ZoneId = BERLIN,
    ) = nextReminder(supplements.toList(), logs, snoozed, training, now, zone)

    @Test
    fun `the next reminder is the earliest intake after now`() {
        assertEquals(Reminder(at("2026-12-24T08:00"), listOf(key(creatine, "2026-12-24"))), next(at("2026-12-24T07:00"), creatine))
        assertEquals(at("2026-12-25T08:00"), next(at("2026-12-24T08:00"), creatine)?.at)
    }

    @Test
    fun `intakes at the same time share one reminder`() {
        val reminder = next(at("2026-12-24T07:00"), creatine, magnesium)!!
        assertEquals(setOf(key(creatine, "2026-12-24"), key(magnesium, "2026-12-24", morning)), reminder.keys.toSet())
    }

    @Test
    fun `reminders continue over month and year ends`() {
        assertEquals(at("2027-01-01T08:00"), next(at("2026-12-31T22:00"), creatine)?.at)
        // Montag und Donnerstag: nach dem 28. Februar, einem Sonntag, kommt Montag, der 1. März.
        assertEquals(at("2027-03-01T08:00"), next(at("2027-02-28T12:00"), magnesium)?.at)
    }

    @Test
    fun `taken intakes are skipped`() {
        assertEquals(at("2026-12-25T08:00"), next(at("2026-12-24T07:00"), creatine, logs = taken(key(creatine, "2026-12-24")))?.at)
    }

    @Test
    fun `no reminder when switched off, ended or without days`() {
        assertNull(next(at("2026-12-24T07:00"), creatine.copy(reminder = false)))
        assertNull(next(at("2026-12-24T07:00"), creatine.copy(endDate = date("2026-12-24"))))
        assertNull(next(at("2026-12-24T07:00"), creatine.copy(days = SupplementDays.Wochentage(emptySet()))))
        assertNull(next(at("2026-12-24T07:00")))
    }

    @Test
    fun `a supplement that starts much later is found`() {
        assertEquals(at("2027-06-01T08:00"), next(at("2026-12-24T07:00"), creatine.copy(startDate = date("2027-06-01")))?.at)
    }

    @Test
    fun `training day supplements remind only after a workout has started`() {
        assertNull(next(at("2026-12-24T18:00"), shake))
        assertEquals(at("2026-12-24T20:00"), next(at("2026-12-24T18:00"), shake, training = setOf(date("2026-12-24")))?.at)
    }

    @Test
    fun `snoozing reminds again after half an hour`() {
        val now = at("2026-12-24T08:05")
        val snoozed = mapOf(key(creatine, "2026-12-24") to snoozedUntil(now))
        assertEquals(Reminder(at("2026-12-24T08:35"), listOf(key(creatine, "2026-12-24"))), next(now, creatine, snoozed = snoozed))
        assertEquals(at("2026-12-25T08:00"), next(at("2026-12-24T08:35"), creatine, snoozed = snoozed)?.at)
    }

    @Test
    fun `a snoozed intake that was taken, deleted or switched off stays quiet`() {
        val now = at("2026-12-24T08:05")
        val key = key(creatine, "2026-12-24")
        val snoozed = mapOf(key to snoozedUntil(now))
        assertEquals(at("2026-12-25T08:00"), next(now, creatine, logs = taken(key), snoozed = snoozed)?.at)
        assertNull(next(now, snoozed = snoozed))
        assertNull(next(now, creatine.copy(reminder = false), snoozed = snoozed))
    }

    @Test
    fun `snoozing shortly before midnight still reminds`() {
        val late = creatine.copy(times = listOf(LocalTime.of(23, 45)))
        val now = at("2026-12-24T23:50")
        assertEquals(at("2026-12-25T00:20"), next(now, late, snoozed = mapOf(key(late, "2026-12-24") to snoozedUntil(now)))?.at)
    }

    @Test
    fun `reminders keep their local time when the clocks change`() {
        assertEquals(Instant.parse("2026-03-28T07:00:00Z"), next(at("2026-03-28T00:00"), creatine)?.at)
        assertEquals(Instant.parse("2026-03-29T06:00:00Z"), next(at("2026-03-29T00:00"), creatine)?.at)
        assertEquals(Instant.parse("2026-10-25T07:00:00Z"), next(at("2026-10-25T00:00"), creatine)?.at)
    }

    @Test
    fun `a time skipped by the clock change is reminded later that night`() {
        val night = creatine.copy(times = listOf(LocalTime.of(2, 30)))
        assertEquals(at("2026-03-29T03:30"), next(at("2026-03-29T01:00"), night)?.at)
    }

    @Test
    fun `a time that exists twice is reminded once`() {
        val night = creatine.copy(times = listOf(LocalTime.of(2, 30)))
        val first = Instant.parse("2026-10-25T00:30:00Z")
        assertEquals(first, next(at("2026-10-25T00:00"), night)?.at)
        assertEquals(at("2026-10-26T02:30"), next(first, night)?.at)
    }

    @Test
    fun `days without a midnight work as well`() {
        // In Kairo springt die Uhr am 24. April 2026 von 0 auf 1 Uhr.
        val cairo = ZoneId.of("Africa/Cairo")
        val late = creatine.copy(times = listOf(LocalTime.of(0, 15)))
        val before = Instant.parse("2026-04-23T21:30:00Z")
        assertEquals(Instant.parse("2026-04-23T22:15:00Z"), next(before, late, zone = cairo)?.at)
        assertEquals(VERGESSEN, intakeStatus(key(late, "2026-04-23"), false, Instant.parse("2026-04-23T22:00:00Z"), cairo))
    }
}
