package io.github.paixent.gymtracker.core.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.RemoteException
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.net.toUri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import io.github.paixent.gymtracker.core.model.STRAVA
import java.io.IOException
import java.time.Duration
import java.time.Instant

private const val PROVIDER = "com.google.android.apps.healthdata"

/**
 * Liest Läufe, Radtouren und Ähnliches aus Health Connect. Dort legen Strava, Samsung Health und andere Apps sie ab. Es
 * wird nur gelesen und nichts verlässt das Handy.
 */
class HealthReader(context: Context) {
    private val context = context.applicationContext
    private val client by lazy { HealthConnectClient.getOrCreate(this.context) }

    val available: Boolean get() = HealthConnectClient.getSdkStatus(context, PROVIDER) == HealthConnectClient.SDK_AVAILABLE

    val request: ActivityResultContract<Set<String>, Set<String>> = PermissionController.createRequestPermissionResultContract()
    private val exercise = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
    private val distance = HealthPermission.getReadPermission(DistanceRecord::class)
    private val calories = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class)
    val permissions: Set<String> = setOf(exercise, distance, calories)

    /** Ohne die Läufe selbst geht nichts, Strecke und Kalorien dürfen fehlen. */
    suspend fun allowed(): Boolean = exercise in granted()

    private suspend fun granted(): Set<String> = guarded { client.permissionController.getGrantedPermissions() } ?: emptySet()

    /** Alles, was seit [from] begonnen hat. Null, wenn die Berechtigung fehlt oder Health Connect nicht antwortet. */
    suspend fun read(from: Instant, to: Instant): List<Activity>? {
        val granted = granted()
        if (exercise !in granted) return null
        return guarded {
            val found = ArrayList<Activity>()
            var page: String? = null
            do {
                val answer = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(from, to), pageToken = page))
                for (session in answer.records) session.toActivity(granted)?.let(found::add)
                page = answer.pageToken
            } while (page != null)
            found
        }
    }

    private suspend fun ExerciseSessionRecord.toActivity(granted: Set<String>): Activity? {
        val kind = kindOf(exerciseType) ?: return null
        val metrics = buildSet {
            add(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
            if (distance in granted) add(DistanceRecord.DISTANCE_TOTAL)
            if (calories in granted) add(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
        }
        val sums = client.aggregate(AggregateRequest(metrics, TimeRangeFilter.between(startTime, endTime), setOf(metadata.dataOrigin)))
        val whole = Duration.between(startTime, endTime).seconds
        val moving = sums[ExerciseSessionRecord.EXERCISE_DURATION_TOTAL]?.seconds?.takeIf { it in 1..whole } ?: whole
        if (moving <= 0) return null
        return Activity(
            kind = kind,
            startedAt = startTime,
            seconds = moving.toInt(),
            meters = sums[DistanceRecord.DISTANCE_TOTAL]?.inMeters?.let { Math.round(it).toInt() }?.takeIf { it > 0 },
            calories = sums[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.let { Math.round(it).toInt() }?.takeIf { it > 0 },
            note = title.orEmpty().trim(),
            externalId = metadata.id,
            source = appName(metadata.dataOrigin.packageName),
        )
    }

    private fun appName(packageName: String): String = when (packageName) {
        "com.strava" -> STRAVA
        "com.sec.android.app.shealth" -> "Samsung Health"
        "com.google.android.apps.fitness" -> "Google Fit"
        "com.garmin.android.apps.connectmobile" -> "Garmin Connect"
        else -> try {
            context.packageManager.run { getApplicationLabel(getApplicationInfo(packageName, 0)).toString() }
        } catch (_: PackageManager.NameNotFoundException) {
            "Health Connect"
        }
    }

    fun openSettings() {
        val intent = if (available) HealthConnectClient.getHealthConnectManageDataIntent(context) else
            Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=$PROVIDER".toUri())
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // Ohne Play Store oder Browser gibt es nichts zu öffnen.
        }
    }

    /** Health Connect ist eine andere App und kann jederzeit absagen: Berechtigung weg, Dienst startet neu, zu viele Anfragen. */
    private suspend fun <T> guarded(ask: suspend () -> T): T? = try {
        if (available) ask() else null
    } catch (_: SecurityException) {
        null
    } catch (_: IllegalStateException) {
        null
    } catch (_: RemoteException) {
        null
    } catch (_: IOException) {
        null
    }
}

/** Null für alles, was ins Training gehört oder keine Ausdauer ist. */
internal fun kindOf(exerciseType: Int): ActivityKind? = when (exerciseType) {
    ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> ActivityKind.LAUFEN
    ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> ActivityKind.RADFAHREN
    ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> ActivityKind.GEHEN
    ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> ActivityKind.WANDERN
    ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> ActivityKind.SCHWIMMEN
    ExerciseSessionRecord.EXERCISE_TYPE_ROWING, ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> ActivityKind.RUDERN
    ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL,
    ExerciseSessionRecord.EXERCISE_TYPE_SKIING,
    ExerciseSessionRecord.EXERCISE_TYPE_SNOWBOARDING,
    ExerciseSessionRecord.EXERCISE_TYPE_SNOWSHOEING,
    ExerciseSessionRecord.EXERCISE_TYPE_SKATING,
    ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING,
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING,
    ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE,
    ExerciseSessionRecord.EXERCISE_TYPE_PADDLING,
    ExerciseSessionRecord.EXERCISE_TYPE_SOCCER,
    ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL,
    ExerciseSessionRecord.EXERCISE_TYPE_TENNIS,
    -> ActivityKind.ANDERES
    else -> null
}
