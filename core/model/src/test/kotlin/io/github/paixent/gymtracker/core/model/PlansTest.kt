package io.github.paixent.gymtracker.core.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlansTest {
    /** Donnerstag. */
    private val today = date("2026-10-29")

    private val torso = PlanTemplate.TORSO.create(today)

    /** Was ab [from] an [count] Tagen dran ist, geplant am Tag [today]. „-“ ist Pause. */
    private fun Plan.names(from: String, count: Int, today: String = from): String =
        List(count) { dueOn(date(from).plusDays(it.toLong()), date(today))?.day?.name ?: "-" }.joinToString(" ")

    private fun Plan.idOf(name: String): Long = days.single { it.name == name }.id

    private fun Plan.trained(name: String, day: String): Plan = advance(idOf(name), date(day))

    // Wechsel

    @Test
    fun `der Wechsel laeuft der Reihe nach durch`() {
        assertEquals("Torso Limbs - Torso Limbs - Torso", torso.names("2026-10-29", 7))
        assertEquals(2, torso.dueOn(date("2026-10-31"), today)?.index)
        assertNull("Pause", torso.dueOn(date("2026-10-31"), today)?.day)
    }

    @Test
    fun `ein ausgelassenes Training bleibt dran`() {
        assertEquals("Torso Limbs - Torso", torso.names("2026-10-31", 4))
        assertEquals("Limbs - Torso", torso.trained("Torso", "2026-10-31").names("2026-11-01", 3))
    }

    @Test
    fun `Pausen vergehen von allein`() {
        val plan = torso.trained("Torso", "2026-10-31").trained("Limbs", "2026-11-01")
        assertEquals("-", plan.names("2026-11-02", 1))
        assertEquals("Torso", plan.names("2026-11-09", 1))
    }

    @Test
    fun `mit WEITER laeuft der Plan nach dem Kalender und wartet nicht`() {
        val plan = torso.copy(missed = MissedRule.WEITER)
        assertEquals("- Torso Limbs -", plan.names("2026-10-31", 4))
        assertEquals("Training ändert daran nichts", plan, plan.trained("Torso", "2026-10-31"))
    }

    @Test
    fun `nach einem vorgezogenen Tag geht es hinter ihm weiter`() {
        assertEquals("- Torso Limbs", torso.trained("Limbs", "2026-10-29").names("2026-10-30", 3))
    }

    @Test
    fun `zwei Trainings am selben Tag zaehlen nacheinander`() {
        assertEquals("- Torso", torso.trained("Torso", "2026-10-29").trained("Limbs", "2026-10-29").names("2026-10-30", 2))
    }

    @Test
    fun `ein Tag ausserhalb des Wechsels aendert nichts`() {
        assertEquals(torso, torso.advance(-99, today))
        val extra = torso.copy(days = torso.days + PlanDay(-3, "Extra"))
        assertEquals(extra, extra.trained("Extra", "2026-10-29"))
    }

    @Test
    fun `eine andere Stelle kann heute dran sein`() {
        val plan = PlanTemplate.PPL.create(today).shiftTo(2, today)
        assertEquals("Beine - Push", plan.names("2026-10-29", 3))
        assertEquals(NextTraining(date("2026-10-31"), plan.days[0]), plan.nextTraining(today, today))
    }

    @Test
    fun `vor dem Anker laeuft der Wechsel rueckwaerts`() {
        assertEquals("Limbs - Torso", torso.names("2026-10-27", 3))
    }

    // Feste Wochentage

    @Test
    fun `feste Wochentage bleiben, egal was trainiert wird`() {
        val plan = PlanTemplate.UPPER.create(today)
        assertEquals("Upper Lower - Upper Lower - -", plan.names("2026-10-26", 7, today = "2026-10-29"))
        assertEquals(plan, plan.trained("Upper", "2026-10-29"))
        assertEquals("Lower", plan.nextTraining(today, today)?.day?.name)
        assertEquals("Upper", plan.nextTraining(date("2026-10-30"), today)?.day?.name)
        assertEquals(3, plan.dueOn(today, today)?.index)
    }

    // Bearbeiten

    @Test
    fun `Bearbeiten aendert nicht, was heute dran ist`() {
        val plan = torso.shiftTo(1, today).editCycle(today) { listOf(CycleStep(null)) + it }
        assertEquals(listOf(null, -1L, -2L, null), plan.cycle)
        assertEquals("Limbs", plan.names("2026-10-29", 1))

        val swapped = plan.editCycle(today) { it.reversed() }
        assertEquals("Limbs", swapped.names("2026-10-29", 1))
        assertEquals(1, swapped.cycleAt(today))
    }

    @Test
    fun `faellt die heutige Stelle weg, rueckt die naechste nach`() {
        val plan = torso.editCycle(today) { steps -> steps.filterNot { it.today } }
        assertEquals("Limbs - Limbs", plan.names("2026-10-29", 3))
        val last = torso.shiftTo(2, today).editCycle(today) { steps -> steps.filterNot { it.today } }
        assertEquals("Limbs", last.names("2026-10-29", 1))
    }

    @Test
    fun `ein geloeschter Tag verschwindet aus Wechsel und Woche`() {
        val plan = torso.shiftTo(1, today).editCycle(today) { listOf(CycleStep(null)) + it }.removeDay(-2, today)
        assertEquals(listOf(null, -1L, null), plan.cycle)
        assertEquals(listOf(-1L, null, null, null, -1L, null, null), plan.week)
        assertEquals(listOf("Torso"), plan.days.map { it.name })
        assertTrue(plan.cycleAt(today) in plan.cycle.indices)

        assertNull(plan.removeDay(-1, today).dueOn(today, today))
    }

    // Ränder

    @Test
    fun `nur Pausen, leerer Wechsel und Plan ohne Tage stuerzen nicht ab`() {
        val pauses = torso.copy(cycle = listOf(null, null))
        assertNull(pauses.nextTraining(today, today))
        assertEquals("-", pauses.names("2027-10-29", 1))

        val empty = torso.copy(cycle = emptyList())
        assertNull(empty.dueOn(today, today))
        assertNull(empty.nextTraining(today, today))
        assertEquals(-1, empty.cycleAt(today))
        assertEquals(empty, empty.trained("Torso", "2026-10-29"))
        assertEquals("Torso", empty.editCycle(today) { it + CycleStep(-1) }.names("2026-10-29", 1))

        assertNull(Plan(name = "Leer", anchorDate = today).dueOn(today, today))
    }

    // Vorlagen

    @Test
    fun `Vorlagen geben Tage und Rhythmus vor`() {
        assertEquals(
            Plan(
                name = "Torso / Limbs",
                days = listOf(PlanDay(-1, "Torso"), PlanDay(-2, "Limbs")),
                cycle = listOf(-1, -2, null),
                week = listOf(-1, null, -2, null, -1, null, null),
                anchorDate = today,
            ),
            torso,
        )
        val upper = PlanTemplate.UPPER.create(today)
        assertEquals(PlanMode.WOCHE, upper.mode)
        assertEquals(listOf(-1L, -2L, null, -1L, -2L, null, null), upper.week)
        assertEquals("Wer später auf den Wechsel umstellt, hat schon einen", listOf(-1L, -2L, null), upper.cycle)
        assertEquals("Mein Plan" to "Eigener Plan", PlanTemplate.EIGEN.create(today).name to PlanTemplate.EIGEN.nameDe)
        assertEquals(
            listOf("Torso / Limbs", "Upper / Lower", "Push / Pull / Beine", "Push / Pull / Beine + Upper / Lower", "Ganzkörper", "Eine Muskelgruppe pro Tag", "Eigener Plan"),
            PlanTemplate.entries.map { it.nameDe },
        )
    }

    @Test
    fun `jede Vorlage hat Training und nur eigene Tage`() {
        for (template in PlanTemplate.entries) {
            val plan = template.create(today)
            val ids = plan.days.map { it.id }.toSet()
            assertTrue(template.name, plan.nextTraining(today, today) != null)
            assertEquals(template.name, plan.days.size, ids.size)
            assertEquals(template.name, ids, plan.cycle.filterNotNull().toSet())
            assertTrue(template.name, plan.week.size == 7 && ids.containsAll(plan.week.filterNotNull()))
        }
    }

    // Texte

    @Test
    fun `der Rhythmus steht in einem Satz`() {
        assertEquals("Torso, Limbs, Pause", torso.rhythmText())
        assertEquals("4 feste Tage pro Woche", PlanTemplate.UPPER.create(today).rhythmText())
        assertEquals("1 fester Tag pro Woche", torso.copy(mode = PlanMode.WOCHE, week = listOf(-1L) + List(6) { null }).rhythmText())
        assertEquals("Noch kein Rhythmus", torso.copy(cycle = emptyList()).rhythmText())
    }

    @Test
    fun `kurze Tagesnamen passen in den Wochenstreifen`() {
        val short = mapOf(
            "Torso" to "Torso", "Schult" to "Schult", "Oberkörper" to "Oberk.", "Ganzkörper A" to "Ganz A", "Tag 1 lang" to "Tag 1.",
            "Arm und Bauch" to "Arm u.", "Arme😀 lang" to "Arme.", "" to "",
        )
        assertEquals(short, short.mapValues { shortDayName(it.key) })
    }

    @Test
    fun `der naechste Tag kommt ueber einen Monatswechsel und Jahre hinweg`() {
        val plan = PlanTemplate.GANZ.create(today)
        assertEquals(LocalDate.of(2027, 1, 1), plan.nextTraining(date("2026-12-30"), date("2026-12-30"))?.date)
        assertEquals("Torso", torso.names("2031-10-29", 1))
    }
}
