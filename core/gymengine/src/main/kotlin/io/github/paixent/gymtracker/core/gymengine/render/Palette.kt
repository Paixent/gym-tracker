package io.github.paixent.gymtracker.core.gymengine.render

import kotlin.math.roundToInt

/** Alle Farben eines Stils, für jede Helligkeit fertig ausgerechnet. In der Bildschleife bleibt nur ein Griff in ein Feld. */
internal class Palette(private val materials: Materials) {
    private val colors = IntArray(Material.entries.size * TONES * ROWS)
    private val rims = Array(Material.entries.size) { materials.getOrNull(Material.entries[it])?.rim }
    private val lines = BooleanArray(rims.size) { (materials.getOrNull(Material.entries[it])?.line ?: -1) >= 0 }

    init {
        for (m in Material.entries) {
            val shades = materials.getOrNull(m) ?: continue
            for (row in 0 until ROWS) {
                val f = row / STEPS
                val at = index(m, 0, row)
                colors[at] = dimmed(shades.light, f)
                colors[at + 1] = dimmed(shades.mid, f)
                colors[at + 2] = dimmed(shades.dark, f)
                colors[at + LINE] = dimmed(if (shades.line >= 0) shades.line else shades.dark, f)
                colors[at + RIM] = dimmed(shades.rim?.color ?: 0, f)
            }
        }
    }

    fun color(material: Material, tone: Int, row: Int): Int = colors[index(material, tone, row)]

    fun rim(material: Material): Rim? = rims[material.ordinal]

    fun hasLine(material: Material): Boolean = lines[material.ordinal]

    private fun index(m: Material, tone: Int, row: Int) = (m.ordinal * ROWS + row) * TONES + tone

    companion object {
        const val LINE = 3
        const val RIM = 4
        private const val TONES = 5
        private const val STEPS = 40.0
        private const val ROWS = 64

        /** Zeile für eine Helligkeit, 1.0 ist unverändert. */
        fun row(brightness: Double): Int = (brightness * STEPS).roundToInt().coerceIn(0, ROWS - 1)
    }
}
