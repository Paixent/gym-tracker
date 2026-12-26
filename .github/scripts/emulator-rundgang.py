#!/usr/bin/env python3
"""Tippt sich im Emulator durch die fertige App und legt Bilder ab.

Aufruf: emulator-rundgang.py <Ordner für Ergebnisse>
Prüft, was nur auf echtem Android geht: Karte, Benachrichtigungen, Standort und Startzeit.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "io.github.paixent.gymtracker"
results = Path(sys.argv[1])
results.mkdir(parents=True, exist_ok=True)
problems = []


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True).stdout


def shell(command, check=True):
    return adb("shell", command, check=check).decode(errors="replace")


def nodes():
    for _ in range(5):
        text = adb("exec-out", "uiautomator dump /dev/tty", check=False).decode(errors="replace")
        end = text.rfind("</hierarchy>")
        if end > 0:
            return list(ET.fromstring(text[text.index("<?xml"):end + len("</hierarchy>")]).iter("node"))
        time.sleep(1)
    return []


def find(label, exact=True):
    def fits(value):
        return value == label if exact else label in value
    return next((n for n in nodes() if fits(n.get("text", "")) or fits(n.get("content-desc", ""))), None)


def tap(label, exact=True, wait=12):
    end = time.time() + wait
    while time.time() < end:
        node = find(label, exact)
        if node is not None:
            left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
            shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
            time.sleep(1.2)
            return True
        time.sleep(0.5)
    problems.append(f"„{label}“ war nicht zu finden, zu sehen war: {texts()[:25]}")
    picture(f"fehlt-{len(problems)}")
    return False


def picture(name):
    (results / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def texts():
    return [n.get("text") or n.get("content-desc") for n in nodes() if n.get("text") or n.get("content-desc")]


def open_notifications(name):
    shell("cmd statusbar expand-notifications")
    time.sleep(2)
    picture(name)


def check_running(where):
    if not shell(f"pidof {PACKAGE}", check=False).strip():
        problems.append(f"Die App läuft nicht mehr ({where})")
    if PACKAGE in adb("logcat", "-d", "-b", "crash").decode(errors="replace"):
        problems.append(f"Die App ist abgestürzt ({where})")


def start():
    return shell(f"am start -W -n {PACKAGE}/.MainActivity")


shell(f"pm clear {PACKAGE}")
adb("logcat", "-c")
# Ein Gym aus der Liste in Berlin, damit die App es erkennt.
adb("emu", "geo", "fix", "13.41132", "52.52069", check=False)
for permission in ("POST_NOTIFICATIONS", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION"):
    shell(f"pm grant {PACKAGE} android.permission.{permission}", check=False)

def start_times(package, activity):
    times = []
    for _ in range(5):
        shell(f"am force-stop {package}")
        time.sleep(1)
        times += re.findall(r"TotalTime: (\d+)", shell(f"am start -W -n {package}/{activity}"))
        time.sleep(1.5)
    return ", ".join(times)


report = ["Frisch installiert: " + start_times(PACKAGE, ".MainActivity")]
# So übersetzt Android die App nach der ersten Nacht am Ladekabel.
shell(f"am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE {PACKAGE}/androidx.profileinstaller.ProfileInstallReceiver")
time.sleep(2)
report.append("Übersetzen: " + shell(f"cmd package compile -m speed-profile -f {PACKAGE}").strip())
report.append("Mit Profil: " + start_times(PACKAGE, ".MainActivity"))
report.append("Zum Vergleich die Einstellungen von Android: " + start_times("com.android.settings", ".Settings"))
shell("am force-stop com.android.settings")
(results / "startzeit.txt").write_text("Kaltstart in ms (Emulator)\n" + "\n".join(report) + "\n")
start()
time.sleep(2)

picture("01-heute")
tap("Plan")
picture("02-plan")
tap("Verlauf")
picture("03-verlauf")
tap("Meine Gyms")
time.sleep(12)
picture("04-karte")
check_running("Karte")
tap("Zurück")

tap("Mein Gym")
time.sleep(2)
picture("05-gym")
tap("Laden")
picture("06-laden")
tap("Geräte")
tap("Langhantel für 300 Coins kaufen")
time.sleep(3)
picture("07-umbauen")
tap("Fertig")
check_running("Mein Gym")

tap("Heute")
tap("Ohne Plan trainieren")
time.sleep(8)
picture("08-gym-erkannt")
seen = texts()
if not any("Gold's Gym" in t for t in seen):
    problems.append(f"Das Gym wurde nicht erkannt: {seen[:25]}")
    if "Später" in seen:
        tap("Später")
tap("Übung hinzufügen")
time.sleep(1)
picture("09-uebungen")
tap("Bankdrücken")
time.sleep(1)
picture("10-uebung")

# Pause läuft, App ist zu: danach muss Bescheid kommen.
tap("Satz 1 abhaken")
picture("11-pause")
if "Satz 2 abhaken" not in texts():
    problems.append(f"Satz 1 ist nicht abgehakt: {texts()[:25]}")
tap("Training kleiner machen")
tap("Mein Gym")
time.sleep(6)
picture("12-gym-mit-maennchen")
shell(f"dumpsys gfxinfo {PACKAGE} reset")
time.sleep(10)
(results / "bilder-pro-sekunde.txt").write_text(shell(f"dumpsys gfxinfo {PACKAGE} framestats"))
picture("13-gym-spaeter")
check_running("Training")
shell("input keyevent HOME")
(results / "alarme.txt").write_text("\n".join(l for l in shell("dumpsys alarm").splitlines() if PACKAGE in l))
time.sleep(100)
open_notifications("14-pause-vorbei")
if not any("ause" in t for t in texts()):
    problems.append(f"Keine Nachricht nach der Pause: {texts()[:25]}")
shell("cmd statusbar collapse")

start()
time.sleep(2)
picture("15-zurueck")
if find("Zum Training") is None and find("Satz 2 abhaken") is None:
    tap("Heute")
if find("Zum Training") is not None:
    tap("Zum Training")
tap("Satz 2 abhaken")
tap("Beenden")
time.sleep(1)
if find("Schon fertig?") is not None:
    everything = [n for n in nodes() if n.get("text") == "Beenden"]
    left, top, right, bottom = map(int, re.findall(r"\d+", everything[-1].get("bounds")))
    shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
    time.sleep(2)
picture("16-zusammenfassung")
tap("Fertig")
tap("Verlauf")
tap("Meine Gyms")
time.sleep(12)
picture("17-karte-mit-gym")
tap("Zurück")
check_running("Karte mit Gym")

# Supplement anlegen, Uhr kurz vor die Einnahme stellen, in der Nachricht abhaken.
tap("Heute")
tap("Supplements")
tap("Hinzufügen")
picture("18-supplement-neu")
tap("Kreatin")
tap("Speichern")
time.sleep(1)
picture("19-supplements")
shell("input keyevent HOME")
shell("settings put global auto_time 0")
shell("date $(date -d @$(( $(date +%s) + 86400 )) +%m%d0759.40)")
time.sleep(40)
open_notifications("20-supplement-erinnerung")
if find("Genommen") is None:
    node = find("Kreatin", exact=False)
    if node is not None:
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
        shell(f"input swipe {(left + right) // 2} {top} {(left + right) // 2} {top + 500} 300")
        time.sleep(1)
if tap("Genommen"):
    time.sleep(2)
shell("cmd statusbar collapse")
start()
time.sleep(3)
picture("21-genommen")
check_running("Supplement")

# Bis zur Frage von Android, dann mit Erlaubnis noch einmal. Vorher steht noch die Seite mit den Supplements offen.
tap("Zurück")
tap("Verlauf")
tap("Läufe und Radtouren")
tap("Strava verbinden")
picture("22-strava")
tap("Verbinden")
time.sleep(4)
picture("23-health-connect-fragt")
check_running("Health Connect")
shell(f"am force-stop {PACKAGE}")
for permission in ("EXERCISE", "DISTANCE", "TOTAL_CALORIES_BURNED"):
    shell(f"pm grant {PACKAGE} android.permission.health.READ_{permission}")
start()
time.sleep(2)
tap("Verlauf")
tap("Läufe und Radtouren")
tap("Strava verbinden")
tap("Verbinden")
time.sleep(3)
picture("24-verbunden")
if find("Jetzt abgleichen") is None:
    problems.append(f"Health Connect ist nicht verbunden: {texts()[:25]}")
tap("Zurück")
time.sleep(1)
picture("25-ausdauer")
# Der Lauf stammt aus emulator-health.sh.
if find("5,2 km", exact=False) is None:
    problems.append(f"Der Lauf aus Health Connect fehlt: {texts()[:40]}")
check_running("Abgleich")

# Der andere Stil, mitten im Betrieb gewechselt.
tap("Zurück")
tap("Heute")
tap("Einstellungen")
tap("Aussehen", exact=False)
tap("Papier")
time.sleep(1)
picture("26-schlicht-aussehen")
tap("Zurück")
tap("Zurück")
time.sleep(1)
picture("27-schlicht-heute")
tap("Verlauf")
picture("28-schlicht-verlauf")
tap("Mein Gym")
picture("29-schlicht-gym")
check_running("Schlichter Stil")

for problem in problems:
    print(f"::error::{problem}")
sys.exit(bool(problems))
