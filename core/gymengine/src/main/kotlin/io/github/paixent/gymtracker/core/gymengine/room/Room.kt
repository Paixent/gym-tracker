package io.github.paixent.gymtracker.core.gymengine.room

import io.github.paixent.gymtracker.core.gymengine.FloorKind
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.RoomSize
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.WallKind
import io.github.paixent.gymtracker.core.gymengine.geometry.Outline
import io.github.paixent.gymtracker.core.gymengine.geometry.SeededRandom
import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Drawing
import io.github.paixent.gymtracker.core.gymengine.render.FlatPainter
import io.github.paixent.gymtracker.core.gymengine.render.Material.*
import io.github.paixent.gymtracker.core.gymengine.render.Materials
import io.github.paixent.gymtracker.core.gymengine.render.PURE_WHITE
import io.github.paixent.gymtracker.core.gymengine.render.RUN_DOWN_MATERIALS
import io.github.paixent.gymtracker.core.gymengine.render.accentLine
import io.github.paixent.gymtracker.core.gymengine.render.materialsOf
import io.github.paixent.gymtracker.core.gymengine.render.mixColors
import io.github.paixent.gymtracker.core.gymengine.solid.SolidBuilder

/** Der leere Raum als fertige Vieleck-Listen im Maßstab [FlatPainter.ROOM_SCALE]. Der Nullpunkt ist die hintere Ecke am Boden. */
internal class Room(
    val size: RoomSize,
    val style: RoomStyle,
    val lamp: Lamp,
    val door: Doorway,
    /** Wände und Boden. Darauf kommen die Schatten der Geräte. */
    val base: Drawing,
    /** Alles an den Wänden und das Licht, liegt über den Schatten. */
    val late: Drawing,
    /** Lampe, hängt vor allem anderen. */
    val lampDrawing: Drawing,
    /** Leuchtende Glühbirne, wird mit der Helligkeit des Augenblicks gemalt. Null, wenn nichts flackert. */
    val bulbGlow: Drawing?,
    val clutter: List<ClutterPiece>,
    val openJobs: Set<Job>,
    /** Umriss der Türöffnung. */
    val opening: Outline,
)

/** Rechnet einen Raum aus. [open] sind Arbeiten, die im Keller noch nicht erledigt sind. */
internal class RoomBuilder(
    private val size: RoomSize,
    private val style: RoomStyle,
    private val accent: Int,
    private val wall: WallKind,
    private val floor: FloorKind,
    open: Set<Job>,
) {
    private val isKeller = style == RoomStyle.KELLER
    private val isClean = !isKeller
    private val open = if (isKeller) open else emptySet()
    private val width = size.width.toDouble()
    private val depth = size.depth.toDouble()
    private val door = Doorway(size)
    private val lamp = Lamp(size, if (Job.LICHT in this.open) 0.86 else 1.0)
    private val painter = FlatPainter(roomMaterials())
    private val base = Drawing()
    private val late = Drawing()
    private val dirt = CellarDirt(width, depth, door)

    // Wände: x entlang der Wand, y nach oben
    private val leftWall = Surface(painter, base, 0.0, 0.0, depth, WALL_HEIGHT) { u, z -> Vec3(0.0, u, z) }
    private val rightWall = Surface(painter, base, 0.0, 0.0, width, WALL_HEIGHT) { u, z -> Vec3(u, 0.0, z) }
    private val floorSurface = Surface(painter, base, 0.0, 0.0, width, depth) { x, y -> Vec3(x, y, 0.0) }

    private fun roomMaterials(): Materials {
        val all = materialsOf(style, accent)
        val room = Materials()
        if (isKeller) {
            room.put(SLAB, 0x4B4D47, 0x2B2D28, 0x1B1D19)
            room.put(WALL_LEFT, 0x3E4139, 0x6E7164, 0x6E7164)
            room.put(WALL_RIGHT, 0x36342C, 0x38302A, 0x231E1A)
        } else {
            room.put(SLAB, 0x4E5752, 0x39423D, 0x262D29)
            room.put(WALL_LEFT, 0x7C8681, 0x4A544F, 0x3B443F)
            room.put(WALL_RIGHT, 0x8B958F, 0x6C7670, 0x4A544F)
        }
        return (if (open.isEmpty()) all else all + RUN_DOWN_MATERIALS) + room
    }

    fun build(): Room {
        // ein Zufallsgenerator für Bodenkante und Wände, einer für den Boden
        val wallRandom = SeededRandom(4711)
        shell(wallRandom)
        walls(wallRandom)
        floor(SeededRandom(99))
        Fixtures(painter, late, size, door, lamp, isKeller, open).paint()
        if (Job.MUELL in open) Cobwebs(painter, late).paint(width, depth)
        val isDull = Job.LICHT in open
        if (isKeller) paintLight(painter, late, lamp, width, depth, isDull)
        val bulb = if (isDull) BareBulb(painter, lamp) else null
        return Room(
            size, style, lamp, door, base, late,
            lampDrawing = bulb?.fitting ?: if (isKeller) cageLamp(painter, lamp) else Drawing(),
            bulbGlow = bulb?.glow,
            clutter = Clutter(painter, width, depth, door).pieces(open),
            openJobs = open,
            opening = painter.screen(
                listOf(Vec3(0.0, door.fromY, 0.0), Vec3(0.0, door.toY, 0.0), Vec3(0.0, door.toY, door.height), Vec3(0.0, door.fromY, door.height)),
            ),
        )
    }

    /** Bodenplatte und Rohbau der beiden Wände. */
    private fun shell(r: SeededRandom) {
        val t = 0.2
        val build = SolidBuilder()
        build.box(-t, -t, -0.42, width, depth, -0.001, SLAB)
        build.box(-t, -t, -0.001, -0.001, depth, WALL_HEIGHT, WALL_LEFT)
        build.box(0.0, -t, -0.001, width, -0.001, WALL_HEIGHT, WALL_RIGHT)
        for (s in build.solids) painter.solid(base, s)
        if (!isKeller) return
        slabEdge(depth, r) { u, z -> Vec3(width, u, z) }
        slabEdge(width, r) { u, z -> Vec3(u, depth, z) }
    }

    private fun slabEdge(length: Double, r: SeededRandom, toRoom: (Double, Double) -> Vec3) {
        val everywhere = Surface(painter, base, -1e3, -1e3, 1e3, 1e3, toRoom)
        dirt.slabEdge(everywhere, Surface(painter, base, 0.0, -0.42, length, -0.06, toRoom), length, r)
    }

    private fun walls(r: SeededRandom) {
        val isRaw = Job.WAENDE in open
        if (isRaw) {
            RunDownWall(leftWall, depth, isRight = false, door).paint()
            RunDownWall(rightWall, width, isRight = true, door).paint()
        }
        // Die gekaufte Wand wird auch unverputzt durchgerechnet, nur ohne zu malen: So liegt der Schmutz danach an derselben Stelle.
        chosenWalls(r, if (isRaw) NOTHING else leftWall::paint, if (isRaw) NOTHING else rightWall::paint)
        if (!isKeller) return
        if (!isRaw && (wall == WallKind.STANDARD || wall == WallKind.ZIEGEL)) dirt.paintDrips(rightWall, accent)
        dirt.walls(leftWall, rightWall, r)
        if (Job.SCHIMMEL in open) {
            val patches = MouldPatches(door, width, depth)
            patches.leftWall(leftWall)
            patches.rightWall(rightWall)
        }
    }

    private fun chosenWalls(r: SeededRandom, left: Brush, right: Brush) {
        val onLeft = WallPainter(left, depth, r, isClean, accent, isRight = false)
        val onRight = WallPainter(right, width, r, isClean, accent, isRight = true)
        val marks = if (isKeller) stencilMarks(width) else emptyList()
        when (wall) {
            WallKind.STANDARD -> if (isKeller) {
                onLeft.concrete()
                onRight.bricks(marks)
            } else {
                leftWall.rectangle(0.0, 0.0, depth, WALL_HEIGHT, 0x59645E)
                rightWall.rectangle(0.0, 0.0, width, WALL_HEIGHT, accent)
                rightWall.rectangle(0.0, 1.3, width, 1.36, mixColors(accent, PURE_WHITE, 0.25))
            }
            WallKind.BETON -> listOf(onLeft, onRight).forEach { it.concrete() }
            WallKind.ZIEGEL -> {
                onLeft.bricks(emptyList())
                onRight.bricks(marks)
            }
            WallKind.OELSOCKEL -> listOf(onLeft, onRight).forEach { it.oilPaint() }
            WallKind.FLIESEN -> listOf(onLeft, onRight).forEach { it.tiles() }
            WallKind.WELLBLECH -> listOf(onLeft, onRight).forEach { it.corrugatedMetal() }
        }
        if (isKeller && (wall == WallKind.BETON || wall == WallKind.WELLBLECH)) {
            for (m in marks) if (m.isLettering) right(m.shape, accentLine(accent), 0.8)
        }
        if (isClean && wall != WallKind.STANDARD) leftWall.rectangle(0.0, 0.0, depth, WALL_HEIGHT, 0x10181A, 0.13)
    }

    private fun floor(r: SeededRandom) {
        val isBroken = Job.BODEN in open
        val paint = FloorPainter(if (isBroken) NOTHING else floorSurface::paint, size, r, isClean, accent)
        when (floor) {
            FloorKind.STANDARD -> paint.rubberTiles()
            FloorKind.ESTRICH -> paint.screed()
            FloorKind.HOLZ -> paint.floorboards()
            FloorKind.RASEN -> paint.artificialTurf()
            FloorKind.RIFFELBLECH -> paint.treadPlate()
        }
        val runDown = RunDownFloor(floorSurface, width, depth, door)
        if (isBroken) {
            runDown.paint()
            runDown.brokenEdges(painter, base)
        }
        if (isKeller) {
            dirt.floor(floorSurface, lamp, hasTileJoints = floor == FloorKind.STANDARD && !isBroken, r)
            if (Job.WAENDE in open) runDown.plasterCrumbs()
            if (Job.SCHIMMEL in open) MouldPatches(door, width, depth).floor(floorSurface)
        } else {
            val skirting = SolidBuilder()
            skirting.box(0.0, 0.0, 0.0, 0.05, depth, 0.16, WHITE)
            skirting.box(0.05, 0.0, 0.0, width, 0.05, 0.16, WHITE)
            for (s in skirting.solids) painter.solid(base, s)
        }
    }

    private companion object {
        val NOTHING: Brush = { _, _, _ -> }
    }
}
