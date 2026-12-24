package io.github.paixent.gymtracker.feature.home

import io.github.paixent.gymtracker.core.data.History
import io.github.paixent.gymtracker.core.model.DayState
import io.github.paixent.gymtracker.core.model.IntakeKey
import io.github.paixent.gymtracker.core.model.IntakeLog
import io.github.paixent.gymtracker.core.model.Plan
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.PlanTemplate
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.SickPeriod
import io.github.paixent.gymtracker.core.model.Supplement
import io.github.paixent.gymtracker.core.model.Workout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class HomeStateTest {
    private val now = TODAY.atTime(19, 0).atZone(ZONE).toInstant()
    private val plan = PlanTemplate.TORSO.create(TODAY)
    private val creatine = Supplement(1, "Kreatin", "5 g", listOf(LocalTime.of(8, 0)), startDate = TODAY.minusDays(10))
    private val key = IntakeKey(1, TODAY, LocalTime.of(8, 0))

    private fun state(
        history: History = history(), plan: Plan? = this.plan, running: Workout? = null,
        logs: List<IntakeLog> = emptyList(), justTaken: Set<IntakeKey> = emptySet(),
    ) = homeState(HomeInput(TODAY, now, history, plan, running, listOf(creatine), logs, justTaken))

    @Test
    fun `heute ist Torso dran`() {
        val card = state().card as TodayCard.Training
        assertEquals("Torso", card.day.name)
        assertEquals("Torso", state().dueDay?.name)
    }

    @Test
    fun `Pause, krank oder ohne Plan`() {
        val pause = state(plan = plan.copy(anchorIndex = 2)).card as TodayCard.Pause
        assertEquals("Morgen: Torso", pause.next?.whenText(TODAY))
        assertEquals(TodayCard.Sick, state(history(sick = listOf(SickPeriod(1, TODAY, TODAY)))).card)
        assertEquals(TodayCard.NoPlan, state(plan = null).card)
    }

    @Test
    fun `ein laufendes Training geht vor, ein fertiges steht danach da`() {
        assertEquals(TodayCard.Running("Torso", 4, 4), state(running = workout(TODAY, sets = 4, running = true)).card)
        val done = state(history(workout(TODAY))).card as TodayCard.Done
        assertEquals(60, done.minutes)
        assertEquals(6000.0, done.volumeKg, 0.001)
    }

    @Test
    fun `der Wochenstreifen`() {
        val week = state(history(workout(LocalDate.of(2026, 12, 21)), sick = listOf(SickPeriod(1, LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22))))).week
        assertEquals(7, week.size)
        assertTrue(week[0].state in setOf(DayState.LIGHT, DayState.MEDIUM, DayState.HARD))
        assertEquals(DayState.SICK, week[1].state)
        assertEquals(DayState.REST, week[2].state)
        assertEquals(listOf("Torso", "Limbs", "Pause", "Torso"), week.drop(3).map { it.text })
        assertTrue(week[3].today)
        assertEquals("22. Dezember, krank", week[1].spoken)
    }

    @Test
    fun `abgehakte Supplements verschwinden erst beim nächsten Öffnen`() {
        assertEquals(1, state().shownIntakes.size)
        val log = IntakeLog(key, true, now)
        assertEquals(1, state(logs = listOf(log), justTaken = setOf(key)).shownIntakes.size)
        assertEquals(0, state(logs = listOf(log)).shownIntakes.size)
        assertEquals(1, state(logs = listOf(log)).intakes.size)
    }

    @Test
    fun `Dauer und Wiederholungen`() {
        assertEquals(5, estimatedMinutes(emptyList()))
        assertEquals(15, estimatedMinutes(listOf(PlanExercise(exerciseId = "a", sets = 5, restSeconds = 120))))
        assertEquals("8 bis 12", PlanExercise(exerciseId = "a").repsText())
        assertEquals("5", PlanExercise(exerciseId = "a", repsMin = 5, repsMax = 5).repsText())
    }

    @Test
    fun `alles über einen Tag`() {
        val gym = Place(7, "Gym am Park", null, null)
        val history = history(workout(TODAY.minusDays(3), kg = 60.0), workout(TODAY, kg = 70.0, placeId = 7))
        fun details(date: LocalDate) = dayDetails(date, TODAY, now, history, listOf(gym), plan, listOf(creatine), emptyList())
        val today = details(TODAY)
        assertEquals("Gym am Park", today.workouts.single().place)
        assertEquals(listOf("Bankdrücken"), today.workouts.single().records)
        assertTrue(today.workouts.single().visit)
        assertEquals(1, today.intakes.size)
        assertEquals("Limbs", details(TODAY.plusDays(1)).due?.day?.name)
        assertTrue(details(TODAY.plusDays(1)).intakes.isEmpty())
        assertNull(details(TODAY.minusDays(1)).due)
        assertFalse(details(TODAY.minusDays(1)).workouts.any())
    }
}
