#!/usr/bin/env bash
mkdir -p emulator-ergebnis
P=io.github.paixent.gymtracker
nproc; adb shell nproc
adb install apks/0.0.1.apk
adb shell am start -W -n $P/.MainActivity; sleep 8
adb logcat -c
for art in frisch profil; do
  if [[ $art == profil ]]; then
    adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE $P/androidx.profileinstaller.ProfileInstallReceiver; sleep 3
    adb shell cmd package compile -m speed-profile -f $P
  fi
  for i in 1 2 3 4 5; do
    adb shell am force-stop $P; sleep 3
    adb shell log -p w -t Probe "== $art $i"
    adb shell am start -W -n $P/.MainActivity | grep Total
    sleep 3
  done
done
adb logcat -d -v time | grep -E "Probe|Displayed" | cut -c1-200 > emulator-ergebnis/stufen.txt
