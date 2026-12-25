package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.FloorArea
import io.github.paixent.gymtracker.core.gymengine.render.FloorShadow
import io.github.paixent.gymtracker.core.gymengine.render.Image
import io.github.paixent.gymtracker.core.gymengine.render.Images
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.Projection
import io.github.paixent.gymtracker.core.gymengine.room.ClutterPiece
import io.github.paixent.gymtracker.core.gymengine.room.Lamp
import io.github.paixent.gymtracker.core.gymengine.room.Room
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Role
import io.github.paixent.gymtracker.core.gymengine.solid.Tag
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/** Bild eines Geräts. [offsetX] und [offsetY] führen von der Ecke seiner Grundfläche zur linken oberen Ecke des Bilds. */
internal class Sprite(val image: Image, @JvmField val scale: Double, @JvmField val offsetX: Double, @JvmField val offsetY: Double)

/** Raum mit allen Schatten, von ([left], [top]) an gemessen vom Nullpunkt des Raums. */
internal class FloorPicture(val image: Image, @JvmField val scale: Double, @JvmField val left: Double, @JvmField val top: Double)

/** Lampe, [glow] liegt darüber und flackert. */
internal class LampPicture(val image: Image, val glow: Image?, @JvmField val scale: Double) {
    val radius = RADIUS * scale
    val above = ABOVE * scale

    companion object {
        const val RADIUS = 1.4
        const val ABOVE = 1.6
    }
}

/** Rechteck in Bildpunkten, gemessen vom Nullpunkt des Raums. */
internal class Region(left: Double, top: Double, val width: Double, val height: Double) {
    val left = floor(left + 0.5)
    val top = floor(top + 0.5)
}

/** Malt fertige Bilder von Raum und Geräten. Arbeitet nur im Hintergrund. */
internal class Baker(private val images: Images, private val density: Double, palette: Palette) {
    val renderer = PartRenderer(palette)
    private val shadow = FloorShadow()
    private val path = Contours()

    /** Raum, darauf Gerümpel und die Schatten von [exhibits], darüber Wandschmuck und Licht. */
    fun paintFloor(room: Room, clutter: List<ClutterPiece>, exhibits: List<Exhibit>, scale: Double, region: Region): FloorPicture {
        val view = Projection(scale, -region.left, -region.top)
        val parts = ArrayList<Part>()
        renderer.prepare(view, density)
        for (e in exhibits) {
            parts += e.twin.fixed
            e.twin.moving.filterTo(parts) { it.role != Role.STACK_GAP }
        }
        parts.forEach(renderer::update)
        shadow.lamp = room.shadowLight
        val image = images.paint(pixels(region.width), pixels(region.height)) { pen ->
            fun paint(d: Drawing) = d.paint(pen, path, (scale / FlatPainter.ROOM_SCALE).toFloat(), -region.left.toFloat(), -region.top.toFloat())
            paint(room.base)
            for (c in clutter) paint(c.drawing)
            shadow.paint(pen, view, parts, room.shadowStrength, room.floorArea)
            paint(room.late)
        }
        return FloorPicture(image, scale, region.left, region.top)
    }

    /** Ein Gerät ohne die Teile in [taken]. Mit [isFull] samt seinen beweglichen Teilen in Ruhe. */
    fun paintItem(e: Exhibit, scale: Double, isFull: Boolean, taken: List<Tag> = emptyList()): Sprite {
        renderer.prepare(Projection(scale), density)
        val all = if (isFull) e.twin.fixed + e.twin.moving else e.twin.fixed
        val parts = all.filter { it.tag == null || it.tag !in taken }
        val area = ScreenArea()
        area.clear()
        for (p in parts) {
            renderer.update(p)
            area.include(p.left.toDouble(), p.top.toDouble(), p.right.toDouble(), p.bottom.toDouble())
        }
        if (parts.isEmpty()) area.include(0.0, 0.0)
        val margin = ceil(2 * density)
        val left = floor(area.left) - margin
        val top = floor(area.top) - margin
        renderer.prepare(Projection(scale, -left, -top), density)
        parts.forEach(renderer::update)
        val image = images.paint(pixels(area.right - left + margin), pixels(area.bottom - top + margin)) { renderer.draw(it, parts) }
        val f = e.footprint
        return Sprite(image, scale, left - (f.x - f.y) * COS30 * scale, top - (f.x + f.y) / 2 * scale)
    }

    fun paintLamp(room: Room, scale: Double): LampPicture? {
        if (room.lampDrawing.isEmpty) return null
        fun paint(d: Drawing): Image {
            val radius = LampPicture.RADIUS * scale
            val above = LampPicture.ABOVE * scale
            val x = radius - room.lamp.hookX * scale
            val y = above - room.lamp.hookY * scale
            return images.paint(pixels(2 * radius), pixels(radius + above)) {
                d.paint(it, path, (scale / FlatPainter.ROOM_SCALE).toFloat(), x.toFloat(), y.toFloat())
            }
        }
        return LampPicture(paint(room.lampDrawing), room.bulbGlow?.let(::paint), scale)
    }

    private fun pixels(length: Double): Int = max(1, ceil(length).toInt())
}

/** Mitte der Lampe auf dem Bildschirm in Feldern. */
internal val Lamp.hookX: Double get() = (x - y) * COS30
internal val Lamp.hookY: Double get() = (x + y) / 2 - bulbZ

internal val Room.floorArea get() = FloorArea(0.0, 0.0, size.width.toDouble(), size.depth.toDouble())

/** Im Keller hängt eine Lampe, sonst kommt das Licht von der Seite. */
internal val Room.shadowLight get() = if (style == RoomStyle.KELLER) lamp.point(lamp.z) else null
internal val Room.shadowStrength get() = if (style == RoomStyle.KELLER) 0.52 else 0.34
