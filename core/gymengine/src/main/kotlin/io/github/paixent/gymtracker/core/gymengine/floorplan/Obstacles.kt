package io.github.paixent.gymtracker.core.gymengine.floorplan

import io.github.paixent.gymtracker.core.gymengine.Equipment
import io.github.paixent.gymtracker.core.gymengine.Equipment.*

/** Rechteck am Boden. */
internal class Block(@JvmField val x0: Double, @JvmField val y0: Double, @JvmField val x1: Double, @JvmField val y1: Double)

/** Hier steht das Männchen, um ein Gerät zu benutzen, in Gerätekoordinaten. */
internal class Spot(@JvmField val x: Double, @JvmField val y: Double)

private fun block(x0: Double, y0: Double, x1: Double, y1: Double) = Block(x0, y0, x1, y1)

/** Feste Teile der Geräte in Gerätekoordinaten. Der Rest der Grundfläche ist begehbar. */
private val BLOCKS: Map<Equipment, List<Block>> = mapOf(
    MATTE to listOf(block(0.08, 0.1, 1.95, 0.9)),
    PFLANZE to listOf(block(0.2, 0.2, 0.8, 0.8)),
    KETTLEBELLS to listOf(block(0.06, 0.06, 0.94, 0.92)),
    SPRUNGBOX to listOf(block(0.1, 0.1, 0.9, 0.9)),
    WASSERSPENDER to listOf(block(0.2, 0.14, 0.8, 0.84)),
    KURZHANTELN to listOf(block(0.04, 0.06, 0.96, 0.95)),
    FLACHBANK to listOf(block(0.2, 0.42, 0.88, 1.58), block(0.88, 0.72, 1.88, 1.28)),
    LANGHANTEL to listOf(block(0.0, 0.42, 3.0, 0.58), block(0.0, 0.08, 0.45, 0.92), block(2.55, 0.08, 3.0, 0.92)),
    HANTELREGAL to listOf(block(0.04, 0.06, 2.96, 0.95)),
    SPINNING_RAD to listOf(block(0.18, 0.16, 1.82, 0.84)),
    LAUFBAND to listOf(block(0.2, 0.06, 2.86, 0.94)),
    RUDERGERAET to listOf(block(0.1, 0.2, 2.88, 0.8)),
    BRUSTPRESSE to listOf(block(0.06, 0.32, 1.28, 1.68)),
    LATZUG to listOf(block(0.1, 0.4, 0.36, 1.6), block(0.36, 0.64, 1.74, 1.36)),
    BEINPRESSE to listOf(block(0.14, 0.62, 1.1, 1.38), block(1.05, 0.32, 2.9, 1.68)),
    POWER_RACK to listOf(block(0.0, 0.34, 0.46, 2.66), block(0.34, 0.34, 1.56, 0.54), block(0.34, 2.46, 1.56, 2.66), block(1.2, 0.0, 1.36, 3.0)),
    KABELZUG to listOf(block(0.06, 0.06, 0.56, 0.92), block(2.44, 0.06, 2.94, 0.92)),
    BOXRING to listOf(block(0.05, 0.05, 3.95, 3.95)),
    MUSIKANLAGE to listOf(block(0.04, 0.1, 1.96, 0.86)),
)

/** Zugänge in der Reihenfolge, in der sie versucht werden. Was fehlt, muss niemand erreichen. */
private val SPOTS: Map<Equipment, List<Spot>> = mapOf(
    BRUSTPRESSE to listOf(Spot(1.62, 1.0)),
    LATZUG to listOf(Spot(1.34, 1.66)),
    BEINPRESSE to listOf(Spot(0.7, 1.8)),
    LAUFBAND to listOf(Spot(3.18, 0.5), Spot(1.9, 1.32), Spot(1.9, -0.32)),
    SPINNING_RAD to listOf(Spot(0.62, 1.24), Spot(0.62, -0.24)),
    RUDERGERAET to listOf(Spot(1.72, 1.26), Spot(1.72, -0.26)),
    POWER_RACK to listOf(Spot(1.86, 1.5)),
    FLACHBANK to listOf(Spot(2.17, 1.0)),
    LANGHANTEL to listOf(Spot(1.5, 0.06), Spot(1.5, 0.94)),
    SPRUNGBOX to listOf(Spot(1.42, 0.5), Spot(0.5, 1.42), Spot(-0.42, 0.5), Spot(0.5, -0.42)),
    KABELZUG to listOf(Spot(1.5, 1.3)),
    MATTE to listOf(Spot(1.5, 1.3), Spot(1.5, -0.3), Spot(2.3, 0.5)),
    BOXRING to listOf(Spot(4.35, 1.85)),
    WASSERSPENDER to listOf(Spot(0.5, 1.22)),
    KURZHANTELN to listOf(Spot(0.5, 1.32)),
    HANTELREGAL to listOf(Spot(1.5, 1.32)),
    KETTLEBELLS to listOf(Spot(0.5, 1.3)),
)

internal val Equipment.blocks: List<Block> get() = BLOCKS.getValue(this)
internal val Equipment.spots: List<Spot> get() = SPOTS[this].orEmpty()
