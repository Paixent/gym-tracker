package io.github.paixent.gymtracker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.model.KnownGym
import io.github.paixent.gymtracker.core.model.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Was alle Bildschirme brauchen. Davon gibt es ein Objekt, es lebt so lange wie die App. */
class AppServices(
    val data: DataContainer,
    /** Der heutige Tag, springt um Mitternacht weiter. */
    val today: StateFlow<LocalDate>,
    /** Ob auf dem Handy gerade Musik läuft. */
    val musicPlaying: Flow<Boolean>,
    /** Vergleicht den Standort mit den bekannten Gyms. Null ohne Berechtigung oder Empfang. */
    val findPlace: suspend () -> FoundPlace?,
    /** Für alles, was zu Ende laufen soll, auch wenn der Bildschirm schon geschlossen ist. */
    val scope: CoroutineScope,
)

sealed interface FoundPlace {
    data class Known(val place: Place) : FoundPlace

    /** Kein eigenes Gym hier. In [nearby] stehen die aus der mitgelieferten Liste, wenn mehrere in Frage kommen. */
    data class Unknown(val lat: Double, val lon: Double, val nearby: List<KnownGym> = emptyList()) : FoundPlace
}

val LocalServices = staticCompositionLocalOf<AppServices> { error("Keine AppServices") }

/** ViewModel für diesen Bildschirm, es bleibt beim Drehen und solange der Bildschirm geöffnet ist. */
@Composable
inline fun <reified VM : ViewModel> gymViewModel(key: String? = null, crossinline create: (AppServices) -> VM): VM {
    val services = LocalServices.current
    return viewModel(key = key) { create(services) }
}
