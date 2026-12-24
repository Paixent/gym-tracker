package io.github.paixent.gymtracker.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.Achievement
import io.github.paixent.gymtracker.core.model.AchievementGroup
import io.github.paixent.gymtracker.core.model.AchievementState
import io.github.paixent.gymtracker.core.model.formatDay
import io.github.paixent.gymtracker.core.model.formatNumber
import io.github.paixent.gymtracker.core.model.upcoming
import io.github.paixent.gymtracker.core.ui.AchievementRing
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ButtonSize
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymButton
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.GymSheet
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.tap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

class AchievementsViewModel(services: AppServices) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<List<AchievementState>?> = services.today.flatMapLatest { services.data.achievements.observe(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Nie mehr als das Ziel und nur ganze Schritte. */
private val AchievementState.reached: String get() = formatNumber(minOf(achievement.goal.toDouble(), progress).toInt())
private val AchievementState.goal: String get() = formatNumber(achievement.goal)

@Composable
fun AchievementsScreen(viewModel: AchievementsViewModel = gymViewModel { AchievementsViewModel(it) }) {
    val navigator = LocalNavigator.current
    val all = viewModel.state.collectAsStateWithLifecycle().value
    val open = { state: AchievementState -> navigator.show(Overlay.Achievement(state.achievement.id)) }
    Screen {
        BackHeader("Erfolge")
        if (all == null) return@Screen
        Muted("${all.count { it.earnedOn != null }} von ${all.size} geschafft", Modifier.padding(top = 2.dp), Gym.type.body)
        val next = all.upcoming().filter { it.progress > 0 }.take(2)
        if (next.isNotEmpty()) Section("Fast geschafft") {
            RowList {
                for (state in next) ListRow(state.achievement.nameDe, state.achievement.textDe, onTap = { open(state) }, arrow = false, leading = { AchievementRing(state, size = 52.dp) }) {
                    Text("${state.reached}/${state.goal}", style = Gym.type.small)
                }
            }
        }
        for (group in AchievementGroup.entries) Section(group.nameDe) {
            for (row in all.filter { it.achievement.group == group }.chunked(3)) Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
                for (state in row) Badge(state, Modifier.weight(1f)) { open(state) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Badge(state: AchievementState, modifier: Modifier, onTap: () -> Unit) {
    Column(modifier.tap(onTap = onTap).padding(vertical = 6.dp), Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
        AchievementRing(state)
        Text(state.achievement.nameDe, Modifier.padding(top = 6.dp), Gym.type.smallStrong, if (state.earnedOn == null) Gym.colors.muted else Gym.colors.text, TextAlign.Center)
        Muted(state.earnedOn?.let(::formatDay) ?: if (state.achievement.goal > 1) "${state.reached} von ${state.goal}" else "Offen", style = Gym.type.tiny, align = TextAlign.Center)
    }
}

@Composable
fun AchievementSheet(id: String, onClose: () -> Unit) {
    val achievement = Achievement.byId(id) ?: return
    val viewModel = gymViewModel { AchievementsViewModel(it) }
    val state = viewModel.state.collectAsStateWithLifecycle().value?.find { it.achievement == achievement }
    GymSheet(onClose, achievement.nameDe, foot = { GymButton("Schließen", onClose, size = ButtonSize.SMALL) }) {
        if (state == null) return@GymSheet
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AchievementRing(state, Modifier.padding(top = 8.dp, bottom = 12.dp), 104.dp)
            Text("${achievement.textDe}.", align = TextAlign.Center)
            Muted(
                state.earnedOn?.let { "Geschafft am ${formatDay(it)}" } ?: if (achievement.goal > 1) "${state.reached} von ${state.goal} ${achievement.unit}" else "Noch offen",
                style = Gym.type.body,
                align = TextAlign.Center,
            )
            Row(Modifier.padding(top = 14.dp, bottom = 12.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Icon(GymIcon.COIN, size = 22.dp, color = Gym.colors.accentText)
                Text("${achievement.coins} Coins ${if (state.earnedOn == null) "Belohnung" else "bekommen"}", style = Gym.type.item)
            }
        }
    }
}
