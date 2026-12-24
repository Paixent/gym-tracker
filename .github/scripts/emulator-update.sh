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
installed_code() { grep -o -m1 'versionCode=[0-9]*' <<< "$(adb shell dumpsys package "$package")" | cut -d= -f2; }

adb root
adb wait-for-device
adb install "$old"
start_and_check alt
before=$(installed_code)
adb shell "mkdir -p /data/data/$package/files && echo bleibt > $marker"

adb install -r "$new"
[[ $(installed_code) -gt $before ]] || fail "Nach dem Update läuft noch die alte Version."
start_and_check neu
[[ $(adb shell cat "$marker" | tr -d '\r') == bleibt ]] || fail "Das Update hat die Daten der App gelöscht."
echo "Update von $before auf $(installed_code) hat geklappt, die Daten sind noch da."
