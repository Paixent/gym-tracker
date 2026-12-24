package io.github.paixent.gymtracker.core.gymengine

enum class RoomStyle { KELLER, CLEAN }

data class Cell(val x: Int, val y: Int)

/** Ein gekauftes Gerät. Ohne [cell] steht es im Lager und wird nicht gezeichnet. */
data class PlacedItem(
    val id: Long,
    val item: Equipment,
    val level: Int = 1,
    val cell: Cell? = null,
    /** 0 bis 3 Vierteldrehungen im Uhrzeigersinn. */
    val rotation: Int = 0,
)

/** Was im Gym steht und wie der Raum aussieht. */
data class GymLayout(
    val items: List<PlacedItem> = emptyList(),
    /** 0 bis 5, siehe [ROOM_SIZES]. */
    val floorLevel: Int = 0,
    val wall: WallKind = WallKind.STANDARD,
    val floor: FloorKind = FloorKind.STANDARD,
    /** Erledigte Arbeiten am Keller. */
    val renovated: Set<Job> = Job.entries.toSet(),
)

data class RoomSize(val width: Int, val depth: Int)

/** Raumgröße in Feldern je Ausbaustufe der Fläche. */
val ROOM_SIZES: List<RoomSize> =
    listOf(RoomSize(5, 5), RoomSize(6, 6), RoomSize(7, 7), RoomSize(8, 8), RoomSize(10, 9), RoomSize(12, 11))

fun roomSize(floorLevel: Int): RoomSize = ROOM_SIZES[floorLevel.coerceIn(0, ROOM_SIZES.lastIndex)]

/** Arbeiten, die das Bild des Kellers ändern, in sinnvoller Reihenfolge. */
enum class Job(val id: String) {
    MUELL("muell"), SCHIMMEL("schimmel"), LICHT("licht"), ROHR("rohr"), FENSTER("fenster"), TUER("tuer"), WAENDE("waende"), BODEN("boden"),
    ;

    companion object {
        fun byId(id: String): Job? = entries.find { it.id == id }
    }
}

/** Wände zum Kaufen. Die Farben sind Muster für den Laden, je Stil. */
enum class WallKind(val id: String, val nameDe: String, val price: Int, val kellerColors: List<Int>, val cleanColors: List<Int>) {
    STANDARD("standard", "Beton und Ziegel", 0, listOf(0x6E7164, 0x62503F), listOf(0x4A544F, 0x56733C)),
    BETON("beton", "Sichtbeton", 150, listOf(0x6E7164, 0x4C4E4A), listOf(0xB9BDB8, 0x9BA19C)),
    ZIEGEL("ziegel", "Alter Ziegel", 200, listOf(0x6A5342, 0x4D4034), listOf(0xE4E2DA, 0xC9C7BE)),
    OELSOCKEL("oelsockel", "Ölsockel", 250, listOf(0x364F29, 0x77786A), listOf(0x56733C, 0xE6E6DF)),
    FLIESEN("fliesen", "Alte Fliesen", 300, listOf(0xA3A394, 0x5E6056), listOf(0xF1F1EC, 0x56733C)),
    WELLBLECH("wellblech", "Wellblech", 400, listOf(0x6D726C, 0x7A4A2F), listOf(0xBCC4C6, 0x939DA0)),
    ;

    companion object {
        fun byId(id: String): WallKind = entries.find { it.id == id } ?: STANDARD
    }
}

/** Böden zum Kaufen. Die Farben sind Muster für den Laden, je Stil. */
enum class FloorKind(val id: String, val nameDe: String, val price: Int, val kellerColors: List<Int>, val cleanColors: List<Int>) {
    STANDARD("standard", "Gummiplatten", 0, listOf(0x434640, 0x171916), listOf(0x38413C, 0x2A312D)),
    ESTRICH("estrich", "Estrich", 200, listOf(0x66685E, 0x4A4C44), listOf(0xA9ADA8, 0x8F948F)),
    HOLZ("holz", "Dielen", 300, listOf(0x5E4A32, 0x3C2D1B), listOf(0xC39A64, 0xA67F4C)),
    RASEN("rasen", "Kunstrasen", 350, listOf(0x34462A, 0xA3A394), listOf(0x4E7A3C, 0xF1F1EC)),
    RIFFELBLECH("riffelblech", "Riffelblech", 450, listOf(0x5A5E59, 0x7C7F78), listOf(0xA7AFB2, 0xC9CFD1)),
    ;

    companion object {
        fun byId(id: String): FloorKind = entries.find { it.id == id } ?: STANDARD
    }
}

enum class Body { MANN, FRAU }

enum class Trousers { LANG, KURZ }

/** Aussehen des Männchens. Farben als 0xRRGGBB. */
data class Look(
    val body: Body = Body.MANN,
    val shirtColor: Int = DEFAULT_ACCENT,
    val trousers: Trousers = Trousers.LANG,
    val trousersColor: Int = 0x15181A,
)

/** Moosgrün, solange nichts anderes eingestellt ist. */
const val DEFAULT_ACCENT = 0x56733C

/** Die Übung, die gerade trainiert wird. [equipment] ist der Name aus dem Übungskatalog, zum Beispiel "KURZHANTEL". */
data class Training(val exerciseId: String? = null, val nameDe: String? = null, val equipment: String? = null)

/** Musik auf dem Handy. Ohne Tempo gilt 112. */
data class Music(val beatsPerMinute: Double = 112.0)

enum class SceneMode { VIEW, BUILD }

/** Was im Bild passiert ist. */
sealed interface SceneEvent {
    /** Gerät angetippt, nicht im Umbau. */
    data class ItemTapped(val id: Long) : SceneEvent

    /** Im Umbau ausgewählt, null ist nichts mehr. */
    data class Selected(val id: Long?) : SceneEvent

    /** Im Umbau auf einen gültigen Platz gestellt oder gedreht. */
    data class Moved(val id: Long, val cell: Cell, val rotation: Int) : SceneEvent

    /** Beim Ziehen auf einem ungültigen Platz losgelassen, das Gerät geht zurück. */
    data class Refused(val reason: PlaceCheck) : SceneEvent

    /** Das Männchen trainiert an einer neuen Station. Beim Aufwärmen ohne Gerät ist [itemId] null. */
    data class StationChanged(val itemId: Long?, val stationName: String, val exerciseId: String, val exerciseName: String) : SceneEvent
}
