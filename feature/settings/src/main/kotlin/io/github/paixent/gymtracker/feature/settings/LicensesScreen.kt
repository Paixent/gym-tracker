package io.github.paixent.gymtracker.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.paixent.gymtracker.core.ui.BackHeader
import io.github.paixent.gymtracker.core.ui.Screen
import io.github.paixent.gymtracker.core.ui.Section
import io.github.paixent.gymtracker.core.ui.Text

private val SOURCES = listOf(
    "Übungen" to listOf(
        "Die Übungszeichnungen stammen von Everkinetic und stehen unter der Lizenz CC BY-SA. Sie wurden eingefärbt und zugeschnitten. github.com/everkinetic/data",
        "Ein Teil der Übungsdaten kommt aus der Free Exercise DB (Unlicense).",
        "Geräte, Räume und Männchen sind eigens für diese App gezeichnet.",
    ),
    "Karte" to listOf(
        "Kartendaten: © OpenStreetMap-Mitwirkende, Lizenz ODbL. openstreetmap.org/copyright",
        "Kartenbilder: OpenFreeMap, © OpenMapTiles. Darstellung: MapLibre Native (BSD-2-Clause).",
    ),
    "Gym-Liste" to listOf(
        "Overture Maps Foundation, overturemaps.org. Mit Daten von Meta, Microsoft, BrightQuery, Uberall und Krick (CDLA-Permissive-2.0), AllThePlaces (CC0) und Foursquare (Apache-2.0).",
        "Copyright 2024 Foursquare Labs, Inc. All rights reserved. Licensed under the Apache License, Version 2.0, apache.org/licenses/LICENSE-2.0. Hinweise: opensource.foursquare.com/places-notice-txt",
        "Die Liste wurde für diese App auf Gyms in Deutschland, Österreich und der Schweiz gekürzt und umgewandelt.",
    ),
    "Schrift" to listOf("Barlow und Barlow Condensed, SIL Open Font License 1.1."),
    "Technik" to listOf("Kotlin, Jetpack Compose und die AndroidX-Bibliotheken, Apache License 2.0."),
)

@Composable
fun LicensesScreen() = Screen {
    BackHeader("Quellen")
    for ((title, texts) in SOURCES) Section(title) { for (text in texts) Text(text, Modifier.padding(bottom = 10.dp)) }
}
