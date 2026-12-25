#!/usr/bin/env python3
"""Tippt im Emulator auf den ersten Text oder die erste Beschreibung mit diesem Wortlaut. Aufruf: emulator-tippen.py <Text>"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

label = sys.argv[1]
end = time.time() + 25
while time.time() < end:
    text = subprocess.run(["adb", "exec-out", "uiautomator dump /dev/tty"], capture_output=True).stdout.decode(errors="replace")
    if "</hierarchy>" in text:
        for node in ET.fromstring(text[text.index("<?xml"):text.rindex("</hierarchy>") + len("</hierarchy>")]).iter("node"):
            if label in (node.get("text"), node.get("content-desc")):
                left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                subprocess.run(["adb", "shell", f"input tap {(left + right) // 2} {(top + bottom) // 2}"], check=True)
                time.sleep(1.5)
                sys.exit(0)
    time.sleep(0.5)
sys.exit(1)
