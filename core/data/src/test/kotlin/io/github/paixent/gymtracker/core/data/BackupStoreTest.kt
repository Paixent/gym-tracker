package io.github.paixent.gymtracker.core.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.paixent.gymtracker.core.data.backup.BackupFolder
import io.github.paixent.gymtracker.core.data.backup.BackupFolder.Document
import io.github.paixent.gymtracker.core.data.backup.RotatingBackups
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/** Ablauf im Ordner: Namen, zehn Dateien, und dass ein Abbruch an jeder Stelle nie eine alte Sicherung kostet. */
@RunWith(AndroidJUnit4::class)
class BackupStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()
    private lateinit var phone: Phone
    private val directory by lazy { temporary.newFolder("sicherung") }

    @Before
    fun openPhone() {
        phone = Phone(ApplicationProvider.getApplicationContext<Application>(), temporary.newFolder())
    }

    @After
    fun closePhone() = runBlocking { phone.close() }

    /** Die App wird beendet, also läuft auch kein Aufräumen mehr. */
    private class Killed : Error("App beendet")

    /** Ordner auf der Platte, der nach [stepsUntilKill] Schritten alles abbricht. */
    private class DiskFolder(private val directory: File, var stepsUntilKill: Int = Int.MAX_VALUE) : BackupFolder {
        var steps = 0

        private fun step() {
            if (steps >= stepsUntilKill) throw Killed()
            steps++
        }

        override fun list(): List<Document> = directory.listFiles()!!.map { DiskDocument(it) }

        override fun create(name: String): Document {
            step()
            return DiskDocument(File(directory, name).apply { check(createNewFile()) })
        }

        private inner class DiskDocument(private val file: File) : Document {
            override val name = file.name
            override val uri: android.net.Uri = android.net.Uri.fromFile(file)
            override val size = file.length()

            override fun open(): InputStream = file.inputStream()

            override suspend fun write(content: suspend (OutputStream) -> Unit) {
                step()
                file.outputStream().use { output ->
                    content(object : OutputStream() {
                        override fun write(b: Int) = output.write(b)

                        override fun write(b: ByteArray, off: Int, len: Int) {
                            // Halb geschriebene Datei, falls hier Schluss ist.
                            output.write(b, off, len / 2)
                            step()
                            output.write(b, off + len / 2, len - len / 2)
                        }
                    })
                }
            }

            override fun rename(name: String) {
                step()
                val target = File(file.parentFile, name)
                check(!target.exists()) { "$name gibt es schon" }
                check(file.renameTo(target))
            }

            override fun delete() {
                step()
                check(file.delete())
            }
        }
    }

    private fun day(day: Int) = LocalDate.of(2026, 12, day)

    private fun names() = directory.list()!!.sorted()

    @Test
    fun `Datei heisst nach dem Tag und laesst sich einspielen`() = runTest {
        phone.fill()
        val expected = phone.everything()

        val written = RotatingBackups(DiskFolder(directory), phone.backups).write(day(24))

        assertEquals(listOf("gym-tracker-2026-12-24.json"), names())
        assertEquals(day(24), written.date)
        val other = Phone(ApplicationProvider.getApplicationContext<Application>(), temporary.newFolder())
        other.backups.import(File(directory, written.name).inputStream())
        assertEquals(expected, other.everything())
        other.close()
    }

    @Test
    fun `zweite Sicherung am selben Tag ersetzt die erste, auch wenn ein Foto dazukam`() = runTest {
        val backups = RotatingBackups(DiskFolder(directory), phone.backups)
        backups.write(day(24))
        phone.fill(withPhoto = true)
        backups.write(day(24))
        assertEquals(listOf("gym-tracker-2026-12-24.zip"), names())
        assertEquals(2, phone.backups.inspect(File(directory, names().single()).inputStream()).workouts)
    }

    @Test
    fun `nur die letzten zehn bleiben, fremde Dateien werden nie angefasst`() = runTest {
        val foreign = listOf("gym-tracker-2020-01-01 (1).json", "urlaub.jpg", "gym-tracker-notizen.json")
        foreign.forEach { File(directory, it).writeText("fremd") }
        val folder = DiskFolder(directory)
        for (day in 1..13) RotatingBackups(folder, phone.backups).write(day(day))

        assertEquals((4..13).map { "gym-tracker-2026-12-%02d.json".format(it) }.plus(foreign).sorted(), names())
        assertEquals((13 downTo 4).map(::day), RotatingBackups(folder, phone.backups).list().map { it.date })
    }

    @Test
    fun `Abbruch an jeder Stelle laesst immer eine gueltige Sicherung jedes Tages uebrig`() = runTest {
        phone.fill()
        val total = run {
            val folder = DiskFolder(directory)
            RotatingBackups(folder, phone.backups).write(day(23))
            RotatingBackups(folder, phone.backups).write(day(24))
            folder.steps = 0
            RotatingBackups(folder, phone.backups).write(day(24))
            folder.steps
        }
        assertTrue("Ablauf hat nur $total Schritte", total >= 6)

        for (kill in 0 until total) {
            directory.listFiles()!!.forEach { it.delete() }
            RotatingBackups(DiskFolder(directory), phone.backups).write(day(23))
            RotatingBackups(DiskFolder(directory), phone.backups).write(day(24))
            val yesterday = File(directory, "gym-tracker-2026-12-23.json").readBytes()
            try {
                RotatingBackups(DiskFolder(directory, stepsUntilKill = kill), phone.backups).write(day(24))
                fail("Abbruch bei Schritt $kill fand nicht statt")
            } catch (_: Killed) {
            }

            val afterRestart = RotatingBackups(DiskFolder(directory), phone.backups).list()

            assertEquals("Abbruch bei Schritt $kill", listOf(day(24), day(23)), afterRestart.map { it.date })
            assertEquals(2, phone.backups.inspect(File(directory, afterRestart[0].name).inputStream()).workouts)
            assertArrayEquals(yesterday, File(directory, "gym-tracker-2026-12-23.json").readBytes())
            RotatingBackups(DiskFolder(directory), phone.backups).write(day(24))
            assertEquals("Reste nach Schritt $kill", listOf("gym-tracker-2026-12-23.json", "gym-tracker-2026-12-24.json"), names())
        }
    }

    @Test
    fun `Schreibfehler laesst die alte Sicherung stehen und raeumt auf`() = runTest {
        RotatingBackups(DiskFolder(directory), phone.backups).write(day(24))
        val before = File(directory, "gym-tracker-2026-12-24.json").readBytes()
        val full = object : BackupFolder {
            private val real = DiskFolder(directory)
            override fun list() = real.list()
            override fun create(name: String): Document = object : Document by real.create(name) {
                override suspend fun write(content: suspend (OutputStream) -> Unit) = throw IOException("Speicher voll")
            }
        }
        try {
            RotatingBackups(full, phone.backups).write(day(24))
            fail("Fehler wurde verschluckt")
        } catch (e: BackupException) {
            assertEquals(BackupException.Reason.FOLDER_NOT_WRITABLE, e.reason)
        }
        assertEquals(listOf("gym-tracker-2026-12-24.json"), names())
        assertArrayEquals(before, File(directory, "gym-tracker-2026-12-24.json").readBytes())
    }

    @Test
    fun `unvollstaendig angekommene Datei ersetzt keine alte`() = runTest {
        RotatingBackups(DiskFolder(directory), phone.backups).write(day(24))
        val before = File(directory, "gym-tracker-2026-12-24.json").readBytes()
        val lossy = object : BackupFolder {
            private val real = DiskFolder(directory)
            override fun list() = real.list()
            override fun create(name: String): Document = object : Document by real.create(name) {
                override suspend fun write(content: suspend (OutputStream) -> Unit) = File(directory, name).writeText("{\"backupVer")
            }
        }
        try {
            RotatingBackups(lossy, phone.backups).write(day(24))
            fail("Kaputte Datei wurde übernommen")
        } catch (e: BackupException) {
            assertEquals(BackupException.Reason.FOLDER_NOT_WRITABLE, e.reason)
        }
        assertArrayEquals(before, File(directory, "gym-tracker-2026-12-24.json").readBytes())
    }
}
