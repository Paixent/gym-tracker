#!/usr/bin/env bash
# Installiert die alte Version, legt eine Datei in ihren Daten ab, spielt die neue darüber und prüft, dass die Datei
# noch da ist und die App beide Male läuft. Aufruf: emulator-update.sh <alte APK> <neue APK> <Ordner für Ergebnisse>
set -euo pipefail

old=$1
new=$2
results=$3
package=io.github.paixent.gymtracker
marker=/data/data/$package/files/update-test
mkdir -p "$results"
trap 'adb logcat -d > "$results/logcat.txt" || true' EXIT
fail() { echo "::error::$1"; exit 1; }

start_and_check() {
  adb logcat -c
  adb shell am start -W -n "$package/.MainActivity"
  sleep 10
  adb exec-out screencap -p > "$results/$1.png"
  adb shell pidof "$package" > /dev/null || fail "Die App läuft nach dem Start nicht mehr ($1)."
  if grep -q "$package" <<< "$(adb logcat -d -b crash)"; then fail "Die App ist abgestürzt ($1)."; fi
}
tip() { .github/scripts/emulator-tippen.py "$1" || fail "„$1“ war nicht zu sehen."; }
installed_code() { grep -o -m1 'versionCode=[0-9]*' <<< "$(adb shell dumpsys package "$package")" | cut -d= -f2; }

adb root
adb wait-for-device
adb install "$old"
# Sonst liegen die Fragen von Android über der App. Der Ort ist ein bekanntes Gym in Berlin.
for permission in POST_NOTIFICATIONS ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION; do adb shell pm grant "$package" "android.permission.$permission"; done
adb emu geo fix 13.41132 52.52069
start_and_check alt
# Ein Plan und ein laufendes Training, damit es etwas zu verlieren gibt.
tip "Plan anlegen"
tip "Torso / Limbs"
tip "Noch leer. Tipp hier und füg Übungen hinzu."
tip "Übung hinzufügen"
tip "Bankdrücken"
tip "Zurück"
tip "Heute"
tip "Ich bin im Gym"
tip "Satz 1 abhaken"
adb exec-out screencap -p > "$results/alt-mit-daten.png"
sleep 3
before=$(installed_code)
adb shell "mkdir -p /data/data/$package/files && echo bleibt > $marker"

adb install -r "$new"
[[ $(installed_code) -gt $before ]] || fail "Nach dem Update läuft noch die alte Version."
start_and_check neu
[[ $(adb shell cat "$marker" | tr -d '\r') == bleibt ]] || fail "Das Update hat die Daten der App gelöscht."
tip "Zum Training"
tip "Satz 2 abhaken"
adb exec-out screencap -p > "$results/neu-mit-daten.png"
if grep -q "$package" <<< "$(adb logcat -d -b crash)"; then fail "Die App ist nach dem Update abgestürzt."; fi
echo "Update von $before auf $(installed_code) hat geklappt, die Daten sind noch da."
