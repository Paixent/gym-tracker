package io.github.paixent.gymtracker.feature.settings

import android.content.ActivityNotFoundException
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatRelativeDate
import io.github.paixent.gymtracker.core.model.formatTime
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.gymViewModel
import java.time.ZoneId

/** [beforeUpdate] ist der Stand, den die App vor dem letzten Update bei sich behalten hat. */
@Composable
fun BackupScreen(beforeUpdate: Uri?, viewModel: BackupViewModel = gymViewModel { BackupViewModel(it) }) {
    val navigator = LocalNavigator.current
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val question = viewModel.question.collectAsStateWithLifecycle().value
    val today by viewModel.today.collectAsStateWithLifecycle()
    val say: (String) -> Unit = { navigator.toast(it) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { if (it != null) viewModel.useFolder(it, say) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) viewModel.ask(it, say) }
    fun open(launch: () -> Unit) = try {
        launch()
    } catch (_: ActivityNotFoundException) {
        navigator.toast("Auf diesem Handy fehlt die App „Dateien“")
    }

    Screen {
        BackHeader("Datensicherung")
        Muted("Nach jedem Training legt die App eine Kopie deiner Daten in einen Ordner auf deinem Handy.", Modifier.padding(top = 4.dp, bottom = 14.dp), Gym.type.body)
        when (val s = state) {
            BackupViewModel.State.Loading -> return@Screen
            BackupViewModel.State.NoFolder -> {
                GymButton("Ordner aussuchen", { open { pickFolder.launch(null) } }, accent = true, enabled = !busy)
                Muted("Leg am besten einen neuen Ordner an, zum Beispiel „Gym-Tracker“ unter Dokumente. So bleibt alles da, auch wenn du die App löschst oder das Handy wechselst.", Modifier.padding(top = 10.dp))
            }
            is BackupViewModel.State.Problem -> {
                Text(s.text, Modifier.padding(bottom = 12.dp))
                GymButton("Ordner neu aussuchen", { open { pickFolder.launch(null) } }, accent = true, enabled = !busy)
            }
            is BackupViewModel.State.Ready -> {
                GymButton(if (busy) "Einen Moment" else "Jetzt sichern", { viewModel.backUpNow(say) }, enabled = !busy)
                Section("Sicherungen") {
                    if (s.backups.isEmpty()) Muted("Noch keine in diesem Ordner", style = Gym.type.body)
                    RowList {
                        for (backup in s.backups) ListRow(
                            formatRelativeDate(backup.date, today),
                            Formatter.formatShortFileSize(context, backup.sizeBytes),
                            onTap = { viewModel.ask(backup.uri, say) },
                        )
                    }
                }
            }
        }
        Section("Mehr") {
            RowList {
                ListRow("Aus einer Datei zurückholen", "Zum Beispiel von deinem alten Handy", onTap = { open { pickFile.launch(arrayOf("application/json", "application/zip", "application/octet-stream")) } })
                if (beforeUpdate != null) ListRow("Stand vor dem letzten Update", "Falls nach einem Update etwas fehlt", onTap = { viewModel.ask(beforeUpdate, say) })
                if (state is BackupViewModel.State.Ready) ListRow("Anderen Ordner nehmen", onTap = { open { pickFolder.launch(null) } })
            }
        }
    }

    if (question != null) {
        val summary = question.summary
        val made = summary.createdAt.atZone(ZoneId.systemDefault())
        GymSheet(viewModel::cancelRestore, "Daten zurückholen?", foot = {
            ButtonPair {
                GymButton("Abbrechen", viewModel::cancelRestore, Modifier.weight(1f), size = ButtonSize.SMALL)
                GymButton("Zurückholen", { viewModel.restore(say) }, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL)
            }
        }) {
            Text("Sicherung vom ${formatDay(made.toLocalDate())} ${made.year}, ${formatTime(made.toLocalTime())} Uhr mit ${plural(summary.workouts, "Training", "Trainings")}.")
            Text("Alles, was jetzt in der App steht, wird dadurch ersetzt.", Modifier.padding(top = 10.dp, bottom = 12.dp))
            if (summary.missingPhotos > 0) Muted("Bei ${plural(summary.missingPhotos, "Übung", "Übungen")} fehlt das eigene Foto.", Modifier.padding(bottom = 12.dp))
        }
    }
}
