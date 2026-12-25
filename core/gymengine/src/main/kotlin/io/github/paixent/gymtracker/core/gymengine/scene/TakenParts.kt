package io.github.paixent.gymtracker.core.gymengine.scene

import io.github.paixent.gymtracker.core.gymengine.body.HeldThing
import io.github.paixent.gymtracker.core.gymengine.solid.Part
import io.github.paixent.gymtracker.core.gymengine.solid.Tag

/** Welche Gewichte gerade nicht in ihrem Regal liegen. */
internal class TakenParts {
    private var held: HeldThing? = null

    fun set(held: HeldThing?) {
        this.held = held
    }

    fun tagsOf(exhibit: Exhibit): List<Tag>? = held?.let { if (it.source === exhibit.machine) it.tags else null }

    fun isTaken(exhibit: Exhibit, part: Part): Boolean {
        val tag = part.tag ?: return false
        val tags = tagsOf(exhibit) ?: return false
        for (i in tags.indices) if (tags[i] == tag) return true
        return false
    }
}
