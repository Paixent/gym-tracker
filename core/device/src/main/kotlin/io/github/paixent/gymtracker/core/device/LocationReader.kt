package io.github.paixent.gymtracker.core.device

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds

/** Liest den Standort einmal, ohne Google-Dienste. Die Berechtigung fragt die Oberfläche ab. */
class LocationReader(context: Context) {
    private val context = context.applicationContext
    private val locations = context.applicationContext.getSystemService(LocationManager::class.java)

    /**
     * Fragt alle eingeschalteten Quellen zugleich. Der erste Standort auf [ACCURATE_METERS] genau gewinnt, sonst der genaueste,
     * der bis [timeout] da ist, sonst der letzte bekannte, wenn er höchstens eine Minute alt ist.
     *
     * Wie genau er ist, steht in [Location.getAccuracy]. Mit der Berechtigung nur für den ungefähren Standort sind es
     * Kilometer.
     *
     * @return null ohne Berechtigung, bei ausgeschaltetem Standort oder wenn nichts zu finden war
     */
    @SuppressLint("MissingPermission")
    suspend fun current(timeout: Duration = 10.seconds): Location? {
        if (!granted(ACCESS_FINE_LOCATION) && !granted(ACCESS_COARSE_LOCATION)) return null
        // Nennt nur Quellen, die mit der erteilten Berechtigung gehen.
        val enabled = locations.getProviders(true)
        val sources = enabled - LocationManager.PASSIVE_PROVIDER
        if (sources.isEmpty()) return null

        var best: Location? = null
        withTimeoutOrNull(timeout) {
            channelFlow { sources.forEach { source -> launch { locate(source)?.let { send(it) } } } }.firstOrNull { found ->
                best = listOfNotNull(best, found).minBy { it.accuracy }
                found.accuracy <= ACCURATE_METERS
            }
        }
        return best ?: enabled.mapNotNull { locations.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }?.takeIf { it.fresh() }
    }

    @SuppressLint("MissingPermission")
    private suspend fun locate(source: String): Location? = suspendCancellableCoroutine { waiting ->
        val signal = CancellationSignal()
        waiting.invokeOnCancellation { signal.cancel() }
        LocationManagerCompat.getCurrentLocation(locations, source, signal, Runnable::run) { waiting.resume(it) }
    }

    private fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PERMISSION_GRANTED

    private fun Location.fresh() = (SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos).nanoseconds <= 1.minutes

    private companion object {
        const val ACCURATE_METERS = 50
    }
}
