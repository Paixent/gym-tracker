package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LastRecordsTest {
    private val history = listOf(
        workout("2026-12-01", entry(BENCH, set(60.0, 8)), entry(SQUAT, set(100.0, 5)), id = 1),
        workout("2026-12-05", entry(BENCH, set(65.0, 8)), id = 2),
        workout("2026-12-08", entry(SQUAT, set(110.0, 5)), id = 3),
        workout("2026-12-12", entry(BENCH, set(70.0, 8)), id = 4),
        workout("2026-12-15", entry(BENCH, set(60.0, 8)), id = 5),
    )

    @Test
    fun `jede Übung steht einmal mit ihrem neuesten Rekord da`() {
        val records = lastRecords(history, EXERCISES, 10)
        assertEquals(listOf(4L to "bench", 3L to "squat"), records.map { it.workout.id to it.line.exerciseId })
        assertEquals("70 kg × 8", records[0].line.valueText(BENCH, null))
    }

    @Test
    fun `die Reihenfolge der Trainings ist egal und die Anzahl begrenzt`() {
        assertEquals(listOf("bench"), lastRecords(history.reversed(), EXERCISES, 1).map { it.line.exerciseId })
    }

    @Test
    fun `das erste Mal ist noch kein Rekord`() = assertEquals(emptyList<RecentRecord>(), lastRecords(history.take(1), EXERCISES, 5))
}
