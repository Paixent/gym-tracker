package io.github.paixent.gymtracker.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.VisitedPlace
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.formatRelativeDate
import io.github.paixent.gymtracker.core.model.plural
import io.github.paixent.gymtracker.core.model.visitedPlaces
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymIcon
import io.github.paixent.gymtracker.core.ui.Icon
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.RowList
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.SectionTitle
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.StepButton
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.TextButton
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import io.github.paixent.gymtracker.core.ui.lineAbove
import io.github.paixent.gymtracker.core.ui.lineBelow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

/** [here] ist das Gym des laufenden Trainings, sonst das vom letzten Mal. */
class PlacesState(val places: List<VisitedPlace>, val here: Long?, val today: LocalDate)

internal fun placesState(workouts: List<Workout>, running: Workout?, places: List<Place>, today: LocalDate, zone: ZoneId): PlacesState {
    val visited = visitedPlaces(workouts + listOfNotNull(running), places, zone)
    val here = running?.placeId ?: workouts.lastOrNull { workout -> visited.any { it.place.id == workout.placeId } }?.placeId
    return PlacesState(visited, here, today)
}

class PlacesViewModel(services: AppServices) : ViewModel() {
    val state: StateFlow<PlacesState?> =
        combine(services.data.finished.filterNotNull(), services.data.session.workout, services.data.places.observeAll(), services.today) { finished, running, places, today ->
            placesState(finished, running, places, today, ZoneId.systemDefault())
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** [face] ist das Männchen, es sitzt in der Nadel des Gyms, in dem man zuletzt war. */
@Composable
fun PlacesScreen(face: ImageBitmap?, viewModel: PlacesViewModel = gymViewModel { PlacesViewModel(it) }) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    if (state == null || state.places.isEmpty()) {
        Screen {
            BackHeader("Meine Gyms")
            if (state != null) Muted(
                "Sobald du mit „Ich bin im Gym“ trainierst, erscheint hier dein erstes Gym auf der Karte.",
                Modifier.padding(horizontal = 16.dp, vertical = 40.dp).fillMaxWidth(), Gym.type.body, TextAlign.Center,
            )
        }
        return
    }
    val colors = Gym.colors
    val map = remember { MapControl() }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val count = plural(state.places.size, "Gym", "Gyms")
    val screenHeight = LocalWindowInfo.current.containerDpSize.height
    Column(Modifier.fillMaxSize()) {
        BackHeader("Meine Gyms", Modifier.padding(start = Gym.side, end = Gym.side, top = if (Gym.compact) 12.dp else 16.dp, bottom = 4.dp))
        Box(Modifier.weight(1f).fillMaxWidth().lineAbove(colors.line).lineBelow(colors.line).padding(vertical = 1.dp)) {
            GymMap(state, selected, face, map, Modifier.fillMaxSize().semantics { contentDescription = "Karte mit $count" }) { selected = it }
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 34.dp), Arrangement.spacedBy(8.dp)) {
                StepButton(GymIcon.PLUS, "Näher heran", { map.zoom(closer = true) })
                StepButton(GymIcon.MINUS, "Weiter weg", { map.zoom(closer = false) })
            }
            Muted(
                "© OpenStreetMap, OpenMapTiles, OpenFreeMap",
                Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp).frame(colors.bg, corner = 4.dp).padding(horizontal = 6.dp, vertical = 1.dp),
                Gym.type.nav, maxLines = 1,
            )
        }
        Column(Modifier.heightIn(max = screenHeight * 0.4f).verticalScroll(rememberScrollState()).padding(start = Gym.side, end = Gym.side, top = 12.dp, bottom = 20.dp)) {
            SplitRow {
                SectionTitle(count)
                TextButton("Alle zeigen", { selected = null; map.showAll() }, Modifier.offset(x = 10.dp), style = Gym.type.small)
            }
            RowList {
                for (visited in state.places) {
                    val place = visited.place
                    val chosen = place.id == selected
                    ListRow(
                        place.name,
                        visited.lastText(state),
                        Modifier.semantics { this.selected = chosen },
                        onTap = { selected = place.id; map.show(place) },
                        arrow = false,
                        leading = { Icon(GymIcon.ORT, color = if (chosen) colors.accentLine else colors.steel) },
                    ) {
                        Text(
                            buildAnnotatedString {
                                append("${visited.visits}")
                                withStyle(SpanStyle(colors.muted, 18.sp)) { append(" ×") }
                            },
                            style = Gym.type.number,
                        )
                    }
                }
            }
        }
    }
}

private fun VisitedPlace.lastText(state: PlacesState): String {
    val day = formatRelativeDate(last, state.today)
    if (place.id != state.here) return day
    return "Zuletzt hier, " + if (last >= state.today.minusDays(1)) day.replaceFirstChar(Char::lowercaseChar) else day
}
