package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.BundledExercises
import io.github.paixent.gymtracker.core.data.repository.PhotoFolder
import io.github.paixent.gymtracker.core.data.repository.RoomExerciseRepository
import io.github.paixent.gymtracker.core.data.repository.RoomPlanRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWorkoutRepository
import io.github.paixent.gymtracker.core.model.Equipment
import io.github.paixent.gymtracker.core.model.Exercise
import io.github.paixent.gymtracker.core.model.Muscle
import io.github.paixent.gymtracker.core.model.PlanDay
import io.github.paixent.gymtracker.core.model.PlanExercise
import io.github.paixent.gymtracker.core.model.Tracking
import io.github.paixent.gymtracker.core.model.Workout
import io.github.paixent.gymtracker.core.model.WorkoutEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class ExerciseRepositoryTest : DatabaseTest() {
    private val photoDir by lazy { File(folder.root, "photos") }
    private val exercises by lazy { RoomExerciseRepository(db, BundledExercises(context.assets), PhotoFolder(photoDir)) }

    private val own = Exercise(
        id = "",
        nameDe = "Reißender Wolf",
        nameEn = "Ripping Wolf",
        aliases = listOf("Wolf", "Mit \"Anführung\", Komma"),
        equipment = Equipment.KETTLEBELL,
        tracking = Tracking.KOERPERGEWICHT_WDH,
        primary = listOf(Muscle.BAUCH, Muscle.GESAESS),
        secondary = listOf(Muscle.WADEN),
        unilateral = true,
        stepsDe = listOf("Hinstellen.", "Losreißen."),
        popularity = 2,
    )

    private fun photo(content: String, name: String = "kamera.jpg") =
        File(folder.root, name).apply { writeText(content) }

    @Test
    fun `mitgelieferte Liste wird vollstaendig geladen`() = runTest {
        val all = exercises.observeAll().first()

        assertEquals(370, all.size)
        assertEquals(370, all.map { it.id }.toSet().size)
        assertTrue(all.none { it.isCustom })
        assertTrue("Jede Übung braucht Namen und Hauptmuskel", all.all { it.nameDe.isNotBlank() && it.primary.isNotEmpty() })
        val bench = all.single { it.id == "barbell-bench-press" }
        assertEquals(Equipment.LANGHANTEL, bench.equipment)
        assertTrue(Muscle.BRUST in bench.primary)
        assertEquals("Jede Übung braucht eine Zeichnung", emptyList<String>(), all.filter { it.images == null }.map { it.id })
    }

    @Test
    fun `fuer die Statistik sind auch geloeschte eigene Uebungen dabei`() = runTest {
        val used = exercises.add(own)
        RoomPlanRepository(db).save(plan("P", listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = used.id))))))
        exercises.delete(used.id)

        val all = exercises.observeMap().first()

        assertEquals(371, all.size)
        assertEquals(used, all[used.id])
        assertEquals("Bankdrücken", all.getValue("barbell-bench-press").nameDe.take(11))
        assertFalse(used.id in exercises.observeAll().first().map { it.id })
    }

    @Test
    fun `jede genannte Zeichnung liegt bei`() = runTest {
        val files = context.assets.list("exercises/img")!!.toSet()
        val missing = exercises.observeAll().first().mapNotNull { it.images }.flatMap { listOfNotNull(it.start, it.end) } - files
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun `eigene Uebung bekommt eine eigene Id und kommt mit allen Angaben zurueck`() = runTest {
        val added = exercises.add(own)

        assertTrue(added.isCustom)
        assertEquals(own.copy(id = added.id), added)
        assertEquals(added, exercises.observe(added.id).first())
        assertEquals(371, exercises.observeAll().first().size)
        assertTrue(added in exercises.observeAll().first())
        assertTrue(exercises.add(own).id != added.id)
    }

    @Test
    fun `eigene Uebung aendern`() = runTest {
        val added = exercises.add(own)
        exercises.update(added.copy(nameDe = "Zahmer Wolf", secondary = emptyList()))
        assertEquals(added.copy(nameDe = "Zahmer Wolf", secondary = emptyList()), exercises.observe(added.id).first())
    }

    @Test
    fun `mitgelieferte Uebungen sind unveraenderlich`() = runTest {
        val bench = exercises.get(listOf("barbell-bench-press")).getValue("barbell-bench-press")
        assertThrows(IllegalArgumentException::class.java) { runBlocking { exercises.update(bench.copy(nameDe = "Anders")) } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { exercises.delete(bench.id) } }
        assertEquals(bench, exercises.observe(bench.id).first())
    }

    @Test
    fun `unbenutzte Uebung wird wirklich geloescht`() = runTest {
        val added = exercises.add(own)
        exercises.delete(added.id)
        assertNull(exercises.observe(added.id).first())
        assertEquals(0, db.count("exercises"))
    }

    @Test
    fun `Uebung mit Verlauf verschwindet nur aus der Liste`() = runTest {
        val added = exercises.add(own)
        RoomWorkoutRepository(db).start(
            Workout(title = "T", startedAt = Instant.EPOCH, entries = listOf(WorkoutEntry(exerciseId = added.id))),
        )

        exercises.delete(added.id)

        assertFalse(exercises.observeAll().first().any { it.id == added.id })
        assertEquals(added, exercises.observe(added.id).first())
        assertEquals(mapOf(added.id to added), exercises.get(listOf(added.id, "gibt-es-nicht")))
    }

    @Test
    fun `Uebung in einem Plan verschwindet nur aus der Liste`() = runTest {
        val added = exercises.add(own)
        RoomPlanRepository(db).save(plan("P", listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = added.id))))))
        exercises.delete(added.id)
        assertEquals(added, exercises.observe(added.id).first())
        assertFalse(exercises.observeAll().first().any { it.id == added.id })
    }

    @Test
    fun `Loeschen laesst sich rueckgaengig machen`() = runTest {
        val used = exercises.add(own)
        RoomPlanRepository(db).save(plan("P", listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = used.id))))))
        val unused = exercises.add(own)
        for (exercise in listOf(used, unused)) {
            exercises.delete(exercise.id)
            assertEquals(exercise, exercises.add(exercise))
            assertTrue(exercise in exercises.observeAll().first())
        }
    }

    @Test
    fun `Foto wird in den eigenen Ordner uebernommen und mit der Uebung ersetzt und geloescht`() = runTest {
        val added = exercises.add(own.copy(photoPath = photo("erstes").path))
        val first = File(added.photoPath!!)
        assertEquals(photoDir, first.parentFile)
        assertEquals("erstes", first.readText())
        assertEquals(added, exercises.observe(added.id).first())

        exercises.update(added.copy(nameDe = "Neuer Name"))
        assertEquals("Foto bleibt beim Umbenennen", "erstes", first.readText())

        exercises.update(added.copy(photoPath = photo("zweites", "neu.png").path))
        val second = File(exercises.observe(added.id).first()!!.photoPath!!)
        assertEquals("zweites", second.readText())
        assertArrayEquals(arrayOf(second.name), photoDir.list())

        exercises.delete(added.id)
        assertEquals(0, photoDir.list()!!.size)
    }

    @Test
    fun `Foto einer ausgeblendeten Uebung bleibt`() = runTest {
        val added = exercises.add(own.copy(photoPath = photo("bild").path))
        RoomPlanRepository(db).save(plan("P", listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = added.id))))))
        exercises.delete(added.id)
        assertEquals("bild", File(exercises.observe(added.id).first()!!.photoPath!!).readText())
    }

    @Test
    fun `fehlendes Foto ist kein Fehler, etwa nach dem Rueckgaengigmachen`() = runTest {
        val added = exercises.add(own.copy(photoPath = photo("bild").path))
        exercises.delete(added.id)
        assertEquals(added.copy(photoPath = null), exercises.add(added))
    }

    @Test
    fun `Aendern holt eine geloeschte Uebung nicht zurueck in die Auswahl`() = runTest {
        val added = exercises.add(own)
        RoomPlanRepository(db).save(plan("P", listOf(PlanDay(name = "A", exercises = listOf(PlanExercise(exerciseId = added.id))))))
        exercises.delete(added.id)
        exercises.update(added.copy(nameDe = "Umbenannt"))
        assertEquals("Umbenannt", exercises.observe(added.id).first()?.nameDe)
        assertFalse(exercises.observeAll().first().any { it.id == added.id })
    }

    @Test
    fun `Suche kennt mitgelieferte und neue eigene Uebungen`() = runTest {
        val search = observe(exercises.observeSearch())
        assertEquals("barbell-bench-press", search.next().search("bankdrükcen").first().id)
        val added = exercises.add(own)
        assertEquals(listOf(added), search.next().search(own.nameDe).take(1))
    }
}
