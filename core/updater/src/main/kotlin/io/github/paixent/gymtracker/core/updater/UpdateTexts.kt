package io.github.paixent.gymtracker.core.updater

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("dd.MM.")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

private fun DateTimeFormatter.local(instant: Instant) = format(instant.atZone(ZoneId.systemDefault()))

/** Ein Satz für den Bildschirm, passend zum Zustand. */
fun UpdateState.text(context: Context): String = when (this) {
    UpdateState.Idle -> context.getString(R.string.updater_idle)
    UpdateState.Checking -> context.getString(R.string.updater_checking)
    is UpdateState.UpToDate ->
        context.getString(R.string.updater_up_to_date, DAY.local(checkedAt), TIME.local(checkedAt))
    is UpdateState.CheckFailed -> context.getString(problem.text, retryAt?.let(TIME::local).orEmpty())
    is UpdateState.Available -> context.getString(R.string.updater_available, release.version)
    is UpdateState.PermissionNeeded -> context.getString(R.string.updater_permission_needed)
    is UpdateState.Downloading ->
        context.getString(R.string.updater_downloading, release.version, (bytes * 100 / total).toInt())
    is UpdateState.Preparing -> context.getString(R.string.updater_preparing, release.version)
    is UpdateState.WaitingForWorkout -> context.getString(R.string.updater_waiting_for_workout, release.version)
    is UpdateState.Installing -> context.getString(R.string.updater_installing, release.version)
    is UpdateState.ConfirmationNeeded -> context.getString(R.string.updater_confirmation_needed, release.version)
    is UpdateState.Failed -> context.getString(problem.text)
}

fun UpdateReport.text(context: Context): String = context.getString(R.string.updater_updated, from, to)
