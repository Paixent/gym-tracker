package io.github.paixent.gymtracker.feature.gym

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import io.github.paixent.gymtracker.core.gymengine.render.Contours
import io.github.paixent.gymtracker.core.gymengine.render.Glow
import io.github.paixent.gymtracker.core.gymengine.render.Image
import io.github.paixent.gymtracker.core.gymengine.render.Images
import io.github.paixent.gymtracker.core.gymengine.render.Pen

private class BitmapImage(val bitmap: Bitmap) : Image {
    override val width: Int = bitmap.width
    override val height: Int = bitmap.height
}

/** Bilder im Speicher, gleich für die Grafikkarte vorbereitet. */
internal object BitmapImages : Images {
    override fun paint(width: Int, height: Int, paint: (Pen) -> Unit): Image {
        val bitmap = createBitmap(width, height)
        paint(CanvasPen().apply { canvas = Canvas(bitmap) })
        bitmap.prepareToDraw()
        return BitmapImage(bitmap)
    }
}

/** Zeichnet die Gym-Szene auf einen [Canvas]. Legt in der Bildschleife nichts an. */
internal class CanvasPen : Pen {
    lateinit var canvas: Canvas
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    private val area = RectF()
    private val path = Path()

    override fun fill(path: Contours, color: Int, alpha: Float) {
        fill.color = argb(color, alpha)
        canvas.drawPath(trace(path, closed = true), fill)
    }

    override fun stroke(path: Contours, color: Int, width: Float, alpha: Float, closed: Boolean) {
        line.color = argb(color, alpha)
        line.strokeWidth = width
        canvas.drawPath(trace(path, closed), line)
    }

    override fun glow(glow: Glow) {
        val colors = IntArray(glow.colors.size) { argb(glow.colors[it], glow.alphas[it]) }
        val shader = RadialGradient(0f, 0f, 1f, colors, glow.offsets, Shader.TileMode.CLAMP)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(glow.radiusX, glow.radiusY)
                postTranslate(glow.centerX, glow.centerY)
            },
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { this.shader = shader }
        val inside = glow.inside
        if (inside == null) {
            area.set(glow.centerX - glow.radiusX, glow.centerY - glow.radiusY, glow.centerX + glow.radiusX, glow.centerY + glow.radiusY)
            canvas.drawOval(area, paint)
        } else {
            canvas.drawPath(trace(inside, closed = true), paint)
        }
    }

    override fun image(image: Image, left: Float, top: Float, width: Float, height: Float, alpha: Float) {
        picture.alpha = (alpha * 255 + 0.5f).toInt()
        area.set(left, top, left + width, top + height)
        canvas.drawBitmap((image as BitmapImage).bitmap, null, area, picture)
    }

    override fun beginClip(path: Contours) {
        canvas.save()
        canvas.clipPath(trace(path, closed = true))
    }

    override fun endClip() = canvas.restore()

    private fun trace(from: Contours, closed: Boolean): Path {
        path.rewind()
        val xy = from.xy
        var i = 0
        for (c in 0 until from.contourCount) {
            val end = from.ends[c]
            path.moveTo(xy[2 * i], xy[2 * i + 1])
            i++
            while (i < end) {
                path.lineTo(xy[2 * i], xy[2 * i + 1])
                i++
            }
            if (closed) path.close()
        }
        return path
    }

    private fun argb(color: Int, alpha: Float): Int = ((alpha * 255 + 0.5f).toInt().coerceIn(0, 255) shl 24) or color
}
