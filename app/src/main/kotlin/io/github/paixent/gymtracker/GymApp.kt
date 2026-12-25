package io.github.paixent.gymtracker

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.github.paixent.gymtracker.core.data.DataContainer
import io.github.paixent.gymtracker.core.device.DayWatcher
import io.github.paixent.gymtracker.core.device.LocationReader
import io.github.paixent.gymtracker.core.device.MusicWatcher
import io.github.paixent.gymtracker.core.ui.AppServices
import io.github.paixent.gymtracker.core.updater.UpdateManager
import io.github.paixent.gymtracker.reminder.RestReminder
import io.github.paixent.gymtracker.reminder.SupplementReminder
import io.github.paixent.gymtracker.reminder.createChannels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Alles, was es in der App genau einmal gibt. */
class GymApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val data by lazy { DataContainer(this) }

    val services by lazy {
        AppServices(data, DayWatcher(this).today, MusicWatcher(this).playing, PlaceFinder(data, LocationReader(this))::find, scope)
    }

    val bookkeeper by lazy { Bookkeeper(data, services.today, scope) }
    val restReminder by lazy { RestReminder(this, data, visible, scope) }
    val supplementReminder by lazy { SupplementReminder(this, data, services.today, scope) }

    /** Beim Entwickeln null: Eine Testversion ist anders unterschrieben und darf sich nicht durch die echte ersetzen. */
    val updates: UpdateManager? by lazy {
        if (BuildConfig.DEBUG) null else UpdateManager.create(
            this, scope,
            isBusy = { data.session.loaded.first { it }; data.session.workout.value != null },
            beforeInstall = { UpdateBackup(this, data).write() },
        )
    }

    private val _visible = MutableStateFlow(false)

    /** Ob man die App gerade sieht. */
    val visible: StateFlow<Boolean> = _visible

    override fun onCreate() {
        super.onCreate()
        stufe("App onCreate")
        scope.launch { data.settings.settings.first(); stufe("Einstellungen") }
        scope.launch { data.exerciseMap.first { it != null }; stufe("Übungen") }
        scope.launch { data.finished.first { it != null }; stufe("Trainings") }
        scope.launch { data.history.first { it != null }; stufe("Verlauf") }
        scope.launch { data.session.loaded.first { it }; stufe("Session") }
        registerActivityLifecycleCallbacks(Visibility(_visible))
        createChannels()
        bookkeeper.start()
        restReminder.start()
        supplementReminder.start()
        stufe("App fertig")
    }
}

private class Visibility(private val visible: MutableStateFlow<Boolean>) : Application.ActivityLifecycleCallbacks {
    private var started = 0

    override fun onActivityStarted(activity: Activity) {
        visible.value = ++started > 0
    }

    override fun onActivityStopped(activity: Activity) {
        visible.value = --started > 0
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

fun stufe(name: String) {
    android.util.Log.w("Probe", "$name ${android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()} ms")
}
