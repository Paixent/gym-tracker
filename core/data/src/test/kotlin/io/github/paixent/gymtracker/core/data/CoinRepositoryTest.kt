package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomSickRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWeeklyGoalRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.data.repository.toRow
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.Renovation
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CoinRepositoryTest : DatabaseTest() {
    private val coins by lazy { coinRepository() }
    private val day = LocalDate.of(2026, 12, 21)

    private val start = CoinEntry("start", 300, CoinReason.START, day)
    private val monday = CoinEntry("besuch:2026-12-21", 100, CoinReason.BESUCH, day)
    private val wednesday = CoinEntry("besuch:2026-12-23", 100, CoinReason.BESUCH, day.plusDays(2))

    @Test
    fun `neue Buchungen zaehlen genau einmal`() = runTest {
        assertEquals(listOf(start, monday), coins.syncEarned(listOf(start, monday)))
        assertEquals(listOf(wednesday), coins.syncEarned(listOf(start, monday, wednesday)))
        assertEquals(emptyList<CoinEntry>(), coins.syncEarned(listOf(start, monday, wednesday)))
        assertEquals(500, coins.observeBalance().first())
        assertEquals("neueste zuerst", listOf(wednesday, monday, start), coins.observeAll().first())
    }

    @Test
    fun `was nicht mehr gilt, verschwindet, geaenderte Betraege werden angepasst`() = runTest {
        coins.syncEarned(listOf(start, monday, wednesday))
        assertEquals(emptyList<CoinEntry>(), coins.syncEarned(listOf(start, wednesday.copy(amount = 120))))
        assertEquals(listOf(wednesday.copy(amount = 120), start), coins.observeAll().first())
    }

    @Test
    fun `Startguthaben und Kaeufe bleiben immer`() = runTest {
        coins.syncEarned(listOf(start, monday))
        gymRepository().buyItem(GymItem.MATTE, date = day)
        coins.syncEarned(emptyList())
        assertEquals(listOf(CoinReason.KAUF, CoinReason.START), coins.observeAll().first().map { it.reason }.sortedBy { it.name })
        assertEquals(200, coins.observeBalance().first())
    }

    @Test
    fun `Erfolge und Renovierungen bleiben beim Abgleich unberuehrt`() = runTest {
        sync(today = day)
        val achievement = CoinEntry("erfolg:erstes", 25, CoinReason.ERFOLG, day)
        db.coinDao().insert(achievement.toRow())
        gymRepository().renovate(Renovation.MUELL, day)
        assertEquals(emptyList<String>(), sync(today = day))
        assertEquals(
            listOf(CoinEntry("reno:muell", -100, CoinReason.RENOVIERUNG, day), achievement, start),
            coins.observeAll().first(),
        )
    }

    @Test
    fun `Abgleich nimmt nur an, was sich aus dem Verlauf ergibt`() {
        for (reason in listOf(CoinReason.KAUF, CoinReason.VERKAUF, CoinReason.ERFOLG, CoinReason.RENOVIERUNG)) {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking { coins.syncEarned(listOf(CoinEntry("x:1", -100, reason, day))) }
            }
        }
    }

    @Test
    fun `ohne Buchungen ist der Kontostand null`() = runTest {
        assertEquals(0, coins.observeBalance().first())
    }

    // Aus dem gespeicherten Verlauf

    private val zone = ZoneId.of("Europe/Vienna")

    private suspend fun train(date: LocalDate, kg: Double, exerciseId: String = "barbell-bench-press", sets: Int = 8): Workout {
        val start = date.atTime(17, 0).atZone(zone).toInstant()
        val entry = WorkoutEntry(exerciseId = exerciseId, sets = List(sets) { WorkoutSet(weightKg = kg, reps = 8, doneAt = start.plusSeconds(60)) })
        return RoomWorkoutRepository(db).saveFinished(
            Workout(title = "Tag A", startedAt = start, endedAt = start.plusSeconds(3600), entries = listOf(entry)),
        )
    }

    private suspend fun sync(today: LocalDate, weeklyGoal: Int = 3) = coinRepository(weeklyGoal).sync(zone, today).map { it.key }

    @Test
    fun `Startguthaben behaelt den Tag der ersten Nutzung`() = runTest {
        assertEquals(listOf("start"), sync(today = day))
        reopenDatabase()
        assertEquals(emptyList<String>(), sync(today = day.plusDays(9)))
        assertEquals(day, coinRepository().observeAll().first().single().date)
    }

    @Test
    fun `Besuch, Wochenziel und Rekord werden einmal gebucht und mit dem Training geloescht`() = runTest {
        sync(today = day)
        train(day, kg = 80.0)
        assertEquals(listOf("besuch:2026-12-21"), sync(day))
        val second = train(day.plusDays(2), kg = 90.0)
        train(day.plusDays(3), kg = 60.0, sets = 7)
        assertEquals(
            listOf("besuch:2026-12-23", "ziel:2026-12-21", "rekord:2026-12-23:barbell-bench-press"),
            sync(day.plusDays(3), weeklyGoal = 2),
        )
        assertEquals(emptyList<String>(), sync(day.plusDays(3), weeklyGoal = 2))

        RoomWorkoutRepository(db).delete(second.id)
        sync(day.plusDays(3), weeklyGoal = 2)
        assertEquals(listOf("besuch:2026-12-21", "start"), coins.observeAll().first().map { it.key })
    }

    @Test
    fun `ein neues Wochenziel aendert nichts an alten Wochen`() = runTest {
        train(day, kg = 80.0)
        assertEquals(true, "ziel:2026-12-21" in sync(day, weeklyGoal = 1))
        RoomWeeklyGoalRepository(db).change(from = 1, to = 4, day = day.plusWeeks(1))
        train(day.plusWeeks(1), kg = 80.0)
        assertEquals(listOf("besuch:2026-12-28"), sync(day.plusWeeks(1), weeklyGoal = 4))
        assertEquals(true, "ziel:2026-12-21" in coins.observeAll().first().map { it.key })
    }

    @Test
    fun `Krankheit und ausgeblendete eigene Uebungen zaehlen mit`() = runTest {
        val exercises = exerciseRepository()
        val own = exercises.add(Exercise("", "Eigene", equipment = Equipment.SONSTIGES, tracking = Tracking.GEWICHT_WDH, primary = listOf(Muscle.BRUST)))
        train(day, kg = 80.0, exerciseId = own.id)
        exercises.delete(own.id)
        RoomSickRepository(db).save(SickPeriod(from = day.plusDays(1), to = day.plusDays(2)))
        train(day.plusDays(3), kg = 90.0, exerciseId = own.id)

        val booked = sync(day.plusDays(3))

        assertEquals(listOf("comeback:2026-12-24", "rekord:2026-12-24:${own.id}"), booked.filter { "besuch" !in it && it != "start" })
    }
}
