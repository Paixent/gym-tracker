package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.solid.Tag

/** Welches Bild eines Geräts gemeint ist. */
internal class SpriteVariant(
    /** Mit den beweglichen Teilen in Ruhe. */
    val isFull: Boolean,
    /** Gewichte, die nicht im Regal liegen. */
    val taken: List<Tag> = emptyList(),
)

/** Bilder eines Geräts. Neben den beiden für den ganzen Raum gibt es bei Bedarf schärfere und solche ohne die Gewichte in der Hand. */
internal class ItemSprites(val exhibit: Exhibit, baker: Baker, scale: Double) {
    private val full = baker.paintItem(exhibit, scale, isFull = true)
    private val fixed = if (exhibit.twin.moving.isEmpty()) full else baker.paintItem(exhibit, scale, isFull = false)

    // Ab hier gehört alles dem Thread, der zeichnet.
    private val special = arrayOfNulls<Sprite>(4)
    private val isOrdered = BooleanArray(4)
    private var taken: List<Tag>? = null

    /**
     * Das passende Bild, oder das nächstbeste, solange [order] das richtige noch backt.
     * [scale] ist die gewünschte Größe, mit [mayOrder] darf dafür neu gebacken werden.
     */
    fun pick(isFull: Boolean, taken: List<Tag>?, scale: Double, mayOrder: Boolean, order: SpriteOrder): Sprite {
        if (taken != null && taken !== this.taken) {
            this.taken = taken
            for (i in TAKEN until special.size) {
                special[i] = null
                isOrdered[i] = false
            }
        }
        val standard = if (isFull) full else fixed
        val slot = (if (isFull) 0 else 1) + if (taken != null) TAKEN else 0
        val made = special[slot]
        if (taken == null && standard.scale == scale) return standard
        if (made != null && made.scale == scale) return made
        if (!isOrdered[slot] && (mayOrder || taken != null && made == null)) {
            isOrdered[slot] = true
            order.order(this, slot, scale, SpriteVariant(isFull, taken.orEmpty()))
        }
        return made ?: standard
    }

    fun put(slot: Int, sprite: Sprite, variant: SpriteVariant) {
        if (slot >= TAKEN && variant.taken !== taken) return
        special[slot] = sprite
        isOrdered[slot] = false
    }

    /** Gibt die scharfen Bilder wieder her. */
    fun dropCloseUps() {
        for (i in 0 until TAKEN) special[i] = null
    }

    private companion object {
        /** Ab hier stehen die Bilder ohne die Gewichte in der Hand. */
        const val TAKEN = 2
    }
}

internal fun interface SpriteOrder {
    fun order(sprites: ItemSprites, slot: Int, scale: Double, variant: SpriteVariant)
}
