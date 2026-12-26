package io.github.paixent.gymtracker.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.ListRow
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SOURCES = listOf(
    "Übungen" to listOf(
        "Die Übungszeichnungen stammen von Everkinetic und stehen unter der Lizenz CC BY-SA. Sie wurden eingefärbt und zugeschnitten. github.com/everkinetic/data",
        "Fehlende Zeichnungen sind für diese App im selben Stil entstanden, zum Teil aus Stücken der Everkinetic-Bilder. Sie stehen unter der Lizenz CC BY-SA 4.0.",
        "Ein Teil der Übungsdaten kommt aus der Free Exercise DB (Unlicense).",
        "Geräte, Räume und Männchen sind eigens für diese App gezeichnet.",
    ),
    "Karte" to listOf(
        "Kartendaten: © OpenStreetMap-Mitwirkende, Lizenz ODbL. openstreetmap.org/copyright",
        "Kartenbilder: OpenFreeMap, © OpenMapTiles. Darstellung: MapLibre Native (BSD-2-Clause).",
    ),
    "Gym-Liste" to listOf(
        "Overture Maps Foundation, overturemaps.org. Mit Daten von Meta, Microsoft, BrightQuery, Uberall und Krick (CDLA-Permissive-2.0), AllThePlaces (CC0) und Foursquare (Apache-2.0).",
        "Copyright 2024 Foursquare Labs, Inc. All rights reserved. Apache License, Version 2.0, beide Texte stehen unten.",
        "Die Liste wurde für diese App auf Gyms in Deutschland, Österreich und der Schweiz gekürzt und umgewandelt.",
    ),
    "Schrift" to listOf(
        "Barlow und Barlow Condensed im klassischen Stil, SIL Open Font License 1.1.",
        "Inter im schlichten Stil, SIL Open Font License 1.1. Für diese App auf die nötigen Zeichen gekürzt.",
    ),
    "Technik" to listOf("Kotlin, Jetpack Compose und die AndroidX-Bibliotheken, Apache License 2.0."),
)

private val TEXTS = listOf("Foursquare Notice" to "foursquare-notice", "Apache License 2.0" to "apache-2.0", "Schrift Barlow" to "Barlow", "Schrift Inter" to "Inter")

@Composable
fun LicensesScreen() = Screen {
    BackHeader("Quellen")
    for ((title, texts) in SOURCES) Section(title) { for (text in texts) Text(text, Modifier.padding(bottom = 10.dp)) }
    Section("Lizenztexte auf Englisch") {
        for ((title, file) in TEXTS) LicenseText(title, file)
    }
}

@Composable
private fun LicenseText(title: String, file: String) {
    val assets = LocalContext.current.assets
    var open by rememberSaveable { mutableStateOf(false) }
    val paragraphs by produceState(emptyList<String>(), open) {
        if (open) value = withContext(Dispatchers.IO) { assets.open("lizenzen/$file.txt").bufferedReader().use { it.readText() }.split("\n\n").map(String::trimEnd) }
    }
    ListRow(title, if (open) "Zuklappen" else "Lesen", onTap = { open = !open })
    if (open) for (paragraph in paragraphs) Muted(paragraph, Modifier.padding(top = 10.dp))
}
