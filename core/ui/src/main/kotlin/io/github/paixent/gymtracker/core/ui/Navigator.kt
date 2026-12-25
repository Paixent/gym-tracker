package io.github.paixent.gymtracker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Die vier Bereiche in der unteren Leiste. */
enum class Tab(val label: String, val icon: GymIcon) {
    HEUTE("Heute", GymIcon.HANTEL),
    PLAN("Plan", GymIcon.PLAN),
    VERLAUF("Verlauf", GymIcon.VERLAUF),
    GYM("Mein Gym", GymIcon.GYM),
}

/** Alle Bildschirme. Sie stehen hier zusammen, damit jedes Feature sie öffnen kann, ohne das andere zu kennen. */
@Serializable
sealed interface Route : NavKey {
    @Serializable data class Root(val tab: Tab) : Route

    @Serializable data object PlanTemplates : Route
    @Serializable data object Rhythm : Route
    @Serializable data class PlanDay(val planId: Long, val dayId: Long) : Route
    @Serializable data object Exercises : Route

    /** Kommt von unten herein und bleibt über allem, bis es kleiner gemacht wird. */
    @Serializable data object Training : Route
    @Serializable data class Summary(val workoutId: Long) : Route

    @Serializable data object Strength : Route
    @Serializable data object Muscles : Route
    @Serializable data object Achievements : Route
    @Serializable data object Places : Route

    /** Ein beendetes Training verbessern. */
    @Serializable data class EditWorkout(val workoutId: Long) : Route
    @Serializable data object Cardio : Route
    @Serializable data object HealthLink : Route
    @Serializable data object Body : Route

    @Serializable data object Supplements : Route
    @Serializable data object Settings : Route
    @Serializable data object Look : Route
    @Serializable data object Figure : Route
    @Serializable data object Backup : Route
    @Serializable data object Licenses : Route
}

/** Blätter von unten, die mehrere Features brauchen. Alle anderen öffnet ein Feature selbst mit [GymSheet]. */
@Serializable
sealed interface Overlay {
    /** Ein Tag im Kalender, als Tag seit 1970, siehe [java.time.LocalDate.toEpochDay]. */
    @Serializable data class Day(val epochDay: Long) : Overlay

    /** Ohne [id] ein neuer Eintrag ab [epochDay]. */
    @Serializable data class Sick(val epochDay: Long, val id: Long? = null) : Overlay
    /** Ohne [id] ein neuer Eintrag für [epochDay]. */
    @Serializable data class Cardio(val epochDay: Long, val id: Long? = null) : Overlay
    @Serializable data class ExerciseDetail(val exerciseId: String) : Overlay
    @Serializable data class PickExercise(val target: PickTarget) : Overlay
    @Serializable data class Achievement(val id: String) : Overlay
}

/** Wohin eine ausgesuchte Übung kommt. */
@Serializable
sealed interface PickTarget {
    @Serializable data class ToPlanDay(val planId: Long, val dayId: Long) : PickTarget
    @Serializable data object ToTraining : PickTarget

    /** Tauscht im laufenden Training die Übung an dieser Stelle. */
    @Serializable data class ReplaceInTraining(val entry: Int) : PickTarget
}

/** Wechselt Bildschirme, öffnet Blätter und zeigt kurze Hinweise. Nur vom Hauptthread benutzen. */
@Stable
class Navigator(tab: Tab = Tab.HEUTE, pushed: List<Route> = emptyList(), overlay: Overlay? = null) {
    var tab by mutableStateOf(tab)
        private set
    private val _pushed = mutableStateListOf<Route>().apply { addAll(pushed) }

    /** Bildschirme über dem Bereich, der oberste zuletzt. */
    val pushed: List<Route> get() = _pushed

    var overlay by mutableStateOf(overlay)
        private set

    var toast by mutableStateOf<Toast?>(null)
        internal set

    private val _reselected = MutableSharedFlow<Tab>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Der offene Bereich wurde noch einmal angetippt: nach oben scrollen. */
    val reselected: SharedFlow<Tab> = _reselected

    fun open(route: Route) {
        overlay = null
        // Ein schneller zweiter Tipp soll nicht denselben Bildschirm doppelt öffnen.
        if (_pushed.lastOrNull() != route) _pushed += route
    }

    /** Öffnet [route] an Stelle des obersten Bildschirms. */
    fun replace(route: Route) {
        overlay = null
        if (_pushed.isEmpty()) _pushed += route else _pushed[_pushed.lastIndex] = route
    }

    fun back() {
        when {
            overlay != null -> overlay = null
            _pushed.isNotEmpty() -> _pushed.removeAt(_pushed.lastIndex)
            tab != Tab.HEUTE -> tab = Tab.HEUTE
        }
    }

    /** Wechselt den Bereich und schließt alles, was darüber liegt. */
    fun go(tab: Tab) {
        overlay = null
        if (_pushed.isEmpty() && this.tab == tab) _reselected.tryEmit(tab)
        _pushed.clear()
        this.tab = tab
    }

    fun show(overlay: Overlay) {
        this.overlay = overlay
    }

    fun closeOverlay() {
        overlay = null
    }

    fun toast(text: String) {
        toast = Toast(text)
    }

    /** Vergleicht nach Identität, damit derselbe Text noch einmal erscheinen kann. */
    class Toast(val text: String)

    @Serializable
    private class Saved(val tab: Tab, val pushed: List<Route>, val overlay: Overlay?)

    companion object {
        val Saver: Saver<Navigator, String> = Saver(
            save = { Json.encodeToString(Saved.serializer(), Saved(it.tab, it.pushed.toList(), it.overlay)) },
            restore = { text -> Json.decodeFromString(Saved.serializer(), text).let { Navigator(it.tab, it.pushed, it.overlay) } },
        )
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(saver = Navigator.Saver) { Navigator() }

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("Kein Navigator") }
