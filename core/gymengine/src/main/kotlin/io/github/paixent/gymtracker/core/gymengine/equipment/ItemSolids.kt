package io.github.paixent.gymtracker.core.gymengine.equipment

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.RoomStyle
import io.github.paixent.gymtracker.core.gymengine.solid.Solid

/** Alle Körper eines Geräts im eigenen Koordinatensystem. [withBar] gilt nur für die Flachbank. */
internal fun solidsOf(item: Equipment, style: RoomStyle, level: Int, withBar: Boolean = false): List<Solid> {
    val b = ItemBuilder(style, level.coerceIn(1, item.maxLevel))
    when (item) {
        Equipment.MATTE -> b.mat()
        Equipment.PFLANZE -> b.plant()
        Equipment.KETTLEBELLS -> b.kettlebells()
        Equipment.SPRUNGBOX -> b.jumpBox()
        Equipment.WASSERSPENDER -> b.waterCooler()
        Equipment.KURZHANTELN -> b.dumbbells()
        Equipment.FLACHBANK -> b.flatBench(withBar)
        Equipment.LANGHANTEL -> b.floorBarbell()
        Equipment.HANTELREGAL -> b.dumbbellRack()
        Equipment.SPINNING_RAD -> b.spinningBike()
        Equipment.LAUFBAND -> b.treadmill()
        Equipment.RUDERGERAET -> b.rower()
        Equipment.BRUSTPRESSE -> b.chestPress()
        Equipment.LATZUG -> b.pulldown()
        Equipment.BEINPRESSE -> b.legPress()
        Equipment.POWER_RACK -> b.powerRack()
        Equipment.KABELZUG -> b.cableStation()
        Equipment.BOXRING -> b.boxingRing()
        Equipment.MUSIKANLAGE -> b.soundSystem()
    }
    return b.solids
}
