package io.github.paixent.gymtracker.core.gymengine

/** Alles, was im Gym stehen kann, mit Grundfläche in Feldern ohne Drehung. Die [id] ist dieselbe wie im Laden. */
enum class Equipment(val id: String, val nameDe: String, val width: Int, val depth: Int, val maxLevel: Int = 3) {
    MATTE("matte", "Matte", 2, 1),
    PFLANZE("pflanze", "Pflanze", 1, 1),
    KETTLEBELLS("kettlebells", "Kettlebells", 1, 1),
    SPRUNGBOX("sprungbox", "Sprungbox", 1, 1),
    WASSERSPENDER("wasserspender", "Wasserspender", 1, 1),
    KURZHANTELN("kurzhanteln", "Kurzhanteln", 1, 1),
    FLACHBANK("flachbank", "Flachbank", 2, 2),
    LANGHANTEL("langhantel", "Langhantel", 3, 1),
    HANTELREGAL("hantelregal", "Hantelregal", 3, 1),
    SPINNING_RAD("spinning_rad", "Spinning-Rad", 2, 1),
    LAUFBAND("laufband", "Laufband", 3, 1),
    RUDERGERAET("rudergeraet", "Rudergerät", 3, 1),
    BRUSTPRESSE("brustpresse", "Brustpresse", 2, 2),
    LATZUG("latzug", "Latzug", 2, 2),
    BEINPRESSE("beinpresse", "Beinpresse", 3, 2),
    POWER_RACK("power_rack", "Power Rack", 2, 3),
    KABELZUG("kabelzug", "Kabelzug", 3, 2),
    BOXRING("boxring", "Boxring", 4, 4),
    MUSIKANLAGE("musikanlage", "Musikanlage", 2, 1, maxLevel = 4),
    ;

    /** Breite nach [rotation] Vierteldrehungen. */
    fun widthAt(rotation: Int): Int = if (rotation and 1 == 0) width else depth
    fun depthAt(rotation: Int): Int = if (rotation and 1 == 0) depth else width

    companion object {
        fun byId(id: String): Equipment? = entries.find { it.id == id }
    }
}
