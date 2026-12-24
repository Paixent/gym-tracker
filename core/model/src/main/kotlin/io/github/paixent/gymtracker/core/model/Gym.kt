package io.github.paixent.gymtracker.core.model

/** Alles, was man kaufen kann. Die [id] steht in der Datenbank und ändert sich nie. */
enum class GymItem(val id: String, val nameDe: String, val price: Int, val upgradable: Boolean = true) {
    MATTE("matte", "Matte", 100, upgradable = false),
    PFLANZE("pflanze", "Pflanze", 100, upgradable = false),
    KETTLEBELLS("kettlebells", "Kettlebells", 150),
    SPRUNGBOX("sprungbox", "Sprungbox", 150),
    WASSERSPENDER("wasserspender", "Wasserspender", 200, upgradable = false),
    KURZHANTELN("kurzhanteln", "Kurzhanteln", 200),
    FLACHBANK("flachbank", "Flachbank", 250),
    LANGHANTEL("langhantel", "Langhantel", 300),
    HANTELREGAL("hantelregal", "Hantelregal", 350),
    SPINNING_RAD("spinning_rad", "Spinning-Rad", 400),
    LAUFBAND("laufband", "Laufband", 450),
    RUDERGERAET("rudergeraet", "Rudergerät", 450),
    BRUSTPRESSE("brustpresse", "Brustpresse", 500),
    LATZUG("latzug", "Latzug", 550),
    BEINPRESSE("beinpresse", "Beinpresse", 650),
    POWER_RACK("power_rack", "Power Rack", 750),
    KABELZUG("kabelzug", "Kabelzug", 900),
    BOXRING("boxring", "Boxring", 2500),
    ;

    /** Preis der Ausbaustufe 2 (halber Preis) oder 3 (vier Fünftel), auf 5 Coins gerundet. */
    fun upgradePrice(toLevel: Int): Int {
        require(upgradable && toLevel in 2..MAX_LEVEL)
        val raw = if (toLevel == 2) price * 0.5 else price * 0.8
        return (Math.round(raw / 5) * 5).toInt()
    }

    companion object {
        const val MAX_LEVEL = 3
        fun byId(id: String): GymItem? = entries.find { it.id == id }
    }
}

/** Ein gekauftes Gerät. Ohne [cell] steht es im Lager. */
data class OwnedItem(
    val id: Long = 0,
    val item: GymItem,
    val level: Int = 1,
    val cell: GridCell? = null,
    /** 0 bis 3, jeweils 90 Grad im Uhrzeigersinn. */
    val rotation: Int = 0,
)

data class GridCell(val x: Int, val y: Int)

@kotlinx.serialization.Serializable
enum class GymStyle { KELLER, CLEAN }

data class GymState(
    val items: List<OwnedItem> = emptyList(),
    /** 0 = Startfläche, bis 5. */
    val floorLevel: Int = 0,
    val wallId: String = "standard",
    val floorId: String = "standard",
    val ownedDecor: Set<String> = emptySet(),
    val savingsGoal: GymItem? = null,
)

/** Eine Buchung. [key] ist eindeutig, damit derselbe Besuch nie zweimal zählt, etwa "besuch:2026-12-24". */
data class CoinEntry(val key: String, val amount: Int, val reason: CoinReason, val date: java.time.LocalDate)

enum class CoinReason { START, BESUCH, WOCHENZIEL, REKORD, COMEBACK, KAUF, VERKAUF }
