# Übungsbibliothek

Daten und Bilder für die Übungsauswahl der App: 370 Übungen mit deutschen und englischen Namen, Suchbegriffen, Muskeln, kurzer Anleitung und Zeichnungen (weiße Linien, transparenter Grund).

## Was in die App gehört

| Pfad | Inhalt |
| --- | --- |
| `out/exercises.json` | alle Übungen, kompakt, nach `nameDe` sortiert |
| `out/img/<id>_1.webp`, `<id>_2.webp` | Start und Ende, 512 x 512, gleicher Ausschnitt und Maßstab, zum Überblenden |
| `out/thumb/<id>.webp` | Vorschaubild, 160 x 160, etwas kräftigere Linien |

Alle Linien sind reines Weiß mit Alphakanal und lassen sich in der App beliebig einfärben. `images` ist `null`, wenn es keine Zeichnung gibt. `images.end` ist `null`, wenn es nur ein Bild gibt (Ausdauergeräte, Plank).

Dateinamen dürfen in Android-Assets Bindestriche enthalten, in `res/drawable` nicht.

In der App liegen diese Dateien unter `core/data/src/main/assets/`: `exercises.json` und der Ordner `exercises/` mit `img/` und `thumb/`. Nach einem neuen Bau den Inhalt von `out/` dorthin kopieren. Der Ordner `out/` selbst wird nicht eingecheckt.

## Neu bauen

```sh
pip install -r requirements.txt
./quellen_holen.sh            # Everkinetic-Zeichnungen, rund 250 MB, wird nicht eingecheckt
python3 build.py              # alles, etwa 4 Minuten auf 4 Kernen
python3 build.py --nur-daten  # nur exercises.json und quellen.json
python3 build.py ID ID        # nur die Bilder dieser Übungen
python3 check.py              # Prüfung (-v zeigt die Suchtreffer)
python3 kontaktbogen.py       # Bilderbögen zum Ansehen in pruefung/
```

| Datei | Zweck |
| --- | --- |
| `daten/*.txt` | die gepflegten Daten, Aufbau steht oben in `build.py` |
| `bilder.py` | Zeichnung laden, Start und Ende ausrichten, zuschneiden, einfärben |
| `quellen.json` | je Übung: Herkunft des Textes und der verwendeten Zeichnungen |
| `hip_thrust_zeichnen.py` | erzeugt die Hip-Thrust-Zeichnung in `quellen/eigene/` |
| `zeichnen_a.py`, `zeichnen_b.py` | setzen je 36 weitere Zeichnungen aus Everkinetic-Teilen zusammen, Vorlagen je Übung in `@uebung(...)` und als Kommentar im SVG |

Die `id` einer Übung entsteht aus dem englischen Namen. Wer `nameEn` ändert, ändert die `id` und trennt damit gespeicherte Trainings von der Übung.

## Quellen und Lizenzen

**Everkinetic** (Zeichnungen, 251 Texte)
- https://github.com/everkinetic/data, Stand `446bb9a3d0c3beb6b84f7c9d77dfc8af707a2ab6` (20.02.2022)
- Lizenz: Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0), `LICENSE.md` des Projekts, gilt dort für das ganze Repository
- Urheberangabe laut README: "Open data project based on http://everkinetic.com created by Greg Priday." In `package.json` stehen Greg Priday und Frank Paczynski.
- Verwendet aus `dist/svg`, `src/images-ai`, `src/images-png-unknown`, `src/images-svg` und `dist/exercises.json`
- Die Zeichnungen in `src/images-png-unknown` haben im Projekt keine Namen. Sie wurden nach Augenschein zugeordnet.

**free-exercise-db** (102 Texte, keine Bilder)
- https://github.com/yuhonas/free-exercise-db, Stand `a304abf2afcf2d2e89db658431f2a1ae52b5ebf1` (20.12.2026)
- Lizenz: The Unlicense (gemeinfrei)

**Eigene Texte:** 17 Übungen, in `exercises.json` mit `"source": "OWN"`.

**Änderungen an den Zeichnungen:** weiße Flächen und Krümel entfernt, Linien weiß eingefärbt und vereinheitlicht, Start- und Endbild ausgerichtet und zugeschnitten, Reihenfolge an die Anleitung angepasst. Der Hip Thrust ist aus Teilen der Zeichnungen 0026 und 0098 zusammengesetzt und ergänzt. 36 weitere Übungen sind mit `zeichnen_a.py` aus Teilen anderer Zeichnungen zusammengesetzt, Geräte, Kabel und Bänder neu gezeichnet.

**Änderungen an den Texten:** ins Deutsche übersetzt und gekürzt, Muskelgruppen verfeinert, offensichtliche Fehler der Vorlage ausgelassen oder berichtigt.

**Weitergabe:** Alle Bilder in `out/` und die Anleitungen mit `"source": "EVERKINETIC"` sind Bearbeitungen und stehen selbst unter CC BY-SA 4.0. Namensnennung, Lizenzhinweis und Änderungshinweis müssen in der App stehen.

## Text für die Seite „Bildquellen“

> **Übungszeichnungen und Anleitungen**
>
> Die Zeichnungen und ein großer Teil der Anleitungen stammen aus dem Projekt Everkinetic (everkinetic.com) von Greg Priday, veröffentlicht unter github.com/everkinetic/data. Lizenz: Creative Commons Namensnennung – Weitergabe unter gleichen Bedingungen 4.0 International (CC BY-SA 4.0), creativecommons.org/licenses/by-sa/4.0/deed.de
>
> Für diese App wurden die Zeichnungen freigestellt, umgefärbt, zugeschnitten und teils neu zusammengesetzt, die Anleitungen übersetzt und gekürzt. Die bearbeiteten Zeichnungen und Anleitungen stehen ebenfalls unter CC BY-SA 4.0.
>
> Weitere Übungsdaten: free-exercise-db, github.com/yuhonas/free-exercise-db, gemeinfrei (The Unlicense), übersetzt und angepasst.
