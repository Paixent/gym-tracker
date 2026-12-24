package io.github.paixent.gymtracker.core.model

/** Alles, was man kaufen kann. Die [id] steht in der Datenbank und ändert sich nie. */
enum class GymItem(
    val id: String,
    val nameDe: String,
    val price: Int,
    val upgradable: Boolean = true,
    /** Eigene Preise der Stufen ab 2, sonst gilt die Regel aus [upgradePrice]. */
    private val upgradePrices: List<Int>? = null,
    private val levelNames: List<String> = emptyList(),
) {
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
    MUSIKANLAGE(
        "musikanlage", "Musikanlage", 150,
        upgradePrices = listOf(300, 600, 1200),
        levelNames = listOf("Bluetooth-Box", "Partybox", "Standboxen mit Bass", "Ganze Anlage"),
    ),
    ;

    /** 1 bei Geräten ohne Ausbau. */
    val maxLevel: Int get() = if (!upgradable) 1 else if (upgradePrices != null) upgradePrices.size + 1 else 3

    /** Name in dieser Stufe. Nur die Musikanlage heißt in jeder Stufe anders. */
    fun nameAt(level: Int): String = levelNames.getOrNull(level - 1) ?: nameDe

    /** Preis der Ausbaustufe 2 (halber Preis) oder 3 (vier Fünftel), auf 5 Coins gerundet. */
    fun upgradePrice(toLevel: Int): Int {
        require(toLevel in 2..maxLevel)
        if (upgradePrices != null) return upgradePrices[toLevel - 2]
        val raw = if (toLevel == 2) price * 0.5 else price * 0.8
        return (Math.round(raw / 5) * 5).toInt()
    }

    companion object {
        fun byId(id: String): GymItem? = entries.find { it.id == id }
    }
}

/** Der Raum fängt als räudiger Keller an, jede Arbeit macht ein Stück davon ordentlich. Die [id] ändert sich nie. */
enum class Renovation(val id: String, val nameDe: String, val textDe: String, val price: Int) {
    MUELL("muell", "Müll raus", "Kartons, Müllsäcke, der alte Reifen und die Spinnweben kommen weg", 100),
    SCHIMMEL("schimmel", "Schimmel weg", "Keine Schimmel- und Wasserflecken mehr an Wänden und Boden", 150),
    LICHT("licht", "Neues Licht", "Eine helle Lampe statt der flackernden Glühbirne", 250),
    ROHR("rohr", "Rohr abdichten", "Kein Tropfen mehr, Eimer und Pfütze sind weg", 300),
    FENSTER("fenster", "Fenster tauschen", "Die Bretter kommen ab, das Glas ist sauber", 400),
    TUER("tuer", "Neue Tür", "Die verrostete, schiefe Tür kommt raus", 500),
    WAENDE("waende", "Wände verputzen", "Kein bröckelnder Putz mehr, danach kannst du die Wand aussuchen", 700),
    BODEN("boden", "Boden neu", "Keine Löcher und Risse mehr, danach kannst du den Boden aussuchen", 900),

    /** Schaltet [GymStyle.CLEAN] frei. */
    CLEAN("clean", "Modern umbauen", "Helles, modernes Gym. Zurück zum Keller geht jederzeit", 1500),
    ;

    companion object {
        /** Ohne den modernen Umbau, der ist ein Extra. */
        val BASIC: List<Renovation> = entries - CLEAN
        fun byId(id: String): Renovation? = entries.find { it.id == id }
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
    /** Gekaufte Wände als „wand:ziegel“ und Böden als „boden:holz“. „standard“ hat jeder und steht nicht dabei. */
    val ownedDecor: Set<String> = emptySet(),
    val savingsGoal: GymItem? = null,
    val renovated: Set<Renovation> = emptySet(),
)

/** Eine Buchung. [key] ist eindeutig, damit derselbe Besuch nie zweimal zählt, etwa "besuch:2026-12-24". */
data class CoinEntry(val key: String, val amount: Int, val reason: CoinReason, val date: java.time.LocalDate)

enum class CoinReason { START, BESUCH, WOCHENZIEL, REKORD, COMEBACK, KAUF, VERKAUF, ERFOLG, RENOVIERUNG }
