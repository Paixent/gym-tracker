package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.RoomActivityRepository
import io.github.paixent.gymtracker.core.model.Activity
import io.github.paixent.gymtracker.core.model.ActivityKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant

class ActivityRepositoryTest : DatabaseTest() {
    private val activities get() = RoomActivityRepository(db)
    private val start = Instant.parse("2026-12-24T17:00:00Z")
    private val run = Activity(kind = ActivityKind.LAUFEN, startedAt = start, seconds = 1800, meters = 5000, note = " schön ")
    private val strava = run.copy(note = "", startedAt = start.minusSeconds(90_000), externalId = "s1", source = "Strava")

    @Test
    fun `eintragen, aendern und loeschen`() = runTest {
        val saved = activities.save(run)
        assertEquals("schön", activities.observeAll().first().single().note)
        activities.save(saved.copy(meters = null, kind = ActivityKind.WANDERN))
        reopenDatabase()
        assertEquals(ActivityKind.WANDERN, activities.observeAll().first().single().kind)
        activities.delete(saved.id)
        assertEquals(emptyList<Activity>(), activities.observeAll().first())
        assertEquals("Ohne Rest", 0, db.activityDao().all().size)
    }

    @Test
    fun `der Abgleich holt alles nur einmal, auch Geloeschtes nicht wieder`() = runTest {
        assertEquals(1, activities.import(listOf(strava)).size)
        assertEquals(0, activities.import(listOf(strava)).size)
        val here = activities.observeAll().first().single()
        activities.delete(here.id)
        assertEquals(0, activities.import(listOf(strava)).size)
        assertEquals(emptyList<Activity>(), activities.observeAll().first())
    }

    @Test
    fun `eine geaenderte Runde bleibt geaendert`() = runTest {
        val here = activities.import(listOf(strava)).single()
        activities.save(here.copy(meters = 6000))
        activities.import(listOf(strava))
        assertEquals(6000, activities.observeAll().first().single().meters)
    }

    @Test
    fun `ohne Dauer wird nichts gespeichert`() {
        assertThrows(IllegalArgumentException::class.java) { kotlinx.coroutines.runBlocking { activities.save(run.copy(seconds = 0)) } }
    }
}
