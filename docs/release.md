# Neue Version herausgeben

## Einmalig: der Schlüssel

Jede Version ist mit demselben Schlüssel unterschrieben. Android nimmt Updates nur an, wenn die Unterschrift gleich bleibt. **Geht der Schlüssel verloren, gibt es keine Updates mehr**, und die App muss gelöscht und neu installiert werden. Er kommt deshalb nie ins Repo (`.gitignore` schließt `*.keystore` und `*.jks` aus), sondern an zwei sichere Orte: zu GitHub und in deinen Passwortmanager.

1. Schlüssel auf dem eigenen Rechner erzeugen, außerhalb des Repos. `keytool` gehört zum JDK und fragt nach dem Passwort:

   ```
   keytool -genkeypair -keystore gym-tracker.keystore -storetype PKCS12 -alias gym-tracker -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Gym-Tracker"
   ```

2. Datei als Text ausgeben: `base64 -w0 gym-tracker.keystore` (macOS: `base64 -i gym-tracker.keystore`, Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("gym-tracker.keystore"))`).
3. Bei GitHub unter **Settings > Secrets and variables > Actions > Secrets** anlegen:

   | Secret | Inhalt |
   | --- | --- |
   | `GYM_KEYSTORE_BASE64` | der Text aus Schritt 2 |
   | `GYM_KEYSTORE_PASSWORD` | das Passwort |
   | `GYM_KEY_ALIAS` | `gym-tracker` |
   | `GYM_KEY_PASSWORD` | dasselbe Passwort, bei PKCS12 gibt es nur eins |

4. Fingerabdruck anzeigen: `keytool -list -v -keystore gym-tracker.keystore`. Die Zeile hinter `SHA256:` kommt auf derselben Seite unter **Variables** als `GYM_CERT_SHA256` hinein. Danach bricht jeder Release ab, der mit einem falschen Schlüssel gebaut wurde.
5. `gym-tracker.keystore` und Passwort im Passwortmanager ablegen und die Datei vom Rechner löschen.

## Jede Version

1. `version.txt` erhöhen, zum Beispiel auf `1.2.0`. Jede Stelle geht bis 999.
2. In `CHANGELOG.md` oben einen Abschnitt `## 1.2.0` schreiben. Er erscheint in der App als „Das ist neu“.
3. Beides nach `main` bringen und warten, bis **Prüfen** grün ist. Vor größeren Änderungen an den Daten auch **App im Emulator** von Hand starten (Reiter Actions).
4. Unter **Actions > Release > Run workflow** starten, der Tag entsteht dabei aus `version.txt`. Oder den Tag selbst setzen: `git tag v1.2.0 && git push origin v1.2.0`

Der Ablauf **Release** testet, baut, prüft die Unterschrift und veröffentlicht `gym-tracker-1.2.0.apk`. Passt etwas nicht zusammen, bricht er vorher mit einer Meldung ab. Die App findet die Version spätestens am nächsten Tag oder sofort über „Suchen“.

Ist eine Version kaputt, nicht den alten Release ändern, sondern eine höhere Nummer herausgeben. Android installiert keine älteren Versionen über neuere.
