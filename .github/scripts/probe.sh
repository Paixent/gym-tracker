#!/usr/bin/env bash
mkdir -p emulator-ergebnis
P=io.github.paixent.gymtracker
adb install apks/0.0.1.apk; adb install apks/debug.apk
adb logcat -c
for art in "" .debug; do
  for v in app0 app1 app2 plain plain-texture liberty liberty-texture; do
    [[ $art == .debug && $v != app0 && $v != app2 ]] && continue
    adb shell am force-stop $P$art
    adb shell log -p w -t Probe "== $art $v"
    adb shell am start -W -n $P$art/$P.feature.stats.ProbeActivity --es v $v
    sleep 12
    adb exec-out screencap -p > emulator-ergebnis/p$art-$v.png
  done
done
adb logcat -d -v time | grep -iE "Probe|Mbgl|maplibre|mln|FATAL|AndroidRuntime|OpenGL|EGL" | cut -c1-300 | tail -150 > emulator-ergebnis/karte.txt
