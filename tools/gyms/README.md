# Gym-Liste

27.240 Gyms in Deutschland, Österreich und der Schweiz mit Name und Koordinaten. Die App schlägt daraus das Gym am Standort vor. Sie sucht auf dem Handy, der Standort wird nirgendwohin geschickt.

In der App liegt die Liste gepackt unter `core/data/src/main/assets/gyms/dach.bin` (rund 430 KB). Gelesen wird sie von `BundledGymDirectory`.

## Neu bauen

```sh
python3 build.py gyms-dach.json ../../core/data/src/main/assets/gyms/dach.bin
```

`build.py` braucht nur Python 3 und beschreibt oben den Aufbau der Datei. `gyms-dach.json` ist eine Liste aus `[Breite, Länge, "Name"]` und wird nicht eingecheckt.

Danach die Anzahl in `GymDirectoryTest` anpassen. Ein Gym hat in der App die Id aus Koordinaten und Name. Ändert sich eins davon, hält die App es für ein neues Gym. Gespeicherte Orte und Trainings bleiben, wie sie sind.

## Herkunft und Auswahl

Overture Maps, Thema `places`, Ausgabe `2026-12-16.0` (`s3://overturemaps-us-west-2/release/2026-12-16.0/theme=places/type=place/`).

Gegenüber der Quelle geändert:

- nur Orte mit Adresse in DE, AT oder CH
- nur die Kategorien `gym`, `cycle_studio` und `boot_camp`, dazu `sport_or_fitness_facility` und `fitness_studio`, wenn der Name nach Fitnessstudio klingt
- ohne dauerhaft geschlossene Orte, ohne Orte mit `confidence` unter 0,6 und ohne Namen, die nach Yoga, Tanz, Kampfsport, Physiotherapie, Schulsport und Ähnlichem klingen
- Einträge mit gleichem oder enthaltenem Namen unter 80 m Abstand zusammengefasst
- Koordinaten auf 5 Stellen gerundet, alle übrigen Angaben weggelassen

Trotzdem stehen noch einzelne Orte darin, die kein Gym sind, etwa Hotels mit Fitnessraum.

## Lizenzen

Maßgeblich ist die [Quellenliste von Overture](https://docs.overturemaps.org/attribution/) für das Thema Places.

| Herkunft | Lizenz |
| --- | --- |
| Meta, Microsoft, BrightQuery, Uberall, Krick | [CDLA-Permissive-2.0](https://cdla.dev/permissive-2-0/) |
| Foursquare | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0), [NOTICE](https://opensource.foursquare.com/places-notice-txt/) |
| AllThePlaces | [CC0-1.0](https://creativecommons.org/publicdomain/zero/1.0/deed.de) |

Hinweis zu Foursquare, wie ihn Overture angibt:

> Copyright 2024 Foursquare Labs, Inc. All rights reserved. Available under Apache 2.0. Foursquare data was transformed to the Overture schema. Changed: 2026-03-18.

Für diese App wurden die Daten wie oben beschrieben gefiltert und verändert.

## Text für die Lizenzseite der App

> **Gym-Liste**
>
> Overture Maps Foundation, overturemaps.org, Ausgabe 2026-12-16.0, für diese App gefiltert und verändert.
>
> Enthält Daten von Meta, Microsoft, BrightQuery, Uberall und Krick (CDLA-Permissive-2.0, cdla.dev/permissive-2-0), von Foursquare (Copyright 2024 Foursquare Labs, Inc. All rights reserved. Apache-2.0, apache.org/licenses/LICENSE-2.0, Hinweise unter opensource.foursquare.com/places-notice-txt) und von AllThePlaces (CC0).
