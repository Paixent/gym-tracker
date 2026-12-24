# Klickbare Simulation

Vorlage für die Android-Oberfläche: Aussehen, Bedienung, Regeln und das Gym mit dem Männchen, als Webseite ohne Bibliotheken. Alle Daten sind erfunden.

- Starten: im Ordner `simulation` einen lokalen Webserver öffnen, zum Beispiel `python3 -m http.server`, dann `index.html` aufrufen.
- Tests: `node test/durchklicken.cjs 390 844` (braucht Playwright, dritte Angabe wählt Teile, z. B. `plan,gym`), `node test/ziehen.cjs`, `node test/plaene.mjs`, `node test/farben.mjs`, `node test/regeln.mjs`, `node test/tempo.cjs`
- Aufbau: vier Bereiche Heute, Plan, Verlauf und Mein Gym, das Training läuft im Vollbild. Pläne und Rhythmus stehen in `js/plans.js`, Erfolge in `js/achievements.js`, Orte in `js/places.js`, Coins, Laden und Renovierung in `js/rules.js`.
- Musik, Standort und Benachrichtigung löst hier das Simulationsfeld ganz oben aus. In der App kommen sie von Android.
- Farben: `js/theme.js` rechnet aus einer Farbe und einem Hintergrund alle anderen aus.
- Gym: `js/gym/`, Hinweise zum Übertragen nach Kotlin in `js/gym/NOTES.md`.

Die Übungszeichnungen in `data/` stammen von Everkinetic (CC BY-SA 4.0), siehe [tools/exercises/README.md](../tools/exercises/README.md).

Die Beispielkarte `data/karte-berlin.json` enthält Daten von © OpenStreetMap-Mitwirkenden und der Overture Maps Foundation (ODbL). Die Gyms darauf sind erfunden.
