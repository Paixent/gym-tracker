package io.github.paixent.gymtracker.core.gymengine.solid

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Paint

/** Eine Fläche eines konvexen Körpers. */
internal class Face(
    val points: List<Vec3>,
    val normal: Vec3,
    /** Normalen der Ecken für weiche Rundungen, null bei ebener Schattierung. */
    var cornerNormals: List<Vec3>? = null,
    /** Deckel am Anfang oder Ende eines Körpers aus Ringen. */
    val isCap: Boolean = false,
) {
    /** Normale nur für die Schattierung, damit eine Fase wie ihre Nachbarfläche leuchtet. */
    var shadingNormal: Vec3? = null
}

/** Kleine aufgemalte Fläche auf einem Körper. */
internal class Decal(val points: List<Vec3>, val normal: Vec3, val paint: Paint, val alpha: Double = 1.0)

/** Bewegliche Teile der Geräte. Alles in einer Gruppe bewegt sich zusammen, [FIXED] nie. */
internal enum class Group {
    FIXED, BAR, STACK, STACK_GAP, ARM, CABLE, SLED, BELT, WHEEL, CRANK, PEDAL_LEFT, PEDAL_RIGHT, SEAT,

    // Kabelzug: linker und rechter Turm
    LEFT_STACK, RIGHT_STACK, LEFT_GAP, RIGHT_GAP, LEFT_PULLEY, RIGHT_PULLEY, LEFT_CABLE, RIGHT_CABLE, LEFT_HANDLE, RIGHT_HANDLE,
}

/** Achse eines länglichen Körpers. */
internal class Axis(val from: Vec3, val to: Vec3) {
    val direction: Vec3 get() = (to - from).normalized()
}

/** Achsenparalleler Quader. */
internal class Bounds(val x0: Double, val y0: Double, val z0: Double, val x1: Double, val y1: Double, val z1: Double)

/** Ein konvexer Körper mit seiner Bemalung. */
internal class Solid(
    var faces: List<Face>,
    var points: List<Vec3>,
    val material: Material,
    /** Kanten- und Achsenrichtungen, sie entscheiden mit über die Reihenfolge beim Zeichnen. */
    var directions: List<Vec3>,
    val isRound: Boolean,
) {
    val decals = ArrayList<Decal>()
    var group = Group.FIXED
    var axis: Axis? = null

    /** Nur bei Quadern gesetzt. */
    var bounds: Bounds? = null

    /** Griff oder dünne Stange: Finger liegen immer davor. */
    var isGrip = false

    /** Teile mit derselben Marke verschwinden zusammen aus dem Regal. */
    var tag: Tag? = null

    /** Helligkeit nur für dieses Teil, null richtet sich nach dem Abstand zur Lampe. */
    var brightness: Double? = null

    fun paint(points: List<Vec3>, normal: Vec3, paint: Paint, alpha: Double = 1.0) {
        decals += Decal(points, normal, paint, alpha)
    }
}

/** Was man aus einem Regal nehmen kann. */
internal enum class Tag {
    KETTLEBELL,
    DUMBBELL_0, DUMBBELL_1, DUMBBELL_2, DUMBBELL_3, DUMBBELL_4, DUMBBELL_5, DUMBBELL_6, DUMBBELL_7, DUMBBELL_8, DUMBBELL_9,
    DUMBBELL_10, DUMBBELL_11, DUMBBELL_12, DUMBBELL_13, DUMBBELL_14, DUMBBELL_15, DUMBBELL_16, DUMBBELL_17,
    ;

    companion object {
        fun dumbbell(place: Int): Tag = entries[DUMBBELL_0.ordinal + place]
    }
}
