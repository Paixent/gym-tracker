package io.github.paixent.gymtracker.core.updater

import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Looper
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowPackageInstaller.ShadowSession
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Merkt sich, was in die Sitzung geschrieben wurde, und meldet anders als das Original von Robolectric nicht sofort
 * Erfolg. Die Antwort von Android schickt der Test selbst über [report].
 */
@Implements(PackageInstaller.Session::class)
class RecordingSession : ShadowSession() {
    @Implementation
    override fun openWrite(name: String, offsetBytes: Long, lengthBytes: Long): OutputStream {
        if (writeFails) throw IOException("No space left on device")
        return object : ByteArrayOutputStream() {
            override fun close() {
                written = toByteArray()
                announcedLength = lengthBytes
            }
        }
    }

    @Implementation
    override fun commit(statusReceiver: IntentSender) {
        checkNotNull(written) { "Datei noch nicht geschlossen" }
        check(!commitFails) { "Session is restricted" }
        committed = statusReceiver
    }

    companion object {
        var writeFails = false
        var commitFails = false
        var written: ByteArray? = null
        var announcedLength = 0L
        @Volatile var committed: IntentSender? = null

        fun reset() {
            writeFails = false
            commitFails = false
            written = null
            announcedLength = 0
            committed = null
        }

        /** Ergänzt den Absender wie Android um das Ergebnis. Das klappt nur bei einem veränderbaren PendingIntent. */
        fun report(sessionId: Int, status: Int, message: String? = null, extras: Intent.() -> Unit = {}) {
            val result = Intent()
                .putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
                .putExtra(PackageInstaller.EXTRA_STATUS, status)
                .putExtra(PackageInstaller.EXTRA_STATUS_MESSAGE, message)
                .apply(extras)
            committed!!.sendIntent(RuntimeEnvironment.getApplication(), 0, result, null, null)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
