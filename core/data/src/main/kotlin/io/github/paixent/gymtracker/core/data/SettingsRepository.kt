package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    /** Unlesbare Werte werden einzeln durch ihre Voreinstellung ersetzt. */
    val settings: Flow<AppSettings>

    /**
     * Ändert die Einstellungen und liefert den neuen Stand. [change] bekommt immer den aktuellen Stand, gleichzeitige
     * Änderungen überschreiben sich also nicht. Ein neues Wochenziel gilt ab der laufenden Woche.
     */
    suspend fun update(change: (AppSettings) -> AppSettings): AppSettings

    /**
     * Aussehen für das allererste Bild. Liest auf dem aufrufenden Thread eine winzige Datei, weil [settings] erst
     * nach dem ersten Bild antwortet und die App sonst kurz in den falschen Farben aufblitzt. Gedacht für genau
     * eine Stelle:
     *
     * ```
     * // MainActivity.onCreate, vor setContent
     * val startDesign = container.settings.startDesign()
     * setContent {
     *     val design by remember { container.settings.settings.map { it.design } }
     *         .collectAsStateWithLifecycle(startDesign)
     *     GymTheme(design) { … }
     * }
     * ```
     */
    fun startDesign(): AppDesign
}
