package io.github.paixent.gymtracker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.paixent.gymtracker.core.data.DataContainer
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
)

val LocalServices = staticCompositionLocalOf<AppServices> { error("Keine AppServices") }

/** ViewModel für diesen Bildschirm, es bleibt beim Drehen und solange der Bildschirm geöffnet ist. */
@Composable
inline fun <reified VM : ViewModel> gymViewModel(key: String? = null, crossinline create: (AppServices) -> VM): VM {
    val services = LocalServices.current
    return viewModel(key = key) { create(services) }
}
