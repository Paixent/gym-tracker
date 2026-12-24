package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.model.GymItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val phones = mutableListOf<Phone>()

    private fun newPhone() =
        Phone(ApplicationProvider.getApplicationContext<Application>(), folder.newFolder()).also(phones::add)

    @After
    fun closePhones() = runBlocking { phones.forEach { it.close() } }

    private suspend fun Phone.exportBytes(): ByteArray = ByteArrayOutputStream().also { backups.export().writeTo(it) }.toByteArray()

    private suspend fun Phone.refuses(file: ByteArray, reason: BackupException.Reason, why: String) {
        val before = everything()
        try {
            backups.import(file.inputStream())
            fail("$why wurde eingespielt")
        } catch (e: BackupException) {
            assertEquals(why, reason, e.reason)
            assertTrue("Text für den Nutzer fehlt", e.message!!.length > 20)
        }
        assertEquals("$why hat Daten verändert", before, everything())
    }

    @Test
    fun `Sicherung auf einem neuen Handy ergibt genau dieselben Daten`() = runTest {
        val old = newPhone().apply { fill() }
        val export = old.backups.export()
        assertEquals("json", export.extension)

        val new = newPhone()
        val summary = new.backups.import(old.exportBytes().inputStream())

        assertEquals(old.everything(), new.everything())
        assertEquals("1.2.3", summary.appVersion)
        assertEquals(2, summary.workouts)
        assertEquals(0, summary.missingPhotos)
        assertEquals("Auch ausgeblendete Übungen und andere unsichtbare Zeilen", old.tables(), new.tables())
    }

    private suspend fun Phone.tables() = Json.parseToJsonElement(exportBytes().decodeToString()).jsonObject["tables"]

    @Test
    fun `leere App laesst sich sichern und einspielen`() = runTest {
        val file = newPhone().exportBytes()
        val phone = newPhone().apply { fill() }
        phone.backups.import(file.inputStream())
        assertEquals(newPhone().everything(), phone.everything())
    }

    @Test
    fun `Einspielen ersetzt alles Vorhandene, danach geht es normal weiter`() = runTest {
        val phone = newPhone().apply { fill() }
        val before = phone.everything()
        val file = phone.exportBytes()
        phone.workouts.finish(phone.workouts.observeRunning().first()!!.id, phone.today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant())
        phone.gym.setWall("standard")
        phone.sick.save(io.github.paixent.gymtracker.core.model.SickPeriod(from = phone.today, to = phone.today))

        phone.backups.import(file.inputStream())

        assertEquals(before, phone.everything())
        val plan = phone.plans.save(plan("Neu"))
        assertTrue(plan in phone.plans.observeAll().first())
    }

    @Test
    fun `verkaufte Geraete geben ihre Id auch auf einem neuen Handy nicht weiter`() = runTest {
        val old = newPhone().apply { fill() }
        val sold = (old.gym.buyItem(GymItem.MATTE, date = old.today) as PurchaseResult.Bought).itemId!!
        old.gym.sellItem(sold, old.today)

        val new = newPhone()
        new.backups.import(old.exportBytes().inputStream())
        val state = new.gym.observe().first()
        assertEquals("verkaufte Geräte bleiben weg", state.items.size, new.db.count("gym_items"))

        val next = (new.gym.buyItem(GymItem.MATTE, date = new.today) as PurchaseResult.Bought).itemId!!
        assertTrue("$next wurde schon einmal vergeben", next > sold)
        assertEquals(old.gym.observe().first(), state)
    }

    @Test
    fun `Statistik laedt nach dem Einspielen neu`() = runTest {
        val file = newPhone().apply { fill() }.exportBytes()
        val phone = newPhone()
        val seen = observe(phone.workouts.observeFinished())
        assertEquals(0, seen.next().size)
        phone.backups.import(file.inputStream())
        assertEquals(1, seen.next().size)
    }

    @Test
    fun `Ordner fuer die Sicherung bleibt der des Handys`() = runTest {
        val old = newPhone().apply { settings.update { it.copy(backupFolder = "content://altes-handy") } }
        val file = old.exportBytes()
        assertTrue("altes-handy" !in file.decodeToString())

        val new = newPhone().apply { settings.update { it.copy(backupFolder = "content://neues-handy") } }
        new.backups.import(file.inputStream())
        assertEquals("content://neues-handy", new.settings.settings.first().backupFolder)
    }

    @Test
    fun `eigene Fotos reisen in einer Zip-Datei mit`() = runTest {
        val old = newPhone().apply { fill(withPhoto = true) }
        assertEquals("zip", old.backups.export().extension)

        val new = newPhone().apply { fill(withPhoto = true) }
        val summary = new.backups.import(old.exportBytes().inputStream())

        assertEquals(old.everything(), new.everything())
        assertEquals(0, summary.missingPhotos)
        assertEquals("Fotos der ersetzten Daten sind weg", 1, new.photoDirectory.list()!!.size)
    }

    @Test
    fun `fehlendes Foto verhindert das Einspielen nicht`() = runTest {
        val old = newPhone().apply { fill(withPhoto = true) }
        val json = unzip(old.exportBytes()).getValue("backup.json")

        val new = newPhone()
        assertEquals(1, new.backups.import(json.inputStream()).missingPhotos)
        assertEquals(null, new.exercises.observeAll().first().single { it.isCustom }.photoPath)
        assertEquals(old.plans.observeAll().first(), new.plans.observeAll().first())
    }

    @Test
    fun `Vorschau zeigt den Inhalt und aendert nichts`() = runTest {
        val file = newPhone().apply { fill() }.exportBytes()
        val phone = newPhone()
        val before = phone.everything()
        val summary = phone.backups.inspect(file.inputStream())
        assertEquals("2026-12-24T20:00:00Z", summary.createdAt.toString())
        assertEquals(2, summary.workouts)
        assertEquals(before, phone.everything())
    }

    @Test
    fun `fremde und neuere Dateien werden abgelehnt`() = runTest {
        val phone = newPhone().apply { fill() }
        val file = phone.exportBytes()
        for ((why, content) in mapOf(
            "Leere Datei" to "",
            "Text" to "Einkaufsliste: Milch",
            "Fremdes JSON" to """{"name":"etwas anderes"}""",
            "JSON-Liste" to "[1,2]",
        )) {
            phone.refuses(content.toByteArray(), BackupException.Reason.NOT_A_BACKUP, why)
        }
        phone.refuses(zip("urlaub.jpg" to byteArrayOf(1)), BackupException.Reason.NOT_A_BACKUP, "Fremdes Zip")
        phone.refuses(file.edit { it + ("backupVersion" to JsonPrimitive(2)) }, BackupException.Reason.NEWER_VERSION, "Neuere Sicherung")
        phone.refuses(
            """{"backupVersion":99,"ganz":"anders"}""".toByteArray(),
            BackupException.Reason.NEWER_VERSION,
            "Neuere Sicherung mit anderem Aufbau",
        )
    }

    @Test
    fun `abgeschnittene Dateien werden abgelehnt`() = runTest {
        val phone = newPhone().apply { fill(withPhoto = true) }
        val zip = phone.exportBytes()
        val json = unzip(zip).getValue("backup.json")
        for (part in listOf(2, 3, 10)) {
            phone.refuses(json.copyOf(json.size - json.size / part), BackupException.Reason.DAMAGED, "JSON ohne 1/$part")
            if (part < 10) phone.refuses(zip.copyOf(zip.size - zip.size / part), BackupException.Reason.DAMAGED, "Zip ohne 1/$part")
        }
        val flipped = zip.copyOf().also { it[zip.size / 3] = (it[zip.size / 3] + 1).toByte() }
        phone.refuses(flipped, BackupException.Reason.DAMAGED, "Zip mit gekipptem Byte")
    }

    @Test
    fun `widerspruechliche Inhalte werden abgelehnt`() = runTest {
        val phone = newPhone().apply { fill() }
        val file = phone.exportBytes()

        suspend fun refusesRows(why: String, table: String, change: (List<JsonObject>) -> List<JsonObject>) = phone.refuses(
            file.edit { root ->
                val tables = root.getValue("tables").jsonObject
                val rows = tables.getValue(table).jsonArray.map { it.jsonObject }
                assertTrue("$table ist leer", rows.isNotEmpty())
                root + ("tables" to JsonObject(tables + (table to JsonArray(change(rows)))))
            },
            BackupException.Reason.DAMAGED,
            why,
        )

        fun set(key: String, value: JsonElement): (List<JsonObject>) -> List<JsonObject> =
            { rows -> listOf(JsonObject(rows[0] + (key to value))) + rows.drop(1) }

        refusesRows("Tag ohne Plan", "planDays", set("planId", JsonPrimitive(999)))
        refusesRows("Planübung ohne Tag", "planExercises", set("planDayId", JsonPrimitive(999)))
        refusesRows("Training mit unbekanntem Plantag", "workouts", set("planDayId", JsonPrimitive(999)))
        refusesRows("Übung ohne Training", "workoutEntries", set("workoutId", JsonPrimitive(999)))
        refusesRows("Satz ohne Übung", "workoutSets", set("entryId", JsonPrimitive(999)))
        refusesRows("Häkchen ohne Supplement", "intakeLogs", set("supplementId", JsonPrimitive(999)))
        refusesRows("Verschiebung ohne Supplement", "intakeSnoozes", set("supplementId", JsonPrimitive(999)))
        fun gymState(key: String, vararg values: String): Map<String, JsonElement>.() -> Map<String, JsonElement> =
            { this + (key to (if (values.size == 1) JsonPrimitive(values[0]) else JsonArray(values.map(::JsonPrimitive)))) }
        suspend fun refusesGymState(why: String, change: Map<String, JsonElement>.() -> Map<String, JsonElement>) = phone.refuses(
            file.edit { root ->
                val tables = root.getValue("tables").jsonObject
                root + ("tables" to JsonObject(tables + ("gymState" to JsonObject(tables.getValue("gymState").jsonObject.change()))))
            },
            BackupException.Reason.DAMAGED,
            why,
        )
        refusesGymState("Wand, die einem nicht gehört", gymState("wallId", "beton"))
        refusesGymState("Boden, der einem nicht gehört", gymState("floorId", "estrich"))
        refusesGymState("Doppelte Renovierung", gymState("renovated", "waende", "boden", "waende"))

        refusesRows("Rhythmus mit fremdem Tag", "plans", set("cycle", JsonArray(listOf(JsonPrimitive(999)))))
        refusesRows("Tag aus einem anderen Plan", "plans") { rows ->
            val days = rows.single { it.getValue("name") == JsonPrimitive("Push/Pull") }.getValue("week")
            rows.map { if (it.getValue("name") == JsonPrimitive("Alter Plan")) JsonObject(it + ("week" to days)) else it }
        }
        refusesRows("Woche mit sechs Tagen", "plans", set("week", JsonArray(List(6) { JsonNull })))
        refusesRows("Stelle außerhalb des Wechsels", "plans", set("anchorIndex", JsonPrimitive(-1)))
        refusesRows("Unbekannter Rhythmus", "plans", set("mode", JsonPrimitive("MOND")))
        refusesRows("Training in unbekanntem Gym", "workouts", set("placeId", JsonPrimitive(999)))
        refusesRows("Gym aus der Liste doppelt", "places") { it + JsonObject(it[0] + ("id" to JsonPrimitive(77))) }
        refusesRows("Halber Standort", "places") { rows -> rows.map { JsonObject(it - "lon") } }
        refusesRows("Unmöglicher Breitengrad", "places", set("lat", JsonPrimitive(91)))
        refusesRows("Stufe über der höchsten", "gymItems", set("level", JsonPrimitive(4)))
        val tables = listOf(
            "places", "achievements", "exercises", "plans", "planDays", "planExercises", "workoutSets", "coinEntries", "bodyWeights",
            "intakeLogs", "intakeSnoozes", "gymItems", "weeklyGoals",
        )
        for (table in tables) {
            refusesRows("Doppelte Zeile in $table", table) { it + it[0] }
        }
        refusesRows("Zwei laufende Trainings", "workouts") { rows -> rows.map { JsonObject(it - "endedAt") } }
        refusesRows("Zwei aktive Pläne", "plans") { rows -> rows.map { JsonObject(it + ("active" to JsonPrimitive(true))) } }
        refusesRows("Ende vor Beginn", "workouts", set("endedAt", JsonPrimitive("1999-01-01T00:00:00Z")))
        refusesRows("Kranktage rückwärts", "sickPeriods", set("toDate", JsonPrimitive("1999-01-01")))
        refusesRows("Überlappende Kranktage", "sickPeriods") { it + JsonObject(it[0] + ("id" to JsonPrimitive(77))) }
        refusesRows("Kein Gewicht", "bodyWeights", set("kg", JsonPrimitive(0)))
        refusesRows("Negative Wiederholungen", "workoutSets", set("reps", JsonPrimitive(-1)))
        refusesRows("Negative Zahl an Sätzen im Plan", "planExercises", set("sets", JsonPrimitive(-1)))
        refusesRows("Negative Dauer im Plan", "planExercises", set("seconds", JsonPrimitive(-1)))
        refusesRows("Unbekannte Satzart", "workoutSets", set("kind", JsonPrimitive("QUATSCH")))
        refusesRows("Kein Datum", "coinEntries", set("date", JsonPrimitive("gestern")))
        refusesRows("Text statt Zahl", "gymItems", set("level", JsonPrimitive("hoch")))
        refusesRows("Stufe 9", "gymItems", set("level", JsonPrimitive(9)))
        refusesRows("Foto außerhalb des Ordners", "exercises", set("photoFile", JsonPrimitive("../gym-tracker.db")))
        refusesRows("Mitgelieferte Übung als eigene", "exercises", set("id", JsonPrimitive("squat")))
        refusesRows("Pflichtfeld fehlt", "supplements") { rows -> rows.map { JsonObject(it - "name") } }
        refusesRows("Null im Pflichtfeld", "supplements", set("name", JsonNull))
        phone.refuses(
            file.edit { root -> root + ("tables" to JsonObject(root.getValue("tables").jsonObject - "workouts")) },
            BackupException.Reason.DAMAGED,
            "Tabelle fehlt",
        )
    }

    private fun ByteArray.edit(change: (Map<String, JsonElement>) -> Map<String, JsonElement>): ByteArray =
        JsonObject(change(Json.parseToJsonElement(decodeToString()).jsonObject)).toString().toByteArray()

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> = ZipInputStream(bytes.inputStream()).use { zip ->
        generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() }
    }

    private fun zip(vararg files: Pair<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
    }.toByteArray()
}
