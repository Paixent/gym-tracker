package io.github.paixent.gymtracker.feature.stats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.paixent.gymtracker.core.model.AppSettings
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.Health
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.LocalServices
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Navigator
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.Toggle
import kotlinx.coroutines.launch

/** Verbindet die App mit Health Connect, wo Strava seine Läufe ablegt. */
@Composable
fun HealthLinkScreen() {
    val services = LocalServices.current
    val navigator = LocalNavigator.current
    val health = services.health
    val settings = services.data.settings.settings.collectAsStateWithLifecycle(null).value
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf(health.available) }
    // Null, bis Health Connect geantwortet hat.
    var allowed by remember { mutableStateOf<Boolean?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Beides kann sich ändern, während man in Health Connect oder den Einstellungen war.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            available = health.available
            allowed = available && health.allowed()
        }
    }
    fun change(change: (AppSettings) -> AppSettings) {
        services.scope.launch { services.data.settings.update(change) }
    }
    val ask = rememberLauncherForActivityResult(health.request) {
        scope.launch {
            allowed = health.allowed()
            if (allowed != true) return@launch navigator.toast("Ohne Erlaubnis kann die App nichts abgleichen")
            services.data.settings.update { it.copy(healthSync = true) }
            sync(health, navigator)
        }
    }

    Screen {
        BackHeader("Strava verbinden")
        if (settings == null || allowed == null) return@Screen
        val linked = settings.healthSync && allowed == true
        Text(
            if (linked) "Verbunden. Neue Läufe und Radtouren kommen von selbst, wenn du die App öffnest."
            else "Strava legt deine Läufe in Health Connect ab, das ist ein Speicher von Android auf deinem Handy. Von dort holt die App sie ab.",
            Modifier.padding(top = 8.dp),
        )
        if (linked) {
            GymButton("Jetzt abgleichen", { scope.launch { sync(health, navigator) } }, Modifier.padding(top = 18.dp), accent = true)
            RowList(Modifier.padding(top = 18.dp)) {
                ListRow("Von selbst abgleichen", "Beim Öffnen der App") { Toggle(true, "Von selbst abgleichen", { change { it.copy(healthSync = false) } }) }
                ListRow("Auch Spaziergänge", "Sonst nur Laufen, Rad, Wandern, Schwimmen und Ähnliches") {
                    Toggle(settings.healthWalks, "Auch Spaziergänge", { on -> change { it.copy(healthWalks = on) } })
                }
                ListRow("Health Connect öffnen", "Erlaubnis ändern oder wegnehmen", onTap = health::openSettings)
            }
        } else {
            Section("So geht es") {
                Step(1, "In Strava unter „Du“ auf das Zahnrad tippen, dann zu den Apps und Geräten und dort Health Connect einschalten.")
                if (available) Step(2, "Hier auf „Verbinden“ tippen und alles erlauben.")
                else Step(2, "Health Connect fehlt auf deinem Handy oder ist zu alt. Hol es dir im Play Store und komm wieder her.")
            }
            if (available) GymButton("Verbinden", {
                if (allowed == true) scope.launch {
                    services.data.settings.update { it.copy(healthSync = true) }
                    sync(health, navigator)
                } else ask.launch(health.permissions)
            }, Modifier.padding(top = 18.dp), accent = true)
            else GymButton("Health Connect holen", health::openSettings, Modifier.padding(top = 18.dp), accent = true)
        }
        Section("Gut zu wissen") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Muted("Die App liest nur Training, Strecke und Kalorien. Sie ändert nichts, und nichts davon verlässt dein Handy.", style = Gym.type.body)
                Muted("Geholt wird, was höchstens 30 Tage her ist. Strava gibt nur Aktivitäten mit GPS weiter, alles andere kannst du selbst eintragen.", style = Gym.type.body)
                Muted("Samsung Health und andere Apps gehen genauso. Steht derselbe Lauf zweimal da, nimmt die App den aus Strava.", style = Gym.type.body)
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(Modifier.padding(vertical = 6.dp)) {
        Text("$number", Modifier.width(30.dp), Gym.type.section, Gym.colors.accentText)
        Text(text, Modifier.weight(1f))
    }
}

private suspend fun sync(health: Health, navigator: Navigator) = navigator.toast(
    when (val new = health.sync()) {
        null -> "Health Connect antwortet gerade nicht. Versuch es gleich noch einmal"
        0 -> "Nichts Neues gefunden"
        else -> "${plural(new, "Eintrag", "Einträge")} geholt"
    },
)
