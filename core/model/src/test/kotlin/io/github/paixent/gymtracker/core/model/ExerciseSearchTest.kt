package io.github.paixent.gymtracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseSearchTest {
    private fun item(
        id: String,
        nameDe: String,
        nameEn: String = "",
        aliases: List<String> = emptyList(),
        equipment: Equipment = Equipment.LANGHANTEL,
        primary: Muscle = Muscle.BRUST,
        secondary: List<Muscle> = emptyList(),
        popularity: Int = 2,
    ) = Exercise(id, nameDe, nameEn, aliases, equipment, Tracking.GEWICHT_WDH, listOf(primary), secondary, popularity = popularity)

    private val bench = item("bench", "Bankdrücken", "Bench Press", popularity = 1)
    private val incline = item("incline", "Schrägbankdrücken mit Kurzhanteln", "Incline Dumbbell Press", equipment = Equipment.KURZHANTEL, popularity = 1)
    private val narrow = item("narrow", "Enges Bankdrücken", "Close-Grip Bench Press", primary = Muscle.TRIZEPS)
    private val deadlift = item("deadlift", "Kreuzheben", "Deadlift", primary = Muscle.RUECKEN_UNTERER, popularity = 1)
    private val tBar = item("t-bar", "T-Bar-Rudern", "T-Bar Row", equipment = Equipment.MASCHINE, primary = Muscle.RUECKEN_OBERER)
    private val back = item("back", "Rückenstrecker", "Back Extension", listOf("Hyperextension"), Equipment.KOERPERGEWICHT, Muscle.RUECKEN_UNTERER)
    private val curl = item("curl", "Hammercurl", "Hammer Curl", equipment = Equipment.KURZHANTEL, primary = Muscle.BIZEPS)
    private val dips = item("dips", "Dips", "Dips", equipment = Equipment.KOERPERGEWICHT, secondary = listOf(Muscle.TRIZEPS))
    private val fly = item("fly", "Butterfly", "Pec Deck", equipment = Equipment.MASCHINE, popularity = 1)
    private val search = ExerciseSearch(listOf(curl, tBar, bench, incline, narrow, deadlift, back, dips, fly))

    private fun ids(query: String, group: MuscleGroup? = null, equipment: Equipment? = null) =
        search.search(query, group, equipment).map { it.id }

    // Ohne Eingabe

    @Test
    fun `an empty query lists everything by popularity and name`() {
        assertEquals(listOf("bench", "fly", "deadlift", "incline", "dips", "narrow", "curl", "back", "t-bar"), ids(""))
        assertEquals(ids(""), ids("  - "))
    }

    @Test
    fun `umlauts are sorted like in a dictionary`() {
        val names = listOf("Zug", "Überzüge", "Uhr", "Unterarmcurl", "Ausfallschritt").map { item(it, it) }
        assertEquals(listOf("Ausfallschritt", "Überzüge", "Uhr", "Unterarmcurl", "Zug"), ExerciseSearch(names).search("").map { it.id })
    }

    // Schreibweisen

    @Test
    fun `case and umlauts do not matter`() {
        for (query in listOf("Rückenstrecker", "rueckenstrecker", "RUCKENSTRECKER", "ru\u0308ckenstrecker")) {
            assertEquals(query, "back", ids(query).first())
        }
    }

    @Test
    fun `sharp s is the same as double s`() {
        val press = ExerciseSearch(listOf(item("a", "Fußheben")))
        assertEquals(1, press.search("fussheben").size)
        assertEquals(1, press.search("FUßHEBEN").size)
    }

    @Test
    fun `hyphens and spaces do not matter`() {
        for (query in listOf("T-Bar-Rudern", "t bar rudern", "tbar rudern", "tbarrudern", "t-bar")) {
            assertEquals(query, "t-bar", ids(query).first())
        }
        assertEquals("bench", ids("bank drücken").first())
        assertEquals("incline", ids("schräg-bankdrücken").first())
    }

    @Test
    fun `every typed letter keeps the exercise in the list`() {
        for (length in 1.."rueckenstrecker".length) {
            assertTrue("rueckenstrecker".take(length), "back" in ids("rueckenstrecker".take(length)))
        }
    }

    // Was durchsucht wird

    @Test
    fun `finds English names and aliases`() {
        assertEquals("bench", ids("bench press").first())
        assertEquals("deadlift", ids("deadlift").first())
        assertEquals(listOf("back"), ids("hyperext"))
    }

    @Test
    fun `finds muscles and equipment`() {
        assertEquals(setOf("deadlift", "t-bar", "back"), ids("Rücken").toSet())
        assertEquals(listOf("incline", "curl"), ids("dumbbell"))
        assertEquals(listOf("fly", "t-bar"), ids("Maschine"))
        assertTrue("dips" in ids("eigengewicht"))
    }

    @Test
    fun `secondary muscles do not match`() {
        assertEquals(listOf("narrow"), ids("Trizeps"))
    }

    @Test
    fun `all words must match, in any order and from any field`() {
        assertEquals(listOf("incline"), ids("kurzhantel brust"))
        assertEquals(listOf("incline"), ids("dumbbell schräg"))
        assertEquals(listOf("narrow"), ids("bankdrücken enges"))
        assertTrue(ids("bankdrücken wade").isEmpty())
    }

    @Test
    fun `filler words are ignored`() {
        assertEquals(listOf("curl"), ids("hammercurl mit der kurzhantel"))
    }

    @Test
    fun `finds the end of a compound word`() {
        assertEquals(listOf("deadlift"), ids("heben"))
        assertEquals(listOf("curl"), ids("curl"))
    }

    // Reihenfolge

    @Test
    fun `exact comes before prefix, word prefix, inner word and typo`() {
        val ranked = ExerciseSearch(
            listOf(
                item("typo", "Cutl", popularity = 1),
                item("inner", "Hammercurl", popularity = 1),
                item("word", "Bizeps Curls", popularity = 1),
                item("prefix", "Curls am Kabel", popularity = 1),
                item("exact", "Curl", popularity = 3),
            ),
        )
        assertEquals(listOf("exact", "prefix", "word", "inner", "typo"), ranked.search("curl").map { it.id })
    }

    @Test
    fun `equal matches are sorted by popularity, then by name`() {
        val ranked = ExerciseSearch(listOf(item("c", "Curl C", popularity = 2), item("b", "Curl B", popularity = 2), item("z", "Curl Z", popularity = 1)))
        assertEquals(listOf("z", "b", "c"), ranked.search("curl").map { it.id })
    }

    @Test
    fun `an exercise named like a muscle comes before exercises for that muscle`() {
        val press = item("press", "Brustpresse", equipment = Equipment.MASCHINE, popularity = 3)
        assertEquals("press", ExerciseSearch(listOf(bench, press, dips)).search("brust").first().id)
    }

    @Test
    fun `each exercise appears once`() {
        val result = ids("press")
        assertEquals(result.distinct(), result)
    }

    // Tippfehler

    @Test
    fun `finds words with one typo from four letters`() {
        assertEquals("dips", ids("dibs").first())
        assertEquals("dips", ids("dipps").first())
        assertEquals("dips", ids("dpis").first())
        assertTrue(ids("dxxs").isEmpty())
    }

    @Test
    fun `short words must be right`() {
        assertTrue(ids("dxp").isEmpty())
    }

    @Test
    fun `finds words with two typos from eight letters`() {
        assertEquals("bench", ids("bnakdrücekn").first())
        assertEquals("deadlift", ids("kreutzhebn").first())
        assertEquals("back", ids("ruckenstreker").first())
        assertTrue(ids("krxxxheben").isEmpty())
    }

    @Test
    fun `seven letters allow only one typo`() {
        val rowing = ExerciseSearch(listOf(item("a", "Klimmzu")))
        assertEquals(1, rowing.search("klimzu").size)
        assertTrue(rowing.search("klxmmzy").isEmpty())
    }

    @Test
    fun `tolerates typos while the word is still being typed`() {
        assertTrue("bench" in ids("bnakdr"))
        assertEquals("bench", ids("bench prss").first())
    }

    // Filter

    @Test
    fun `filters by muscle group and equipment`() {
        assertEquals(listOf("deadlift", "back", "t-bar"), ids("", group = MuscleGroup.RUECKEN))
        assertEquals(listOf("incline", "curl"), ids("", equipment = Equipment.KURZHANTEL))
        assertEquals(listOf("bench"), ids("bankdrücken", MuscleGroup.BRUST, Equipment.LANGHANTEL))
        assertTrue(ids("bankdrücken", MuscleGroup.BEINE).isEmpty())
    }

    @Test
    fun `no exercises give no results`() {
        assertTrue(ExerciseSearch(emptyList()).search("bank").isEmpty())
    }

    // Geschwindigkeit

    @Test
    fun `searches 400 exercises quickly`() {
        val first = listOf("Bank", "Schräg", "Kabel", "Kurzhantel", "Langhantel", "Trizeps", "Waden", "Rücken", "Schulter", "Bein")
        val second = listOf("drücken", "heben", "ziehen", "strecken", "beugen", "rudern", "curls", "pressen")
        val third = listOf("im Stehen", "im Sitzen", "am Turm", "mit engem Griff", "einarmig")
        val exercises = first.flatMap { a -> second.flatMap { b -> third.map { c -> "$a$b $c" } } }.mapIndexed { i, name ->
            item("e$i", name, "English Exercise Name $i", listOf("$name alt", "another name $i", "Übung $i"), Equipment.entries[i % 11], Muscle.entries[i % 19])
        }
        assertEquals(400, exercises.size)
        val index = ExerciseSearch(exercises)
        val queries = listOf("b", "bank", "bankdrücken", "bnakdrücekn", "kurzhantel rudern eng", "xyzwvutsrq", "trizepsstreckn im stehen")
        assertFalse(index.search("bnakdrücekn").isEmpty())

        // Die schnellste von vielen Runden, damit andere Prozesse auf dem Rechner das Ergebnis nicht verfälschen.
        val fastest = (1..60).minOf {
            val start = System.nanoTime()
            for (query in queries) index.search(query)
            System.nanoTime() - start
        }
        val perQueryMs = fastest / 1e6 / queries.size
        assertTrue("$perQueryMs ms pro Suche", perQueryMs < 5)
    }
}
