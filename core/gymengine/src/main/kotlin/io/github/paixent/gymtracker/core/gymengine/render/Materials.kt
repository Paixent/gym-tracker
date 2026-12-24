package io.github.paixent.gymtracker.core.gymengine.render

import io.github.paixent.gymtracker.core.gymengine.Look
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material.*

/** Farben aller Materialien für einen Stil und eine Akzentfarbe. Materialien, die es im Stil nicht gibt, fehlen. */
internal class Materials private constructor(private val shades: Array<Shades?>) {
    constructor() : this(arrayOfNulls<Shades>(Material.entries.size))

    operator fun get(m: Material): Shades = checkNotNull(shades[m.ordinal]) { "$m hat in diesem Stil keine Farben" }

    fun getOrNull(m: Material): Shades? = shades[m.ordinal]

    fun put(m: Material, light: Int, mid: Int, dark: Int, line: Int = -1, rim: Rim? = null) {
        shades[m.ordinal] = Shades(light, mid, dark, line, rim)
    }

    /** Diese Farben, ergänzt oder ersetzt durch [others]. */
    operator fun plus(others: Materials): Materials =
        Materials(Array(shades.size) { others.shades[it] ?: shades[it] })
}

private const val LIGHT_BONE = 0xDCDCCB
private const val BACKDROP = 0x0A0D09

internal fun accentLine(accent: Int): Int = mixColors(accent, LIGHT_BONE, 0.2)
internal fun accentFill(accent: Int): Int = mixColors(accent, BACKDROP, 0.42)

internal fun materialsOf(style: RoomStyle, accent: Int): Materials =
    if (style == RoomStyle.KELLER) kellerMaterials(accent) else cleanMaterials(accent)

private fun cleanMaterials(accent: Int) = Materials().apply {
    put(STEEL, 0xD6DDDF, 0x9CA7AB, 0x667075)
    put(POST, 0xD6DDDF, 0x9CA7AB, 0x667075)
    put(FRAME, 0x6A757B, 0x4A5459, 0x30383C)
    put(PAD, 0x555D63, 0x40474C, 0x2E3438)
    put(RUBBER, 0x3A4044, 0x282D30, 0x1A1E20)
    put(STACK, 0x6A757B, 0x4A5459, 0x30383C)
    put(RED, 0xE25B4F, 0xC8372D, 0x922820)
    put(BLUE, 0x4B80D8, 0x2C62B8, 0x1F4683)
    put(YELLOW, 0xF3CD63, 0xE0B02B, 0xA57E1A)
    put(PLATE_1, 0xE25B4F, 0xC8372D, 0x922820)
    put(PLATE_2, 0x4B80D8, 0x2C62B8, 0x1F4683)
    put(PLATE_3, 0xF3CD63, 0xE0B02B, 0xA57E1A)
    put(SAFETY, 0xE25B4F, 0xC8372D, 0x922820)
    put(KNOB, 0xE25B4F, 0xC8372D, 0x922820)
    put(PIN, 0xF3CD63, 0xE0B02B, 0xA57E1A)
    put(WHITE, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(COVER, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(ARM, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(POT, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(LEAF, 0x5DA35F, 0x357A48, 0x22563A)
    put(WATER, 0xA9CFF0, 0x78ACDD, 0x4C80B4)
    put(SOIL, 0x5A4636, 0x46362A, 0x33271E)
    put(SCREEN, mixColors(accent, PURE_WHITE, 0.2), accent, mixColors(accent, PURE_BLACK, 0.4))
    put(MAT, 0x4B80D8, 0x2C62B8, 0x1F4683)
    put(MAT_LINE, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(DUMBBELL, 0x646F76, 0x485157, 0x2A3135)
    put(DUMBBELL_CAP, 0xD6DDDF, 0x9CA7AB, 0x667075)
    put(ACCENT, mixColors(accent, PURE_WHITE, 0.2), accent, mixColors(accent, PURE_BLACK, 0.4))
    put(WOOD, 0xE2C08E, 0xC99F66, 0x8E6B3E)
    put(CANVAS, 0xF4F4EE, 0xE1E1DA, 0xA9ABA3)
    put(IRON, 0x5E686E, 0x434C52, 0x272E32)
    put(BONE, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(ROPE, 0xF4F4EE, 0xE1E1DA, 0xA9ABA3)
    put(RAW, 0xD6DDDF, 0x9CA7AB, 0x667075)
    put(RUST, 0xC8CDCF, 0x9CA7AB, 0x667075)
    put(CHALK, 0xFAFAF6, 0xE8E8E2, 0xAEB0A8)
    put(TAPE, 0x8A959B, 0x6A757B, 0x4A5459)
    put(PIPE, 0xD6DDDF, 0x9CA7AB, 0x667075)
    put(CABLE, 0x3A4044, 0x282D30, 0x1A1E20)
    put(DOOR, 0x6A757B, 0x4A5459, 0x30383C)
}

private fun kellerMaterials(accent: Int) = Materials().apply {
    put(STEEL, 0xB4B6AC, 0x7E8179, 0x42453F)
    put(POST, 0x6C7270, 0x3B403F, 0x181B1A, 0x0A0C0B)
    put(FRAME, 0x565C59, 0x313634, 0x161918, 0x0A0C0B)
    put(PAD, 0x53554F, 0x2F312D, 0x171916, 0x0A0B0A)
    put(RUBBER, 0x454A47, 0x252827, 0x111413)
    put(STACK, 0x979A90, 0x646860, 0x33362F)
    put(RED, 0x7E4034, 0x5E2D24, 0x361813)
    put(BLUE, 0x4A5A62, 0x334047, 0x1B2427)
    put(YELLOW, 0x93793B, 0x6F5A2A, 0x3F3217)
    put(PLATE_1, 0x7A3F36, 0x57302A, 0x2E1714, 0x130908)
    put(PLATE_2, 0x4C5A66, 0x343F49, 0x1A2127, 0x0A0D10)
    put(PLATE_3, 0x93793B, 0x6F5A2A, 0x3F3217, 0x171207)
    put(SAFETY, 0x9FA197, 0x6E7168, 0x3A3C36)
    put(KNOB, 0x7A3F36, 0x57302A, 0x2E1714)
    put(PIN, 0xA98A42, 0x856A30, 0x4A3A1A)
    put(WHITE, 0xA9A99C, 0x7E7F73, 0x45473E)
    put(COVER, 0x686E69, 0x454B47, 0x202422, 0x0C0E0D)
    put(ARM, 0xB4B6AC, 0x7E8179, 0x42453F)
    put(POT, 0x7C7D72, 0x56584E, 0x2C2E28)
    put(LEAF, 0x5C7048, 0x3D5231, 0x223019)
    put(WATER, 0x7E958E, 0x54706A, 0x2F453F)
    put(SOIL, 0x3E332A, 0x2C241D, 0x1B1612)
    put(SCREEN, mixColors(accent, LIGHT_BONE, 0.42), accentLine(accent), accent)
    put(MAT, 0x4A4F49, 0x30352F, 0x191C18)
    put(MAT_LINE, mixColors(accent, PURE_WHITE, 0.12), accent, mixColors(accent, PURE_BLACK, 0.4))
    put(DUMBBELL, 0x737975, 0x3F4542, 0x1A1D1C, 0x0A0B0B)
    put(DUMBBELL_CAP, 0xB4B6AC, 0x7E8179, 0x42453F)
    put(RAW, 0xB9BBB0, 0x8E9187, 0x53564E)
    put(RUST, 0x7A4A2F, 0x5C351F, 0x361F13)
    put(CHALK, 0xDEDFD2, 0xC2C4B6, 0x8E9184)
    put(TAPE, 0x8E918A, 0x6A6D66, 0x3F423C)
    put(ACCENT, accentLine(accent), accent, accentFill(accent), 0x0C0F0A)
    put(WOOD, 0x8A6E48, 0x6A5234, 0x3C2D1B, 0x1A130B)
    put(CANVAS, 0xA3A396, 0x7F8074, 0x4A4C43)
    put(IRON, 0x5B605D, 0x353A38, 0x171A19, 0x0A0B0B)
    put(BONE, 0xC9C9B8, 0xA3A394, 0x66675B)
    put(ROPE, 0xB7B7A6, 0x8D8D7E, 0x55564B)
    put(PIPE, 0x6F7266, 0x4C4F45, 0x262822)
    put(COPPER, 0x6E6A48, 0x4E4F34, 0x2A2C1C)
    put(CABLE, 0x2A2C2A, 0x1A1C1A, 0x0C0D0C)
    put(DOOR, 0x59635A, 0x38423A, 0x1C221D, 0x0C0F0C)
    put(BULB, 0xF6F2B4, 0xEDE796, 0xCFC66E)
    put(SHADE, 0x59635A, 0x38423A, 0x1C221D, 0x0C0F0C)
}

/** Was nur im heruntergekommenen Keller vorkommt. */
internal val RUN_DOWN_MATERIALS = Materials().apply {
    put(RUSTY_PIPE, 0x9A5C35, 0x6B3C21, 0x371E11, 0x160B06)
    put(CARTON, 0xA5875A, 0x7D633E, 0x4B3A23, 0x1D150B)
    put(BAG, 0x4A5154, 0x23282A, 0x0E1011, 0x060707)
    put(BLUE_BAG, 0x51697A, 0x2D4250, 0x152029, 0x080C0F)
    put(TYRE, 0x4B4D49, 0x292B28, 0x121312, 0x070807)
    put(GLASS, 0x7FA268, 0x47683C, 0x22361D, 0x0C130A)
    put(BROWN_GLASS, 0xA06A38, 0x68421F, 0x33200E, 0x130B05)
    put(ZINC, 0xA9ADA6, 0x747A74, 0x3D423E, 0x141614)
    put(PLANK, 0xC29A62, 0x9A7747, 0x574123, 0x1E150B)
    put(DULL_BULB, 0xF0CF7C, 0xD2A350, 0x8A6528, 0x2A1D0A)
}

/** Gegenlicht von rechts, es trifft die Kante dunkler Stoffe. */
private val RIM_DIRECTION = Vec3(0.62, -0.7, 0.25).normalized()

private const val HAIR_COLOR = 0x3A2A20
private const val SKIN_COLOR = 0xD9A27B
private const val SHOE_COLOR = 0x1E2022

internal fun outfitMaterials(look: Look) = Materials().apply {
    val shirt = cloth(look.shirtColor)
    val shirtRim = Rim(RIM_DIRECTION, 0.86, mixColors(shirt.mid, 0xE6EBC8, 0.42)).takeIf { luminance(shirt.mid) < 0.45 }
    put(SHIRT, shirt.light, shirt.mid, shirt.dark, rim = shirtRim)
    putDarkCloth(PANTS, look.trousersColor)
    putDarkCloth(SHOE, SHOE_COLOR)
    put(HAIR, mixColors(HAIR_COLOR, PURE_WHITE, 0.17), HAIR_COLOR, mixColors(HAIR_COLOR, PURE_BLACK, 0.38))
    put(SKIN, mixColors(SKIN_COLOR, PURE_WHITE, 0.26), SKIN_COLOR, mixColors(SKIN_COLOR, 0x3A1408, 0.3))
    put(SOLE, 0xF2F3EE, 0xD5D8D2, 0x8E938E)
    put(TIE, mixColors(look.shirtColor, PURE_WHITE, 0.2), look.shirtColor, mixColors(look.shirtColor, PURE_BLACK, 0.4))
}

private fun Materials.putDarkCloth(m: Material, color: Int) {
    val s = cloth(color)
    val rim = Rim(RIM_DIRECTION, 0.78, mixColors(s.mid, 0xB9C0A8, 0.45)).takeIf { luminance(s.mid) < 0.2 }
    put(m, s.light, s.mid, s.dark, rim = rim)
}

/** Dunkler Stoff wird angehoben, sonst versinkt eine schwarze Hose im schwarzen Boden. Gedeckte Farben bekommen eine warme Lichtseite. */
private fun cloth(color: Int): Shades {
    val l = luminance(color)
    return when {
        l < 0.16 -> Shades(mixColors(color, PURE_WHITE, 0.25), mixColors(color, PURE_WHITE, 0.1), mixColors(color, PURE_BLACK, 0.3))
        l < 0.55 -> Shades(mixColors(color, 0xDDE3B4, 0.3), mixColors(color, 0xDDE3B4, 0.05), mixColors(color, PURE_BLACK, 0.36))
        else -> Shades(mixColors(color, PURE_WHITE, 0.2), mixColors(color, PURE_BLACK, 0.07), mixColors(color, PURE_BLACK, 0.42))
    }
}
