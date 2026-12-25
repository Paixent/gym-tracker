package io.github.paixent.gymtracker

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate

/** Geht mit Beispieldaten durch die echte App und legt von jedem Bildschirm ein Bild ab. */
@RunWith(AndroidJUnit4::class)
open class TourTest {
    protected open val folder = "build/tour"

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GymApp>()
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun start(demo: Boolean) {
        runBlocking {
            if (demo) app.data.fillWithDemo(LocalDate.now())
            app.data.history.filterNotNull().first()
        }
        scenario = ActivityScenario.launch(MainActivity::class.java)
        if (demo) skipNews()
    }

    /** Der Hinweis auf die vielen neuen Erfolge soll auf keinem Bild sein. */
    private fun skipNews() {
        fun news() = compose.onAllNodesWithText("Erfolg: ", substring = true).fetchSemanticsNodes()
        repeat(3) {
            Thread.sleep(300)
            compose.waitUntil(10_000) { news().isEmpty() }
        }
    }

    @After
    fun close() = scenario.close()

    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onAllNodesWithText(text)[0]
        val scrolled = runCatching { node.performScrollTo() }
        if (scrolled.isFailure) compose.waitForIdle()
        node.performClick()
        compose.waitForIdle()
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        Thread.sleep(400)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("$folder/$name.png")
    }

    /** Die Bilder der Szene entstehen erst beim ersten Zeichnen und im Hintergrund. */
    private fun gymPicture(name: String) = repeat(4) {
        picture(name)
        Thread.sleep(700)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
    }

    @Test
    fun `erster Start ohne Daten`() {
        start(demo = false)
        waitFor("Heute")
        picture("00-heute-leer")
        for (tab in listOf("Plan", "Verlauf")) {
            tap(tab)
            picture("00-$tab-leer")
        }
    }

    /** Was Denis am ersten Tag macht: Plan anlegen, Übung eintragen, trainieren, Zusammenfassung ansehen. */
    @Test
    fun `erster Tag`() {
        start(demo = false)
        tap("Plan anlegen")
        tap("Torso / Limbs")
        picture("30-plan-neu")
        tap("Noch leer. Tipp hier und füg Übungen hinzu.")
        waitFor("Übung hinzufügen")
        tap("Übung hinzufügen")
        waitFor("Name, Muskel oder")
        picture("31-uebung-suchen")
        compose.onNode(hasSetTextAction()).performTextInput("latzug")
        waitFor("Latzug zur Brust")
        picture("32-suche")
        tap("Latzug zur Brust")
        compose.waitForIdle()
        picture("33-gewaehlt")
        compose.onNodeWithContentDescription("Zurück").performClick()
        tap("Heute")
        tap("Ich bin im Gym")
        waitFor("Satz 1 abhaken")
        picture("35-erstes-training")
        for (i in 1..3) tap("Satz $i abhaken")
        picture("36-alle-saetze")
        tap("Beenden")
        picture("37-beenden")
        if (compose.onAllNodesWithText("Weiter").fetchSemanticsNodes().isNotEmpty()) compose.onAllNodesWithText("Beenden").onLast().performClick()
        waitFor("Fertig")
        picture("38-zusammenfassung")
        tap("Fertig")
        waitFor("Ansehen")
        picture("39-heute-danach")
    }

    @Test
    fun `Bereiche und Einstellungen`() {
        start(demo = true)
        waitFor("Torso")
        picture("01-heute")
        tap("Plan")
        picture("02-plan")
        tap("Verlauf")
        picture("03-verlauf")
        for ((card, name) in listOf("Kraft" to "kraft", "Muskeln" to "muskeln", "Ausdauer" to "ausdauer", "Körpergewicht" to "gewicht", "Erfolge" to "erfolge", "Meine Gyms" to "gyms")) {
            tap(card)
            picture("03-$name")
            compose.onNodeWithContentDescription("Zurück").performClick()
        }
        tap("Heute")
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        waitFor("Wochenziel")
        picture("04-einstellungen")
        tap("Dein Männchen")
        picture("04-maennchen")
        compose.onNodeWithContentDescription("Zurück").performClick()
        tap("Aussehen")
        picture("05-aussehen")
        tap("Eigene Farbe")
        picture("06-farbmischer")
        tap("Hell")
        picture("07-hell")
        compose.onNodeWithContentDescription("Zurück").performClick()
        tap("Datensicherung")
        picture("08-sicherung")
    }

    @Test
    fun `Ausdauer und alte Trainings`() {
        start(demo = true)
        tap("Verlauf")
        tap("Ausdauer")
        waitFor("Kilometer pro Woche")
        tap("Eintragen")
        picture("40-lauf-eintragen")
        back()
        tap("Strava verbinden")
        waitFor("Gut zu wissen")
        picture("41-strava")
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onNodeWithContentDescription("Zurück").performClick()
        tap("Körpergewicht")
        tap("Eintragen")
        picture("42-gewicht-eintragen")
        back()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onAllNodesWithText("Torso")[0].performScrollTo().performClick()
        waitFor("Training ändern")
        picture("43-tag")
        tap("Training ändern")
        waitFor("Satz ergänzen")
        picture("44-training-aendern")
        compose.onAllNodesWithText("kg ×", substring = true)[0].performClick()
        waitFor("Fertig")
        picture("45-satz-aendern")
    }

    private fun back() {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun `Mein Gym`() {
        start(demo = true)
        tap("Mein Gym")
        waitFor("Laden")
        gymPicture("20-gym")
        val gym = compose.onNodeWithContentDescription("Dein Gym mit", substring = true)
        gym.performTouchInput { pinch(center - Offset(40f, 40f), center - Offset(300f, 400f), center + Offset(40f, 40f), center + Offset(300f, 400f)) }
        gymPicture("20-gym-nah")
        gym.performTouchInput { doubleClick() }
        tap("Laden")
        picture("21-laden")
        for ((page, name) in listOf("Geräte" to "geraete", "Musik" to "musik", "Fläche" to "flaeche", "Wände" to "waende")) {
            tap(page)
            picture("22-laden-$name")
        }
        tap("Geräte")
        compose.onNodeWithContentDescription("Matte für 100 Coins kaufen").performClick()
        waitFor("Verkaufen")
        gymPicture("23-umbauen")
        tap("Verkaufen")
        waitFor("Verkaufen?")
        picture("24-verkaufen")
        tap("Behalten")
        tap("Fertig")
        compose.onNodeWithContentDescription("Coins, Verlauf zeigen", substring = true).performClick()
        picture("25-coins")
    }

    @Test
    fun `Training`() {
        start(demo = true)
        tap("Ich bin im Gym")
        waitFor("Satz")
        picture("10-training")
        compose.onNodeWithContentDescription("Mehr zu dieser Übung").performClick()
        waitFor("Scheiben ausrechnen")
        picture("14-mehr")
        tap("Scheiben ausrechnen")
        picture("15-scheiben")
        back()
        compose.onNodeWithContentDescription("Latzug", substring = true).performClick()
        waitFor("Übernehmen")
        picture("16-steigern")
        compose.onNodeWithContentDescription("Seitheben", substring = true).performScrollTo().performClick()
        waitFor("Supersatz mit")
        picture("17-supersatz")
        compose.onNodeWithContentDescription("Bankdrücken", substring = true).performScrollTo().performClick()
        tap("Satz 1 abhaken")
        picture("11-pause")
        compose.onNodeWithContentDescription("Training kleiner machen").performClick()
        picture("12-training-klein")
        tap("Mein Gym")
        gymPicture("13-gym-training")
    }
}

/** Dasselbe auf einem schmalen Handy mit großer Schrift. */
@Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f)
class SmallTourTest : TourTest() {
    override val folder = "build/tour-klein"
}
