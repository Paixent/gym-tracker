package io.github.paixent.gymtracker.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.ui.ButtonPair
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.ProgressBar
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.updater.UpdateManager
import io.github.paixent.gymtracker.core.updater.UpdateState
import io.github.paixent.gymtracker.core.updater.text

private class UpdateAction(val label: String, val run: () -> Unit)

/** Die eine Taste, die gerade weiterführt. Null, während die App selbst arbeitet. */
private fun UpdateState.next(updates: UpdateManager, context: Context): UpdateAction? = when (this) {
    UpdateState.Idle, is UpdateState.UpToDate, is UpdateState.CheckFailed -> UpdateAction("Suchen", updates::checkNow)
    is UpdateState.Available, is UpdateState.WaitingForWorkout -> UpdateAction("Installieren", updates::install)
    is UpdateState.PermissionNeeded -> UpdateAction("Erlauben") { context.open(settings) }
    is UpdateState.ConfirmationNeeded -> UpdateAction("Bestätigen", updates::openConfirmation)
    is UpdateState.Failed -> UpdateAction("Nochmal", updates::install)
    UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Preparing, is UpdateState.Installing -> null
}

private fun Context.open(settings: Intent) {
    try {
        startActivity(settings)
    } catch (_: ActivityNotFoundException) {
        startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
    }
}

private val UpdateState.share: Float? get() = (this as? UpdateState.Downloading)?.let { if (total > 0) bytes.toFloat() / total else 0f }

@Composable
internal fun UpdateRow(version: String, updates: UpdateManager?) {
    if (updates == null) {
        ListRow("Version $version", "Testversion, aktualisiert sich nicht selbst")
        return
    }
    val context = LocalContext.current
    val state by updates.state.collectAsStateWithLifecycle()
    Column {
        ListRow("Version $version", state.text(context)) {
            state.next(updates, context)?.let { GymButton(it.label, it.run, Modifier.width(128.dp), size = ButtonSize.SMALL) }
        }
        if (state is UpdateState.Downloading) ProgressBar({ state.share ?: 0f }, Modifier.padding(bottom = 12.dp))
    }
}

/**
 * Bietet ein neues Update an, sobald es gefunden ist, und zeigt den Fortschritt. Gehört ganz außen in die App. Während
 * eines Trainings ([busy]) stört es nicht.
 */
@Composable
fun UpdateSheet(updates: UpdateManager, busy: Boolean) {
    val context = LocalContext.current
    val state by updates.state.collectAsStateWithLifecycle()
    val report by updates.report.collectAsStateWithLifecycle()
    var closedFor by rememberSaveable { mutableStateOf<String?>(null) }
    val release = when (val s = state) {
        is UpdateState.Available -> s.release
        is UpdateState.PermissionNeeded -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.Preparing -> s.release
        is UpdateState.WaitingForWorkout -> s.release
        is UpdateState.Installing -> s.release
        is UpdateState.ConfirmationNeeded -> s.release
        is UpdateState.Failed -> s.release
        else -> null
    }
    val done = report
    if (busy) return
    if (done != null) {
        GymSheet(updates::reportSeen, "Neue Version", done.text(context), foot = { GymButton("Weiter", updates::reportSeen, accent = true, size = ButtonSize.SMALL) }) { Notes(done.notes) }
    } else if (release != null && closedFor != release.version.toString()) {
        // Zuziehen versteckt nur das Blatt, in den Einstellungen geht es weiter. „Später“ gilt bis zur nächsten Version.
        val close = { closedFor = release.version.toString() }
        GymSheet(close, "Update auf ${release.version}", if (state is UpdateState.Available) null else state.text(context), foot = {
            ButtonPair {
                val waiting = state is UpdateState.Available || state is UpdateState.Failed
                GymButton(if (waiting) "Später" else "Ausblenden", { if (waiting) updates.dismiss() else close() }, Modifier.weight(1f), size = ButtonSize.SMALL)
                state.next(updates, context)?.let { GymButton(it.label, it.run, Modifier.weight(1f), accent = true, size = ButtonSize.SMALL) }
            }
        }) {
            state.share?.let { ProgressBar({ state.share ?: it }, Modifier.padding(top = 4.dp, bottom = 16.dp)) }
            Notes(release.notes)
        }
    }
}

/** Neuigkeiten aus GitHub: Überschriften und Listen, mehr kommt darin nicht vor. */
@Composable
private fun Notes(markdown: String) {
    val lines = markdown.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) Muted("Kleine Verbesserungen", style = Gym.type.body)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        for (line in lines) {
            val text = line.replace("**", "").replace("`", "")
            when {
                text.startsWith("#") -> Text(text.trimStart('#').trim(), Modifier.padding(top = 12.dp, bottom = 4.dp), Gym.type.item)
                text.startsWith("- ") || text.startsWith("* ") -> Row(Modifier.padding(vertical = 3.dp)) {
                    Muted("•", Modifier.width(18.dp), Gym.type.body)
                    Text(text.drop(2), Modifier.weight(1f))
                }
                else -> Text(text, Modifier.padding(vertical = 4.dp))
            }
        }
    }
}
