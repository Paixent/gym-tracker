package io.github.paixent.gymtracker

import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppStyle
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Geht mit Beispieldaten durch die echte App und legt von jedem Bildschirm ein Bild ab. */
@RunWith(AndroidJUnit4::class)
open class TourTest {
    protected open val folder = "build/tour"
    protected open val design = AppDesign()

    /** Fertiges Design auf hellem Grund im selben Stil. */
    protected open val light = "Hell"

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GymApp>()
    private lateinit var scenario: ActivityScenario<MainActivity>

    private fun start(demo: Boolean) {
        runBlocking {
            app.data.settings.update { it.copy(design = design) }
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

    /** Tippt auf ein Symbol, auch wenn die Seite gerade weiter unten steht. */
    private fun press(description: String) {
        val node = compose.onNodeWithContentDescription(description)
        repeat(4) {
            if (!node.isDisplayed()) compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeDown() }
            compose.waitForIdle()
        }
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
        press("Zurück")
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
        for ((card, name) in listOf("Kraft" to "kraft", "Muskeln" to "muskeln", "Läufe und Radtouren" to "ausdauer", "Körpergewicht" to "gewicht", "Erfolge" to "erfolge", "Meine Gyms" to "gyms")) {
            tap(card)
            picture("03-$name")
            press("Zurück")
        }
        tap("Heute")
        press("Einstellungen")
        waitFor("Wochenziel")
        picture("04-einstellungen")
        tap("Dein Männchen")
        picture("04-maennchen")
        press("Zurück")
        tap("Aussehen")
        picture("05-aussehen")
        tap("Eigene Farbe")
        picture("06-farbmischer")
        tap(light)
        picture("07-hell")
        press("Zurück")
        tap("Datensicherung")
        picture("08-sicherung")
    }

    @Test
    fun `Ausdauer und alte Trainings`() {
        start(demo = true)
        tap("Verlauf")
        tap("Läufe und Radtouren")
        waitFor("Kilometer pro Woche")
        tap("Eintragen")
        picture("60-lauf-eintragen")
        back()
        tap("Strava verbinden")
        waitFor("Gut zu wissen")
        picture("61-strava")
        back()
        waitFor("Kilometer pro Woche")
        back()
        tap("Körpergewicht")
        tap("Eintragen")
        picture("62-gewicht-eintragen")
        back()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.onAllNodesWithText("Torso")[0].performScrollTo().performClick()
        waitFor("Training ändern")
        picture("63-tag")
        tap("Training ändern")
        waitFor("Satz ergänzen")
        picture("64-training-aendern")
        compose.onAllNodesWithText(" × ", substring = true)[0].performClick()
        waitFor("Fertig")
        picture("65-satz-aendern")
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
    fun `Listen und Blätter`() {
        start(demo = true)
        waitFor("Torso")
        tap("Anderer Tag")
        picture("40-anderer-tag")
        press("Schließen")
        tap("Krank")
        picture("41-krank")
        press("Schließen")
        tap("Supplements")
        waitFor("Hinzufügen")
        picture("42-supplements")
        compose.onNodeWithContentDescription("Kreatin bearbeiten").performClick()
        picture("43-supplement")
        press("Schließen")
        press("Zurück")
        tap("Plan")
        tap("Rhythmus")
        waitFor("Im Wechsel")
        picture("44-rhythmus")
        press("Zurück")
        compose.waitForIdle()
        compose.onAllNodesWithText("Torso").onLast().performClick()
        waitFor("Trainingstag")
        picture("45-trainingstag")
        compose.onNodeWithContentDescription("Bankdrücken einstellen").performScrollTo().performClick()
        picture("46-uebung-im-plan")
        press("Schließen")
        press("Zurück")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Alle Übungen").performClick()
        waitFor("Name, Muskel oder")
        picture("47-uebungen")
        compose.onNode(hasSetTextAction()).performTextInput("bankdrücken")
        tap("Bankdrücken")
        waitFor("So geht es")
        picture("48-anleitung")
        press("Schließen")
        press("Zurück")
        tap("Verlauf")
        tap("Limbs")
        waitFor("kg bewegt")
        picture("49-tag")
        press("Schließen")
        tap("Heute")
        press("Einstellungen")
        tap("Quellen")
        picture("50-quellen")
    }

    @Test
    fun `Blätter im Training`() {
        start(demo = true)
        tap("Ich bin im Gym")
        waitFor("Satz")
        compose.onNodeWithContentDescription("Mehr zu dieser Übung").performClick()
        picture("51-mehr")
        tap("Reihenfolge ändern")
        picture("52-reihenfolge")
        press("Schließen")
        compose.onAllNodesWithContentDescription("direkt eingeben", substring = true)[0].performClick()
        picture("53-zahl")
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

/** Dasselbe im schlichten Stil. */
class PlainLightTourTest : TourTest() {
    override val folder = "build/tour-schlicht-hell"
    override val design = AppDesign(0x3E8E4E, AppBackground.HELL, AppStyle.SCHLICHT)
    override val light = "Wolke"
}

class PlainDarkTourTest : TourTest() {
    override val folder = "build/tour-schlicht-dunkel"
    override val design = AppDesign(0x3E8E4E, AppBackground.DUNKEL, AppStyle.SCHLICHT)
    override val light = "Papier"
}

@Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f)
class PlainSmallTourTest : TourTest() {
    override val folder = "build/tour-schlicht-klein"
    override val design = AppDesign(0x2F74D0, AppBackground.HELL, AppStyle.SCHLICHT)
    override val light = "Papier"
}

/** Dasselbe auf einem schmalen Handy mit großer Schrift. */
@Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f)
class SmallTourTest : TourTest() {
    override val folder = "build/tour-klein"
}
