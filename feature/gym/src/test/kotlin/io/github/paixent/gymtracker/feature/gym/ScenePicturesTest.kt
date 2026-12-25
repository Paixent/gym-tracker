package io.github.paixent.gymtracker.feature.gym

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.gymengine.Body
import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.FloorKind
import io.github.paixent.gymtracker.core.gymengine.GymLayout
import io.github.paixent.gymtracker.core.gymengine.GymScene
import io.github.paixent.gymtracker.core.gymengine.Job
import io.github.paixent.gymtracker.core.gymengine.Look
import io.github.paixent.gymtracker.core.gymengine.Music
import io.github.paixent.gymtracker.core.gymengine.PlacedItem
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.SceneMode
import io.github.paixent.gymtracker.core.gymengine.Training
import io.github.paixent.gymtracker.core.gymengine.WallKind
import io.github.paixent.gymtracker.core.gymengine.findPlace
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Malt die Szene mit Androids echtem Zeichner in Bilder unter build/szene, zum Anschauen neben der Simulation. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ScenePicturesTest {
    private val folder = File("build/szene").apply { mkdirs() }

    private fun layout(floor: Int, vararg items: Pair<Equipment, Int>) = GymLayout(floorLevel = floor).let { empty ->
        items.foldIndexed(empty) { i, all, (item, level) ->
            val place = checkNotNull(findPlace(all, item)) { "Kein Platz für ${item.nameDe}" }
            all.copy(items = all.items + PlacedItem(i + 1L, item, level, place.cell, place.rotation))
        }
    }

    private fun draw(name: String, layout: GymLayout, style: RoomStyle = RoomStyle.KELLER, look: Look = Look(), seconds: Double = 0.1, setUp: GymScene.() -> Unit = {}): Bitmap {
        val scene = GymScene(BitmapImages, Runnable::run, {}, {})
        scene.resize(1080, 1500, 2.8125)
        scene.setGym(layout, style, 0x56733C, look)
        scene.setUp()
        var time = 10.0
        val end = time + seconds
        while (time < end) {
            time += 0.05
            scene.advance(time)
        }
        val bitmap = createBitmap(1080, 1500)
        bitmap.eraseColor(BACKGROUND)
        scene.paint(CanvasPen().apply { canvas = Canvas(bitmap) })
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertNotEquals("$name ist leer", BACKGROUND, bitmap[540, 850])
        return bitmap
    }

    private val some = layout(1, Equipment.KURZHANTELN to 1, Equipment.FLACHBANK to 2, Equipment.LANGHANTEL to 1, Equipment.MUSIKANLAGE to 2, Equipment.PFLANZE to 1)
    private val many = layout(
        4, Equipment.POWER_RACK to 3, Equipment.KABELZUG to 2, Equipment.HANTELREGAL to 3, Equipment.LAUFBAND to 2, Equipment.BEINPRESSE to 1, Equipment.LATZUG to 2,
        Equipment.BRUSTPRESSE to 3, Equipment.MUSIKANLAGE to 4, Equipment.RUDERGERAET to 1, Equipment.SPINNING_RAD to 1, Equipment.WASSERSPENDER to 1, Equipment.MATTE to 1,
    )

    @Test
    fun `Keller von rau bis renoviert`() {
        draw("1-rau", GymLayout(renovated = emptySet()))
        draw("2-halb", some.copy(renovated = setOf(Job.MUELL, Job.SCHIMMEL, Job.LICHT)))
        draw("3-fertig", some)
        draw("4-voll", many)
    }

    @Test
    fun `sauberer Stil und andere Wände`() {
        draw("5-sauber", many, RoomStyle.CLEAN)
        draw("6-ziegel", some.copy(wall = WallKind.ZIEGEL, floor = FloorKind.HOLZ))
    }

    @Test
    fun `Training mit Musik`() {
        for (s in listOf(2, 9, 25)) draw("7-training-$s", some, seconds = s.toDouble()) {
            setMusic(Music())
            setTraining(Training("x", "Bankdrücken", "LANGHANTEL"))
        }
        draw("7-training-frau", many, look = Look(Body.FRAU), seconds = 14.0) { setTraining(Training("y", "Latziehen", "MASCHINE")) }
    }

    @Test
    fun `Umbau mit Gerät am Finger`() {
        draw("8-umbau", some, seconds = 0.3) {
            advance(9.0)
            setMode(SceneMode.BUILD)
            select(2)
        }
    }

    private companion object {
        val BACKGROUND = Color.rgb(0x0D, 0x10, 0x0D)
    }
}
