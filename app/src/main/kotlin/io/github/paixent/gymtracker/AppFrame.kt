package io.github.paixent.gymtracker

import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.ui.DesignControl
import io.github.paixent.gymtracker.core.ui.DesignHost
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.LocalNavigator
import io.github.paixent.gymtracker.core.ui.LocalServices
import io.github.paixent.gymtracker.core.ui.Navigator
import io.github.paixent.gymtracker.core.ui.Route
import io.github.paixent.gymtracker.core.ui.SheetHost
import io.github.paixent.gymtracker.core.ui.Tab
import io.github.paixent.gymtracker.core.ui.ToastHost
import io.github.paixent.gymtracker.core.ui.rememberNavigator
import io.github.paixent.gymtracker.feature.settings.UpdateSheet
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge

/** Bis hierhin wächst die Schrift mit der Einstellung des Handys mit. */
private const val MAX_FONT_SCALE = 1.3f

/** Der Rahmen um alle Bildschirme. */
@Composable
fun AppFrame(app: GymApp, design: DesignControl, wanted: MutableState<Route?>) {
    val navigator = rememberNavigator()
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalServices provides app.services,
        LocalNavigator provides navigator,
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE)),
    ) {
        DesignHost(design) {
            SystemBars(light = design.design.background == AppBackground.HELL)
            Watch(app, navigator)
            AskToNotify(app)
            LaunchedEffect(wanted.value) {
                when (val route = wanted.value) {
                    null -> Unit
                    Route.Training -> openTraining(app, navigator)
                    else -> navigator.open(route)
                }
                wanted.value = null
            }
            Box(Modifier.fillMaxSize().background(Gym.colors.bg)) {
                SheetHost {
                    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) { Screens(app, navigator) }
                    Overlays(navigator)
                    app.updates?.let { updates ->
                        val workout by app.data.session.workout.collectAsStateWithLifecycle()
                        val loaded by app.data.session.loaded.collectAsStateWithLifecycle()
                        UpdateSheet(updates, busy = !loaded || workout != null)
                    }
                }
                ToastHost(navigator, Modifier.align(Alignment.TopCenter))
                FrameMeter(app, Modifier.align(Alignment.TopEnd).statusBarsPadding())
            }
        }
    }
}

private suspend fun openTraining(app: GymApp, navigator: Navigator) {
    app.data.session.loaded.collectLatest { loaded ->
        if (loaded && app.data.session.workout.value != null && navigator.pushed.lastOrNull() != Route.Training) navigator.open(Route.Training)
    }
}

/** Helle oder dunkle Zeichen in der Leiste oben, passend zum Hintergrund. */
@Composable
private fun SystemBars(light: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }
}

/** Fragt bei der ersten Pause, ob die App Bescheid geben darf. Vorher wüsste niemand, wofür. Nach einem Nein fragt sie nicht noch einmal. */
@Composable
private fun AskToNotify(app: GymApp) {
    val activity = LocalActivity.current ?: return
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    if (Build.VERSION.SDK_INT >= 33) LaunchedEffect(app) {
        app.data.session.rest.first { it != null }
        val allowed = activity.checkSelfPermission(POST_NOTIFICATIONS) == PERMISSION_GRANTED
        if (!allowed && app.data.settings.settings.first().restReminder && !activity.shouldShowRequestPermissionRationale(POST_NOTIFICATIONS)) ask.launch(POST_NOTIFICATIONS)
    }
}

/** Was nur passiert, solange man die App sieht. */
@Composable
private fun Watch(app: GymApp, navigator: Navigator) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    LaunchedEffect(app) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (app.data.session.finishForgotten()) {
                if (navigator.pushed.lastOrNull() == Route.Training) navigator.go(Tab.HEUTE)
                navigator.toast("Dein letztes Training ist von selbst beendet, deine Sätze sind gespeichert")
            }
            merge(app.bookkeeper.messages, app.health.messages).collect {
                navigator.toast(it)
                // Der nächste Hinweis soll diesen nicht gleich verdrängen.
                delay(TOAST_MILLIS)
            }
        }
    }
    LaunchedEffect(app) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            app.data.session.rest.collectLatest { rest ->
                val left = rest?.let { Duration.between(Instant.now(), it.endsAt) } ?: return@collectLatest
                if (left <= Duration.ZERO) return@collectLatest
                delay(left.toMillis())
                navigator.toast("Pause vorbei, nächster Satz")
                context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180), -1))
            }
        }
    }
}

private const val TOAST_MILLIS = 2_800L
