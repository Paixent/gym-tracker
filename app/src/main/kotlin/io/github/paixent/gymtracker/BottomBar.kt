package io.github.paixent.gymtracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Navigator
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.lineAbove
import io.github.paixent.gymtracker.core.ui.lineBelow
import io.github.paixent.gymtracker.core.ui.name
import io.github.paixent.gymtracker.core.ui.rememberRestCountdown
import io.github.paixent.gymtracker.core.ui.tap

/** Leiste mit den vier Bereichen, darüber das laufende Training. */
@Composable
fun BottomBar(app: GymApp, navigator: Navigator, current: Tab) {
    val colors = Gym.colors
    val workout by app.data.session.workout.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().background(colors.bg).lineAbove(colors.line)) {
        workout?.let { RunningBar(app, it) { navigator.open(Route.Training) } }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp)) {
            for (tab in Tab.entries) {
                val chosen = tab == current
                Column(
                    Modifier.weight(1f).height(if (Gym.compact) 62.dp else 68.dp).selectable(chosen, null, null, role = Role.Tab) { navigator.go(tab) },
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.size(54.dp, 30.dp).frame(if (chosen) colors.tabMark else Color.Transparent, corner = 15.dp), Alignment.Center) {
                        Icon(tab.icon, stroke = 1.9f, color = if (chosen) colors.accentText else colors.muted)
                    }
                    Text(tab.label, style = if (chosen) Gym.type.nav.copy(fontWeight = FontWeight.SemiBold) else Gym.type.nav, color = if (chosen) colors.tabLabel else colors.muted, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RunningBar(app: GymApp, workout: Workout, onTap: () -> Unit) {
    val colors = Gym.colors
    val index by app.data.session.entry.collectAsStateWithLifecycle()
    val rest by app.data.session.rest.collectAsStateWithLifecycle()
    val exercises by app.data.exerciseMap.collectAsStateWithLifecycle()
    val countdown = rememberRestCountdown(rest)
    val entry = workout.entries.getOrNull(index)
    Row(
        Modifier.fillMaxWidth().height(60.dp).background(colors.surface).lineBelow(colors.line).tap("Training öffnen", shrinkTo = 0.985f, onTap = onTap).padding(start = 20.dp, end = 16.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(workout.title, style = Gym.type.label.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            Muted(if (entry == null) "Noch keine Übung" else exercises?.get(entry.exerciseId).name, style = Gym.type.tiny, maxLines = 1)
        }
        val left = countdown.text
        Text(left ?: "${workout.doneSets} von ${workout.entries.sumOf { it.sets.size }}", style = Gym.type.section, color = if (left == null) colors.text else colors.accentText, maxLines = 1)
        Icon(GymIcon.HOCH, size = 22.dp)
    }
}
