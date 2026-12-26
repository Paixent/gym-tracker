# Bauplan der App

Vorlage ist die klickbare Simulation in [`simulation/`](../simulation/README.md). Denis hat sie am 24.12.2026 freigegeben. Aussehen, Texte, Abstände, Regeln und Bedienung werden genau übernommen. Wo hier nichts steht, gilt die Simulation.

## Regeln für alle Teile

- Alles, was der Nutzer sieht, ist Deutsch: einfache Wörter, ganze Sätze, keine Gedankenstriche. Texte aus der Simulation übernehmen.
- Kein Bild länger als 16 ms: nichts aus Datei oder Datenbank auf dem Hauptthread, Berechnungen über viele Trainings auf `Dispatchers.Default`, Listen mit festen Schlüsseln, Animationen über `graphicsLayer` oder Zeichnen statt neuem Layout, Zustand so tief wie möglich lesen.
- Jede Eingabe wird sofort gespeichert. Nach Drehen, Prozessende und Neustart ist alles noch da.
- Tippflächen mindestens 48 dp. Schrift skaliert mit der Einstellung des Handys, bis 1,3-fach bricht nichts. Jedes Symbol ohne Text hat eine Beschreibung für TalkBack. Ist „Animationen entfernen“ an, fallen Bewegungen weg.
- Rechnen gehört nach `core:model` (reines Kotlin, mit Tests), Speichern nach `core:data`, Anzeigen nach `feature:*`. Ein Feature kennt kein anderes, gewechselt wird über `Navigator`.
- Farben nur über `Gym.colors`, Schrift nur über `Gym.type`, Ecken und Abstände, die vom Stil abhängen, nur über `Gym.shapes`, Bausteine aus `core:ui`. Fehlt ein Baustein, kommt er dorthin.
- Erst der fehlschlagende Test, dann der Code. Bildschirme bekommen Tests mit Robolectric und Bilder mit Roborazzi (`src/test/snapshots/`), die man neben die Simulation legt.
- Keine neue Bibliothek außer den hier genannten.

## Module

| Modul | Inhalt | Vorlage |
| --- | --- | --- |
| `core:model` | Regeln und Datenklassen | `rules.js`, `plans.js`, `achievements.js` |
| `core:data` | Room, DataStore, Sicherung, Gym-Liste | |
| `core:device` | Musik, Standort, Tageswechsel | |
| `core:ui` | Farben, Schrift, Bausteine, Symbole, Wege | `css/`, `ui.js`, `theme.js`, `plates.js`, `chart.js` |
| `core:gymengine` | Raum, Geräte, Männchen, Laufwege, reines Kotlin | `js/gym/` |
| `feature:home` | Heute, ein Tag, Kranktage | `heute.js`, `tag.js` |
| `feature:plan` | Plan, Vorlagen, Rhythmus, Trainingstag | `plan.js` |
| `feature:training` | Training, Zusammenfassung, Pause | `training.js` |
| `feature:exercises` | Übungsliste, Anleitung, eigene Übung | `exercises.js` |
| `feature:stats` | Verlauf, Kraft, Muskeln, Erfolge, Karte | `verlauf.js`, `stats.js`, `erfolge.js`, `orte.js`, `map.js` |
| `feature:supplements` | Supplements und Erinnerungen | `supplements.js` |
| `feature:gym` | Mein Gym, Umbauen, Laden | `views/gym.js` |
| `feature:settings` | Einstellungen, Aussehen, Männchen, Sicherung, Update | `settings.js` |
| `app` | Start, Navigation, Leiste, laufendes Training | `main.js`, `router.js` |

## Verträge

### Pläne (`core:model`, `core:data`)

```kotlin
enum class PlanMode { WECHSEL, WOCHE }
enum class MissedRule { WARTEN, WEITER }
data class Plan(
    val id: Long = 0, val name: String, val days: List<PlanDay> = emptyList(), val active: Boolean = false,
    val mode: PlanMode = PlanMode.WECHSEL, val missed: MissedRule = MissedRule.WARTEN,
    /** Ids der Tage der Reihe nach, null ist Pause. */
    val cycle: List<Long?> = emptyList(),
    /** Montag bis Sonntag, immer sieben Einträge. */
    val week: List<Long?> = List(7) { null },
    /** Am Tag [anchorDate] ist Stelle [anchorIndex] in [cycle] dran. */
    val anchorDate: LocalDate, val anchorIndex: Int = 0,
)
```

- Neue Tage haben eine negative Id, die nur in diesem Plan eindeutig ist. `PlanRepository.save` vergibt echte und ersetzt sie auch in `cycle` und `week`.
- `fun Plan.dueOn(date, today): Due?`, `nextTraining`, `advance(dayId, date)`, `shiftTo(index, today)`, `editCycle`, `removeDay`, `PlanTemplate.entries`, `PlanTemplate.create(today)`, `rhythmText()`, `shortDayName()` rechnen wie `plans.js` und liefern neue Objekte. `nextPlanDay` entfällt.

### Orte

```kotlin
data class Place(val id: Long = 0, val name: String, val lat: Double?, val lon: Double?, val directoryId: String? = null)
data class KnownGym(val directoryId: String, val name: String, val lat: Double, val lon: Double)
```

- `Workout.placeId: Long?`. `PlaceRepository`: `observeAll()`, `save(place)`, `rename`, `delete` (Trainings verlieren nur den Ort).
- `GymDirectory.nearest(lat, lon, withinMeters = 150): List<KnownGym>` liest eine gepackte Datei aus den Assets (Quelle `/mnt/project-files/bau/karte/gyms-dach.json`). Der Standort wird nur beim Tippen auf „Ich bin im Gym“ gelesen und verlässt das Handy nie.
- `visitedPlaces(workouts, places)` liefert je Ort Besuche und letzten Tag.

### Erfolge, Renovierung, Musikanlage

- `Achievement` ist eine feste Liste wie in `achievements.js` mit denselben Ids, Texten, Zielen und Coins. `achievementProgress(AchievementInput): Map<Achievement, Double>`.
- `AchievementRepository`: `observe(): Flow<List<AchievementState>>` (Fortschritt, Tag des Schaffens), `collect(today): List<Achievement>` trägt Neues ein und bucht `erfolg:<id>` mit `CoinReason.ERFOLG`. Einmal Geschafftes bleibt.
- `enum class Renovation` wie `RENOVATIONS`. `GymState.renovated: Set<Renovation>`, `GymRepository.renovate(...)`, `setStyle`. „Modern umbauen“ schaltet `GymStyle.CLEAN` frei.
- `GymItem.MUSIKANLAGE` mit vier Stufen, eigenen Preisen und Namen je Stufe (`nameAt(level)`), `maxLevel` je Gerät.
- `CoinRepository.sync` lässt `ERFOLG` und Renovierungen unberührt.

### Gemeinsamer Stand (`core:data`)

- `DataContainer.finished: StateFlow<List<Workout>?>` ist einmal geladen für alle Bildschirme, null bis zum ersten Laden. Ebenso `exerciseMap`.
- `core:device`: `MusicWatcher.playing: Flow<Boolean>` (`AudioManager.isMusicActive`, `registerAudioPlaybackCallback`, keine Berechtigung), `LocationReader.current(timeout): Location?` (`LocationManagerCompat.getCurrentLocation`, keine Google-Dienste), `DayWatcher.today: StateFlow<LocalDate>` (Mitternacht, Zeitzone, Uhr gestellt).

### Oberfläche (`core:ui`)

- `GymTheme(design) { }`, `Gym.colors`, `Gym.type`, `Gym.shapes`, `LocalData: DataContainer`, `LocalNavigator: Navigator`, `gymViewModel { data -> MyViewModel(data) }`.
- `sealed interface Route : NavKey`, `Navigator.open(route)`, `back()`, `tab(Tab)`, `toast(text)`. Alle Ziele stehen in `core:ui`, damit jedes Feature sie öffnen kann.
- Blätter von unten über `GymSheet(onClose)`.
- Es gibt zwei Stile, Klassisch und Schlicht (`AppStyle`). Bildschirme fragen nie danach. Sie nehmen `Card` und `Panel` für Flächen, `RowList` mit `ListRow`, `PlainRow` oder `ChoiceRow` für Listen, `Modifier.lazyRow(first, last)` für Zeilen einer LazyColumn, `rowLine()` für Trennlinien, `stage()` für Gezeichnetes und `frame()` ohne eigene Ecke für Tasten. Rahmen kommen aus `Gym.colors.edge`, im schlichten Stil ist das kein Rahmen.
- Neue Bildschirme immer in beiden Stilen ansehen (`PlainLightTourTest`, `PlainDarkTourTest`, `PlainSmallTourTest`).

### Gym (`core:gymengine`)

- Reines Kotlin ohne Android. Zeichnet auf `interface Pen` (Vielecke, Linien, Text, Bild), damit es sich am Rechner testen lässt. `feature:gym` liefert den Pen für `android.graphics.Canvas` und backt feste Teile in Bitmaps.
- `GymScene`: `setState`, `setStyle`, `setAccent`, `setLook`, `setTraining`, `setMusic`, `setMode`, `select`, Finger und Zoom wie `view.js`. Bild fertig in höchstens 4 ms auf dem S21 FE.

### Karte

- `org.maplibre.gl:android-sdk:13.8.1` mit Kacheln von OpenFreeMap, eigener Stil in den Farben der App, Nennung immer sichtbar. Ohne Netz bleibt die Liste der Gyms nutzbar.

### Ausdauer und Strava

- Läufe sind `Activity`, keine `Workout`s. Sie stehen im Kalender mit eigenem Zeichen, zählen aber nicht als Besuch und bringen keine Coins.
- Strava kommt über Health Connect (`HealthReader` in `core:device`, `HealthSync` in `app`), weil die Schnittstelle von Strava seit Juni 2026 ein bezahltes Abo verlangt. Gelesen werden die letzten 30 Tage, nur Training, Strecke und Kalorien.
- `newActivities` entscheidet, was neu ist: Strava gewinnt gegen denselben Lauf aus einer anderen App, ein Eintrag von Hand mit gleichem Tag und fast gleicher Strecke bleibt, Gelöschtes kommt nicht wieder.

### Supersätze

- Übungen direkt nacheinander mit derselben `supersetGroup`. Nur über `superset`, `unlink`, `moveEntry` und `removeEntry` ändern, die halten die Gruppen sauber.

## Reihenfolge

1. Kern (Pläne, Erfolge, Renovierung, Orte, Gerätedienste), Gym-Zeichner und `core:ui` mit App-Rahmen gleichzeitig.
2. Bildschirme.
3. Erinnerungen, Updater, Sicherung, erster Start.
4. Prüfung im Emulator, erste Version.
