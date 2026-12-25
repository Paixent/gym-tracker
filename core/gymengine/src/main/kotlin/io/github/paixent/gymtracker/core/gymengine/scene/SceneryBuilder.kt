package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.actor.Stage
import io.github.paixent.gymtracker.core.gymengine.body.FigureRig
import io.github.paixent.gymtracker.core.gymengine.equipment.ItemModel
import io.github.paixent.gymtracker.core.gymengine.equipment.solidsOf
import io.github.paixent.gymtracker.core.gymengine.exercise.Exercises
import io.github.paixent.gymtracker.core.gymengine.floorplan.Floorplan
import io.github.paixent.gymtracker.core.gymengine.render.Images
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.materialsOf
import io.github.paixent.gymtracker.core.gymengine.render.outfitMaterials
import io.github.paixent.gymtracker.core.gymengine.room.ClutterPiece
import io.github.paixent.gymtracker.core.gymengine.room.Room
import io.github.paixent.gymtracker.core.gymengine.room.RoomBuilder
import io.github.paixent.gymtracker.core.gymengine.room.WALL_HEIGHT
import io.github.paixent.gymtracker.core.gymengine.room.doorLeaf
import io.github.paixent.gymtracker.core.gymengine.roomSize
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.toMesh
import io.github.paixent.gymtracker.core.gymengine.geometry.COS30

/** Baut im Hintergrund eine [Scenery] und behält davon, was sich beim nächsten Mal wieder verwenden lässt. */
internal class SceneryBuilder(private val images: Images) {
    private data class ModelKey(val item: Equipment, val level: Int, val style: RoomStyle, val withBar: Boolean)

    private val models = HashMap<ModelKey, ItemModel>()
    private var last: Scenery? = null
    private var lastBaker: Baker? = null

    fun build(request: SceneryRequest): Scenery {
        val old = last
        val before = old?.request
        val isSameStyle = before != null && before.style == request.style && before.accent == request.accent
        val palette = if (isSameStyle && before.look == request.look) old.palette else paletteOf(request)
        val baker = lastBaker?.takeIf { before != null && palette === old.palette && before.density == request.density } ?: Baker(images, request.density, palette)
        lastBaker = baker
        val room = if (isSameStyle && isSameRoom(before.layout, request.layout) && before.openJobs == request.openJobs) old.room else roomOf(request)
        val furnishing = if (before != null && room === old.room && before.layout.items == request.layout.items) old.furnishing else furnish(request, room, baker, old)
        val lampColor = if (isSameStyle) old.lampColor else Speaker.lampColor(request.accent)
        val canKeepPictures = isSameStyle && before.scale == request.scale && before.density == request.density
        val made = Scenery(
            request, room, furnishing,
            floor = if (canKeepPictures && furnishing === old.furnishing && before.lifted == request.lifted) old.floor else floorOf(request, room, furnishing, baker),
            sprites = furnishing.exhibits.map { e ->
                old?.sprites?.takeIf { canKeepPictures }?.find { it.exhibit === e } ?: ItemSprites(e, baker, request.scale)
            },
            lamp = if (canKeepPictures && room === old.room) old.lamp else baker.paintLamp(room, request.scale),
            doorLeaf = if (room === old?.room) old.doorLeaf else leafOf(room),
            palette = palette,
            glow = if (isSameStyle) old.glow else Speaker.paintGlow(images, lampColor),
            lampColor = lampColor,
            rig = if (before != null && before.hasSameFigure(request)) old.rig else rigOf(request),
        )
        last = made
        return made
    }

    /** Scharfes Bild des sichtbaren Ausschnitts, wenn herangezoomt ist. */
    fun closeUp(scenery: Scenery, scale: Double, region: Region): FloorPicture =
        baker(scenery).paintFloor(scenery.room, scenery.furnishing.clutter, scenery.standing, scale, region)

    fun closeUpLamp(scenery: Scenery, scale: Double): LampPicture? = baker(scenery).paintLamp(scenery.room, scale)

    fun closeUpItem(scenery: Scenery, exhibit: Exhibit, scale: Double, variant: SpriteVariant): Sprite =
        baker(scenery).paintItem(exhibit, scale, variant.isFull, variant.taken)

    private fun baker(scenery: Scenery): Baker =
        lastBaker?.takeIf { it.renderer.palette === scenery.palette } ?: Baker(images, scenery.request.density, scenery.palette)

    private fun paletteOf(r: SceneryRequest) = Palette(materialsOf(r.style, r.accent) + outfitMaterials(r.look))

    private fun isSameRoom(a: GymLayout, b: GymLayout) = a.floorLevel == b.floorLevel && a.wall == b.wall && a.floor == b.floor

    private fun roomOf(r: SceneryRequest): Room =
        RoomBuilder(roomSize(r.layout.floorLevel), r.style, r.accent, r.layout.wall, r.layout.floor, r.openJobs).build()

    private fun rigOf(r: SceneryRequest): FigureRig {
        Exercises.all // die Tabellen gleich mit laden, nicht erst beim ersten Schritt
        return figureRig(r.style, r.look).apply { warmUp() }
    }

    private fun leafOf(room: Room): List<Part> {
        val isKeller = room.style == RoomStyle.KELLER
        val brightness = if (isKeller) room.lamp.brightnessAt(0.3, room.door.middleY) * 0.6 + 0.4 else 1.0
        return doorLeaf(isKeller, Job.TUER in room.openJobs).map { s -> Part(s.toMesh()).also { it.brightness = brightness } }
    }

    private fun furnish(r: SceneryRequest, room: Room, baker: Baker, old: Scenery?): Furnishing {
        val items = r.layout.items.filter { it.cell != null }
        val hasBar = items.any { it.item == Equipment.LANGHANTEL || it.item == Equipment.POWER_RACK }
        val isSameLight = old != null && old.room.style == room.style && old.room.size == room.size && old.room.lamp.isAsStrongAs(room.lamp)
        val exhibits = items.map { placed ->
            val model = modelOf(placed, r.style, hasBar)
            old?.furnishing?.exhibits?.takeIf { isSameLight }?.find { it.placed == placed && it.model === model }
                ?: Exhibit(placed, model, brightnessOf(placed, room)).apply {
                    baker.renderer.prepare(r.scale, 0.0, 0.0, r.density)
                    findCovers(baker.renderer)
                }
        }.inPaintOrder()
        // Bleiben alle Geräte stehen, bleibt auch der Grundriss, und das Männchen fängt nicht von vorne an.
        val stage = old?.furnishing?.takeIf { it.exhibits.size == exhibits.size && it.exhibits.containsAll(exhibits) && old.room.size == room.size }?.stage
            ?: Stage(Floorplan(room.size, items), exhibits.associate { it.id to it.machine })
        return Furnishing(exhibits, stage, freeClutter(room, exhibits))
    }

    private fun modelOf(placed: PlacedItem, style: RoomStyle, hasBar: Boolean): ItemModel {
        val withBar = hasBar && placed.item == Equipment.FLACHBANK
        return models.getOrPut(ModelKey(placed.item, placed.level, style, withBar)) {
            ItemModel(placed.item, placed.level, solidsOf(placed.item, style, placed.level, withBar))
        }
    }

    private fun brightnessOf(placed: PlacedItem, room: Room): Double {
        val cell = placed.cell
        if (room.style != RoomStyle.KELLER || cell == null) return 1.0
        return room.lamp.brightnessAt(cell.x + placed.item.widthAt(placed.rotation) / 2.0, cell.y + placed.item.depthAt(placed.rotation) / 2.0)
    }

    /** Geräte verdrängen, was herumliegt. Der Eimer steht unter der ersten undichten Stelle, die frei ist. */
    private fun freeClutter(room: Room, exhibits: List<Exhibit>): List<ClutterPiece> {
        var hasBucket = false
        return room.clutter.filter { piece ->
            val isFree = !(piece.dripY != null && hasBucket) &&
                exhibits.none { piece.touches(it.footprint.x, it.footprint.y, it.footprint.width, it.footprint.depth) }
            if (isFree && piece.dripY != null) hasBucket = true
            isFree
        }
    }

    private fun floorOf(r: SceneryRequest, room: Room, furnishing: Furnishing, baker: Baker): FloorPicture {
        val k = r.scale
        val width = room.size.width
        val depth = room.size.depth
        val region = Region(
            -(depth * COS30 + 0.3) * k, -(WALL_HEIGHT + 0.3) * k,
            ((width + depth) * COS30 + 0.6) * k, ((width + depth) / 2.0 + WALL_HEIGHT + 0.9) * k,
        )
        return baker.paintFloor(room, furnishing.clutter, furnishing.exhibits.filter { it.id != r.lifted }, k, region)
    }

    /** Alle Geräte außer dem, das gerade getragen wird. */
    private val Scenery.standing get() = furnishing.exhibits.filter { it.id != request.lifted }
}
