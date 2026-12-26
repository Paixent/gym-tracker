package io.github.paixent.gymtracker.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.AppStyle
import io.github.paixent.gymtracker.core.model.FigureBody
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.TrouserLength
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Stepper
import io.github.paixent.gymtracker.core.ui.Toggle
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.updater.UpdateManager

/** [updates] ist null, wenn sich diese Version nicht selbst aktualisiert, wie beim Entwickeln. */
@Composable
fun SettingsScreen(version: String, updates: UpdateManager?, viewModel: SettingsViewModel = gymViewModel { SettingsViewModel(it) }) {
    val navigator = LocalNavigator.current
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val askToNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (!allowed) navigator.toast("Erlaub in den Android-Einstellungen Benachrichtigungen, dann klappt es")
    }
    val askToLocate = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { allowed ->
        if (allowed.values.none { it }) navigator.toast("Ohne Standort trägst du das Gym selbst ein")
    }
    fun notify(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33) askToNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Screen {
        BackHeader("Einstellungen")
        val settings = state?.settings ?: return@Screen
        RowList(Modifier.padding(top = 8.dp)) {
            ListRow("Aussehen", settings.design.run { (if (style == AppStyle.KLASSISCH) "" else "${style.nameDe}, ") + "${colorName(color)}, ${background.nameDe}" }, onTap = { navigator.open(Route.Look) }) {
                Spacer(Modifier.size(24.dp).frame(Color(settings.design.color or OPAQUE), Gym.colors.lineStrong, 12.dp))
            }
            ListRow("Dein Männchen", settings.figure.textDe, onTap = { navigator.open(Route.Figure) })
            ListRow("Wochenziel", "Coins gibt es für höchstens ${plural(settings.weeklyGoal + 1, "Besuch", "Besuche")}") {
                Stepper("${settings.weeklyGoal}", "Besuche pro Woche", viewModel::changeGoal)
            }
        }
        Section("Erinnerungen") {
            RowList {
                SwitchRow("Supplements", state.supplements.ifEmpty { "Noch keine eingetragen" }, settings.supplementReminders) { on ->
                    viewModel.change { it.copy(supplementReminders = on) }
                    notify(on)
                }
                SwitchRow("Pausenuhr", "Auch bei gesperrtem Handy", settings.restReminder) { on ->
                    viewModel.change { it.copy(restReminder = on) }
                    notify(on)
                }
            }
        }
        Section("Im Gym") {
            RowList {
                SwitchRow("Gym erkennen", "Schaut nur beim Tippen auf „Ich bin im Gym“, wo du bist. Der Ort bleibt auf deinem Handy.", settings.locateGym) { on ->
                    viewModel.change { it.copy(locateGym = on) }
                    if (on) askToLocate.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
                SwitchRow("Musik mitspielen", "Hörst du Musik, spielt die Anlage in deinem Gym sichtbar mit.", settings.musicInGym) { on -> viewModel.change { it.copy(musicInGym = on) } }
            }
        }
        Section("Ausdauer") {
            RowList { ListRow("Strava verbinden", if (settings.healthSync) "Eingeschaltet, neue Läufe kommen von selbst" else "Holt Läufe und Radtouren von selbst", onTap = { navigator.open(Route.HealthLink) }) }
        }
        Section("App") {
            RowList {
                ListRow("Datensicherung", if (settings.backupFolder == null) "Noch nicht eingerichtet" else "Nach jedem Training", onTap = { navigator.open(Route.Backup) })
                UpdateRow(version, updates)
                if (updates != null) SwitchRow("Nach Updates suchen", "Einmal am Tag, wenn du die App öffnest", settings.updateCheckEnabled) { on -> viewModel.change { it.copy(updateCheckEnabled = on) } }
                ListRow("Quellen", "Zeichnungen, Karte und Schrift", onTap = { navigator.open(Route.Licenses) })
                SwitchRow("Bilder pro Sekunde zeigen", "Zum Prüfen, ob alles flüssig läuft", settings.showFrameMeter) { on -> viewModel.change { it.copy(showFrameMeter = on) } }
            }
        }
    }
}

@Composable
private fun SwitchRow(name: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) = ListRow(name, sub) { Toggle(on, name, onChange) }

/** „Mann, lange Hose“ */
private val FigureLook.textDe: String
    get() = (if (body == FigureBody.FRAU) "Frau" else "Mann") + ", " + (if (trousers == TrouserLength.LANG) "lange" else "kurze") + " Hose"
