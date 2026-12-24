package io.github.paixent.gymtracker.core.model

import java.time.Duration
import java.time.LocalTime
import java.time.YearMonth
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fünf Jahre Daten: 800 Trainings mit je 20 Sätzen. Jede einzelne Auswertung muss in wenigen Millisekunden fertig sein. */
class FiveYearsTest {
    private val random = Random(5)
    private val today = date("2026-12-24")
    private val firstDay = today.minusDays(800L * 16 / 7 + 5)
    private val exercises = List(60) { i ->
        exercise(
            id = "exercise-$i",
            nameDe = "Übung $i",
            tracking = if (i % 10 == 0) Tracking.KOERPERGEWICHT_WDH else Tracking.GEWICHT_WDH,
            primary = listOf(Muscle.entries[i % Muscle.entries.size]),
            secondary = listOf(Muscle.entries[(i * 7 + 3) % Muscle.entries.size]),
        )
    }.associateBy { it.id }

    /** Alle ein bis vier Tage ein Training mit fünf Übungen und langsam steigenden Gewichten. */
    private val workouts: List<Workout> = List(800) { n ->
        workout(
            firstDay.plusDays(n * 16L / 7).toString(),
            *Array(5) { e ->
                val exercise = exercises.getValue("exercise-${(n * 5 + e) % 60}")
                entry(exercise, *Array(4) { set(20.0 + (n / 40) * 2.5 + random.nextInt(4), 5 + random.nextInt(8)) })
            },
            bodyWeight = 80.0,
            planDayId = n % 3L + 1,
            id = n + 1L,
        )
    }
    private val sick = List(25) { firstDay.plusDays(it * 70L + 10) }.map { SickPeriod(from = it, to = it.plusDays(4)) }
    private val now = at("2026-12-24T12:00")

    private val slow = ArrayList<String>()

    /** Mehrere Läufe, der schnellste zählt: So stören weder das Aufwärmen der Laufzeit noch andere Programme. */
    private fun <T> measured(name: String, compute: () -> T): T {
        var result: T? = null
        val fastest = (1..12).minOf {
            val start = System.nanoTime()
            result = compute()
            System.nanoTime() - start
        }
        if (fastest > LIMIT.toNanos()) slow += "$name: ${fastest / 1_000_000} ms"
        return checkNotNull(result)
    }

    @Test
    fun `every statistic is quick with five years of data`() {
        assertEquals(16_000, workouts.sumOf { it.doneSets })
        val rules = GameRules()
        val some = exercises.values.first()

        val days = measured("Besuchstage") { visitDays(workouts, BERLIN, rules) }
        assertEquals(800, days.size)
        assertEquals(800, measured("Besuche pro Woche") { visitsPerWeek(days) }.values.sum())
        assertEquals(800, measured("Besuche pro Monat") { visitsPerMonth(days) }.values.sum())

        val goals = WeeklyGoals(List(20) { GoalChange(firstDay.plusDays(it * 90L), 1 + it % 2) }, initial = 2)
        assertTrue(measured("Serie") { streak(days, sick, today, goals) }.weeks > 200)

        val coins = measured("Coins") { entriesFor(CoinHistory(firstDay, workouts, sick, exercises, goals, BERLIN), rules) }
        assertEquals(coins.size, coins.map { it.key }.toSet().size)
        assertTrue(measured("Guthaben") { CoinLedger(coins).balance } > 80_000)

        val calendar = measured("Kalender anlegen") { TrainingCalendar(workouts, sick, exercises, BERLIN, rules) }
        measured("Kalender, zwölf Monate") { (1..12).map { calendar.month(YearMonth.of(2025, it), today) } }

        assertEquals(800, measured("Menge pro Training") { volumePerWorkout(workouts, exercises, BERLIN) }.size)
        assertTrue(measured("Menge pro Woche") { volumePerWeek(workouts, exercises, today, BERLIN) }.size > 260)
        // Jede Übung hat hier genau einen Haupt- und einen Hilfsmuskel; liegen beide in einer Gruppe, zählt nur der Hauptmuskel.
        assertTrue(measured("Sätze pro Muskelgruppe") { setsPerMuscleGroup(workouts, exercises, firstDay, today, BERLIN) }.values.sum() in 16_000.0..24_000.0)
        assertEquals(125, measured("Kranktage") { sickDaysPerYear(sick) }.values.sum())
        assertEquals(Duration.ofHours(1), measured("Dauer") { averageDuration(workouts) })

        assertTrue(measured("Fortschritt") { exerciseProgress(some.id, workouts, exercises, BERLIN) }.points.size > 60)
        assertTrue(measured("Bestwerte") { exerciseRecords(some.id, workouts, exercises) }.heaviest != null)
        measured("Rekorde im letzten Training") { brokenRecords(workouts.last(), workouts, exercises) }

        assertEquals(60, measured("Letztes Mal") { lastSets(workouts) }.size)

        val supplements = List(5) { Supplement(it + 1L, "S$it", "1", listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), startDate = firstDay) }
        val logs = days.flatMap { day -> supplements.flatMap { s -> s.times.map { IntakeLog(IntakeKey(s.id, day, it), true, TICKED) } } }
        val training = measured("Trainingstage") { trainingDays(workouts, BERLIN) }
        measured("Supplement-Übersicht") { supplementOverview(supplements[0], YearMonth.of(2026, 12), logs, training, now, BERLIN) }
        assertEquals(800, measured("Supplement, alle Tage") { supplementOverview(supplements[0], firstDay, today, logs, training, now, BERLIN) }.takenDays)
        assertTrue(measured("Nächste Erinnerung") { nextReminder(supplements, logs, emptyMap(), training, now, BERLIN) } != null)

        val places = List(12) { Place(it + 1L, "Gym $it", 52.0, 13.0) }
        val placed = workouts.map { it.copy(placeId = it.id % 12 + 1) }
        assertEquals(12, measured("Besuchte Gyms") { visitedPlaces(placed, places, BERLIN) }.size)
        val input = AchievementInput(placed, sick, exercises, goals, supplements, logs, GymState(), today, BERLIN)
        assertEquals(800.0, measured("Erfolge") { achievementProgress(input) }.getValue(Achievement.BESUCHE250), 0.0)

        assertTrue("Zu langsam: $slow", slow.isEmpty())
    }

    private companion object {
        /** Großzügig, damit ein ausgelasteter Rechner den Test nicht scheitern lässt. Üblich sind unter 5 ms. */
        val LIMIT: Duration = Duration.ofMillis(60)
    }
}
