package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.Look
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.Trousers
import io.github.paixent.gymtracker.core.gymengine.actor.Stage
import io.github.paixent.gymtracker.core.gymengine.body.FigureRig
import io.github.paixent.gymtracker.core.gymengine.render.Image
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.room.ClutterPiece
import io.github.paixent.gymtracker.core.gymengine.room.Room
import io.github.paixent.gymtracker.core.gymengine.solid.Part

/** Alles, wovon die fertigen Bilder abhängen. */
internal data class SceneryRequest(
    val layout: GymLayout,
    val style: RoomStyle,
    val accent: Int,
    val look: Look,
    /** Dieses Gerät wird gerade getragen und wirft keinen Schatten. */
    val lifted: Long?,
    /** Bildpunkte je Feld, wenn der ganze Raum zu sehen ist. */
    val scale: Double,
    val density: Double,
) {
    /** Arbeiten, die man noch sieht. Im modernen Stil ist alles fertig. */
    val openJobs: Set<Job> get() = if (style == RoomStyle.KELLER) Job.entries.toSet() - layout.renovated else emptySet()

    /** Dieselbe Figur, höchstens mit anderen Farben. */
    fun hasSameFigure(o: SceneryRequest): Boolean = style == o.style && look.body == o.look.body && look.trousers == o.look.trousers
}

/** Möbliertes Gym, unabhängig von Farben und Bildgröße. Solange es dasselbe bleibt, trainiert das Männchen ungestört weiter. */
internal class Furnishing(
    /** Von hinten nach vorne. */
    val exhibits: List<Exhibit>,
    val stage: Stage,
    /** Gerümpel, das keinem Gerät im Weg liegt. */
    val clutter: List<ClutterPiece>,
) {
    val speakers = exhibits.filter { it.speaker != null }

    /** Hier tropft es in einen Eimer, y an der linken Wand. */
    val dripY: Double? = clutter.firstNotNullOfOrNull { it.dripY }

    fun find(id: Long?): Exhibit? {
        for (i in exhibits.indices) if (exhibits[i].id == id) return exhibits[i]
        return null
    }
}

/** Ein fertig vorbereiteter Stand des Gyms. Entsteht im Hintergrund und wird am Anfang eines Bilds als Ganzes ausgetauscht. */
internal class Scenery(
    val request: SceneryRequest,
    val room: Room,
    val furnishing: Furnishing,
    val floor: FloorPicture,
    /** Passend zu [Furnishing.exhibits]. */
    val sprites: List<ItemSprites>,
    val lamp: LampPicture?,
    val doorLeaf: List<Part>,
    val palette: Palette,
    /** Lichtfleck der Musikanlage und seine Farbe, die auch die Lämpchen haben. */
    val glow: Image,
    val lampColor: Int,
    val rig: FigureRig,
) {
    val hasOldDoor = Job.TUER in room.openJobs
    val floorArea = room.floorArea
}

internal fun figureRig(style: RoomStyle, look: Look) = FigureRig(style, look.body, look.trousers == Trousers.LANG)
