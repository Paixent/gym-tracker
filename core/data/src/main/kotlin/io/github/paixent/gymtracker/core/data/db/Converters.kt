package io.github.paixent.gymtracker.core.data.db

import androidx.room3.ColumnTypeConverter
import io.github.paixent.gymtracker.core.model.Muscle
import kotlinx.serialization.json.Json
import java.time.Instant

/** Aufzählungen speichert Room von selbst unter ihrem Namen. */
internal object Converters {
    @ColumnTypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @ColumnTypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @ColumnTypeConverter
    fun stringsToJson(value: List<String>): String = Json.encodeToString(value)

    @ColumnTypeConverter
    fun jsonToStrings(value: String): List<String> = Json.decodeFromString(value)

    @ColumnTypeConverter
    fun musclesToJson(value: List<Muscle>): String = Json.encodeToString(value)

    @ColumnTypeConverter
    fun jsonToMuscles(value: String): List<Muscle> = Json.decodeFromString(value)
}
