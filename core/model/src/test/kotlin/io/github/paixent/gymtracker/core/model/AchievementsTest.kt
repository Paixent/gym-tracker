package io.github.paixent.gymtracker.core.model

import io.github.paixent.gymtracker.core.model.Achievement.ANLAGE
import io.github.paixent.gymtracker.core.model.Achievement.BANK100
import io.github.paixent.gymtracker.core.model.Achievement.BESUCHE10
import io.github.paixent.gymtracker.core.model.Achievement.BESUCHE250
import io.github.paixent.gymtracker.core.model.Achievement.ERSTES
import io.github.paixent.gymtracker.core.model.Achievement.GERAETE12
import io.github.paixent.gymtracker.core.model.Achievement.GESUND90
import io.github.paixent.gymtracker.core.model.Achievement.GYMS3
import io.github.paixent.gymtracker.core.model.Achievement.HUNDERTKILO
import io.github.paixent.gymtracker.core.model.Achievement.PILLEN30
import io.github.paixent.gymtracker.core.model.Achievement.REKORDE10
import io.github.paixent.gymtracker.core.model.Achievement.RENOVIERT
import io.github.paixent.gymtracker.core.model.Achievement.TONNEN1000
import io.github.paixent.gymtracker.core.model.Achievement.WOCHEN4
import io.github.paixent.gymtracker.core.model.Achievement.ZURUECK
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementsTest {
    /** Donnerstag. */
    private val today = date("2026-12-24")
    private val morning = LocalTime.of(8, 0)

    private fun progress(
        workouts: List<Workout> = emptyList(),
        sick: List<SickPeriod> = emptyList(),
        exercises: Map<String, Exercise> = EXERCISES,
        goal: Int = 1,
        supplements: List<Supplement> = emptyList(),
        logs: List<IntakeLog> = emptyList(),
        gym: GymState = GymState(),
    ) = achievementProgress(AchievementInput(workouts, sick, exercises, { goal }, supplements, logs, gym, today, BERLIN))

    private fun visits(vararg days: String) = days.map { workoutWithSets(it, 8) }

    @Test
    fun `24 Erfolge mit festen Ids und zusammen 4675 Coins`() {
        assertEquals(24, Achievement.entries.size)
        assertEquals(24, Achievement.entries.map { it.id }.toSet().size)
        assertEquals(4675, Achievement.entries.sumOf { it.coins })
        assertEquals(Renovation.BASIC.size, RENOVIERT.goal)
        assertEquals(GymItem.MUSIKANLAGE.maxLevel, ANLAGE.goal)
        assertEquals(GESUND90, Achievement.byId("gesund90"))
        assertEquals(null, Achievement.byId("mondlandung"))
    }

    @Test
    fun `am Anfang ist noch nichts geschafft`() {
        val progress = progress()
        assertEquals(Achievement.entries.toSet(), progress.keys)
        assertTrue(progress.values.all { it == 0.0 })
    }

    @Test
    fun `Besuche zaehlen je Tag und erst ab acht Saetzen`() {
        val progress = progress(visits("2026-12-01T08:00", "2026-12-01T19:00", "2026-12-03") + workoutWithSets("2026-12-05", 7))
        assertEquals(listOf(2.0, 2.0, 2.0), listOf(ERSTES, BESUCHE10, BESUCHE250).map(progress::getValue))
    }

    @Test
    fun `die laengste Serie zaehlt, auch wenn sie vorbei ist`() {
        val weeks = visits("2026-10-05", "2026-10-12", "2026-10-19", "2026-11-09")
        assertEquals(3.0, progress(weeks).getValue(WOCHEN4), 0.0)
        val sick = listOf(SickPeriod(from = date("2026-10-26"), to = date("2026-11-02")))
        assertEquals("Kranke Wochen pausieren nur", 4.0, progress(weeks, sick).getValue(WOCHEN4), 0.0)
    }

    @Test
    fun `gesunde Tage seit dem letzten Kranktag oder dem ersten Training`() {
        val workouts = visits("2026-12-04")
        fun healthy(vararg sick: SickPeriod) = progress(workouts, sick.toList()).getValue(GESUND90)
        assertEquals(20.0, healthy(), 0.0)
        assertEquals("Krankheit vor dem ersten Training", 20.0, healthy(SickPeriod(from = date("2026-11-01"), to = date("2026-11-05"))), 0.0)
        val flu = SickPeriod(from = date("2026-12-10"), to = date("2026-12-14"))
        assertEquals(10.0, healthy(flu, SickPeriod(from = date("2026-12-06"), to = date("2026-12-06"))), 0.0)
        assertEquals("heute krank", 0.0, healthy(flu, SickPeriod(from = today, to = today)), 0.0)
        assertEquals("ohne Training", 0.0, progress(sick = listOf(flu)).getValue(GESUND90), 0.0)
    }

    @Test
    fun `wieder da ist, wer vor und nach der Krankheit trainiert hat`() {
        val sick = listOf(SickPeriod(from = date("2026-12-10"), to = date("2026-12-14")))
        fun comeback(vararg days: String, last: Int = 8) =
            progress(visits(*days).dropLast(1) + workoutWithSets(days.last(), last), sick).getValue(ZURUECK)
        assertEquals(1.0, comeback("2026-12-01", "2026-12-20"), 0.0)
        assertEquals("nur davor", 0.0, comeback("2026-12-01", "2026-12-05"), 0.0)
        assertEquals("nur danach", 0.0, comeback("2026-12-15", "2026-12-20"), 0.0)
        assertEquals("danach nur kurz", 0.0, comeback("2026-12-01", "2026-12-20", last = 7), 0.0)
    }

    private fun supplement(id: Long, days: SupplementDays = SupplementDays.Taeglich, vararg times: LocalTime = arrayOf(morning)) =
        Supplement(id, "S$id", "1", times.toList(), days, startDate = date("2026-12-01"))

    private fun taken(supplement: Supplement, vararg days: Int) =
        days.flatMap { day -> supplement.times.map { IntakeLog(IntakeKey(supplement.id, date("2026-12-24").withDayOfMonth(day), it), true, TICKED) } }

    @Test
    fun `Supplements zaehlen Tage in Folge, an denen alles genommen wurde`() {
        val creatine = supplement(1)
        val magnesium = supplement(2, SupplementDays.Taeglich, LocalTime.of(21, 0), LocalTime.of(12, 0))
        fun pills(vararg logs: List<IntakeLog>) = progress(supplements = listOf(creatine, magnesium), logs = logs.toList().flatten()).getValue(PILLEN30)

        val both = taken(creatine, 20, 21, 22, 23) + taken(magnesium, 20, 21, 22, 23)
        assertEquals("heute ist noch Zeit", 4.0, pills(both), 0.0)
        assertEquals(5.0, pills(both, taken(creatine, 24), taken(magnesium, 24)), 0.0)
        assertEquals("gestern fehlt eine von zwei", 0.0, pills(both.filterNot { it.key.date.dayOfMonth == 23 && it.key.time.hour == 21 }), 0.0)
        assertEquals("zurückgenommen", 2.0, pills(both.map { if (it.key.date.dayOfMonth == 21) it.copy(taken = false) else it }), 0.0)
    }

    @Test
    fun `Tage ohne faelliges Supplement zaehlen nicht und unterbrechen nichts`() {
        val trainingDay = supplement(1, SupplementDays.Trainingstage)
        val workouts = visits("2026-12-14", "2026-12-17", "2026-12-21")
        assertEquals(2.0, progress(workouts, supplements = listOf(trainingDay), logs = taken(trainingDay, 17, 21)).getValue(PILLEN30), 0.0)
        assertEquals(0.0, progress(workouts, supplements = listOf(trainingDay)).getValue(PILLEN30), 0.0)

        val stopped = supplement(2).copy(endDate = date("2026-12-05"))
        assertEquals(4.0, progress(supplements = listOf(stopped), logs = taken(stopped, 1, 2, 3, 4)).getValue(PILLEN30), 0.0)
    }

    @Test
    fun `Rekorde zaehlen je Uebung und Training einmal, auch in kurzen Trainings`() {
        val workouts = listOf(
            workout("2026-12-01", entry(BENCH, set(80.0, 5)), entry(SQUAT, set(100.0, 5))),
            workout("2026-12-03", entry(BENCH, set(80.0, 8), set(85.0, 5)), entry(SQUAT, set(110.0, 5))),
            workout("2026-12-05", entry(BENCH, set(85.0, 5))),
        )
        assertEquals(2.0, progress(workouts.reversed()).getValue(REKORDE10), 0.0)
    }

    @Test
    fun `das schwerste Gewicht zaehlt ohne Aufwaermsaetze und nur mit Wiederholungen`() {
        val bench = exercise("barbell-bench-press", "Bankdrücken")
        val exercises = EXERCISES + (bench.id to bench)
        val workouts = listOf(
            workout("2026-12-01", entry(bench, set(92.5, 5), set(120.0, 0), warmUp(100.0, 1))),
            workout("2026-12-03", entry(SQUAT, set(140.0, 3), set(150.0, 1, done = false))),
        )
        val progress = progress(workouts, exercises = exercises)
        assertEquals(140.0, progress.getValue(HUNDERTKILO), 0.0)
        assertEquals(92.5, progress.getValue(BANK100), 0.0)
    }

    @Test
    fun `Tonnen rechnen wie die Statistik`() {
        val workouts = listOf(workout("2026-12-01", entry(SQUAT, set(100.0, 10), warmUp(100.0, 10)), entry(PULL_UP, set(reps = 10)), bodyWeight = 80.0))
        assertEquals(1.8, progress(workouts).getValue(TONNEN1000), 1e-9)
    }

    @Test
    fun `verschiedene Gyms`() {
        val workouts = visits("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04").zip(listOf(1L, 2L, 1L, null)) { w, id -> w.copy(placeId = id) }
        assertEquals(2.0, progress(workouts).getValue(GYMS3), 0.0)
    }

    @Test
    fun `das eigene Gym`() {
        val gym = GymState(
            items = listOf(OwnedItem(1, GymItem.MATTE), OwnedItem(2, GymItem.BRUSTPRESSE, 3), OwnedItem(3, GymItem.MUSIKANLAGE), OwnedItem(4, GymItem.MUSIKANLAGE, 2)),
            renovated = setOf(Renovation.MUELL, Renovation.LICHT, Renovation.CLEAN),
        )
        val progress = progress(gym = gym)
        assertEquals(4.0, progress.getValue(GERAETE12), 0.0)
        assertEquals(2.0, progress.getValue(ANLAGE), 0.0)
        assertEquals("Der moderne Umbau zählt nicht dazu", 2.0, progress.getValue(RENOVIERT), 0.0)
    }

    @Test
    fun `als Naechstes kommt, was anteilig am weitesten ist`() {
        val states = Achievement.entries.map { AchievementState(it, progress = if (it == BANK100) 90.0 else if (it == GYMS3) 2.0 else 0.0, if (it == ERSTES) today else null) }
        assertEquals(listOf(BANK100, GYMS3), states.upcoming().take(2).map { it.achievement })
        assertEquals(23, states.upcoming().size)
    }
}
