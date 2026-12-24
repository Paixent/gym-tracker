package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ColorMixTest {
    @Test
    fun `Grau behält den Farbton von vorher`() {
        assertEquals(27, colorMix(0x777777, ColorMix(27, 50, 50)).hue)
        assertEquals(130, colorMix(0x777777).hue)
    }

    @Test
    fun `zerlegt und wieder gemischt ist es fast dieselbe Farbe`() {
        for (color in listOf(0x364F29, 0x29414F, 0x572018, 0x6E5A1C, 0xC9C6AE)) {
            val again = colorMix(color).color
            for (shift in listOf(16, 8, 0)) assertTrue("%06X wurde %06X".format(color, again), abs((color shr shift and 255) - (again shr shift and 255)) <= 6)
        }
    }

    @Test
    fun `jede Mischung ergibt eine gültige Farbe`() {
        for (hue in 0..360 step 30) for (strength in 0..100 step 25) for (lightness in 0..100 step 25) assertTrue(ColorMix(hue, strength, lightness).color in 0..0xFFFFFF)
    }
}
