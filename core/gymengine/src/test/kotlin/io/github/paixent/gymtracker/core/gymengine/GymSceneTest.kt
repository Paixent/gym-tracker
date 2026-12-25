package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.geometry.COS30
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Glow
import io.github.paixent.gymtracker.core.gymengine.render.Image
import io.github.paixent.gymtracker.core.gymengine.render.Images
import io.github.paixent.gymtracker.core.gymengine.render.Pen
import io.github.paixent.gymtracker.core.gymengine.room.WALL_HEIGHT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Fährt die Szene ohne Handy: Finger, Umbau, Training, Renovieren. Jede kaputte Zahl im Bild fällt auf. */
class GymSceneTest {
    private class Blank(override val width: Int, override val height: Int) : Image

    /** Zählt mit und lässt keine unendlichen Koordinaten durch. */
    private class CheckingPen : Pen {
        var strokes = 0
        private var clips = 0

        override fun fill(path: Contours, color: Int, alpha: Float) = check(path, alpha)
        override fun stroke(path: Contours, color: Int, width: Float, alpha: Float, closed: Boolean) {
            assertTrue("Strichbreite $width", width.isFinite() && width >= 0)
            check(path, alpha)
        }

        override fun glow(glow: Glow) = assertTrue(glow.radiusX > 0 && glow.radiusY > 0 && glow.centerX.isFinite() && glow.centerY.isFinite())

        override fun image(image: Image, left: Float, top: Float, width: Float, height: Float, alpha: Float) {
            strokes++
            assertTrue("Bild $left $top $width $height $alpha", (left + top + width + height).isFinite() && alpha in 0f..1f)
        }

        override fun beginClip(path: Contours) {
            clips++
        }

        override fun endClip() {
            clips--
        }

        fun finish() = assertEquals("offener Ausschnitt", 0, clips)

        private fun check(path: Contours, alpha: Float) {
            strokes++
            assertTrue("Deckkraft $alpha", alpha in 0f..1f)
            val end = if (path.contourCount == 0) 0 else path.ends[path.contourCount - 1]
            for (i in 0 until 2 * end) if (!path.xy[i].isFinite()) throw AssertionError("kaputte Koordinate")
        }
    }

    private object BlankImages : Images {
        override fun paint(width: Int, height: Int, paint: (Pen) -> Unit): Image {
            assertTrue("Bildgröße $width x $height", width in 1..4096 && height in 1..4096)
            CheckingPen().also(paint).finish()
            return Blank(width, height)
        }
    }

    private val events = ArrayList<SceneEvent>()
    private var time = 5.0
    private val density = 2.8125
    private val scene = GymScene(BlankImages, Runnable::run, {}, { events += it }).apply { resize(1080, 1500, density) }

    private fun run(seconds: Double, step: Double = 1 / 60.0) {
        val end = time + seconds
        while (time < end) {
            time += step
            scene.advance(time)
            CheckingPen().also(scene::paint).finish()
        }
    }

    private fun show(layout: GymLayout, style: RoomStyle = RoomStyle.KELLER) = scene.setGym(layout, style, DEFAULT_ACCENT, Look())

    private fun gym(floor: Int, vararg items: Equipment) =
        placeAll(GymLayout(items.mapIndexed { i, item -> PlacedItem(i + 1L, item, 1 + i % item.maxLevel) }, floor))

    /** Bildpunkt über der Mitte eines Felds, solange der ganze Raum zu sehen ist. */
    private fun pixel(layout: GymLayout, x: Double, y: Double): Pair<Float, Float> {
        val room = roomSize(layout.floorLevel)
        val w = 1080 / density
        val h = 1500 / density
        val scale = minOf(w / ((room.width + room.depth) * COS30 + 0.5), h / ((room.width + room.depth) / 2.0 + WALL_HEIGHT + 0.9))
        val px = w / 2 - (room.width - room.depth) / 2.0 * COS30 * scale + (x - y) * COS30 * scale
        val py = h / 2 - ((room.width + room.depth) / 2.0 - WALL_HEIGHT + 0.1) / 2 * scale + (x + y) / 2 * scale
        return (px * density).toFloat() to (py * density).toFloat()
    }

    private fun drag(from: Pair<Float, Float>, to: Pair<Float, Float>, id: Int = 0) {
        scene.fingerDown(id, from.first, from.second, time)
        for (i in 1..12) {
            scene.fingerMoved(id, from.first + (to.first - from.first) * i / 12, from.second + (to.second - from.second) * i / 12, time)
            run(0.016)
        }
        scene.fingerUp(id, time)
    }

    @Test
    fun `ohne Gym passiert nichts und es wartet`() {
        run(0.1)
        assertEquals(Double.POSITIVE_INFINITY, scene.wait(), 0.0)
        assertTrue(!scene.isReady)
    }

    @Test
    fun `ein ruhiges renoviertes Gym braucht keine neuen Bilder`() {
        show(gym(1, Equipment.FLACHBANK))
        run(0.5)
        assertTrue(scene.isReady)
        assertTrue("Lampe darf selten flackern, wartet ${scene.wait()}", scene.wait() > 0.02)
        scene.isCalm = true
        run(0.1)
        assertEquals(Double.POSITIVE_INFINITY, scene.wait(), 0.0)
        scene.setTraining(Training())
        run(0.1)
        assertEquals(0.0, scene.wait(), 0.0)
    }

    @Test
    fun `im Umbau ziehen stellt das Gerät um, auf einem anderen geht es zurück`() {
        val layout = GymLayout(listOf(PlacedItem(7, Equipment.SPRUNGBOX, 1, Cell(1, 3)), PlacedItem(8, Equipment.PFLANZE, 1, Cell(3, 0))), 0)
        show(layout)
        scene.setMode(SceneMode.BUILD)
        run(0.2)
        drag(pixel(layout, 1.5, 3.5), pixel(layout, 3.5, 3.5))
        run(0.5)
        assertEquals(listOf(SceneEvent.Selected(7), SceneEvent.Moved(7, Cell(3, 3), 0)), events)
        events.clear()
        // von der neuen Stelle auf die Pflanze
        drag(pixel(layout, 3.5, 3.5), pixel(layout, 3.5, 0.5))
        run(0.8)
        assertEquals(listOf<SceneEvent>(SceneEvent.Refused(PlaceCheck.OCCUPIED)), events)
        // über den Rand hinaus bleibt es im Raum
        events.clear()
        drag(pixel(layout, 3.5, 3.5), pixel(layout, 9.0, 3.5))
        run(0.8)
        assertEquals(listOf<SceneEvent>(SceneEvent.Moved(7, Cell(4, 3), 0)), events)
        // das Gerät steht noch da und lässt sich wieder nehmen
        events.clear()
        drag(pixel(layout, 4.5, 3.5), pixel(layout, 2.5, 1.5))
        run(0.5)
        assertEquals(SceneEvent.Moved(7, Cell(2, 1), 0), events.last())
    }

    @Test
    fun `antippen meldet das Gerät, nur im Umbau wird gewählt`() {
        val layout = GymLayout(listOf(PlacedItem(7, Equipment.SPRUNGBOX, 1, Cell(1, 3))), 0)
        show(layout)
        run(0.2)
        val (x, y) = pixel(layout, 1.5, 3.5)
        scene.fingerDown(0, x, y, time)
        scene.fingerUp(0, time + 0.05)
        assertEquals(listOf<SceneEvent>(SceneEvent.ItemTapped(7)), events)
        events.clear()
        scene.setMode(SceneMode.BUILD)
        run(1.0)
        scene.fingerDown(0, x, y, time)
        scene.fingerUp(0, time + 0.05)
        run(1.0)
        val (nothingX, nothingY) = pixel(layout, 4.5, 0.5)
        scene.fingerDown(0, nothingX, nothingY, time)
        scene.fingerUp(0, time + 0.05)
        assertEquals(listOf<SceneEvent>(SceneEvent.Selected(7), SceneEvent.Selected(null)), events)
    }

    @Test
    fun `zoomen und schleudern federn zurück und kommen zur Ruhe`() {
        val layout = gym(2, Equipment.LATZUG)
        show(layout)
        scene.isCalm = true
        run(0.2)
        scene.fingerDown(0, 500f, 700f, time)
        scene.fingerDown(1, 580f, 760f, time)
        for (i in 1..20) {
            scene.fingerMoved(0, 500f - 20 * i, 700f - 20 * i, time)
            scene.fingerMoved(1, 580f + 20 * i, 760f + 20 * i, time)
            run(0.016)
        }
        scene.fingerUp(1, time)
        scene.fingerUp(0, time)
        run(0.3)
        drag(500f to 700f, 900f to 1300f)
        run(4.0)
        assertEquals(Double.POSITIVE_INFINITY, scene.wait(), 0.0)
    }

    @Test
    fun `alle Geräte im größten Gym, lange trainiert`() {
        val layout = placeAll(GymLayout(Equipment.entries.mapIndexed { i, e -> PlacedItem(i + 1L, e, e.maxLevel) }, 5))
        show(layout)
        scene.setMusic(Music())
        for ((i, equipment) in listOf("LANGHANTEL", "KURZHANTEL", "MASCHINE", "KABELZUG", "KOERPERGEWICHT", null, "KETTLEBELL").withIndex()) {
            scene.setTraining(Training("uebung-$i", "Übung $i", equipment))
            run(25.0, 1 / 12.0)
        }
        scene.setTraining(null)
        run(40.0, 1 / 15.0)
        scene.isCalm = true
        run(0.1)
        assertEquals("Das Männchen ist nach Hause", Double.POSITIVE_INFINITY, scene.wait(), 0.0)
        assertTrue(events.any { it is SceneEvent.StationChanged })
    }

    @Test
    fun `jede Arbeit am Keller zeigt eine Überblendung, auch mitten im Training`() {
        var layout = gym(1, Equipment.KURZHANTELN, Equipment.MATTE).copy(renovated = emptySet())
        show(layout)
        scene.setTraining(Training())
        run(3.0, 1 / 20.0)
        for (job in Job.entries) {
            layout = layout.copy(renovated = layout.renovated + job)
            show(layout)
            run(0.4)
        }
        run(4.0, 1 / 20.0)
        show(growRoom(layout, 2))
        run(1.0)
        show(growRoom(layout, 2), RoomStyle.CLEAN)
        run(1.0)
    }

    @Test
    fun `wildes Tippen und Ziehen bringt nichts durcheinander`() {
        val random = Random(4)
        var layout = gym(3, Equipment.FLACHBANK, Equipment.POWER_RACK, Equipment.MUSIKANLAGE, Equipment.LAUFBAND, Equipment.PFLANZE)
        show(layout)
        run(0.1)
        repeat(700) {
            val x = random.nextInt(1080).toFloat()
            val y = random.nextInt(200, 1300).toFloat()
            when (random.nextInt(14)) {
                0, 1, 2 -> scene.fingerDown(random.nextInt(3), x, y, time)
                3, 4, 5, 6 -> scene.fingerMoved(random.nextInt(3), x, y, time)
                7, 8 -> scene.fingerUp(random.nextInt(3), time)
                9 -> scene.cancelFingers()
                10 -> scene.setMode(SceneMode.entries.random(random))
                11 -> scene.setTraining(if (random.nextBoolean()) Training(equipment = "LANGHANTEL") else null)
                12 -> {
                    // verkaufen und wieder kaufen, auch mitten im Ziehen oder Trainieren
                    val gone = layout.items.random(random)
                    layout = placeAll(layout.copy(items = layout.items - gone + gone.copy(id = gone.id + 10, cell = null)))
                    show(layout)
                }
                13 -> scene.resize(1080, random.nextInt(900, 1700), density)
            }
            run(random.nextDouble(0.2), 1 / 30.0)
        }
        for (e in events) if (e is SceneEvent.Moved) assertTrue(e.cell.x >= 0 && e.cell.y >= 0)
    }
}
