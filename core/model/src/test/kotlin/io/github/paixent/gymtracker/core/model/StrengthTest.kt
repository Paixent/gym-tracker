package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrengthTest {
    // estimatedOneRepMax

    @Test
    fun `estimates the maximum from weight and reps`() {
        assertEquals(100.0, estimatedOneRepMax(75.0, 10)!!, 1e-9)
        assertEquals(93.33, estimatedOneRepMax(80.0, 5)!!, 0.005)
    }

    @Test
    fun `one rep is the maximum itself`() {
        assertEquals(120.0, estimatedOneRepMax(120.0, 1)!!, 0.0)
    }

    @Test
    fun `no estimate above ten reps`() {
        assertNull(estimatedOneRepMax(60.0, 11))
    }

    @Test
    fun `no estimate without reps or weight`() {
        assertNull(estimatedOneRepMax(60.0, 0))
        assertNull(estimatedOneRepMax(60.0, -3))
        assertNull(estimatedOneRepMax(0.0, 5))
        assertNull(estimatedOneRepMax(-10.0, 5))
        assertNull(estimatedOneRepMax(Double.NaN, 5))
    }

    // Trainingsmenge

    @Test
    fun `set volume is weight times reps`() {
        assertEquals(800.0, set(80.0, 10).volumeKg(Tracking.GEWICHT_WDH, bodyWeightKg = null), 0.0)
    }

    @Test
    fun `warm-up sets and open sets have no volume`() {
        assertEquals(0.0, warmUp(40.0, 10).volumeKg(Tracking.GEWICHT_WDH, null), 0.0)
        assertEquals(0.0, set(80.0, 10, done = false).volumeKg(Tracking.GEWICHT_WDH, null), 0.0)
    }

    @Test
    fun `sets with missing or senseless values have no volume`() {
        assertEquals(0.0, set(80.0, null).volumeKg(Tracking.GEWICHT_WDH, null), 0.0)
        assertEquals(0.0, set(null, 10).volumeKg(Tracking.GEWICHT_WDH, null), 0.0)
        assertEquals(0.0, set(-5.0, 10).volumeKg(Tracking.GEWICHT_WDH, null), 0.0)
        assertEquals(0.0, set(80.0, -1).volumeKg(Tracking.GEWICHT_WDH, null), 0.0)
    }

    @Test
    fun `body weight counts together with extra weight or support`() {
        val tracking = Tracking.KOERPERGEWICHT_WDH
        assertEquals(800.0, set(null, 10).volumeKg(tracking, 80.0), 0.0)
        assertEquals(900.0, set(10.0, 10).volumeKg(tracking, 80.0), 0.0)
        assertEquals(500.0, set(-30.0, 10).volumeKg(tracking, 80.0), 0.0)
    }

    @Test
    fun `support above the body weight never gives negative volume`() {
        assertEquals(0.0, set(-90.0, 10).volumeKg(Tracking.KOERPERGEWICHT_WDH, 80.0), 0.0)
    }

    @Test
    fun `without a known body weight only positive extra weight counts`() {
        val tracking = Tracking.KOERPERGEWICHT_WDH
        assertEquals(100.0, set(10.0, 10).volumeKg(tracking, null), 0.0)
        assertEquals(0.0, set(-30.0, 10).volumeKg(tracking, null), 0.0)
        assertEquals(0.0, set(null, 10).volumeKg(tracking, null), 0.0)
    }

    @Test
    fun `time and distance have no volume`() {
        assertEquals(0.0, set(20.0, 1, seconds = 60).volumeKg(Tracking.ZEIT, 80.0), 0.0)
        assertEquals(0.0, set(meters = 5000).volumeKg(Tracking.STRECKE, 80.0), 0.0)
    }

    @Test
    fun `workout volume adds all exercises with the body weight of that day`() {
        val workout = workout(
            "2026-12-24",
            entry(BENCH, warmUp(40.0, 10), set(80.0, 10), set(80.0, 8)),
            entry(PULL_UP, set(null, 10)),
            entry(PLANK, set(seconds = 60)),
            bodyWeight = 80.0,
        )
        assertEquals(1440.0 + 800.0, workout.volumeKg(EXERCISES), 0.0)
        assertEquals(1440.0, workout.entries[0].volumeKg(BENCH, 80.0), 0.0)
    }

    @Test
    fun `a deleted exercise still counts with weight times reps`() {
        val workout = workout("2026-12-24", entry(exercise("eigene-weg", "Weg"), set(50.0, 10), set(null, 12)))
        assertEquals(500.0, workout.volumeKg(EXERCISES), 0.0)
    }

    // Fortschritt

    @Test
    fun `progress has one point per day with best values`() {
        val history = listOf(
            workout("2026-12-24", entry(BENCH, set(85.0, 5), set(80.0, 10), set(85.0, 6))),
            workout("2026-12-21", entry(BENCH, set(80.0, 8))),
        )

        val points = exerciseProgress(BENCH.id, history, EXERCISES, BERLIN).points

        assertEquals(listOf(date("2026-12-21"), date("2026-12-24")), points.map { it.date })
        // 80 × 10 ergibt 106,7 und schlägt 85 × 6 mit 102,0.
        assertEquals(106.67, points[1].bestOneRepMaxKg!!, 0.005)
        assertEquals(85.0, points[1].heaviest!!.weightKg!!, 0.0)
        assertEquals(6, points[1].heaviest!!.reps)
        assertEquals(425.0 + 800.0 + 510.0, points[1].volumeKg, 0.0)
    }

    @Test
    fun `two workouts on one day become one point`() {
        val history = listOf(
            workout("2026-12-24T08:00", entry(BENCH, set(80.0, 5))),
            workout("2026-12-24T19:00", entry(BENCH, set(90.0, 3))),
        )

        val point = exerciseProgress(BENCH.id, history, EXERCISES, BERLIN).points.single()

        assertEquals(670.0, point.volumeKg, 0.0)
        assertEquals(90.0, point.heaviest!!.weightKg!!, 0.0)
    }

    @Test
    fun `days without a counting set of the exercise are left out`() {
        val history = listOf(
            workout("2026-12-20", entry(BENCH, warmUp(40.0, 10))),
            workout("2026-12-21", entry(BENCH, set(80.0, 8, done = false))),
            workout("2026-12-22", entry(SQUAT, set(100.0, 5))),
        )
        assertTrue(exerciseProgress(BENCH.id, history, EXERCISES, BERLIN).points.isEmpty())
        assertTrue(exerciseProgress(BENCH.id, emptyList(), EXERCISES, BERLIN).points.isEmpty())
    }

    @Test
    fun `more than ten reps give no maximum but still a heaviest set`() {
        val point = exerciseProgress(BENCH.id, listOf(workout("2026-12-24", entry(BENCH, set(60.0, 15)))), EXERCISES, BERLIN).points.single()
        assertNull(point.bestOneRepMaxKg)
        assertEquals(60.0, point.heaviest!!.weightKg!!, 0.0)
    }

    @Test
    fun `body weight exercises only get a maximum when the body weight is known`() {
        val history = listOf(
            workout("2026-12-21", entry(PULL_UP, set(10.0, 5))),
            workout("2026-12-24", entry(PULL_UP, set(-20.0, 10), set(10.0, 6)), bodyWeight = 80.0),
        )

        val points = exerciseProgress(PULL_UP.id, history, EXERCISES, BERLIN).points

        // Sonst spränge die Kurve von 11,7 auf 108 kg, sobald jemand sein Gewicht einträgt.
        assertNull(points[0].bestOneRepMaxKg)
        assertEquals(108.0, points[1].bestOneRepMaxKg!!, 1e-9)
        assertEquals(10.0, points[1].heaviest!!.weightKg!!, 0.0)
    }

    @Test
    fun `time and distance progress shows the best single set`() {
        val history = listOf(
            workout("2026-12-24", entry(PLANK, set(seconds = 60), set(seconds = 75)), entry(RUN, set(meters = 3000, seconds = 1200))),
        )
        val plank = exerciseProgress(PLANK.id, history, EXERCISES, BERLIN).points.single()
        assertEquals(75, plank.longestSeconds)
        assertNull(plank.heaviest)
        assertEquals(3000, exerciseProgress(RUN.id, history, EXERCISES, BERLIN).points.single().farthestMeters)
    }

    @Test
    fun `a workout across midnight belongs to the day it started`() {
        val history = listOf(workout("2026-12-31T23:30", entry(BENCH, set(80.0, 5)), minutes = 90))
        assertEquals(date("2026-12-31"), exerciseProgress(BENCH.id, history, EXERCISES, BERLIN).points.single().date)
    }
}
