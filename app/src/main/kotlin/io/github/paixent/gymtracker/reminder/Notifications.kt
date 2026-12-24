package io.github.paixent.gymtracker.reminder

import android.Manifest.permission.POST_NOTIFICATIONS
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.paixent.gymtracker.MainActivity
import io.github.paixent.gymtracker.R
import java.time.Instant

internal const val SUPPLEMENTS = "supplements"
internal const val REST_OVER = "pause"
internal const val REST_RUNNING = "pause-laeuft"

internal fun Context.createChannels() {
    fun channel(id: String, name: String, about: String, importance: Int, vibrate: Boolean) =
        NotificationChannelCompat.Builder(id, importance).setName(name).setDescription(about).setVibrationEnabled(vibrate).build()
    NotificationManagerCompat.from(this).createNotificationChannelsCompat(
        listOf(
            channel(SUPPLEMENTS, "Supplements", "Erinnert dich an deine Supplements", NotificationManagerCompat.IMPORTANCE_HIGH, true),
            channel(REST_OVER, "Pause vorbei", "Meldet, wann der nächste Satz dran ist", NotificationManagerCompat.IMPORTANCE_HIGH, true),
            channel(REST_RUNNING, "Laufende Pause", "Zeigt leise, wie lange die Pause noch geht", NotificationManagerCompat.IMPORTANCE_LOW, false),
        ),
    )
}

internal fun Context.notification(channel: String, title: String, text: String, toTraining: Boolean = false): NotificationCompat.Builder {
    val open = Intent(this, MainActivity::class.java).setAction(if (toTraining) MainActivity.OPEN_TRAINING else Intent.ACTION_MAIN)
    return NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_hantel)
        .setContentTitle(title)
        .setContentText(text)
        .setContentIntent(PendingIntent.getActivity(this, 0, open, FIXED))
        .setAutoCancel(true)
}

internal const val FIXED = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

@SuppressLint("MissingPermission")
internal fun Context.post(tag: String, notification: NotificationCompat.Builder) {
    val allowed = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, POST_NOTIFICATIONS) == PERMISSION_GRANTED
    if (allowed) NotificationManagerCompat.from(this).notify(tag, 0, notification.build())
}

internal fun Context.withdraw(tag: String) = NotificationManagerCompat.from(this).cancel(tag, 0)

/** Schickt [intent] zur genannten Zeit, auf die Sekunde genau, wenn Android es erlaubt. */
internal fun Context.wakeAt(at: Instant, intent: PendingIntent) {
    val alarms = getSystemService(AlarmManager::class.java)
    if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
}

internal fun Context.dontWake(intent: PendingIntent) = getSystemService(AlarmManager::class.java).cancel(intent)
