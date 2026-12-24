package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomPlaceRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSickRepository
import io.github.paixent.gymtracker.core.data.repository.RoomSupplementRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.CoinEntry
import io.github.paixent.gymtracker.core.model.CoinReason
import io.github.paixent.gymtracker.core.model.GymItem
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AchievementRepositoryTest : DatabaseTest() {
    private val achievements by lazy { achievementRepository(weeklyGoal = 1) }
    private val workouts by lazy { RoomWorkoutRepository(db) }
    private val zone = ZoneId.of("Europe/Vienna")
    private val today = LocalDate.of(2026, 12, 24)

    private suspend fun train(date: LocalDate, kg: Double = 60.0, placeId: Long? = null): Workout {
        val start = date.atTime(17, 0).atZone(zone).toInstant()
        val entry = WorkoutEntry(exerciseId = "barbell-bench-press", sets = List(8) { WorkoutSet(weightKg = kg, reps = 5, doneAt = start.plusSeconds(60)) })
        return workouts.saveFinished(Workout(title = "Torso", startedAt = start, endedAt = start.plusSeconds(3600), entries = listOf(entry), placeId = placeId))
    }

    private suspend fun progress(achievement: Achievement) = achievements.observe(today, zone).first().single { it.achievement == achievement }

    @Test
    fun `Geschafftes wird einmal eingetragen und bringt einmal Coins`() = runTest {
        assertEquals(emptyList<Achievement>(), achievements.collect(today, zone))
        train(today, kg = 100.0)

        val results = withContext(Dispatchers.IO) { List(4) { async { achievements.collect(today, zone) } }.awaitAll() }

        assertEquals(listOf(listOf(Achievement.ERSTES, Achievement.HUNDERTKILO, Achievement.BANK100)), results.filter { it.isNotEmpty() })
        assertEquals(
            setOf(
                CoinEntry("erfolg:erstes", 25, CoinReason.ERFOLG, today),
                CoinEntry("erfolg:hundertkilo", 75, CoinReason.ERFOLG, today),
                CoinEntry("erfolg:bank100", 250, CoinReason.ERFOLG, today),
            ),
            coinRepository().observeAll().first().toSet(),
        )
        assertEquals(emptyList<Achievement>(), achievements.collect(today.plusDays(1), zone))
        assertEquals(today, progress(Achievement.ERSTES).earnedOn)
        assertNull(progress(Achievement.BESUCHE10).earnedOn)
    }

    @Test
    fun `einmal Geschafftes bleibt, auch wenn das Training geloescht wird`() = runTest {
        val workout = train(today)
        achievements.collect(today, zone)
        workouts.delete(workout.id)

        assertEquals(emptyList<Achievement>(), achievements.collect(today, zone))
        assertEquals(0.0 to today, progress(Achievement.ERSTES).let { it.progress to it.earnedOn })
        assertEquals(25, coinRepository().observeBalance().first())
    }

    @Test
    fun `der Fortschritt kommt aus allen Teilen der App`() = runTest {
        val places = RoomPlaceRepository(db)
        val gyms = List(2) { places.save(Place(name = "Gym $it", lat = null, lon = null)).id }
        train(today.minusDays(20), kg = 80.0, placeId = gyms[0])
        train(today.minusDays(3), kg = 85.0, placeId = gyms[1])
        RoomSickRepository(db).save(SickPeriod(from = today.minusDays(12), to = today.minusDays(7)))
        val supplements = RoomSupplementRepository(db)
        val creatine = supplements.save(Supplement(name = "Kreatin", amount = "5 g", times = listOf(LocalTime.of(8, 0)), startDate = today.minusDays(90)))
        for (back in 0L..4L) supplements.log(IntakeLog(IntakeKey(creatine.id, today.minusDays(back), LocalTime.of(8, 0)), true, today.atStartOfDay(zone).toInstant()))
        gymRepository().buyItem(GymItem.MATTE)

        val seen = achievements.observe(today, zone).first().associate { it.achievement to it.progress }

        assertEquals(24, seen.size)
        assertEquals(2.0, seen.getValue(Achievement.BESUCHE50), 0.0)
        assertEquals(2.0, seen.getValue(Achievement.GYMS3), 0.0)
        assertEquals(7.0, seen.getValue(Achievement.GESUND90), 0.0)
        assertEquals(5.0, seen.getValue(Achievement.PILLEN30), 0.0)
        assertEquals(1.0, seen.getValue(Achievement.REKORDE10), 0.0)
        assertEquals(1.0, seen.getValue(Achievement.ZURUECK), 0.0)
        assertEquals("Ohne Coins kein Gerät", 0.0, seen.getValue(Achievement.GERAETE12), 0.0)
    }

    @Test
    fun `der Beobachter sieht neue Trainings und Erfolge`() = runTest {
        val seen = observe(achievements.observe(today, zone))
        assertEquals(0.0, seen.next()[0].progress, 0.0)
        train(today)
        assertEquals(1.0 to null, seen.next()[0].let { it.progress to it.earnedOn })
        achievements.collect(today, zone)
        assertEquals(today, seen.next()[0].earnedOn)
    }
}
