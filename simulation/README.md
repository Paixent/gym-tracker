# Klickbare Simulation

Vorlage für die Android-Oberfläche: Aussehen, Bedienung, Regeln und das Gym mit dem Männchen, als Webseite ohne Bibliotheken. Alle Daten sind erfunden.

- Starten: im Ordner `simulation` einen lokalen Webserver öffnen, zum Beispiel `python3 -m http.server`, dann `index.html` aufrufen.
- Tests: `node test/durchklicken.cjs 390 844` (braucht Playwright), `node test/ziehen.cjs`, `node test/farben.mjs`, `node test/regeln.mjs`, `node test/tempo.cjs`
- Farben: `js/theme.js` rechnet aus einer Farbe und einem Hintergrund alle anderen aus.
- Gym: `js/gym/`, Hinweise zum Übertragen nach Kotlin in `js/gym/NOTES.md`.

Die Übungszeichnungen in `data/` stammen von Everkinetic (CC BY-SA 4.0), siehe [tools/exercises/README.md](../tools/exercises/README.md).
