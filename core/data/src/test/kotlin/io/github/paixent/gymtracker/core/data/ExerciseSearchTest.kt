package io.github.paixent.gymtracker.core.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.repository.BundledExercises
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.MuscleGroup
import io.github.paixent.gymtracker.core.model.Tracking
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseSearchTest {
    private val search by lazy {
        ExerciseSearch(runBlocking { BundledExercises(ApplicationProvider.getApplicationContext<android.app.Application>().assets).load() })
    }

    private fun first(text: String) = search.find(text).firstOrNull()?.id

    @Test
    fun `findet deutsche und englische Namen, auch mit anderer Schreibweise`() {
        for (text in listOf("bankdrücken", "Bankdruecken", "BANKDRUCKEN", "bench press", "press bench", "Barbell Bench")) {
            assertEquals(text, "barbell-bench-press", first(text))
        }
        assertEquals("pull-up", first("pullup"))
        assertEquals("face-pull", first("facepull"))
        assertEquals("treadmill-running", first("laufband"))
    }

    @Test
    fun `verzeiht Tippfehler`() {
        assertEquals("barbell-bench-press", first("Bankdrükcen"))
        assertEquals("barbell-bench-press", first("bnakdrücken"))
        assertEquals("barbell-bench-press", first("banch press"))
        assertEquals("barbell-back-squat", first("knibeuge"))
        assertEquals("barbell-deadlift", first("kreutzheben"))
        assertEquals("pull-up", first("klimzug"))
    }

    @Test
    fun `kurze Woerter muessen stimmen, Unsinn findet nichts`() {
        assertEquals(emptyList<Exercise>(), search.find("xyzxyz"))
        assertEquals(emptyList<Exercise>(), search.find("bqk"))
        assertEquals("ein falsches Wort reicht", emptyList<Exercise>(), search.find("bankdrücken xyzxyz"))
    }

    @Test
    fun `findet Muskeln, Muskelgruppen und Geraete`() {
        val calves = search.find("waden").map { it.id }
        assertTrue("standing-calf-raise-machine" in calves)
        assertTrue(search.find("rücken").any { Muscle.RUECKEN_LAT in it.primary })
        assertTrue(search.find("kabelzug bizeps").all { it.equipment == Equipment.KABEL })
    }

    @Test
    fun `Filter gelten fuer Hauptmuskel und Geraet`() {
        val hits = search.find("curl", MuscleGroup.ARME, Equipment.KABEL)
        assertEquals("cable-biceps-curl", hits.first().id)
        assertTrue(hits.all { it.equipment == Equipment.KABEL && it.primary.any { m -> m.group == MuscleGroup.ARME } })
        assertEquals(12, search.find(equipment = Equipment.CARDIO).size)
    }

    @Test
    fun `ohne Suchtext stehen die eigenen Uebungen oben, danach die gaengigen`() {
        val times = mapOf("plank" to 3, "skull-crusher" to 9)
        val hits = search.find { times[it] ?: 0 }
        assertEquals(361, hits.size)
        assertEquals(listOf("skull-crusher", "plank"), hits.take(2).map { it.id })
        assertEquals(1, hits[2].popularity)
        assertEquals(3, hits.last().popularity)
    }

    @Test
    fun `eigene Uebungen ohne englischen Namen werden gefunden`() {
        val own = Exercise("eigene-1", "Örtliche Übung", equipment = Equipment.SONSTIGES, tracking = Tracking.ZEIT, primary = listOf(Muscle.BAUCH))
        assertEquals(listOf(own), ExerciseSearch(listOf(own)).find("ortliche ubung"))
    }

    @Test
    fun `jeder Buchstabe findet in wenigen Millisekunden`() {
        val text = "schrägbankdrükcen kurzhantel"
        val inputs = (1..text.length).map(text::take)
        repeat(5) { inputs.forEach { search.find(it) } }
        val slowest = inputs.maxOf { input -> List(9) { val s = System.nanoTime(); search.find(input); (System.nanoTime() - s) / 1e6 }.sorted()[4] }
        println("MENGE  Suche in 361 Übungen, langsamste Eingabe: %.2f ms".format(slowest))
        assertTrue("$slowest ms", slowest < 25)
    }
}
