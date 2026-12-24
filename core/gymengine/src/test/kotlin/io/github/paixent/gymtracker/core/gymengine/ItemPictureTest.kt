package io.github.paixent.gymtracker.core.gymengine

import io.github.paixent.gymtracker.core.gymengine.compare.Recorder
import io.github.paixent.gymtracker.core.gymengine.compare.Reference
import io.github.paixent.gymtracker.core.gymengine.equipment.ItemModel
import io.github.paixent.gymtracker.core.gymengine.equipment.Machine
import io.github.paixent.gymtracker.core.gymengine.equipment.solidsOf
import io.github.paixent.gymtracker.core.gymengine.render.Palette
import io.github.paixent.gymtracker.core.gymengine.render.PartRenderer
import io.github.paixent.gymtracker.core.gymengine.render.materialsOf
import org.junit.Test

/** Geräte sehen aus wie in der Simulation: jede Fläche, Farbe und Reihenfolge, auf allen Stufen, in allen Drehungen und beiden Stilen. */
class ItemPictureTest {
    @Test
    fun allItemsMatchTheSimulation() {
        val reference = Reference.load("items")
        for (title in reference.cases.keys) {
            val words = title.split(' ')
            val style = RoomStyle.valueOf(words[0].uppercase())
            val item = Equipment.byId(words[1])!!
            val level = words[2].toInt()
            val renderer = PartRenderer(Palette(materialsOf(style, DEFAULT_ACCENT)))
            renderer.prepare(80.0, 400.0, 200.0, 2.0)
            val model = ItemModel(item, level, solidsOf(item, style, level, withBar = words.size > 4))
            val machine = Machine(1, model, Cell(2, 3), words[3].toInt(), if (style == RoomStyle.KELLER) 0.9 else 1.0)
            machine.rest()
            val parts = machine.fixed + machine.moving
            parts.forEach(renderer::update)
            val recorder = Recorder()
            renderer.draw(recorder, parts)
            reference.check(title, recorder)
        }
        reference.finish("Geräte")
    }
}
