package io.github.paixent.gymtracker.feature.exercises

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.LocalServices
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Foto und Löschen, nur für selbst angelegte Übungen. */
@Composable
internal fun OwnExerciseRows(exercise: Exercise, onDeleted: () -> Unit) {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val context = LocalContext.current.applicationContext
    var deleting by rememberSaveable { mutableStateOf(false) }
    val exercises = services.data.exercises
    // Die Fotoauswahl von Android braucht keine Berechtigung, die App sieht nur das gewählte Bild.
    val choose = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) services.scope.launch {
            val photo = copyPhoto(context, uri)
            if (photo == null) withContext(Dispatchers.Main) { navigator.toast("Das Bild lässt sich nicht öffnen") } else {
                exercises.update(exercise.copy(photoPath = photo.path))
                withContext(Dispatchers.IO) { photo.delete() }
            }
        }
    }
    RowList(Modifier.padding(top = 20.dp)) {
        ListRow(if (exercise.photoPath == null) "Foto hinzufügen" else "Anderes Foto", "Aus deiner Galerie", onTap = { choose.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) })
        if (exercise.photoPath != null) ListRow("Foto entfernen", onTap = { services.scope.launch { exercises.update(exercise.copy(photoPath = null)) } }, arrow = false)
        ListRow("Übung löschen", onTap = { deleting = true }, arrow = false)
    }
    if (deleting) GymSheet({ deleting = false }, "Übung löschen?", foot = {
        ButtonPair {
            GymButton("Behalten", { deleting = false }, Modifier.weight(1f), size = ButtonSize.SMALL)
            GymButton("Löschen", {
                services.scope.launch { exercises.delete(exercise.id) }
                onDeleted()
                navigator.toast("Übung gelöscht")
            }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
        }
    }) { Text("„${exercise.nameDe}“ verschwindet aus der Auswahl. In Plänen und alten Trainings bleibt sie stehen.") }
}

private const val LONGEST_SIDE = 1600

/** Kopiert das Bild verkleinert und richtig herum in den Cache. Null, wenn es sich nicht lesen lässt. */
internal suspend fun copyPhoto(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
    val file = File.createTempFile("foto", ".jpg", context.cacheDir)
    try {
        if (Build.VERSION.SDK_INT >= 28) {
            val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > LONGEST_SIDE) decoder.setTargetSize(
                    (info.size.width * LONGEST_SIDE / longest).coerceAtLeast(1), (info.size.height * LONGEST_SIDE / longest).coerceAtLeast(1),
                )
            }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bitmap.recycle()
        } else {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Kein Zugriff")
            input.use { from -> file.outputStream().use { from.copyTo(it) } }
        }
        file
    } catch (_: IOException) {
        file.delete()
        null
    } catch (_: SecurityException) {
        file.delete()
        null
    }
}
