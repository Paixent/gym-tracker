#!/usr/bin/env bash
# Prüft auf echtem Android, ob ein Lauf aus Health Connect ankommt. Aufruf: emulator-health.sh <Test-APK>
set -euo pipefail

adb install -t "$1"
answer=$(adb shell am instrument -w io.github.paixent.gymtracker.core.device.test/androidx.test.runner.AndroidJUnitRunner)
echo "$answer"
grep -q '^OK (' <<< "$answer" || { echo "::error::Health Connect liefert den Lauf nicht richtig."; exit 1; }
