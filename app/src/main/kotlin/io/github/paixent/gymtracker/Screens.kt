package io.github.paixent.gymtracker

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import io.github.paixent.gymtracker.core.ui.Ease
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.Navigator
import io.github.paixent.gymtracker.core.ui.Overlay
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.feature.exercises.ExerciseDetailSheet
import io.github.paixent.gymtracker.feature.exercises.ExerciseListScreen
import io.github.paixent.gymtracker.feature.exercises.PickExerciseSheet
import io.github.paixent.gymtracker.feature.gym.FigureScreen
import io.github.paixent.gymtracker.feature.gym.GymScreen
import io.github.paixent.gymtracker.feature.gym.rememberFigureImage
import io.github.paixent.gymtracker.feature.home.DaySheet
import io.github.paixent.gymtracker.feature.home.HomeScreen
import io.github.paixent.gymtracker.feature.home.SickSheet
import io.github.paixent.gymtracker.feature.plan.PlanDayScreen
import io.github.paixent.gymtracker.feature.plan.PlanScreen
import io.github.paixent.gymtracker.feature.plan.PlanTemplatesScreen
import io.github.paixent.gymtracker.feature.plan.RhythmScreen
import io.github.paixent.gymtracker.feature.settings.BackupScreen
import io.github.paixent.gymtracker.feature.settings.LicensesScreen
import io.github.paixent.gymtracker.feature.settings.LookScreen
import io.github.paixent.gymtracker.feature.settings.SettingsScreen
import io.github.paixent.gymtracker.feature.stats.AchievementSheet
import io.github.paixent.gymtracker.feature.stats.AchievementsScreen
import io.github.paixent.gymtracker.feature.stats.BodyScreen
import io.github.paixent.gymtracker.feature.stats.CardioScreen
import io.github.paixent.gymtracker.feature.stats.CardioSheet
import io.github.paixent.gymtracker.feature.stats.HealthLinkScreen
import io.github.paixent.gymtracker.feature.stats.HistoryScreen
import io.github.paixent.gymtracker.feature.stats.MusclesScreen
import io.github.paixent.gymtracker.feature.stats.PlacesScreen
import io.github.paixent.gymtracker.feature.stats.StrengthScreen
import io.github.paixent.gymtracker.feature.supplements.SupplementsScreen
import io.github.paixent.gymtracker.feature.training.EditWorkoutScreen
import io.github.paixent.gymtracker.feature.training.SummaryScreen
import io.github.paixent.gymtracker.feature.training.TrainingScreen

private val TABS = Tab.entries.map { Route.Root(it) }

/** Zeigt den offenen Bildschirm. Die vier Bereiche behalten ihren Stand, auch während ein anderer offen ist. */
@Composable
fun Screens(app: GymApp, navigator: Navigator) {
    fun entry(route: Route) = NavEntry(route, contentKey = route.toString()) { Page(app, navigator, route) }
    val roots = rememberDecoratedNavEntries(remember { TABS.map(::entry) }, listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()))
    val pushed = rememberDecoratedNavEntries(navigator.pushed.map(::entry), listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()))
    val shown = listOf(roots[Tab.HEUTE.ordinal]) + listOfNotNull(roots[navigator.tab.ordinal].takeIf { navigator.tab != Tab.HEUTE }) + pushed

    val density = LocalDensity.current
    val side = with(density) { 28.dp.roundToPx() }
    val below = with(density) { 56.dp.roundToPx() }
    NavDisplay(
        entries = shown,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { forward(initialState.key(), targetState.key(), side, below) },
        popTransitionSpec = { backward(initialState.key(), targetState.key(), side, below) },
        predictivePopTransitionSpec = { backward(initialState.key(), targetState.key(), side, below) },
        onBack = navigator::back,
    )
}

private val TAB_KEYS = TABS.mapTo(HashSet()) { it.toString() }
private val TRAINING_KEY = Route.Training.toString()

private fun Scene<Route>.key(): Any = entries.last().contentKey

/** Ohne eine eigene Bewegung nähme Compose den alten Bildschirm sofort weg. */
private val Stay = fadeOut(tween(240), targetAlpha = 0.999f)

/** Der neue Bildschirm legt sich über den alten, der so lange stehen bleibt. */
private fun forward(from: Any, to: Any, side: Int, below: Int): ContentTransform {
    val enter = when {
        from in TAB_KEYS && to in TAB_KEYS -> fadeIn(tween(120, easing = Ease))
        to == TRAINING_KEY -> fadeIn(tween(240, easing = Ease)) + slideInVertically(tween(240, easing = Ease)) { below }
        else -> fadeIn(tween(200, easing = Ease)) + slideInHorizontally(tween(200, easing = Ease)) { side }
    }
    return enter togetherWith Stay
}

/** Der alte Bildschirm verschwindet und gibt den darunter frei. */
private fun backward(from: Any, to: Any, side: Int, below: Int): ContentTransform {
    val exit = when {
        from in TAB_KEYS && to in TAB_KEYS -> fadeOut(tween(120, easing = Ease))
        from == TRAINING_KEY -> fadeOut(tween(180, easing = Ease)) + slideOutVertically(tween(180, easing = Ease)) { below }
        else -> fadeOut(tween(180, easing = Ease)) + slideOutHorizontally(tween(180, easing = Ease)) { side }
    }
    return EnterTransition.None togetherWith exit
}

@Composable
private fun Page(app: GymApp, navigator: Navigator, route: Route) {
    Column(Modifier.fillMaxSize().background(Gym.colors.bg)) {
        Box(Modifier.weight(1f)) {
            when (route) {
                is Route.Root -> when (route.tab) {
                    Tab.HEUTE -> HomeScreen()
                    Tab.PLAN -> PlanScreen()
                    Tab.VERLAUF -> HistoryScreen()
                    Tab.GYM -> GymScreen()
                }
                Route.PlanTemplates -> PlanTemplatesScreen()
                Route.Rhythm -> RhythmScreen()
                is Route.PlanDay -> PlanDayScreen(route.planId, route.dayId)
                Route.Exercises -> ExerciseListScreen()
                Route.Training -> TrainingScreen()
                is Route.Summary -> SummaryScreen(route.workoutId)
                is Route.EditWorkout -> EditWorkoutScreen(route.workoutId)
                Route.Strength -> StrengthScreen()
                Route.Muscles -> MusclesScreen()
                Route.Achievements -> AchievementsScreen()
                Route.Places -> PlacesScreen(face = rememberFigureImage())
                Route.Cardio -> CardioScreen()
                Route.HealthLink -> HealthLinkScreen()
                Route.Body -> BodyScreen()
                Route.Supplements -> SupplementsScreen()
                Route.Settings -> SettingsScreen(BuildConfig.VERSION_NAME, app.updates)
                Route.Look -> LookScreen()
                Route.Figure -> FigureScreen()
                Route.Backup -> BackupScreen(remember { UpdateBackup.uri(app) })
                Route.Licenses -> LicensesScreen()
            }
        }
        if (route is Route.Root) BottomBar(app, navigator, route.tab) else Box(Modifier.navigationBarsPadding())
    }
}

/** Das offene Blatt aus [Navigator.overlay]. Seine ViewModels leben so lange wie es selbst. */
@Composable
fun Overlays(navigator: Navigator) {
    val overlay = navigator.overlay ?: return
    val close = navigator::closeOverlay
    key(overlay) {
        val owner = remember { object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() } }
        DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
            when (overlay) {
                is Overlay.Day -> DaySheet(overlay.epochDay, close)
                is Overlay.Sick -> SickSheet(overlay.epochDay, overlay.id, close)
                is Overlay.Cardio -> CardioSheet(overlay.epochDay, overlay.id, close)
                is Overlay.ExerciseDetail -> ExerciseDetailSheet(overlay.exerciseId, close)
                is Overlay.PickExercise -> PickExerciseSheet(overlay.target, close)
                is Overlay.Achievement -> AchievementSheet(overlay.id, close)
            }
        }
    }
}
