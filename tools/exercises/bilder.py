"""Bildverarbeitung: Everkinetic-Zeichnung -> weisse Linien auf transparentem Grund.

Alles laeuft ueber eine Alpha-Maske (0 = leer, 1 = Linie). Start- und Endbild einer
Uebung werden zuerst in dasselbe Koordinatensystem gebracht und dann mit exakt
demselben Ausschnitt und Massstab verkleinert, damit man sie ueberblenden kann.
"""
import io
import os
import re

import numpy as np
import resvg_py
from PIL import Image
from scipy import ndimage as ndi

HIER = os.path.dirname(os.path.abspath(__file__))
EK = os.path.join(HIER, "quellen", "everkinetic")
EIGEN = os.path.join(HIER, "quellen", "eigene")

ARBEIT = 1500        # laengste Seite der Arbeitsaufloesung in Pixeln
BILD, RAND = 512, 24  # Ausgabegroesse und gleichmaessiger Rand
THUMB, THUMB_RAND = 160, 7
STRICH_BILD = 3.1    # Mindest-Strichstaerke im 512er Bild
STRICH_THUMB = 1.75  # Mindest-Strichstaerke im 160er Bild


# ---------------------------------------------------------------- Quellen laden
def svg_nur_linien(text):
    """Weisse Flaechen (g fill=#FFF) entfernen, nur die Liniengruppe behalten."""
    text = re.sub(r'<g fill="#(?:FFF|fff|ffffff|FFFFFF)">.*?</g>', "", text, flags=re.S)
    text = re.sub(r'<path fill="#(?:FFF|FFFFFF)"[^>]*?/>', "", text, flags=re.S)
    m = re.search(r'viewBox="([\d.\- ]+)"', text)
    x, y, w, h = m.group(1).split()
    kopf = f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="{x} {y} {w} {h}">'
    return re.sub(r"<svg [^>]*>", kopf, text, count=1), float(w), float(h)


def lade_svg(pfad):
    text, w, h = svg_nur_linien(open(pfad, encoding="utf8").read())
    zoom = max(1, round(ARBEIT / max(w, h)))
    png = bytes(resvg_py.svg_to_bytes(svg_string=text, zoom=zoom))
    a = np.asarray(Image.open(io.BytesIO(png)).convert("RGBA"), dtype=np.float32)
    return a[..., 3] / 255.0


def lade_png(pfad, faktor):
    b = Image.open(pfad).convert("RGBA")
    grund = Image.new("RGBA", b.size, "white")
    grund.alpha_composite(b)
    g = grund.convert("L")
    if faktor != 1:
        g = g.resize((max(1, round(g.width * faktor)), max(1, round(g.height * faktor))), Image.LANCZOS)
    return np.clip((255 - np.asarray(g, dtype=np.float32)) / 255.0, 0, 1)


def png_groesse(pfad):
    with Image.open(pfad) as b:
        return b.size


def dateien(ref):
    """Bildverweis aus daten/*.txt -> Liste der Quelldateien (relativ zu quellen/)."""
    art, _, rest = ref.partition(":")
    teile = rest.split("/")
    nr = teile[0]
    if art == "ek":        # beste Fassung: hochaufgeloeste Zeichnung (S, F), sonst SVG
        hoch = []
        for n in ("S", "F"):
            for zusatz in (" new", ""):
                p = f"everkinetic/src/images-ai/{nr}-{n}{zusatz}.ai.png"
                if os.path.exists(os.path.join(HIER, "quellen", p)):
                    hoch.append(p)
                    break
        return hoch if len(hoch) == 2 else dateien("svg:" + rest)
    if art == "svg":       # dist/svg, relaxation + tension
        namen = teile[1].split(",") if len(teile) > 1 else ["relaxation", "tension"]
        return [f"everkinetic/dist/svg/{nr}-{n}.svg" for n in namen]
    if art == "ai":        # src/images-ai, F + S (Reihenfolge angebbar)
        namen = teile[1].split(",") if len(teile) > 1 else ["F", "S"]
        return [f"everkinetic/src/images-ai/{nr}-{n}.ai.png" for n in namen]
    if art == "ai1":       # einzelne Zeichnung, z. B. treadmill
        return [f"everkinetic/src/images-ai/{nr}.ai.png"]
    if art == "unk":       # src/images-png-unknown, a + b
        namen = teile[1].split(",") if len(teile) > 1 else ["a", "b"]
        namen = [("" if n == "-" else n) for n in namen]
        return [f"everkinetic/src/images-png-unknown/{nr}{n}.svg.png" for n in namen]
    if art == "alt":       # src/images-svg, nur PNG-Fassung brauchbar gross
        return [f"everkinetic/src/images-svg/{nr}{n}.svg" for n in teile[1].split(",")]
    if art == "web":       # src/images-web
        return [f"everkinetic/src/images-web/{nr}-{n}.png" for n in teile[1].split(",")]
    if art == "eigen":
        return [f"eigene/{nr}_{n}.svg" for n in (1, 2)]
    if art == "eigen1":    # eigene Zeichnung, nur ein Bild
        return [f"eigene/{nr}_1.svg"]
    raise ValueError(f"unbekannter Bildverweis {ref}")


# ------------------------------------------------------------------ Ausrichten
ANKER = {"unten": (0.72, 1, 0, 1), "oben": (0, 0.22, 0, 1), "links": (0, 1, 0, 0.35), "rechts": (0, 1, 0.65, 1)}


def ecken(m):
    t = m > 0.25
    ys, xs = np.where(t.any(1))[0], np.where(t.any(0))[0]
    return xs[0], ys[0], xs[-1] + 1, ys[-1] + 1


def lage_aus_svg(nr, ms):
    """Ungefaehre Lage des zweiten Bildes, abgelesen am SVG-Paar derselben Uebung.

    Die SVG-Paare liegen schon passend uebereinander (gleiche viewBox), die
    hochaufgeloesten PNGs sind dagegen einzeln beschnitten.
    """
    pf = [os.path.join(EK, "dist", "svg", f"{nr}-{n}.svg") for n in ("relaxation", "tension")]
    if not all(os.path.exists(p) for p in pf):
        return None
    sv = [lade_svg(p) for p in pf]
    if sv[0].shape != sv[1].shape:
        return None
    es, em = [ecken(saeubern(m)) for m in sv], [ecken(m) for m in ms]
    f = np.mean([(e[3] - e[1]) / (s[3] - s[1]) for e, s in zip(em, es)]
                + [(e[2] - e[0]) / (s[2] - s[0]) for e, s in zip(em, es)])
    mitte = lambda e: np.array([(e[1] + e[3]) / 2, (e[0] + e[2]) / 2])
    # Unterkante und Mitte mitteln: Fuesse zaehlen, Hantelenden sind im SVG oft beschnitten
    d = (mitte(es[1]) - mitte(es[0])) * f - (mitte(em[1]) - mitte(em[0]))
    du = (es[1][3] - es[0][3]) * f - (em[1][3] - em[0][3])
    return (d[0] + du) / 2, d[1]


def verschiebung(a, b, anker=None, nahe=None):
    """Verschiebung (dy, dx), die b am besten auf a legt (Kreuzkorrelation der Linien).

    anker schraenkt den Vergleich auf einen Bildteil ein, z. B. "unten" = Fuesse
    bleiben stehen, "oben" = Klimmzugstange bleibt haengen.
    """
    f = 4
    if anker:
        def teil(m):
            y0, y1, x0, x1 = ANKER[anker]
            o = np.zeros_like(m)
            h, w = m.shape
            t = np.s_[int(y0 * h):int(y1 * h), int(x0 * w):int(x1 * w)]
            o[t] = m[t]
            return o
        a, b = teil(a), teil(b)
    def klein(m):
        h, w = (m.shape[0] // f) * f, (m.shape[1] // f) * f
        return m[:h, :w].reshape(h // f, f, w // f, f).max(axis=(1, 3))
    ka, kb = ndi.gaussian_filter(klein(a), 1.2), ndi.gaussian_filter(klein(b), 1.2)
    H, W = ka.shape[0] + kb.shape[0], ka.shape[1] + kb.shape[1]
    k = np.fft.irfft2(np.fft.rfft2(ka, (H, W)) * np.conj(np.fft.rfft2(kb, (H, W))), (H, W))
    if nahe is not None:        # nur in der Naehe der bekannten Lage suchen
        yy = (np.arange(H) + H // 2) % H - H // 2
        xx = (np.arange(W) + W // 2) % W - W // 2
        r = 0.06 * max(a.shape + b.shape) / f
        ab = np.hypot(yy[:, None] - nahe[0] / f, xx[None, :] - nahe[1] / f)
        k = np.where(ab <= r, k * (1 - 0.15 * ab / r), -np.inf)
    dy, dx = np.unravel_index(np.argmax(k), k.shape)
    dy, dx = (dy - H if dy > H // 2 else dy), (dx - W if dx > W // 2 else dx)
    return int(dy) * f, int(dx) * f


def auf_flaeche(m, dy, dx, H, W):
    o = np.zeros((H, W), np.float32)
    h, w = m.shape
    o[dy:dy + h, dx:dx + w] = m
    return o


def lade_paar(ref, versatz=None, anker=None):
    """Alle Bilder eines Verweises als gleich grosse, zueinander ausgerichtete Masken."""
    pf = [os.path.join(HIER, "quellen", p) for p in dateien(ref)]
    if pf[0].endswith(".svg"):
        ms = [lade_svg(p) for p in pf]
        fest = all(m.shape == ms[0].shape for m in ms)
    else:
        gross = max(max(png_groesse(p)) for p in pf)
        f = min(1.0, ARBEIT / gross)
        ms = [lade_png(p, f) for p in pf]
        fest = ref.startswith("web:")
    if len(ms) == 1:
        return ms
    if fest and versatz is None and anker is None:
        return ms
    nahe = None
    if ref.startswith("ek:") and not fest and anker is None:
        nahe = lage_aus_svg(ref[3:].split("/")[0], ms)
    dy, dx = (0, 0) if fest and anker is None else verschiebung(ms[0], ms[1], anker, nahe)
    if versatz:                 # (dx, dy) in Arbeitspixeln, von Hand nachgestellt
        dy, dx = dy + versatz[1], dx + versatz[0]
    d = [(0, 0), (dy, dx)]
    oy, ox = -min(y for y, _ in d), -min(x for _, x in d)
    H = max(y + oy + m.shape[0] for (y, _), m in zip(d, ms))
    W = max(x + ox + m.shape[1] for (_, x), m in zip(d, ms))
    return [auf_flaeche(m, y + oy, x + ox, H, W) for (y, x), m in zip(d, ms)]


# ------------------------------------------------------------------- Saeubern
def saeubern(m, loeschen=()):
    """Randkruemel und Staub entfernen; loeschen = Rechtecke (x0,y0,x1,y1) in Promille."""
    H, W = m.shape
    m = m.copy()
    for x0, y0, x1, y1 in loeschen:
        m[int(y0 * H / 1000):int(y1 * H / 1000), int(x0 * W / 1000):int(x1 * W / 1000)] = 0
    m[m < 0.08] = 0
    lab, n = ndi.label(m > 0.25, structure=np.ones((3, 3)))
    if n == 0:
        return m
    fl = ndi.sum_labels(np.ones_like(m), lab, np.arange(1, n + 1))
    box = ndi.find_objects(lab)
    diag = np.hypot(H, W)
    haupt = np.zeros_like(lab, bool)
    klein = []
    for i, (f, b) in enumerate(zip(fl, box), 1):
        laenge = np.hypot(b[0].stop - b[0].start, b[1].stop - b[1].start)
        if laenge < 0.006 * diag:
            klein.append(i)
        elif laenge < 0.02 * diag and (b[0].start < 3 or b[1].start < 3 or b[0].stop > H - 3 or b[1].stop > W - 3):
            klein.append(i)       # Kruemel direkt am Blattrand
        else:
            haupt[b] |= lab[b] == i
    if klein:
        weg = np.isin(lab, klein)
        weg = ndi.binary_dilation(weg, iterations=2) & ~haupt
        m[weg] = 0
    return m


def strichstaerke(m):
    """Mittlere Strichstaerke in Arbeitspixeln: Flaeche / (halber Umfang)."""
    t = m > 0.5
    fl = t.sum()
    innen = ndi.binary_erosion(t)
    rand = (t & ~innen).sum()
    return 2.0 * fl / max(1, rand)


def verdicken(m, r):
    if r <= 0.05:
        return m
    d = ndi.distance_transform_edt(m <= 0.5)
    return np.maximum(m, np.clip(r + 0.5 - d, 0, 1).astype(np.float32) * (d > 0))


# ------------------------------------------------------------------- Ausgeben
def rahmen(masken):
    """Gemeinsamer quadratischer Ausschnitt (x, y, seite) um alle Masken."""
    alle = np.max(masken, axis=0) > 0.12
    ys, xs = np.where(alle.any(1))[0], np.where(alle.any(0))[0]
    y0, y1, x0, x1 = ys[0], ys[-1] + 1, xs[0], xs[-1] + 1
    s = max(y1 - y0, x1 - x0)
    return (x0 + x1 - s) / 2.0, (y0 + y1 - s) / 2.0, float(s)


def zuschneiden(m, r, groesse, rand, strich):
    x, y, s = r
    innen = groesse - 2 * rand
    sk = innen / s
    st = strichstaerke(m) * sk
    m = verdicken(m, max(0.0, (strich - st) / 2 / sk))
    seite = groesse / sk
    X, Y = x - rand / sk, y - rand / sk
    p = int(np.ceil(max(0, -X, -Y, X + seite - m.shape[1], Y + seite - m.shape[0]))) + 2
    b = Image.fromarray((np.pad(m, p) * 255).astype(np.uint8), "L")
    b = b.resize((groesse, groesse), Image.LANCZOS, box=(X + p, Y + p, X + p + seite, Y + p + seite))
    return np.asarray(b, np.float32) / 255.0


def speichern(maske, pfad, stufen=16):
    """Weiss mit Alpha, verlustfreies WebP. Alpha auf wenige Stufen gerundet (kleinere Datei)."""
    a = np.clip(maske, 0, 1)
    a = np.round(a * (stufen - 1)) / (stufen - 1)
    o = np.full(a.shape + (4,), 255, np.uint8)
    o[..., 3] = np.round(a * 255)
    Image.fromarray(o, "RGBA").save(pfad + ".neu", "WEBP", lossless=True, quality=100, method=6, exact=True)
    os.replace(pfad + ".neu", pfad)      # nie eine halbe Datei stehen lassen
