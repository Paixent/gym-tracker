package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivitiesTest {
    private fun run(start: String = "2026-12-24T18:00", minutes: Int = 30, meters: Int? = 5000, id: String? = null, source: String? = null, kind: ActivityKind = ActivityKind.LAUFEN) =
        Activity(kind = kind, startedAt = at(start), seconds = minutes * 60, meters = meters, externalId = id, source = source)

    @Test
    fun `pace fits the sport`() {
        assertEquals("6:00 min/km", run().paceText)
        assertEquals("20 km/h", run(kind = ActivityKind.RADFAHREN, minutes = 30, meters = 10_000).paceText)
        assertEquals("2:00 min/100 m", run(kind = ActivityKind.SCHWIMMEN, minutes = 20, meters = 1000).paceText)
        assertNull(run(meters = null).paceText)
        assertNull(run(meters = 0).paceText)
    }

    @Test
    fun `text with and without distance`() {
        assertEquals("5,24 km in 30:00, 5:44 min/km", run(meters = 5240).textDe)
        assertEquals("1:15:00", run(meters = null, minutes = 75).textDe)
        assertEquals("800 m", formatDistance(800))
        assertEquals("12 km", formatDistance(12_000))
    }

    @Test
    fun `nothing is imported twice`() {
        val known = listOf(run(id = "a"))
        assertEquals(emptyList<Activity>(), newActivities(listOf(run(id = "a")), known))
        assertEquals(emptyList<Activity>(), newActivities(listOf(run(id = "b", start = "2026-12-24T18:01")), known))
        val later = run(id = "c", start = "2026-12-24T19:00")
        assertEquals(listOf(later), newActivities(listOf(later, later), known))
    }

    @Test
    fun `of two apps with the same run strava wins`() {
        val samsung = run(id = "s", start = "2026-12-24T17:59", minutes = 32, source = "Samsung Health")
        val strava = run(id = "t", source = STRAVA)
        assertEquals(listOf(strava), newActivities(listOf(samsung, strava), emptyList()))
        val typed = run()
        assertEquals(emptyList<Activity>(), newActivities(listOf(strava), listOf(typed)))
        val noon = run(start = "2026-12-24T12:00", meters = 5200)
        assertEquals("Von Hand am selben Tag mit fast gleicher Strecke", emptyList<Activity>(), newActivities(listOf(strava), listOf(noon)))
        assertEquals(listOf(strava), newActivities(listOf(strava), listOf(noon.copy(meters = 9000))))
        assertEquals(listOf(strava), newActivities(listOf(strava), listOf(run(start = "2026-12-23T12:00"))))
    }

    @Test
    fun `sums and bests`() {
        val short = run(minutes = 4, meters = 1000)
        val fast = run(minutes = 25, meters = 5000)
        val far = run(minutes = 70, meters = 10_000)
        val all = listOf(short, fast, far, run(kind = ActivityKind.RADFAHREN, meters = 40_000))
        assertEquals(ActivitySums(3, 16_000, 99 * 60), all.take(3).sums())
        assertEquals(far, activityBests(all, ActivityKind.LAUFEN).longest)
        assertEquals(fast, activityBests(all, ActivityKind.LAUFEN).fastest)
        assertNull(activityBests(all, ActivityKind.WANDERN).longest)
    }
}
