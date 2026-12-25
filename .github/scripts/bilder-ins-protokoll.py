#!/usr/bin/env python3
"""Schreibt kleine Bilder und kurze Texte als Base64 ins Protokoll, damit man sie auch ohne Download ansehen kann."""
import base64
import io
import sys
from pathlib import Path

from PIL import Image

for path in sorted(Path(sys.argv[1]).rglob("*")):
    if path.suffix == ".png" and path.stat().st_size:
        out = io.BytesIO()
        with Image.open(path) as image:
            image.convert("RGB").resize((540, 540 * image.height // image.width)).save(out, "WEBP", quality=70)
        data, name = out.getvalue(), path.with_suffix(".webp").name
    elif path.suffix == ".txt" and path.name != "logcat.txt":
        data, name = path.read_bytes()[:20_000], path.name
    else:
        continue
    text = base64.b64encode(data).decode()
    print(f"DATEI {name}")
    for i in range(0, len(text), 4000):
        print(f"DATEN {text[i:i + 4000]}")
