package io.github.paixent.gymtracker

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.paixent.gymtracker.core.model.colors
import io.github.paixent.gymtracker.core.ui.DesignControl
import io.github.paixent.gymtracker.core.ui.Route
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Länger wartet der Startbildschirm nicht auf die Daten. */
private const val LONGEST_SPLASH_MILLIS = 1_200L

class MainActivity : ComponentActivity() {
    /** Wohin eine angetippte Benachrichtigung führt. */
    private var drawn = false
    private val wanted = mutableStateOf<Route?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        stufe("Activity onCreate")
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as GymApp
        val data = app.data
        val start = data.settings.startDesign()
        window.setBackgroundDrawable(ColorDrawable(start.colors().bg or 0xFF000000.toInt()))

        var ready = false
        val began = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition { !ready && SystemClock.uptimeMillis() - began < LONGEST_SPLASH_MILLIS }
        lifecycleScope.launch {
            combine(data.history, data.session.loaded) { history, loaded -> history != null && loaded }.first { it }
            ready = true
            stufe("bereit")
        }

        val design = DesignControl(start, app.services.scope) { new -> data.settings.update { it.copy(design = new) } }
        lifecycleScope.launch { data.settings.settings.map { it.design }.distinctUntilChanged().collect(design::load) }
        app.updates?.let { updates ->
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) { updates.onAppVisible(data.settings.settings.first().updateCheckEnabled) }
            }
        }
        if (savedInstanceState == null) follow(intent)
        setContent {
            AppFrame(app, design, wanted)
            androidx.compose.runtime.SideEffect { stufe("Compose") }
        }
        stufe("Activity fertig")
        window.decorView.viewTreeObserver.addOnDrawListener { if (!drawn) { drawn = true; stufe("erstes Bild") } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    private fun follow(intent: Intent) {
        if (intent.action == OPEN_TRAINING) wanted.value = Route.Training
    }

    companion object {
        const val OPEN_TRAINING = "training"
    }
}
