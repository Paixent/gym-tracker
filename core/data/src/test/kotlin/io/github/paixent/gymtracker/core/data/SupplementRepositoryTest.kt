package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomSupplementRepository
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.SupplementDays
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class SupplementRepositoryTest : DatabaseTest() {
    private val supplements by lazy { RoomSupplementRepository(db) }
    private val day = LocalDate.of(2026, 12, 24)
    private val morning = LocalTime.of(8, 0)
    private val now = Instant.parse("2026-12-24T07:05:00Z")

    private val creatine = Supplement(name = "Kreatin", amount = "5 g", times = listOf(morning), startDate = day)

    @Test
    fun `alle Angaben kommen zurueck`() = runTest {
        val all = listOf(
            creatine,
            Supplement(
                name = "Magnesium",
                amount = "2 Kapseln",
                times = listOf(LocalTime.of(21, 30), LocalTime.of(7, 5)),
                days = SupplementDays.Wochentage(setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)),
                startDate = day,
                endDate = day.plusDays(30),
                reminder = false,
            ),
            creatine.copy(name = "Eiweiß", days = SupplementDays.Trainingstage),
        ).map { supplements.save(it) }

        assertEquals(all, supplements.observeAll().first())
        assertEquals(all[1], supplements.get(all[1].id))
        assertEquals(3, all.map { it.id }.toSet().size)
    }

    @Test
    fun `Aendern behaelt Id und Haken`() = runTest {
        val saved = supplements.save(creatine)
        supplements.log(IntakeLog(IntakeKey(saved.id, day, morning), taken = true, loggedAt = now))

        val changed = supplements.save(saved.copy(amount = "3 g", endDate = day.plusDays(1)))

        assertEquals(listOf(changed), supplements.observeAll().first())
        assertEquals(1, supplements.observeLogs(day, day).first().size)
    }

    @Test
    fun `Haken setzen, aendern und entfernen`() = runTest {
        val id = supplements.save(creatine).id
        val key = IntakeKey(id, day, morning)

        assertTrue(supplements.log(IntakeLog(key, taken = true, loggedAt = now)))
        assertEquals(listOf(IntakeLog(key, true, now)), supplements.observeLogs(day, day).first())

        val later = now.plusSeconds(60)
        supplements.log(IntakeLog(key, taken = false, loggedAt = later))
        assertEquals(listOf(IntakeLog(key, false, later)), supplements.observeLogs(day, day).first())

        supplements.clearLog(key)
        assertEquals(emptyList<IntakeLog>(), supplements.observeLogs(day, day).first())
    }

    @Test
    fun `Zeitraum schliesst beide Raender ein und ist geordnet`() = runTest {
        val id = supplements.save(creatine).id
        val keys = (4L downTo 0L).map { IntakeKey(id, day.minusDays(it), morning) } + IntakeKey(id, day, LocalTime.of(20, 0))
        keys.reversed().forEach { supplements.log(IntakeLog(it, true, now)) }

        assertEquals(keys.subList(1, 4), supplements.observeLogs(day.minusDays(3), day.minusDays(1)).first().map { it.key })
        assertEquals(keys, supplements.observeLogs(day.minusDays(10), day).first().map { it.key })
    }

    @Test
    fun `Loeschen nimmt die Haken mit`() = runTest {
        val gone = supplements.save(creatine).id
        val stays = supplements.save(creatine.copy(name = "Magnesium")).id
        for (id in listOf(gone, stays)) supplements.log(IntakeLog(IntakeKey(id, day, morning), true, now))

        supplements.delete(gone)

        assertNull(supplements.get(gone))
        assertEquals(listOf(stays), supplements.observeLogs(day, day).first().map { it.key.supplementId })
    }

    @Test
    fun `Genommen aus einer alten Benachrichtigung zu einem geloeschten Supplement`() = runTest {
        val id = supplements.save(creatine).id
        supplements.delete(id)
        assertFalse(supplements.log(IntakeLog(IntakeKey(id, day, morning), true, now)))
        assertEquals(0, db.count("intake_logs"))
    }

    @Test
    fun `verschobene Erinnerung uebersteht einen Neustart, bis abgehakt wird`() = runTest {
        val id = supplements.save(creatine).id
        val key = IntakeKey(id, day, morning)
        assertTrue(supplements.snooze(key, now.plusSeconds(1800)))
        assertTrue(supplements.snooze(key, now.plusSeconds(3600)))

        reopenDatabase()

        val reopened = RoomSupplementRepository(db)
        assertEquals(mapOf(key to now.plusSeconds(3600)), reopened.observeSnoozed().first())
        reopened.log(IntakeLog(key, taken = true, loggedAt = now))
        assertEquals(emptyMap<IntakeKey, Instant>(), reopened.observeSnoozed().first())
    }

    @Test
    fun `alte Verschiebungen sammeln sich nicht an`() = runTest {
        val id = supplements.save(creatine).id
        val keys = (0L..3L).map { IntakeKey(id, day.plusDays(it), morning) }
        keys.forEachIndexed { i, key -> supplements.snooze(key, now.plusSeconds(86_400L * i)) }
        assertEquals(keys.takeLast(2).toSet(), supplements.observeSnoozed().first().keys)
    }

    @Test
    fun `geloeschtes Supplement laesst sich nicht verschieben und nimmt Verschiebungen mit`() = runTest {
        val id = supplements.save(creatine).id
        val key = IntakeKey(id, day, morning)
        supplements.snooze(key, now)
        supplements.delete(id)
        assertEquals(0, db.count("intake_snoozes"))
        assertFalse(supplements.snooze(key, now))
        assertEquals(0, db.count("intake_snoozes"))
    }
}
