# Gym-Tracker

Android-App zum Mitschreiben beim Training: Sätze, Wiederholungen, Gewicht, Trainingsplan, Statistik, Kranktage, Supplement-Erinnerungen und ein eigenes kleines Gym, das man mit Coins aus echten Gym-Besuchen ausbaut.

- Alle Daten bleiben auf dem Handy. Es gibt kein Konto und keinen Server.
- Neue Versionen erscheinen unter [Releases](../../releases). Die App findet und installiert sie selbst.
- Sprache der App: Deutsch. Ab Android 8.

## Bauen

Benötigt JDK 21 und das Android SDK (Plattform 37.1).

```
./gradlew :app:assembleDebug   # App bauen
./gradlew test                 # Tests
```

## Aufbau

| Modul | Aufgabe |
| --- | --- |
| `app` | Einstieg, Navigation, Benachrichtigungen |
| `core/model` | Datentypen und alle Berechnungen, reines Kotlin |
| `core/data` | Datenbank, Einstellungen, Sicherung, Übungsliste, Gym-Liste |
| `core/device` | Musik, Standort und Tageswechsel vom Handy |
| `core/ui` | Designs, Bausteine der Oberfläche |
| `core/gymengine` | Gym-Ansicht und Männchen als 3D-Körper, reines Kotlin |
| `core/updater` | Updates aus den GitHub-Releases |
| `feature/*` | Die einzelnen Bereiche der App |

## Lizenzen der Übungsdaten

Die Zeichnungen und ein Teil der Anleitungen in `core/data/src/main/assets/` stammen von [Everkinetic](https://github.com/everkinetic/data) (Greg Priday) und stehen, auch in der bearbeiteten Form, unter [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/deed.de). Weitere Übungsdaten: [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (Unlicense). Einzelheiten und Änderungen stehen in [tools/exercises/README.md](tools/exercises/README.md).

## Lizenzen der Gym-Liste

Die Gym-Liste in `core/data/src/main/assets/gyms/` stammt aus [Overture Maps Places](https://docs.overturemaps.org/guides/places/), gefiltert und verändert. Sie enthält Daten von Meta, Microsoft, BrightQuery, Uberall und Krick ([CDLA-Permissive-2.0](https://cdla.dev/permissive-2-0/)), von Foursquare ([Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0), Copyright 2024 Foursquare Labs, Inc.) und von AllThePlaces (CC0). Einzelheiten stehen in [tools/gyms/README.md](tools/gyms/README.md).
