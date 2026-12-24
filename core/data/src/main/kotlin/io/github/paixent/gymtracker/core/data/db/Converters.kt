package io.github.paixent.gymtracker.core.data.db

import androidx.room3.ColumnTypeConverter
import io.github.paixent.gymtracker.core.model.Muscle
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Aufzählungen speichert Room von selbst unter ihrem Namen. Tage und Uhrzeiten als ISO-Text sortieren sich richtig. */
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
    fun idsToJson(value: List<Long?>): String = Json.encodeToString(value)

    @ColumnTypeConverter
    fun jsonToIds(value: String): List<Long?> = Json.decodeFromString(value)

    @ColumnTypeConverter
    fun musclesToJson(value: List<Muscle>): String = Json.encodeToString(value)

    @ColumnTypeConverter
    fun jsonToMuscles(value: String): List<Muscle> = Json.decodeFromString(value)

    @ColumnTypeConverter
    fun dateToIso(value: LocalDate?): String? = value?.toString()

    @ColumnTypeConverter
    fun isoToDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    @ColumnTypeConverter
    fun timeToIso(value: LocalTime?): String? = value?.toString()

    @ColumnTypeConverter
    fun isoToTime(value: String?): LocalTime? = value?.let(LocalTime::parse)

    @ColumnTypeConverter
    fun timesToJson(value: List<LocalTime>): String = stringsToJson(value.map { it.toString() })

    @ColumnTypeConverter
    fun jsonToTimes(value: String): List<LocalTime> = jsonToStrings(value).map(LocalTime::parse)

    @ColumnTypeConverter
    fun weekdaysToJson(value: Set<DayOfWeek>): String = stringsToJson(value.sorted().map { it.name })

    @ColumnTypeConverter
    fun jsonToWeekdays(value: String): Set<DayOfWeek> = jsonToStrings(value).map(DayOfWeek::valueOf).toSet()
}
