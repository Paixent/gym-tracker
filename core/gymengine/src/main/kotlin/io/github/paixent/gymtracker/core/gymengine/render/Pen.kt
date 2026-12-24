package io.github.paixent.gymtracker.core.gymengine.render

/** Zeichenfläche des Geräts. Maße in Bildpunkten, Farben als 0xRRGGBB, Kanten immer geglättet. */
interface Pen {
    /** Füllt alle Umrisse zusammen als eine Fläche, Überlappungen werden nicht dunkler. */
    fun fill(path: Contours, color: Int, alpha: Float = 1f)

    /** Linie entlang jedes Umrisses, mit [closed] zurück zum Anfang. */
    fun stroke(path: Contours, color: Int, width: Float, alpha: Float = 1f, closed: Boolean = false)

    /** Ellipse mit Farbverlauf von der Mitte zum Rand. Kommt nur beim Backen der Bilder vor. */
    fun glow(glow: Glow)

    fun image(image: Image, left: Float, top: Float, width: Float, height: Float, alpha: Float = 1f)

    /** Bis [endClip] erscheint nur, was innerhalb von [path] liegt. */
    fun beginClip(path: Contours)
    fun endClip()
}

/** Verlauf in einer Ellipse. [offsets] laufen von 0 in der Mitte bis 1 am Rand. */
class Glow(
    val centerX: Float,
    val centerY: Float,
    val radiusX: Float,
    val radiusY: Float,
    val offsets: FloatArray,
    /** 0xRRGGBB je Stelle. */
    val colors: IntArray,
    val alphas: FloatArray,
    /** Nur innerhalb dieser Umrisse, null ohne Grenze. */
    val inside: Contours? = null,
)

/** Fertig gemaltes Bild. Ändert sich nicht mehr und darf aus jedem Thread gezeichnet werden. */
interface Image {
    val width: Int
    val height: Int
}

/** Legt Bilder an. Wird auch im Hintergrund benutzt. */
interface Images {
    /** Durchsichtiges Bild, auf das [paint] malt. */
    fun paint(width: Int, height: Int, paint: (Pen) -> Unit): Image
}
