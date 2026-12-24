package io.github.paixent.gymtracker.feature.training

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberFieldTest {
    private fun type(keys: String) = keys.fold("", ::typed)

    @Test
    fun tippen() {
        assertEquals("77,5", type("77,5"))
        assertEquals("0,5", type(",5"))
        assertEquals("7,5", type("7,,5"))
        assertEquals("7", type("77<"))
        assertEquals("", type("<"))
        assertEquals("-10", type("10-"))
        assertEquals("10", type("10--"))
        assertEquals("123456", type("12345678"))
    }

    @Test
    fun lesen() {
        assertEquals(77.5, parseTyped("77,5")!!, 0.0)
        assertEquals(-12.5, parseTyped("-12,5")!!, 0.0)
        assertEquals(7.0, parseTyped("7,")!!, 0.0)
        for (text in listOf("", "-", "-,")) assertNull(text, parseTyped(text))
    }
}
