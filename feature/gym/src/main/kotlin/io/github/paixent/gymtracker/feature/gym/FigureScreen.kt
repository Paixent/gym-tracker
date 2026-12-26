package io.github.paixent.gymtracker.feature.gym

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.paixent.gymtracker.core.model.FigureBody
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.TrouserLength
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Segmented
import io.github.paixent.gymtracker.core.ui.SplitRow
import io.github.paixent.gymtracker.core.ui.Swatches
import io.github.paixent.gymtracker.core.ui.Text
import io.github.paixent.gymtracker.core.ui.frame
import io.github.paixent.gymtracker.core.ui.gymViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val APP_COLOR = "Farbe der App"

private val SHIRTS = listOf("Schwarz" to 0x17191A, "Grau" to 0x7E8583, "Weiß" to 0xE4E6E0, "Blau" to 0x3A5F8F, "Rot" to 0x93352B, "Orange" to 0xB8662C)
private val TROUSERS = listOf(
    "Schwarz" to 0x15181A, "Anthrazit" to 0x41474A, "Grau" to 0x8E9491, "Dunkelblau" to 0x22345E, "Oliv" to 0x525C33, "Beige" to 0xB7A27A, "Weiß" to 0xE4E6E0,
)

class FigureViewModel(services: AppServices) : ViewModel() {
    private val settings = services.data.settings
    val look: StateFlow<FigureLook?> = settings.settings.map { it.figure }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(change: (FigureLook) -> FigureLook) {
        viewModelScope.launch { settings.update { it.copy(figure = change(it.figure)) } }
    }
}

@Composable
fun FigureScreen(viewModel: FigureViewModel = gymViewModel { FigureViewModel(it) }) {
    val look = viewModel.look.collectAsStateWithLifecycle().value
    val accent = Gym.colors.accentLine.toArgb() and 0xFFFFFF
    Screen {
        BackHeader("Dein Männchen")
        if (look == null) return@Screen
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(16.dp)) {
            FigurePreview(remember(look, accent) { look.toLook(accent) }, Modifier.size(124.dp, 176.dp).frame(Gym.colors.surface, Gym.colors.edge, Gym.shapes.figure))
            Column(Modifier.weight(1f)) {
                Segmented(listOf(FigureBody.MANN to "Mann", FigureBody.FRAU to "Frau"), look.body, { body -> viewModel.change { it.copy(body = body) } })
                Text("Hose", Modifier.padding(top = 14.dp, bottom = 4.dp), Gym.type.item)
                Segmented(listOf(TrouserLength.LANG to "Lang", TrouserLength.KURZ to "Kurz"), look.trousers, { length -> viewModel.change { it.copy(trousers = length) } })
            }
        }
        val shirts = listOf(APP_COLOR to accent) + SHIRTS
        val shirt = look.shirtColor ?: accent
        SplitRow(Modifier.padding(top = 20.dp)) {
            Text("T-Shirt", style = Gym.type.item)
            Muted(shirts.find { it.second == shirt }?.first.orEmpty())
        }
        Swatches(shirts, shirt) { color -> viewModel.change { it.copy(shirtColor = color.takeIf { color != accent }) } }
        SplitRow(Modifier.padding(top = 12.dp)) {
            Text("Hosenfarbe", style = Gym.type.item)
            Muted(TROUSERS.find { it.second == look.trousersColor }?.first.orEmpty())
        }
        Swatches(TROUSERS, look.trousersColor) { color -> viewModel.change { it.copy(trousersColor = color) } }
    }
}

/** Das Männchen als kleines Bild, zum Beispiel für die Karte. Null, bis es gemalt ist. */
@Composable
fun rememberFigureImage(viewModel: FigureViewModel = gymViewModel { FigureViewModel(it) }): ImageBitmap? {
    val look = viewModel.look.collectAsStateWithLifecycle().value
    val accent = Gym.colors.accentLine.toArgb() and 0xFFFFFF
    return produceState<ImageBitmap?>(null, look, accent) { if (look != null) value = figureImage(look.toLook(accent), 180, 226) }.value
}
