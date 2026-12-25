package io.github.paixent.gymtracker.core.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.paixent.gymtracker.core.model.AppBackground
import io.github.paixent.gymtracker.core.model.AppDesign
import io.github.paixent.gymtracker.core.model.AppStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BausteineTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun gallery(design: AppDesign) {
        val navigator = Navigator()
        compose.setContent {
            GymTheme(design) {
                CompositionLocalProvider(LocalNavigator provides navigator) {
                    Screen(Modifier.fillMaxSize().background(Gym.colors.bg)) {
                        TabHeader("Mittwoch") { IconButton(GymIcon.ZAHNRAD, "Einstellungen", {}, size = 26.dp) }
                        Card {
                            Muted("Torso Limbs Pause")
                            Text("Torso", style = Gym.type.hero)
                            Muted("6 Übungen, 18 Sätze, etwa 55 Minuten", style = Gym.type.body)
                            GymButton("Ich bin im Gym", {}, Modifier.padding(top = 14.dp), accent = true, size = ButtonSize.MAIN)
                            GymButton("Ansehen", {}, Modifier.padding(top = 8.dp), icon = GymIcon.PLUS)
                        }
                        Section("Supplements") {
                            RowList {
                                ListRow("Kreatin", "5 g um 8:00", trailing = { CheckButton(true, "Kreatin genommen", {}) })
                                ListRow("Magnesium", "2 Kapseln um 21:00", trailing = { CheckButton(false, "Magnesium genommen", {}) })
                                ListRow("Alle Übungen", "Suchen, mit Bildern", onTap = {})
                                ListRow("Sätze", trailing = { Stepper("3", "Sätze", {}) })
                                ListRow("Ton", trailing = { Toggle(true, "Ton", {}); Toggle(false, "Ton", {}) })
                            }
                        }
                        Segmented(listOf(1 to "Im Wechsel", 2 to "Feste Wochentage"), 1, {}, Modifier.padding(top = 16.dp))
                        Chips(listOf("a" to "Alle", "b" to "Brust", "c" to "Rücken", "d" to "Schultern", "e" to "Arme"), "a", {})
                        GymField("", {}, "Notiz, freiwillig", placeholder = "zum Beispiel Erkältung")
                        Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(4.dp)) { Plate.entries.forEach { PlateCell(it) } }
                        GoalBar(2, 3)
                    }
                }
            }
        }
    }

    @Test
    fun `Bausteine in Moosgrün`() {
        gallery(AppDesign())
        compose.onRoot().captureRoboImage("src/test/snapshots/bausteine-dunkel.png")
    }

    @Test
    fun `Bausteine hell und in Rot`() {
        gallery(AppDesign(0x572018, AppBackground.HELL))
        compose.onRoot().captureRoboImage("src/test/snapshots/bausteine-hell-rot.png")
    }

    @Test
    fun `Bausteine schlicht und hell`() {
        gallery(AppDesign(0x2F6FD0, AppBackground.HELL, AppStyle.SCHLICHT))
        compose.onRoot().captureRoboImage("src/test/snapshots/bausteine-schlicht-hell.png")
    }

    @Test
    fun `Bausteine schlicht in Moosgrün auf Schwarz`() {
        gallery(AppDesign(background = AppBackground.SCHWARZ, style = AppStyle.SCHLICHT))
        compose.onRoot().captureRoboImage("src/test/snapshots/bausteine-schlicht-schwarz.png")
    }

    @Test
    fun `Blatt öffnet, meldet Schließen und verschwindet`() {
        var open by mutableStateOf(true)
        compose.setContent {
            GymTheme {
                SheetHost(Modifier.background(Gym.colors.bg)) {
                    Text("Darunter")
                    if (open) GymSheet({ open = false }, "Krank", "Deine Serie pausiert, du verlierst nichts.", foot = { GymButton("Speichern", {}, accent = true) }) {
                        RowList { repeat(4) { ListRow("Zeile $it", "darunter") } }
                    }
                }
            }
        }
        compose.onNodeWithText("Zeile 1").assertExists()
        compose.onNodeWithText("Darunter").assertDoesNotExist()
        compose.onRoot().captureRoboImage("src/test/snapshots/blatt.png")
        compose.onNodeWithContentDescription("Schließen").performClick()
        compose.waitForIdle()
        assertEquals(false, open)
        compose.onNodeWithText("Zeile 1").assertDoesNotExist()
        compose.onNodeWithText("Darunter").assertExists()
    }

    @Test
    fun `Zurück schließt das Blatt`() {
        var open by mutableStateOf(true)
        compose.setContent { GymTheme { SheetHost { if (open) GymSheet({ open = false }, "Blatt") { Text("Inhalt") } } } }
        compose.waitForIdle()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(false, open)
    }

    @Test
    fun `Plus zählt beim Halten weiter und beim Tippen genau eins`() {
        var count by mutableIntStateOf(0)
        compose.setContent { GymTheme { Stepper("$count", "Sätze", { count += it }) } }
        compose.onNodeWithContentDescription("Sätze mehr").performClick()
        assertEquals(1, count)
        compose.onNodeWithContentDescription("Sätze mehr").performTouchInput { down(center); advanceEventTime(1500); up() }
        compose.waitForIdle()
        assertTrue("$count", count in 6..25)
        val held = count
        compose.onNodeWithContentDescription("Sätze weniger").performClick()
        assertEquals(held - 1, count)
    }

    @Test
    fun `Häkchen, Schalter und Auswahl melden ihren Zustand`() {
        var checked by mutableStateOf(false)
        var on by mutableStateOf(true)
        var chosen by mutableIntStateOf(1)
        compose.setContent {
            GymTheme {
                Row {
                    CheckButton(checked, "Satz 1 geschafft", { checked = it })
                    Toggle(on, "Ton", { on = it })
                    Segmented(listOf(1 to "Eins", 2 to "Zwei"), chosen, { chosen = it })
                }
            }
        }
        compose.onNodeWithContentDescription("Satz 1 geschafft").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithContentDescription("Ton").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithText("Zwei").performClick().assertIsSelected()
        assertEquals(2, chosen)
    }

    @Test
    fun `Feld behält beim Tippen den eigenen Stand`() {
        val seen = mutableListOf<String>()
        compose.setContent { GymTheme { GymField("", { seen += it }, "Name", maxLength = 5) } }
        compose.onNode(hasSetTextAction()).performTextInput("Torso")
        compose.onNode(hasSetTextAction()).performTextInput("x")
        compose.waitForIdle()
        assertEquals("Torso", seen.last())
        compose.onNodeWithText("Torso").assertExists()
    }
}
