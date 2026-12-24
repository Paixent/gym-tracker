package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SetFieldsTest {
    private val running = workout("2026-12-24", entry(BENCH, set(60.0, 10), set(60.0, 10, done = false), set(60.0, 8, done = false), set(50.0, 8, done = false)), minutes = null)

    private fun Workout.weights() = entries[0].sets.map { it.weightKg }

    @Test
    fun `ein neues Gewicht gilt für alle offenen Sätze danach mit demselben Gewicht`() {
        assertEquals(listOf(60.0, 62.5, 62.5, 50.0), running.setValue(0, 1, SetField.GEWICHT, 62.5, BENCH).weights())
    }

    @Test
    fun `abgehakte Sätze danach bleiben, wie sie sind`() {
        val ticked = workout("2026-12-24", entry(BENCH, set(60.0, 10, done = false), set(60.0, 10)), minutes = null)
        assertEquals(listOf(65.0, 60.0), ticked.setValue(0, 0, SetField.GEWICHT, 65.0, BENCH).weights())
    }

    @Test
    fun `Wiederholungen gelten nur für den einen Satz`() {
        assertEquals(listOf(10, 12, 8, 8), running.setValue(0, 1, SetField.WIEDERHOLUNGEN, 12.0, BENCH).entries[0].sets.map { it.reps })
    }

    @Test
    fun `Werte bleiben in ihren Grenzen`() {
        assertEquals(0.0, running.setValue(0, 1, SetField.GEWICHT, -5.0, BENCH).weights()[1]!!, 0.0)
        assertEquals(999.0, running.setValue(0, 1, SetField.GEWICHT, 5000.0, BENCH).weights()[1]!!, 0.0)
        assertEquals(1, running.setValue(0, 1, SetField.WIEDERHOLUNGEN, 0.0, BENCH).entries[0].sets[1].reps)
    }

    @Test
    fun `unsinnige Werte und Stellen ändern nichts`() {
        assertSame(running, running.setValue(0, 1, SetField.GEWICHT, Double.NaN, BENCH))
        assertSame(running, running.setValue(0, 9, SetField.GEWICHT, 60.0, BENCH))
        assertSame(running, running.setValue(3, 0, SetField.GEWICHT, 60.0, BENCH))
    }

    @Test
    fun `Kilometer und Minuten werden als Meter und Sekunden gespeichert`() {
        val run = workout("2026-12-24", entry(RUN, set(done = false)), minutes = null)
        val changed = run.setValue(0, 0, SetField.KILOMETER, 2.5, RUN).setValue(0, 0, SetField.MINUTEN, 14.0, RUN).entries[0].sets[0]
        assertEquals(2500, changed.meters)
        assertEquals(840, changed.seconds)
        assertEquals("2,5", SetField.KILOMETER.textOf(changed))
        assertEquals("14", SetField.MINUTEN.textOf(changed))
    }

    @Test
    fun `Sätze als kurzer Text`() {
        assertEquals("77,5 × 8", set(77.5, 8).text(Tracking.GEWICHT_WDH))
        assertEquals("77,5 kg × 8", set(77.5, 8).textWithUnit(Tracking.GEWICHT_WDH))
        assertEquals("12 Wdh", set(reps = 12).text(Tracking.KOERPERGEWICHT_WDH))
        assertEquals("+10 × 8", set(10.0, 8).text(Tracking.KOERPERGEWICHT_WDH))
        assertEquals("45 s", set(seconds = 45).text(Tracking.ZEIT))
        assertEquals("2,5 km", set(meters = 2500).text(Tracking.STRECKE))
        assertEquals("0 × 0", set().text(null))
    }
}
