package io.github.paixent.gymtracker.core.data

import io.github.paixent.gymtracker.core.data.repository.DataStoreSettingsRepository
import io.github.paixent.gymtracker.core.data.repository.RoomWeeklyGoalRepository
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppSettings
import io.github.paixent.gymtracker.core.model.AppStyle
import io.github.paixent.gymtracker.core.model.FigureBody
import io.github.paixent.gymtracker.core.model.FigureLook
import io.github.paixent.gymtracker.core.model.GoalChange
import io.github.paixent.gymtracker.core.model.GymStyle
import io.github.paixent.gymtracker.core.model.TrouserLength
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate

class SettingsRepositoryTest : DatabaseTest() {
    private val today = LocalDate.of(2026, 12, 24)
    private val files by lazy { folder.newFolder("files") }
    private var job = Job()
    private val settings by lazy { create() }

    private fun create() = DataStoreSettingsRepository(files, lazyOf(RoomWeeklyGoalRepository(db)), CoroutineScope(Dispatchers.IO + job)) { today }

    /** Wie ein Neustart der App: DataStore erlaubt pro Datei nur eine offene Instanz. */
    private suspend fun restarted(): DataStoreSettingsRepository {
        job.cancelAndJoin()
        job = Job()
        return create()
    }

    @After
    fun stop() = runBlocking { job.cancelAndJoin() }

    private val everythingChanged = AppSettings(
        design = AppDesign(0xB3261E, AppBackground.HELL, AppStyle.SCHLICHT),
        gymStyle = GymStyle.CLEAN,
        figure = FigureLook(FigureBody.FRAU, 0xFFFFFF, TrouserLength.KURZ, 0x000000),
        weeklyGoal = 5,
        setupDone = true,
        restReminder = false,
        supplementReminders = false,
        backupFolder = "content://ordner/baum",
        updateCheckEnabled = false,
        showFrameMeter = true,
        musicInGym = false,
        locateGym = false,
    )

    @Test
    fun `ohne Datei gelten die Voreinstellungen`() = runTest {
        assertEquals(AppSettings(), settings.settings.first())
        assertEquals(AppDesign(), settings.startDesign())
    }

    @Test
    fun `alle Einstellungen ueberstehen einen Neustart`() = runTest {
        settings.update { everythingChanged }
        assertEquals(everythingChanged, restarted().settings.first())
    }

    @Test
    fun `gleichzeitige Aenderungen gehen nicht verloren`() = runTest {
        withContext(Dispatchers.IO) {
            listOf(
                async { settings.update { it.copy(setupDone = true) } },
                async { settings.update { it.copy(restReminder = false) } },
                async { settings.update { it.copy(gymStyle = GymStyle.CLEAN) } },
            ).awaitAll()
        }
        assertEquals(AppSettings(setupDone = true, restReminder = false, gymStyle = GymStyle.CLEAN), settings.settings.first())
    }

    @Test
    fun `Aenderungen kommen beim Beobachter an`() = runTest {
        val seen = observe(settings.settings)
        assertEquals(AppSettings(), seen.next())
        settings.update { it.copy(setupDone = true) }
        assertEquals(AppSettings(setupDone = true), seen.next())
    }

    @Test
    fun `unlesbare Datei fuehrt zu Voreinstellungen und laesst sich wieder beschreiben`() = runTest {
        settings.update { everythingChanged }
        job.cancelAndJoin()
        for (file in files.walk().filter { it.isFile }) file.writeBytes(byteArrayOf(1, 2, 3, 0, 99))

        val restarted = restarted()

        assertEquals(AppDesign(), restarted.startDesign())
        assertEquals(AppSettings(), restarted.settings.first())
        restarted.update { it.copy(weeklyGoal = 4) }
        assertEquals(4, restarted().settings.first().weeklyGoal)
    }

    @Test
    fun `ein unbekannter Wert verdirbt nicht die uebrigen Einstellungen`() {
        val text = """
            {"weeklyGoal":5,"setupDone":"vielleicht","gymStyle":"UNTERWASSER","neuesFeld":1,"backupFolder":"content://x",
             "design":{"color":255,"background":"NEON"},"figure":{"body":"FRAU","trousers":7}}
        """.trimIndent()
        assertEquals(
            AppSettings(weeklyGoal = 5, backupFolder = "content://x", design = AppDesign(color = 255), figure = FigureLook(FigureBody.FRAU)),
            decodeSettings(text),
        )
        assertEquals(AppSettings(), decodeSettings("kein json"))
        assertEquals(AppSettings(), decodeSettings("[]"))
    }

    @Test
    fun `Aussehen ist nach einem Neustart sofort da`() = runTest {
        settings.update { it.copy(design = AppDesign(0x0000AB, AppBackground.SCHWARZ)) }
        assertEquals(AppDesign(0x0000AB, AppBackground.SCHWARZ), settings.startDesign())
        assertEquals(AppDesign(0x0000AB, AppBackground.SCHWARZ), restarted().startDesign())
    }

    @Test
    fun `der Stil ist nach einem Neustart sofort da`() = runTest {
        val design = AppDesign(0x0000AB, AppBackground.HELL, AppStyle.SCHLICHT)
        settings.update { it.copy(design = design) }
        assertEquals(design, restarted().startDesign())
    }

    @Test
    fun `die Kopie von früher ohne Stil bleibt lesbar`() {
        File(files, "start-design").writeText("0000AB SCHWARZ")
        assertEquals(AppDesign(0x0000AB, AppBackground.SCHWARZ, AppStyle.KLASSISCH), settings.startDesign())
        File(files, "start-design").writeText("0000AB SCHWARZ BAROCK")
        assertEquals(AppDesign(0x0000AB, AppBackground.SCHWARZ), settings.startDesign())
    }

    @Test
    fun `Einstellungen von früher ohne Stil bleiben klassisch`() {
        assertEquals(
            AppSettings(design = AppDesign(0x0000AB, AppBackground.HELL, AppStyle.KLASSISCH)),
            decodeSettings("""{"design":{"color":171,"background":"HELL"}}"""),
        )
        assertEquals(
            AppSettings(design = AppDesign(0x0000AB, AppBackground.HELL)),
            decodeSettings("""{"design":{"color":171,"background":"HELL","style":"BAROCK"}}"""),
        )
    }

    @Test
    fun `fehlende Kopie des Aussehens wird beim Lesen nachgeholt`() = runTest {
        settings.update { it.copy(design = AppDesign(0x0000AB, AppBackground.SCHWARZ)) }
        File(files, "start-design").delete()

        val restarted = restarted()
        assertEquals(AppDesign(), restarted.startDesign())
        restarted.settings.first()
        assertEquals(AppDesign(0x0000AB, AppBackground.SCHWARZ), restarted().startDesign())
    }

    @Test
    fun `neues Wochenziel wird mit seiner Woche festgehalten`() = runTest {
        settings.update { it.copy(setupDone = true) }
        assertEquals(emptyList<GoalChange>(), RoomWeeklyGoalRepository(db).observeAll().first())

        settings.update { it.copy(weeklyGoal = 4) }

        val history = RoomWeeklyGoalRepository(db).observeAll().first()
        assertEquals(listOf(3, 4), history.map { it.goal })
        assertEquals(LocalDate.of(2026, 12, 21), history.last().date)
    }
}
