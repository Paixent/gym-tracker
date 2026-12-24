#!/usr/bin/env python3
"""Pruefboegen: alle Bilder (Start, Ende) und Vorschaubilder mit deutschem Namen auf #0A0C0A."""
import json
import os

from PIL import Image, ImageDraw, ImageFont

HIER = os.path.dirname(os.path.abspath(__file__))
GRUND, TEXT, GRAU = "#0A0C0A", "#FFFFFF", "#8A948A"
SCHRIFT = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"


def main():
    d = json.load(open(os.path.join(HIER, "out", "exercises.json"), encoding="utf8"))["exercises"]
    d = [e for e in d if e["images"]]
    ziel = os.path.join(HIER, "pruefung")
    os.makedirs(ziel, exist_ok=True)
    for f in os.listdir(ziel):
        if f.endswith(".png"):
            os.remove(os.path.join(ziel, f))
    s1, s2 = ImageFont.truetype(SCHRIFT, 13), ImageFont.truetype(SCHRIFT, 10)

    def bild(ordner, name, g):
        return Image.open(os.path.join(HIER, "out", ordner, name)).convert("RGBA").resize((g, g), Image.LANCZOS)

    # Bilder: je Zelle Start und Ende nebeneinander
    G, C, R = 196, 5, 9
    for n in range(0, len(d), C * R):
        b = Image.new("RGB", (C * (2 * G + 8), R * (G + 34)), GRUND)
        z = ImageDraw.Draw(b)
        for k, e in enumerate(d[n:n + C * R]):
            x, y = k % C * (2 * G + 8), k // C * (G + 34)
            z.text((x + 4, y + 3), e["nameDe"][:56], fill=TEXT, font=s1)
            z.text((x + 4, y + 19), e["id"], fill=GRAU, font=s2)
            for j, f in enumerate(v for v in e["images"].values() if v):
                t = bild("img", f, G)
                b.paste(t, (x + j * G, y + 32), t)
            z.line((x + 2 * G + 6, y, x + 2 * G + 6, y + G + 30), fill="#2A2E2A")
        b.save(os.path.join(ziel, f"bilder_{n // (C * R) + 1:02d}.png"))
    # Vorschaubilder in Originalgroesse und klein (56 px, wie in einer Liste)
    C, R = 10, 11
    for n in range(0, len(d), C * R):
        b = Image.new("RGB", (C * 200, R * 184), GRUND)
        z = ImageDraw.Draw(b)
        for k, e in enumerate(d[n:n + C * R]):
            x, y = k % C * 200, k // C * 184
            z.text((x + 3, y + 3), e["nameDe"][:32], fill=TEXT, font=s2)
            for g, dx, dy in ((160, 0, 18), (56, 143, 20)):
                t = bild("thumb", e["id"] + ".webp", g)
                b.paste(t, (x + dx, y + dy), t)
        b.save(os.path.join(ziel, f"vorschau_{n // (C * R) + 1:02d}.png"))


if __name__ == "__main__":
    main()
