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
    problems.append(f"„{label}“ war nicht zu finden")
    return False


def picture(name):
    (results / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def check_running(where):
    if not shell(f"pidof {PACKAGE}", check=False).strip():
        problems.append(f"Die App läuft nicht mehr ({where})")
    if PACKAGE in adb("logcat", "-d", "-b", "crash").decode(errors="replace"):
        problems.append(f"Die App ist abgestürzt ({where})")


def start():
    return shell(f"am start -W -n {PACKAGE}/.MainActivity")


shell(f"pm clear {PACKAGE}")
adb("logcat", "-c")
# Berlin, Alexanderplatz: dort liegen Gyms aus der Liste in der Nähe.
adb("emu", "geo", "fix", "13.4125", "52.5219", check=False)
for permission in ("POST_NOTIFICATIONS", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION"):
    shell(f"pm grant {PACKAGE} android.permission.{permission}", check=False)

times = []
for _ in range(5):
    shell(f"am force-stop {PACKAGE}")
    time.sleep(1)
    times += re.findall(r"TotalTime: (\d+)", start())
    time.sleep(2)
(results / "startzeit.txt").write_text("Kaltstart in ms (Emulator): " + ", ".join(times) + "\n")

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
time.sleep(4)
picture("08-training")
if find("Bankdrücken") is None:
    tap("Übung", exact=False)
    time.sleep(1)
    picture("09-uebungen")
tap("Bankdrücken")
time.sleep(1)
picture("10-uebung")
tap("Satz 1 abhaken")
picture("11-pause")
shell("cmd statusbar expand-notifications")
time.sleep(2)
picture("12-benachrichtigungen")
shell("cmd statusbar collapse")
time.sleep(1)
tap("Training kleiner machen")
tap("Mein Gym")
time.sleep(5)
picture("13-gym-mit-maennchen")
shell(f"dumpsys gfxinfo {PACKAGE} reset")
time.sleep(10)
(results / "bilder-pro-sekunde.txt").write_text(shell(f"dumpsys gfxinfo {PACKAGE}"))
picture("14-gym-spaeter")
check_running("Training")

(results / "alarme.txt").write_text("\n".join(l for l in shell("dumpsys alarm").splitlines() if PACKAGE in l))
for problem in problems:
    print(f"::error::{problem}")
sys.exit(bool(problems))
