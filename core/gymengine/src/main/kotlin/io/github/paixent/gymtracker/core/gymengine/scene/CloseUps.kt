package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.render.Projection
import kotlin.math.floor

/** Scharfe Bilder für den herangezoomten Ausschnitt. Bis sie fertig sind, reichen die vergrößerten. */
internal class CloseUps(private val workshop: Workshop, private val builder: SceneryBuilder) : SpriteOrder {
    var floor: FloorPicture? = null
        private set
    var lamp: LampPicture? = null
        private set

    private var scenery: Scenery? = null
    private var isSharpFor: Scenery? = null
    private var isOrdered = false
    private var width = 0.0
    private var height = 0.0
    private var originX = 0.0
    private var originY = 0.0

    /** Nach jedem Austausch. In einem anderen Raum passen die alten Bilder nicht mehr. */
    fun setScenery(s: Scenery) {
        if (s.room !== scenery?.room) {
            floor = null
            lamp = null
        }
        scenery = s
        isOrdered = false
    }

    fun prepare(s: Scenery, camera: Camera) {
        val view = camera.view
        width = camera.width * camera.density
        height = camera.height * camera.density
        originX = view.originX
        originY = view.originY
        if (view.scale <= s.request.scale * 1.03) {
            if (floor != null || lamp != null) for (sprites in s.sprites) sprites.dropCloseUps()
            floor = null
            lamp = null
            return
        }
        if (camera.isMoving || isOrdered) return
        val made = floor
        if (made != null && made.scale == view.scale && isSharpFor === s && covers(made, 2.0)) return
        isOrdered = true
        val scale = view.scale
        val margin = floor(MARGIN * camera.density)
        val region = Region(-view.originX - margin, -view.originY - margin, width + 2 * margin, height + 2 * margin)
        workshop.order({ builder.closeUp(s, scale, region) to builder.closeUpLamp(s, scale) }) { (newFloor, newLamp) ->
            if (scenery === s) {
                floor = newFloor
                lamp = newLamp
                isSharpFor = s
                isOrdered = false
            }
        }
    }

    /** Füllt [p] den ganzen Bildschirm? */
    fun covers(p: FloorPicture, tolerance: Double): Boolean =
        -originX >= p.left - tolerance && -originY >= p.top - tolerance &&
            -originX + width <= p.left + p.image.width + tolerance && -originY + height <= p.top + p.image.height + tolerance

    fun isVisible(area: ScreenArea, view: Projection): Boolean =
        area.right * view.scale + view.originX > 0 && area.left * view.scale + view.originX < width &&
            area.bottom * view.scale + view.originY > 0 && area.top * view.scale + view.originY < height

    override fun order(sprites: ItemSprites, slot: Int, scale: Double, variant: SpriteVariant) {
        val s = scenery ?: return
        workshop.order({ builder.closeUpItem(s, sprites.exhibit, scale, variant) }) { sprites.put(slot, it, variant) }
    }

    private companion object {
        /** So viel mehr als der Bildschirm wird gebacken, in dp. */
        const val MARGIN = 90.0
    }
}
