package io.github.paixent.gymtracker.reminder

import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import io.github.paixent.gymtracker.core.model.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ReminderTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 24)
    private val creatine = Supplement(1, "Kreatin", "5 g", listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), startDate = today.minusDays(10))
    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Instant = date.atTime(hour, minute).atZone(zone).toInstant()
    private fun input(logs: List<IntakeLog> = emptyList(), snoozed: Map<IntakeKey, Instant> = emptyMap(), supplement: Supplement = creatine) =
        ReminderInput(listOf(supplement), logs, snoozed, emptySet())

    private fun times(keys: List<IntakeKey>) = keys.map { it.time.hour }

    @Test
    fun `zur geplanten Zeit ist genau diese Einnahme dran`() {
        assertEquals(listOf(8), times(input().dueSince(at(today, 8), at(today, 8, 1), zone)))
        assertEquals(emptyList<Int>(), times(input().dueSince(at(today, 20), at(today, 19), zone)))
    }

    @Test
    fun `war das Handy aus, kommt alles von heute nach, aber nichts von gestern`() {
        assertEquals(listOf(8, 20), times(input().dueSince(at(today.minusDays(2), 20), at(today, 21), zone)))
    }

    @Test
    fun `Abgehaktes und Ausgeschaltetes meldet sich nicht`() {
        val log = IntakeLog(IntakeKey(1, today, LocalTime.of(8, 0)), true, at(today, 7))
        assertEquals(emptyList<Int>(), times(input(listOf(log)).dueSince(at(today, 8), at(today, 8, 1), zone)))
        assertEquals(emptyList<Int>(), times(input(supplement = creatine.copy(reminder = false)).dueSince(at(today, 8), at(today, 8, 1), zone)))
    }

    @Test
    fun `verschoben meldet es sich später noch einmal`() {
        val key = IntakeKey(1, today, LocalTime.of(8, 0))
        val later = input(snoozed = mapOf(key to at(today, 8, 31)))
        assertEquals(at(today, 8, 31), later.next(at(today, 8, 1), zone)?.at)
        assertEquals(listOf(key), later.dueSince(at(today, 8, 31), at(today, 8, 31), zone))
    }

    @Test
    fun `Kennzeichen der Benachrichtigung hin und zurück`() {
        val key = IntakeKey(12, today, LocalTime.of(8, 0))
        assertEquals(key, intakeKey(key.tag))
        for (broken in listOf("", "a|b|c", "1|2026-12-24", "1|2026-12-24|8")) assertNull(broken, intakeKey(broken))
    }

    @Test
    fun `der nächste Satz nach der Pause`() {
        fun exercise(id: String, name: String) = Exercise(id, name, equipment = Equipment.LANGHANTEL, tracking = Tracking.GEWICHT_WDH, primary = listOf(Muscle.BRUST))
        val exercises = listOf(exercise("a", "Bankdrücken"), exercise("b", "Rudern")).associateBy { it.id }
        fun entry(id: String, vararg doneAt: Int?) = WorkoutEntry(exerciseId = id, sets = doneAt.map { minute -> WorkoutSet(reps = 8, doneAt = minute?.let { at(today, 18, it) }) })
        fun text(vararg entries: WorkoutEntry) = nextSetText(Workout(title = "Torso", startedAt = at(today, 18), entries = entries.toList()), exercises)
        assertEquals("Bankdrücken, Satz 2 von 3", text(entry("a", 1, null, null), entry("b", null)))
        assertEquals("zuerst die Übung von eben", "Rudern, Satz 2 von 2", text(entry("a", 1, null), entry("b", 5, null)))
        assertEquals("Rudern, Satz 1 von 1", text(entry("a", 1, 2), entry("b", null)))
        assertEquals("Weiter geht es", text(entry("a", 1)))
    }
}
