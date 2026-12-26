package io.github.paixent.gymtracker.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Lädt die Bilder zu den Übungen im Hintergrund und merkt sich die zuletzt gezeigten. */
object ExerciseImages {
    private const val CACHE_BYTES = 16 * 1024 * 1024
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    internal fun cached(path: String, longestSide: Int = Int.MAX_VALUE): ImageBitmap? = cache.get(key(path, longestSide))

    private fun key(path: String, longestSide: Int) = if (longestSide == Int.MAX_VALUE) path else "$path@$longestSide"

    /** Null, wenn es das Bild nicht gibt oder es kaputt ist. [longestSide] verkleinert große Fotos schon beim Laden. */
    suspend fun load(context: Context, path: String, longestSide: Int = Int.MAX_VALUE): ImageBitmap? = cached(path, longestSide) ?: withContext(Dispatchers.IO) {
        val bitmap = if (path.startsWith("/")) decodePhoto(path, longestSide) else try {
            context.assets.open("exercises/$path").use(BitmapFactory::decodeStream)
        } catch (_: IOException) {
            null
        }
        bitmap?.apply { prepareToDraw() }?.asImageBitmap()?.also { cache.put(key(path, longestSide), it) }
    }

    private fun decodePhoto(path: String, longestSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= longestSide) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

/** Kleines Bild auf einer abgesetzten Fläche, ohne Bild eine Hantel. */
@Composable
fun ExerciseThumb(exercise: Exercise?, size: Dp, modifier: Modifier = Modifier, background: Color = Gym.colors.tile) {
    Box(modifier.size(size).frame(background, corner = if (size > 56.dp) Gym.shapes.pictureLarge else Gym.shapes.picture), contentAlignment = Alignment.Center) {
        val photo = exercise?.photoPath
        when {
            photo != null -> Photo(photo, Modifier.fillMaxSize().clip(RoundedCornerShape(Gym.shapes.picture)), ContentScale.Crop, 320)
            exercise?.images != null -> Drawing("thumb/${exercise.id}.webp", Modifier.size(size * 0.9f))
            else -> Icon(GymIcon.HANTEL, size = 24.dp, color = Gym.colors.text)
        }
    }
}

/** Zeichnung aus der mitgelieferten Liste in der Schriftfarbe. [path] zählt ab dem Ordner `exercises` in den Assets. */
@Composable
fun Drawing(path: String, modifier: Modifier = Modifier) {
    val image = rememberExerciseImage(path)
    Box(modifier) { if (image != null) Image(image, null, Modifier.fillMaxSize(), colorFilter = ColorFilter.tint(Gym.colors.text)) }
}

@Composable
fun Photo(path: String, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit, longestSide: Int = 1080) {
    val image = rememberExerciseImage(path, longestSide)
    Box(modifier) { if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = scale) }
}

@Composable
private fun rememberExerciseImage(path: String, longestSide: Int = Int.MAX_VALUE): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState(ExerciseImages.cached(path, longestSide), path) { value = ExerciseImages.load(context, path, longestSide) }
    return image
}
