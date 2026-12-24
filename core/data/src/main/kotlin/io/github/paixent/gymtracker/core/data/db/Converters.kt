package io.github.paixent.gymtracker.core.data.db

import androidx.room3.ColumnTypeConverter
import java.time.Instant

/** Aufzählungen speichert Room von selbst unter ihrem Namen. */
internal object Converters {
    @ColumnTypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @ColumnTypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}
