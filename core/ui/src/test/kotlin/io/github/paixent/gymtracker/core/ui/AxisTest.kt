package io.github.paixent.gymtracker.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AxisTest {
    @Test
    fun `runde Schritte um die Werte`() {
        val axis = axisFor(listOf(88.7, 98.2))
        assertEquals(listOf(85.0, 90.0, 95.0, 100.0), axis.ticks)
    }

    @Test
    fun `auch ein einzelner oder immer gleicher Wert bekommt Platz`() {
        for (values in listOf(listOf(60.0), listOf(60.0, 60.0), listOf(0.0), listOf(12_345.0))) {
            val axis = axisFor(values)
            assertTrue("$values", axis.max > axis.min && axis.min <= values[0] && values[0] <= axis.max && axis.ticks.size in 2..5)
        }
    }

    @Test
    fun `große Zahlen in Tonnen`() {
        assertEquals("850", axisLabel(850.0))
        assertEquals("1,5t", axisLabel(1500.0))
    }
}
