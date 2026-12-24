package io.github.paixent.gymtracker.core.data

import androidx.room3.useReaderConnection
import io.github.paixent.gymtracker.core.data.db.GymDatabase

/** Fragt an den Repositories vorbei, damit Tests auch sehen, was diese nicht zeigen. */
internal suspend fun GymDatabase.count(table: String): Int = scalar("SELECT COUNT(*) FROM $table").toInt()

internal suspend fun GymDatabase.scalar(sql: String): String = useReaderConnection { connection ->
    connection.usePrepared(sql) { it.step(); if (it.isNull(0)) "null" else it.getText(0) }
}
