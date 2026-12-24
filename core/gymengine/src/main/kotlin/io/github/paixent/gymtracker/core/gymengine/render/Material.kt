package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3

/** Woraus etwas besteht. Welche Farben das sind, steht je Stil in [Materials]. */
internal enum class Material {
    // Geräte
    STEEL, POST, FRAME, PAD, RUBBER, STACK, RED, BLUE, YELLOW, PLATE_1, PLATE_2, PLATE_3, SAFETY, KNOB, PIN, WHITE, COVER, ARM, POT, LEAF,
    WATER, SOIL, SCREEN, MAT, MAT_LINE, DUMBBELL, DUMBBELL_CAP, ACCENT, WOOD, CANVAS, IRON, BONE, ROPE, RAW, RUST, CHALK, TAPE, PIPE,
    COPPER, CABLE, DOOR, BULB, SHADE,

    // Raum
    SLAB, WALL_LEFT, WALL_RIGHT,

    // heruntergekommener Keller
    RUSTY_PIPE, CARTON, BAG, BLUE_BAG, TYRE, GLASS, BROWN_GLASS, ZINC, PLANK, DULL_BULB,

    // Figur
    SHIRT, PANTS, HAIR, SKIN, SHOE, SOLE, TIE,
    ;

    /** Anstrich, dessen Ton vom Licht abhängt. */
    val lit = Paint(this, Paint.BY_LIGHT, 0)

    /** Fester Ton: 0 hell, 1 mittel, 2 dunkel. */
    fun tone(tone: Int) = Paint(this, tone, 0)
}

/** Farbe einer aufgemalten Fläche: Material mit festem oder vom Licht abhängigem Ton, oder ohne Material eine feste Farbe. */
internal class Paint(@JvmField val material: Material?, @JvmField val tone: Int, @JvmField val color: Int) {
    companion object {
        const val BY_LIGHT = -1
        fun fixed(color: Int) = Paint(null, 0, color)
    }
}

/** Lichtkante dunkler Stoffe: von der Seite [direction] ab dem Wert [from]. */
internal class Rim(@JvmField val direction: Vec3, @JvmField val from: Double, @JvmField val color: Int)

/** Die drei Töne eines Materials, dazu Umriss und Lichtkante, wenn es welche hat. */
internal class Shades(
    @JvmField val light: Int,
    @JvmField val mid: Int,
    @JvmField val dark: Int,
    /** Farbe des Umrisses oder -1, dann gilt [dark]. */
    @JvmField val line: Int = -1,
    @JvmField val rim: Rim? = null,
) {
    fun tone(tone: Int): Int = if (tone == 0) light else if (tone == 1) mid else dark
}
