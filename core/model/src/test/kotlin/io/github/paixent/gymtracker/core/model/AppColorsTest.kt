package io.github.paixent.gymtracker.core.model

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppColorsTest {
    private fun hex(color: Int): String = "#%06X".format(color)

    private fun AppColors.byRole(): Map<String, Int> = mapOf(
        "bg" to bg, "surface" to surface, "surfaceHigh" to surfaceHigh, "line" to line, "lineStrong" to lineStrong,
        "steel" to steel, "muted" to muted, "text" to text, "accent" to accent, "onAccent" to onAccent,
        "accentEdge" to accentEdge, "accentLine" to accentLine, "accentText" to accentText, "accentDim" to accentDim,
        "level1" to level1, "level2" to level2, "level3" to level3, "danger" to danger,
    )

    @Test
    fun `gives the same colors as the simulation`() {
        val lines = javaClass.getResourceAsStream("/farben-aus-der-simulation.txt")!!.bufferedReader().readLines().filter { !it.startsWith("# ") }
        assertEquals(180, lines.size)
        for (line in lines) {
            val parts = line.split(' ')
            val design = AppDesign(parts[0].drop(1).toInt(16), AppBackground.valueOf(parts[1]))
            val expected = parts.drop(2).associate { it.substringBefore('=') to it.substringAfter('=') }
            assertEquals("${parts[0]} ${parts[1]}", expected, design.colors().byRole().mapValues { hex(it.value) })
        }
    }

    @Test
    fun `every color stays readable on every background`() {
        val random = Random(7)
        repeat(300) {
            val color = random.nextInt(0x1000000)
            for (background in AppBackground.entries) {
                val colors = AppDesign(color, background).colors()
                val name = "${hex(color)} $background"
                assertTrue(name, contrast(colors.onAccent, colors.accent) >= 4.5)
                for (ground in listOf(colors.bg, colors.surface, colors.surfaceHigh)) {
                    assertTrue(name, contrast(colors.text, ground) >= 7)
                    assertTrue(name, contrast(colors.accentText, ground) >= 4.5)
                    assertTrue(name, contrast(colors.accentLine, ground) >= 3)
                    assertTrue(name, contrast(colors.danger, ground) >= 4.5)
                }
            }
        }
    }

    @Test
    fun `im schlichten Stil bleibt jede Farbe auf jedem Hintergrund lesbar`() {
        val random = Random(7)
        repeat(300) {
            val color = random.nextInt(0x1000000)
            for (background in AppBackground.entries) {
                val colors = AppDesign(color, background, AppStyle.SCHLICHT).colors()
                val name = "${hex(color)} $background"
                assertTrue(name, contrast(colors.onAccent, colors.accent) >= 4.5)
                assertTrue(name, contrast(colors.onButton, colors.button) >= 7)
                assertTrue(name, contrast(colors.text, colors.thumb) >= 7)
                assertTrue(name, contrast(colors.onThumb, colors.thumb) >= 7)
                for (ground in listOf(colors.bg, colors.surface, colors.surfaceHigh)) {
                    assertTrue(name, contrast(colors.text, ground) >= 7)
                    assertTrue(name, contrast(colors.muted, ground) >= 4.5)
                    assertTrue(name, contrast(colors.accentText, ground) >= 4.5)
                    // Ohne Rand muss ein Haken oder Balken allein durch seine Farbe auffallen.
                    assertTrue(name, contrast(colors.accent, ground) >= 3)
                    assertTrue(name, contrast(colors.accentEdge, ground) >= 3)
                    assertTrue(name, contrast(colors.accentLine, ground) >= 3)
                    assertTrue(name, contrast(colors.danger, ground) >= 4.5)
                    assertTrue(name, contrast(colors.button, ground) >= 7)
                }
            }
        }
    }

    @Test
    fun `schlichte Flächen hängen nicht von der gewählten Farbe ab`() {
        for (background in AppBackground.entries) {
            val grounds = listOf(0x364F29, 0x572018, 0x29414F, 0x000000, 0xFFFFFF).map { color ->
                AppDesign(color, background, AppStyle.SCHLICHT).colors().run { listOf(bg, surface, surfaceHigh, line, muted, text, button, onButton, thumb) }
            }
            assertEquals("$background", 1, grounds.distinct().size)
        }
    }

    @Test
    fun `schlicht hebt Karten ohne Rand vom Grund ab`() {
        val light = AppDesign(background = AppBackground.HELL, style = AppStyle.SCHLICHT).colors()
        assertEquals(0xFFFFFF, light.surface)
        assertNotEquals(light.bg, light.surface)
        assertEquals(0x000000, AppDesign(background = AppBackground.SCHWARZ, style = AppStyle.SCHLICHT).colors().bg)
        assertEquals(null, light.edge)
    }

    @Test
    fun `der klassische Stil füllt Haupttaste und Auswahl mit der gewählten Farbe`() {
        for (background in AppBackground.entries) AppDesign(0x29414F, background).colors().run {
            assertEquals(accent, button)
            assertEquals(onAccent, onButton)
            assertEquals(accentEdge, buttonEdge)
            assertEquals(accent, thumb)
            assertEquals(line, edge)
            assertEquals(lineStrong, edgeStrong)
        }
    }

    @Test
    fun `the chosen color is used unchanged when it is visible`() {
        assertEquals(0x364F29, AppDesign().colors().accent)
        val onItself = AppDesign(0x000000, AppBackground.SCHWARZ).colors()
        assertNotEquals(0x000000, onItself.accent)
    }

    @Test
    fun `black background is really black`() {
        assertEquals(0x000000, AppDesign(background = AppBackground.SCHWARZ).colors().bg)
    }

    @Test
    fun `bits above the color do not matter`() {
        assertEquals(AppDesign(0x364F29).colors(), AppDesign(0xFF364F29.toInt()).colors())
    }

    @Test
    fun `contrast of black and white is the highest possible`() {
        assertEquals(21.0, contrast(0x000000, 0xFFFFFF), 1e-9)
        assertEquals(1.0, contrast(0x364F29, 0x364F29), 1e-9)
    }
}
