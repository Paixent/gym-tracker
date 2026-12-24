package io.github.paixent.gymtracker.core.device

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Ob gerade irgendeine App auf dem Handy Musik spielt. Braucht keine Berechtigung und erfährt nicht, welche App und was.
 *
 * Android verrät auch nicht, ob ein Ton aus dieser App kommt. Eigene Töne müssen deshalb
 * [AudioAttributes.USAGE_ALARM] oder [AudioAttributes.USAGE_ASSISTANCE_SONIFICATION] tragen, sonst zählen sie als Musik.
 */
class MusicWatcher(context: Context) {
    private val audio = context.applicationContext.getSystemService(AudioManager::class.java)

    /** Hört nur zu, solange jemand sammelt. */
    val playing: Flow<Boolean> = callbackFlow {
        val callback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
                trySend(Unit)
            }
        }
        audio.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
        send(Unit)
        awaitClose { audio.unregisterAudioPlaybackCallback(callback) }
    }.conflate().map { audio.activePlaybackConfigurations.any { it.isMusic() } }.distinctUntilChanged()

    // isMusicActive hilft hier nicht: Der Rückruf kommt, bevor der Ton anläuft und bevor er ganz aus ist. Es nennt dann noch
    // den alten Stand, und danach kommt kein Rückruf mehr. Außerdem zählt es Navigationsansagen und Spiele mit.
    private fun AudioPlaybackConfiguration.isMusic() = when (audioAttributes.usage) {
        // Ohne Angabe spielt Android über die Medienlautstärke, so machen es einfache Musik-Apps.
        AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_UNKNOWN -> true
        else -> false
    }
}
