#!/usr/bin/env python3
"""Setzt Uebungszeichnungen aus Teilen der Everkinetic-Zeichnungen zusammen (Start und Ende als SVG).

    python3 zeichnen_a.py                 alle Uebungen -> quellen/eigene/<id>_1.svg, _2.svg
    python3 zeichnen_a.py ID [ID ...]     nur diese
    python3 zeichnen_a.py --schau X ID    nur Vorschau: X/<id>.png mit Raster (nichts nach quellen/)

Oben steht das Werkzeug, darunter je Uebung eine Funktion. Die benutzten Vorlagen stehen im Aufruf
@uebung(...) und landen als Kommentar im SVG. Alles sind Bearbeitungen unter CC BY-SA 4.0.

Ein Teil besteht aus Linien (L) und deckender Flaeche (F). Auf dem Blatt wird von hinten nach vorn
gelegt: jede Flaeche verdeckt, was darunter liegt. Masse in Zeicheneinheiten = Pixel, stehender Mann
etwa 1500 hoch, y zeigt nach unten.
"""
import os
import sys
from functools import lru_cache

import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy import ndimage as ndi

import bilder as B

STRICH = 8.0                   # Strichstaerke neu gezeichneter Linien


# ------------------------------------------------------------------ Grundlagen
def kurve(pts, n=20, zu=False):
    """Catmull-Rom-Kurve durch die Punkte."""
    p = [tuple(q) for q in pts]
    p = np.array([p[-1]] + p + p[:2] if zu else [p[0]] + p + [p[-1]], float)
    o = []
    for a, b, c, d in zip(p, p[1:], p[2:], p[3:]):
        t = np.linspace(0, 1, n, endpoint=False)[:, None]
        o.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t**2 + (3 * b - a - 3 * c + d) * t**3))
    return np.vstack(o + [p[-2:-1]])


def flaeche(poly, form):
    b = Image.new("1", (form[1], form[0]))
    ImageDraw.Draw(b).polygon([(float(x), float(y)) for x, y in poly], fill=1)
    return np.asarray(b).copy()


def striche(form, k, w, spitz=False):
    """Dichte Punktfolge k als Strich der Breite w; spitz = an den Enden duenner."""
    k = np.asarray(k, float)
    d = np.r_[0, np.cumsum(np.hypot(*np.diff(k, axis=0).T))]
    n = max(2, int(d[-1] / 2))
    t = np.linspace(0, d[-1], n)
    x, y = np.interp(t, d, k[:, 0]), np.interp(t, d, k[:, 1])
    b = Image.new("1", (form[1], form[0]))
    z = ImageDraw.Draw(b)
    r = np.full(n, w / 2.0)
    if spitz:
        r *= 0.3 + 0.7 * np.sqrt(np.clip(np.sin(np.pi * np.linspace(0, 1, n)), 0, 1))
    for a, c, q in zip(x, y, r):
        z.ellipse((a - q, c - q, a + q, c + q), fill=1)
    return np.asarray(b).copy()


def fuellen(L, r=10, loch=()):
    """Umriss -> deckende Flaeche. Luecken bis 2r werden ueberbrueckt; loch = Punkte in offenen Loechern."""
    m = np.pad(L, r + 3)
    zu = ndi.distance_transform_edt(~m) <= r
    lab, _ = ndi.label(~zu)
    aus = lab == lab[0, 0]
    for x, y in loch:
        n = lab[int(y) + r + 3, int(x) + r + 3]
        if n:
            aus |= lab == n
    F = ndi.distance_transform_edt(~aus) > r - 1
    return F[r + 3:-r - 3, r + 3:-r - 3] | L


def drehmatrix(w):
    w = np.radians(w)
    return np.array([[np.cos(w), -np.sin(w)], [np.sin(w), np.cos(w)]])


# ------------------------------------------------------------------------ Teil
class Teil:
    """Ausgeschnittenes Stueck einer Zeichnung auf einer gemeinsamen Flaeche."""

    def __init__(self, L, F=None):
        self.L = L.astype(np.float32)      # Deckkraft der Linien 0..1
        self.F = L > 0.5 if F is None else F

    def kopie(self):
        return Teil(self.L.copy(), self.F.copy())

    # -- schneiden
    def nur(self, *polys):
        m = np.any([flaeche(p, self.L.shape) for p in polys], axis=0)
        return Teil(self.L * m, self.F & m)

    def ohne(self, *polys):
        m = np.any([flaeche(p, self.L.shape) for p in polys], axis=0)
        return Teil(self.L * ~m, self.F & ~m)

    def radiere(self, *polys):
        """Nur Linien loeschen, die Flaeche deckt weiter."""
        m = np.any([flaeche(p, self.L.shape) for p in polys], axis=0)
        return Teil(self.L * ~m, self.F | ((self.L > 0.5) & m))

    def dazu(self, *polys):
        """Flaeche ergaenzen (deckt), ohne Linien."""
        for p in polys:
            self.F = self.F | flaeche(p, self.L.shape)
        return self

    def loch(self, *polys):
        for p in polys:
            self.F = self.F & ~flaeche(p, self.L.shape) | (self.L > 0.5)
        return self

    def stueck(self, x, y):
        """Nur den zusammenhaengenden Linienzug am Punkt behalten (samt Flaeche)."""
        lab, _ = ndi.label(self.L > 0.3, np.ones((3, 3)))
        _, (iy, ix) = ndi.distance_transform_edt(lab == 0, return_indices=True)
        return Teil(self.L * (lab == lab[iy[int(y), int(x)], ix[int(y), int(x)]]), self.F)

    # -- zeichnen
    def linie(self, pts, w=STRICH, spitz=False, rund=True):
        self.L = np.maximum(self.L, striche(self.L.shape, kurve(pts) if rund and len(pts) > 2 else pts, w, spitz))
        self.F = self.F | (self.L > 0.5)
        return self

    def muskel(self, *linien, w=STRICH):
        for l in linien:
            self.linie(l, w, True)
        return self

    # -- bewegen
    def _abbilden(self, fx, fy):
        """Neue Pixel aus alten Koordinaten (fx, fy) holen."""
        def hole(m):
            return ndi.map_coordinates(m.astype(np.float32), [fy, fx], order=1, mode="constant")
        return Teil(hole(self.L), hole(self.F) > 0.5)

    def matrix(self, A, um=(0, 0), nach=None, form=None):
        """p -> A (p - um) + nach."""
        nach = um if nach is None else nach
        h, w = form or self.L.shape
        I = np.linalg.inv(np.asarray(A, float))
        y, x = np.mgrid[0:h, 0:w].astype(np.float32)
        x, y = x - nach[0], y - nach[1]
        return self._abbilden(I[0, 0] * x + I[0, 1] * y + um[0], I[1, 0] * x + I[1, 1] * y + um[1])

    def dreh(self, w, um, nach=None, s=1.0):
        return self.matrix(drehmatrix(w) * s, um, nach)

    def schieb(self, dx, dy):
        return self.matrix(np.eye(2), (0, 0), (dx, dy))

    def spiegel(self, x):
        """Links und rechts vertauschen, Achse bei x."""
        return self.matrix([[-1, 0], [0, 1]], (x, 0), (x, 0))

    def pose(self, alt, neu, fest=(), hart=4.0):
        """Glied biegen: Gelenkpunkte alt -> neu, fest = Strecken (a, b), die liegen bleiben."""
        alt, neu = [np.array(p, float) for p in alt], [np.array(p, float) for p in neu]
        k = [(alt[i], alt[i + 1], neu[i], neu[i + 1]) for i in range(len(alt) - 1)]
        return self.biege(k + [(np.array(a, float), np.array(b, float)) * 2 for a, b in fest], hart)

    def biege(self, knochen, hart=4.0):
        """Jeder Knochen (a, b) -> (c, d) dreht und streckt sich nur in seiner Richtung, dazwischen fliessend."""
        h, w = self.L.shape
        ys, xs = np.where(self.F)
        ecken = np.array([[xs.min(), ys.min()], [xs.max(), ys.max()]] + [q for k in knochen for q in k[2:]])
        rand = 160 + max(np.hypot(*(k[2] - k[0])) for k in knochen)
        x0, y0 = np.maximum(0, ecken.min(0) - rand).astype(int)
        x1, y1 = np.minimum((w, h), ecken.max(0) + rand).astype(int)
        y, x = np.mgrid[y0:y1, x0:x1].astype(np.float32)
        gx = gy = gw = 0
        for a, b, c, d in knochen:
            la, ln = np.hypot(*(b - a)), np.hypot(*(d - c))
            ea, en = (b - a) / la, (d - c) / ln
            t = (x - c[0]) * en[0] + (y - c[1]) * en[1]
            q = -(x - c[0]) * en[1] + (y - c[1]) * en[0]
            tk = np.clip(t, 0, ln)
            g = 1.0 / (((t - tk)**2 + q**2) / 400 + 0.05) ** (hart / 2)
            # innerhalb des Knochens strecken, darueber hinaus unverzerrt weiter
            ta = np.where(t < 0, t, np.where(t > ln, la + t - ln, t * la / ln))
            gx, gy, gw = gx + g * (a[0] + ta * ea[0] - q * ea[1]), gy + g * (a[1] + ta * ea[1] + q * ea[0]), gw + g
        o = Teil(np.zeros((h, w), np.float32), np.zeros((h, w), bool))
        s = self._abbilden(gx / gw, gy / gw)
        o.L[y0:y1, x0:x1], o.F[y0:y1, x0:x1] = s.L, s.F
        return o

    def strich(self, ziel=STRICH):
        """Strichstaerke angleichen ."""
        st = B.strichstaerke(self.L)
        if ziel - st > 0.4:
            L = B.verdicken(self.L, (ziel - st) / 2)
            return Teil(L, self.F | (L > 0.5))
        if st - ziel > 1:                    # etwas duenner, feine Enden bleiben
            d = ndi.distance_transform_edt(self.L > 0.5)
            r = min(1.6, (st - ziel) / 2)
            kern = ndi.gaussian_filter((d > r).astype(np.float32), 0.6)
            fein = ndi.maximum_filter(d, 9) < 3.2
            return Teil(np.where(fein, self.L, np.minimum(kern * 1.15, self.L)), self.F)
        return self


# --------------------------------------------------------------------- Vorlage
W, H = 2200, 2000              # uebliche Blattgroesse


def pfad(name):
    ek, un = os.path.join(B.EK, "dist", "svg"), os.path.join(B.EK, "src")
    if name[:4].isdigit() and name[4:] in ("r", "t"):
        return os.path.join(ek, f"{name[:4]}-{'relaxation' if name[4] == 'r' else 'tension'}.svg")
    if name[:4].isdigit() and name[4:] in ("S", "F"):    # hochaufgeloeste Fassung
        neu = os.path.join(un, "images-ai", f"{name[:4]}-{name[4]} new.ai.png")
        return neu if os.path.exists(neu) else os.path.join(un, "images-ai", f"{name[:4]}-{name[4]}.ai.png")
    if name.startswith("ai"):
        return os.path.join(un, "images-ai", name[2:] + ".ai.png")
    if name.startswith("f"):
        return os.path.join(un, "images-png", name + ".svg.png")
    return os.path.join(un, "images-png-unknown", name + ".svg.png")


@lru_cache(None)
def _roh(name, s):
    pf = pfad(name)
    if pf.endswith(".svg"):
        import io
        import resvg_py
        text, w, h = B.svg_nur_linien(open(pf, encoding="utf8").read())
        a = np.asarray(Image.open(io.BytesIO(bytes(resvg_py.svg_to_bytes(svg_string=text, zoom=8)))).convert("RGBA"))
        m = a[..., 3].astype(np.float32) / 255
        z = 8.0
    else:
        m, z = B.lade_png(pf, 1), 1.0
    m = B.saeubern(m)
    if s != z:
        b = Image.fromarray((m * 255).astype(np.uint8))
        m = np.asarray(b.resize((round(b.width * s / z), round(b.height * s / z)), Image.LANCZOS), np.float32) / 255
    return m


def lade(name, s=1.0, x=0, y=0, r=10, loch=(), form=None, spiegel=False, ohne=()):
    """Vorlage im Massstab s, linke obere Ecke bei (x, y). SVG: s = Pixel je SVG-Einheit, PNG: Faktor.

    loch und ohne sind in Koordinaten der (gespiegelten, skalierten) Vorlage ohne Verschiebung.
    """
    m = _roh(name, s)
    if spiegel:
        m = m[:, ::-1]
    for p in ohne:
        m = m * ~flaeche(p, m.shape)
    F = fuellen(m > 0.5, r, loch)
    h, w = form or (H, W)
    o = []
    for a in (m, F):
        z = np.zeros((h, w), a.dtype)
        x0, y0 = max(0, x), max(0, y)
        q = a[y0 - y:h - y, x0 - x:w - x]
        z[y0:y0 + q.shape[0], x0:x0 + q.shape[1]] = q
        o.append(z)
    return Teil(*o)


# ----------------------------------------------------------------------- Blatt
class Blatt:
    def __init__(self, form=(H, W)):
        self.m = np.zeros(form, np.float32)

    def lege(self, *teile):
        for t in teile:
            self.m = np.maximum(self.m * ~t.F, t.L)
        return self

    def decke(self, *polys):
        for p in polys:
            self.m = self.m * ~flaeche(p, self.m.shape)
        return self

    def linie(self, pts, w=STRICH, spitz=False, rund=True):
        self.m = np.maximum(self.m, striche(self.m.shape, kurve(pts) if rund and len(pts) > 2 else pts, w, spitz))
        return self

    def muskel(self, *linien, w=STRICH):
        for l in linien:
            self.linie(l, w, True)
        return self

    def eck(self, pts, w=STRICH, zu=True, decken=True):
        """Vieleck mit geraden Kanten."""
        if decken:
            self.decke(pts)
        return self.linie(list(pts) + ([pts[0]] if zu else []), w, rund=False)

    def rundeck(self, pts, r=18, w=STRICH):
        """Vieleck mit runden Ecken (Polster)."""
        k = rund_ecken(pts, r)
        self.decke(k)
        return self.linie(np.vstack([k, k[:1]]), w, rund=False)

    def rohr(self, a, b, d=24, w=STRICH, enden=True):
        """Gerade Stange oder Strebe der Dicke d."""
        a, b = np.array(a, float), np.array(b, float)
        e = (b - a) / np.hypot(*(b - a))
        q = np.array([-e[1], e[0]]) * d / 2
        self.decke([a + q, b + q, b - q, a - q])
        if enden:
            return self.linie([a + q, b + q, b - q, a - q, a + q], w, rund=False)
        self.linie([a + q, b + q], w)
        return self.linie([a - q, b - q], w)

    def bogenrohr(self, pts, d=24, w=STRICH, enden=True, rund=True):
        k = kurve(pts) if rund else rund_ecken(pts, d * 1.4, False)
        t = np.gradient(k, axis=0)
        t /= np.maximum(1e-6, np.hypot(t[:, 0], t[:, 1]))[:, None]
        q = np.stack([-t[:, 1], t[:, 0]], -1) * d / 2
        p = np.vstack([k + q, (k - q)[::-1]])
        voll = striche(self.m.shape, k, d)
        self.m = self.m * ~voll
        if enden:
            return self.linie(np.vstack([p, p[:1]]), w, rund=False)
        self.linie(k + q, w, rund=False)
        return self.linie(k - q, w, rund=False)

    def sauber(self, d=24):
        """Kruemel entfernen: Linienreste, die in alle Richtungen kleiner als d sind."""
        lab, _ = ndi.label(self.m > 0.3, np.ones((3, 3)))
        weg = [i for i, b in enumerate(ndi.find_objects(lab), 1) if np.hypot(b[0].stop - b[0].start, b[1].stop - b[1].start) < d]
        if weg:
            self.m = self.m * ~np.isin(lab, weg)
        return self

    def ellipse(self, m, a, b, w0=0, w=STRICH, decken=True):
        t = np.linspace(0, 2 * np.pi, 120)
        p = np.stack([a * np.cos(t), b * np.sin(t)], -1) @ drehmatrix(w0).T + np.array(m, float)
        if decken:
            self.decke(p)
        return self.linie(p, w, rund=False)


def rund_ecken(pts, r, zu=True):
    p = np.array(pts, float)
    n = len(p)
    o = []
    for i in range(n):
        if not zu and i in (0, n - 1):
            o.append(p[i][None])
            continue
        a, b, c = p[i - 1], p[i], p[(i + 1) % n]
        la, lc = np.hypot(*(a - b)), np.hypot(*(c - b))
        s = min(r, la / 2, lc / 2)
        a, c = b + (a - b) / la * s, b + (c - b) / lc * s
        t = np.linspace(0, 1, 10)[:, None]
        o.append((1 - t)**2 * a + 2 * t * (1 - t) * b + t**2 * c)
    return np.vstack(o)


# --------------------------------------------------------------------- Ausgabe
UEBUNGEN = {}


def uebung(id_, quellen):
    def f(fn):
        UEBUNGEN[id_] = (fn, quellen)
        return fn
    return f


def beschnitt(ms):
    a = np.any(ms, axis=0)
    ys, xs = np.where(a.any(1))[0], np.where(a.any(0))[0]
    r = 20
    y0, y1, x0, x1 = max(0, ys[0] - r), ys[-1] + r, max(0, xs[0] - r), xs[-1] + r
    return [m[y0:y1, x0:x1] for m in ms]


def als_svg(m, pf, quellen):
    import potrace
    d = []
    f = lambda p: f"{p.x:.1f} {p.y:.1f}"
    for c in potrace.Bitmap(~m).trace(turdsize=30, alphamax=1.0, opttolerance=0.5):
        d.append("M" + f(c.start_point))
        for s in c.segments:
            d.append(f"L{f(s.c)}L{f(s.end_point)}" if s.is_corner else f"C{f(s.c1)} {f(s.c2)} {f(s.end_point)}")
        d.append("z")
    h, w = m.shape
    open(pf, "w").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">\n'
        f"<!-- Bearbeitung der Everkinetic-Zeichnungen {quellen}, CC BY-SA 4.0 -->\n"
        f'<g fill="#333" fill-rule="evenodd"><path d="{"".join(d)}"/></g>\n</svg>\n')


def schau(ms, pf, raster=True, breite=1000):
    """Bilder nebeneinander auf dunklem Grund, mit Koordinatenraster alle 100 Einheiten."""
    o = []
    for m in ms:
        ys, xs = np.where(m.any(1))[0], np.where(m.any(0))[0]
        o.append((xs[0], ys[0], xs[-1], ys[-1]))
    x0, y0 = min(b[0] for b in o) - 20, min(b[1] for b in o) - 20
    x1, y1 = max(b[2] for b in o) + 20, max(b[3] for b in o) + 20
    s = min(breite / (x1 - x0), breite * 1.1 / (y1 - y0))
    gr = (round((x1 - x0) * s), round((y1 - y0) * s))
    bl = Image.new("RGB", (gr[0] * len(ms) + 8 * (len(ms) - 1), gr[1]), (90, 90, 90))
    for i, m in enumerate(ms):
        q = Image.fromarray((m * 255).astype(np.uint8)).resize(gr, Image.LANCZOS, box=(x0, y0, x1, y1)) \
            if x0 >= 0 and y0 >= 0 and x1 <= m.shape[1] and y1 <= m.shape[0] else \
            Image.fromarray((np.pad(m, 60) * 255.0).astype(np.uint8)).resize(gr, Image.LANCZOS, box=(x0 + 60, y0 + 60, x1 + 60, y1 + 60))
        t = Image.new("RGB", gr, (18, 24, 21))
        if raster:
            d = ImageDraw.Draw(t)
            f = ImageFont.load_default(13)
            for v in range(int(x0 // 100 + 1) * 100, int(x1), 100):
                d.line([((v - x0) * s, 0), ((v - x0) * s, gr[1])], fill=(40, 70, 90) if v % 500 else (110, 70, 40))
                d.text(((v - x0) * s + 2, 0), str(v), fill=(120, 170, 200), font=f)
            for v in range(int(y0 // 100 + 1) * 100, int(y1), 100):
                d.line([(0, (v - y0) * s), (gr[0], (v - y0) * s)], fill=(40, 70, 90) if v % 500 else (110, 70, 40))
                d.text((2, (v - y0) * s), str(v), fill=(120, 170, 200), font=f)
        t.paste(Image.new("RGB", gr, "white"), (0, 0), q)
        bl.paste(t, (i * (gr[0] + 8), 0))
    bl.save(pf)


def main():
    arg = sys.argv[1:]
    ziel = None
    if arg[:1] == ["--schau"]:
        ziel, arg = arg[1], arg[2:]
    for i in arg or UEBUNGEN:
        fn, q = UEBUNGEN[i]
        ms = [ndi.gaussian_filter(b.sauber().m, 1.0) > 0.45 for b in fn()]
        if ziel:
            schau(ms, os.path.join(ziel, i + ".png"))
        else:
            for n, m in enumerate(beschnitt(ms), 1):
                als_svg(m, os.path.join(B.EIGEN, f"{i}_{n}.svg"), q)
        print(i)


# ==================================================================== Uebungen
def P(pts, dx=0, dy=0):
    """Punkte verschieben (Vorlagen- in Blattkoordinaten)."""
    return [(x + dx, y + dy) for x, y in pts]


# --- Rudern sitzend (Seitenansicht nach rechts, Vorlage 0025)
R_KABEL = {"S": [(797, 395), (1500, 395), (1500, 600), (797, 600)], "F": [(504, 400), (1500, 400), (1500, 540), (504, 520)]}
R_PLATTE = [[(818, 690), (904, 580), (930, 580), (1100, 690), (1100, 720), (960, 950), (900, 950), (780, 812), (800, 818), (850, 862),
             (880, 896), (930, 892), (952, 850), (975, 800), (1012, 735), (1010, 700), (980, 655), (952, 665), (950, 625), (925, 617)]]
R_BANK = [[(50, 690), (134, 688), (134, 702), (150, 740), (185, 775), (270, 782), (345, 768), (440, 732), (470, 714), (470, 700), (590, 700),
           (598, 716), (612, 738), (625, 840), (50, 840)]]


def rudern_unten(x, y, fuss=None):
    """Huefte und Beine; fuss = neuer Knoechel (Knie gebeugt)."""
    t = lade("0025S", .75, x, y, ohne=R_PLATTE + R_BANK + [[(797, 395), (1500, 395), (1500, 580), (797, 600)]])
    t = t.nur(P([(100, 604), (215, 615), (300, 560), (330, 545), (420, 500), (640, 500), (850, 640), (1100, 560), (1100, 950), (100, 950)], x, y))
    if fuss:
        t = t.pose(P([(290, 660), (612, 590), (860, 800)], x, y), P([(290, 660), (612, 590), fuss], x, y))
    return t


def rudern_oben(bild, x, y):
    """Rumpf mit Armen; die Faeuste sind leer (Buegel entfernt)."""
    b = R_KABEL[bild]
    if bild == "S":
        buegel = [[(660, 340), (680, 300), (830, 300), (830, 520), (660, 520), (670, 481), (700, 480), (745, 462), (762, 420), (760, 390),
                   (735, 352), (700, 341), (690, 349), (675, 342)]]
        t = lade("0025S", .75, x, y, ohne=buegel + [b])
        return t.nur(P([(40, 0), (400, 0), (400, 250), (900, 300), (900, 510), (400, 500), (345, 500), (345, 560), (310, 590), (230, 632), (100, 628)], x, y))
    buegel = [[(375, 340), (380, 305), (520, 305), (520, 530), (375, 530), (381, 486), (410, 488), (455, 465), (475, 420), (468, 385),
               (445, 352), (410, 342), (400, 349), (390, 343)]]
    t = lade("0025F", .75, x, y, ohne=buegel + [b])
    return t.nur(P([(0, 0), (400, 0), (400, 250), (600, 300), (600, 500), (400, 500), (380, 530), (340, 570), (250, 625), (150, 620), (100, 560)], x, y))


@uebung("seated-row-machine", "0025")
def seated_row_machine():
    o = []
    x, y = 300, 100
    beine = rudern_unten(x, y, (700, 960))
    for bild in "SF":
        b = Blatt()
        k = rudern_oben(bild, x, y)
        hand = (1008, 505)
        if bild == "F":
            k = k.dreh(5, (196 + x, 575 + y), (134 + x, 575 + y))
            hand = (680, 512)
        arm = {"S": [(560, 380), (740, 440), (930, 480), (985, 430), (1100, 440), (1100, 600), (940, 560), (720, 540), (560, 500)],
               "F": [(330, 420), (560, 420), (600, 480), (640, 430), (800, 440), (800, 600), (660, 570), (480, 700), (330, 640)]}[bild]
        # Gestell: Bodenrohr, Saeule mit Gewichten, Ausleger, Sitz
        b.rohr((470, 1128), (1270, 1128), 34)
        b.rundeck([(1190, 90), (1330, 90), (1330, 1146), (1190, 1146)], 30)
        b.linie([(1226, 128), (1226, 700)]).linie([(1294, 128), (1294, 700)])
        for h in range(700, 1100, 48):
            b.eck([(1212, h), (1308, h), (1308, h + 48), (1212, h + 48)], 8)
        b.rohr((800, 150), (1190, 150), 40)
        b.rohr((560, 900), (560, 1112), 40)
        b.rundeck([(420, 858), (770, 858), (770, 906), (420, 906)], 22)
        dreh = (850, 150)
        # hinterer Arm und Rumpf, davor Brustpolster, davor vorderer Arm
        b.lege(k)
        b.rohr((655, 590), (800, 590), 30).rohr((800, 560), (800, 1112), 36)
        b.rundeck([(618, 395), (662, 395), (662, 645), (618, 645)], 18)
        b.rohr(dreh, (hand[0], hand[1] - 40), 26).rohr((hand[0], hand[1] - 62), (hand[0], hand[1] + 92), 26)
        b.ellipse(dreh, 26, 26)
        b.lege(k.nur(arm))
        b.lege(beine)
        o.append(b)
    return o


# --- Baeuchlings auf der Schraegbank (Seitenansicht, Koerper 0073 waagerecht aufgebaut, dann gekippt)
SX, SY, SW = 500, 800, -42     # Lage des Koerpers auf dem Blatt, Neigung
SM = (SX + 600, SY + 150)      # Drehpunkt der Neigung


def schraeg(p):
    """Punkt am waagerechten Koerper -> Blatt."""
    return tuple(drehmatrix(SW) @ (np.array(p, float) + (SX, SY) - SM) + SM)


def liege_koerper():
    t = lade("0073F", .4, SX, SY, spiegel=True)
    t = t.ohne(P([(700, 252), (760, 252), (772, 243), (786, 205), (800, 225), (830, 230), (880, 222), (898, 222), (925, 225), (1000, 219), (1035, 208),
                  (1088, 160), (1300, 160), (1300, 1000), (600, 1000), (600, 300)], SX, SY))
    t.linie(P([(760, 251), (800, 254), (850, 245), (900, 220)], SX, SY))
    return t


def liege_arm(ellbogen, hand, bild="S"):
    """Arm mit Kurzhantel aus 0024, im Koordinatensystem des waagerechten Koerpers."""
    if bild == "S":
        t = lade("0024S", .6, 0, 0, ohne=[[(300, 435), (423, 435), (438, 480), (447, 530), (447, 536), (300, 540)],
                                          [(502, 370), (700, 300), (700, 540), (505, 540), (497, 500), (500, 410)]])
        t = t.nur([(440, 190), (470, 170), (540, 170), (549, 215), (535, 260), (513, 300), (513, 372), (505, 400), (508, 530), (620, 530), (620, 640),
                   (370, 640), (370, 530), (440, 530), (415, 440), (415, 290), (430, 250), (437, 215)])
        alt = [(480, 200), (465, 390), (485, 590)]
    else:
        t = lade("0024F", .6, 0, 0)
        t = t.nur([(296, 170), (290, 90), (310, 60), (400, 50), (520, 60), (525, 130), (490, 165), (455, 143), (430, 160), (390, 160), (377, 200), (366, 232),
                   (385, 226), (460, 226), (460, 330), (230, 330), (230, 226), (305, 226)])
        alt = [(480, 130), (335, 100), (350, 275)]
    return t.pose(alt, P([(850, 150), ellbogen, hand], SX, SY))


def schraegbank(b, unten=430, oben=880):
    """Polster und Gestell; das Polster liegt am Bauch an."""
    pts = [schraeg(p) for p in ((unten, 262), (oben, 262), (oben, 306), (unten, 306))]
    boden = 1335
    m, f = np.array(schraeg((560, 306))), np.array(schraeg((800, 306)))
    b.rohr((m[0] - 130, boden), (f[0] + 160, boden), 30)
    b.rohr((m[0], m[1]), (m[0], boden - 15), 36)
    b.rohr((f[0], f[1]), (f[0] + 90, boden - 15), 30)
    b.rundeck(pts, 20)


@uebung("chest-supported-dumbbell-row", "0073 und 0024")
def chest_supported_dumbbell_row():
    o = []
    for bild in "SF":
        b = Blatt()
        k = liege_koerper()
        arm = liege_arm((725, 290), (590, 440)) if bild == "S" else liege_arm((680, 70), (600, 230), "F")
        fern = arm.schieb(45, 5)
        b.lege(fern.dreh(SW, SM).strich())
        schraegbank(b)
        b.lege(k.dreh(SW, SM).strich()).lege(arm.dreh(SW, SM).strich())
        o.append(b)
    return o


def griff(b, hand, zu, laenge=78, breite=46, w=13):
    """Einhandgriff am Kabel: Stange durch die Faust, Buegel laeuft zum Kabel. Vor der Faust zeichnen."""
    m, z = np.array(hand, float), np.array(zu, float)
    e = (z - m) / np.hypot(*(z - m))
    q = np.array([-e[1], e[0]])
    sp = m + e * laenge
    b.linie([sp, z], 7)
    for v in (-1, 1):
        b.rohr(m + q * breite * v, sp + q * 7 * v, w, 6)
    b.rohr(m - q * (breite + 9), m + q * (breite + 9), 22, 7)
    b.ellipse(sp, 11, 11, 0, 7)


# --- Halbkniend, ein Arm am Kabel (Beine 443c)
def knie_unten(x, y):
    t = lade("443c", .6, x, y).nur(P([(150, 1130), (276, 1120), (276, 1000), (289, 1000), (290, 945), (300, 850), (321, 800), (380, 844), (440, 850), (505, 838), (530, 800),
                                      (800, 850), (800, 1450), (0, 1450), (0, 1130)], x, y))
    t = t.ohne(P([(150, 700), (240, 700), (290, 905), (345, 930), (340, 950), (290, 952), (295, 985), (293, 1012), (200, 1090), (150, 1090)], x, y))
    return t.linie(P([(303, 880), (297, 940), (290, 1000), (292, 1030)], x, y)).dazu(P([(320, 800), (520, 800), (520, 1000), (300, 1000)], x, y))


ARM_HAENGT = [(110, 285), (200, 290), (192, 330), (188, 360), (150, 398), (152, 420), (122, 480), (113, 500), (113, 560), (104, 640), (135, 640), (190, 668),
              (180, 690), (140, 690), (140, 760), (60, 790), (20, 790), (10, 400), (60, 330)]


@uebung("one-arm-cable-lat-pull-around", "ohne Nummer 443, 949, 318")
def pull_around():
    x, y = 500, 300
    kabel = (330, 560)
    # Start: Arm quer vor dem Koerper zum Kabel gestreckt
    a = Blatt()
    ox, oy = x - 215, y - 22
    o = lade("949a", .42, ox, oy, ohne=[[(180, 200), (365, 200), (365, 326), (338, 308), (322, 312), (298, 350), (318, 384), (340, 402), (357, 405), (362, 425), (385, 480),
                                          (415, 525), (440, 553), (470, 572), (520, 594), (519, 650), (300, 680), (180, 560)]])
    o = o.nur(P([(180, 230), (800, 230), (800, 840), (760, 846), (700, 860), (660, 870), (590, 864), (560, 800), (300, 600)], ox, oy))
    arm = lade("443a", .6, x + 170, y + 250).nur(P(ARM_HAENGT, x + 170, y + 250))
    fern = arm.dreh(4, (x + 330, y + 560), (x + 345, y + 590))
    a.lege(fern.strich(), knie_unten(x, y).strich())
    griff(a, (ox + 345, oy + 350), kabel)
    a.lege(o.strich())
    # Ende: Ellenbogen an der Huefte
    b = Blatt()
    dx, dy = x + 158, y + 233
    r = lade("443a", .6, dx, dy).nur(P([(0, 0), (500, 0), (500, 270), (372, 300), (420, 420), (380, 420), (375, 590), (340, 612), (260, 625), (170, 600), (190, 668), (180, 690),
                                        (140, 690), (140, 760), (60, 790), (0, 790)], dx, dy))
    b.lege(knie_unten(x, y).strich(), r.strich())
    ax, ay = dx - 432, dy + 25
    f = lade("318a", .54, ax, ay, spiegel=True).nur(P([(790, 255), (1000, 220), (1000, 620), (690, 620), (690, 560), (715, 540), (780, 540), (782, 510), (800, 440), (818, 420), (786, 340), (770, 300)], ax, ay))
    b.lege(f.strich())
    griff(b, (ax + 745, ay + 572), kabel, 95)
    b.lege(f.strich())
    return a, b


# --- Oberkoerper mit beiden Armen zur Seite gestreckt (651a, Haende aus 0025), breiter Stand 0140
def dreh_oben(x, y):
    """Rumpf und Kopf nach links gedreht, beide Faeuste bei (x + 158, y + 425) uebereinander."""
    t = lade("651a", .42, x, y).nur(P([(350, 0), (767, 0), (767, 500), (665, 640), (600, 690), (500, 700), (400, 665), (380, 470), (440, 470), (442, 455), (436, 430),
                                       (300, 425), (300, 300)], x, y))
    t.linie(P([(436, 452), (400, 452), (370, 456), (330, 460), (290, 462)], x, y)).dazu(P([(300, 390), (450, 380), (450, 452), (300, 458)], x, y))
    ux, uy = x - 547, y + 18
    u = rudern_oben("S", 0, 0).spiegel(1334 / 2).nur([(520, 200), (862, 200), (862, 560), (520, 560)]).schieb(ux, uy).dreh(0, (x + 317, y + 425), s=.88)
    o = Teil(np.maximum(t.L * ~u.F, u.L), t.F | u.F)
    o = o.radiere(P([(288, 345), (347, 345), (347, 402), (288, 402)], x, y))
    return o.linie(P([(285, 375), (315, 384), (350, 385)], x, y), 9).linie(P([(290, 328), (317, 320), (345, 312)], x, y), 8)


def beine_breit(x, y, s=.7):
    k = s / .6
    return lade("0140F", s, x, y).nur(P([(480 * k, 568 * k), (690 * k, 560 * k), (900 * k, 568 * k), (1000 * k, 1500 * k), (300 * k, 1500 * k)], x, y))


@uebung("cable-torso-rotation", "ohne Nummer 651, 0025, 0140")
def cable_torso_rotation():
    o = []
    for seite in "lr":
        b = Blatt()
        bx, by = 300, 200
        unten = beine_breit(bx, by).strich()
        t = dreh_oben(bx + 793 - 525, by - 2)
        hand = (bx + 793 - 525 + 112, by + 438)
        if seite == "r":
            t, hand = t.spiegel(bx + 793), (2 * (bx + 793) - hand[0], hand[1])
        t = t.strich()
        b.lege(unten)
        if seite == "r":
            b.lege(t)
        griff(b, hand, (120, by + 438), 100 if seite == "l" else 120)
        b.lege(t if seite == "l" else t.nur([(hand[0] - 45, 0), (2100, 0), (2100, 900), (hand[0] - 45, 900)]))
        o.append(b)
    return o


# --- Stehend, halb von vorn: alle diese Vorlagen zeigen denselben Mann in demselben Stand
def stand_unten(x, y):
    """Hose und Beine aus 0018F."""
    return lade("0018F", .63, x, y).nur(P([(400, 562), (584, 562), (620, 578), (680, 580), (735, 568), (752, 548), (1000, 548), (1000, 1300), (400, 1300)], x, y)).strich()


def stand_beine(x, y):
    return stand_unten(x, y).nur(P([(400, 772), (540, 772), (620, 800), (680, 770), (720, 772), (800, 722), (1000, 722), (1000, 1300), (400, 1300)], x, y))


def haende_vorn(x, y):
    """0094S: Arme haengen, Buegelgriffe vor den Oberschenkeln (ohne Band). Kabel gehen ab bei (660, 808) und (790, 788)."""
    dx, dy = x + 446, y - 6
    t = lade("0094S", .5, dx, dy, ohne=[[(180, 830), (206, 812), (250, 814), (262, 812), (300, 803), (335, 794), (400, 790), (420, 900), (150, 900)]])
    t = t.nur(P([(0, 0), (520, 0), (520, 790), (320, 800), (270, 815), (190, 822), (150, 835), (0, 818)], dx, dy))
    return t.strich()


def arme_y(x, y, links=(140, 105), rechts=(1110, 40)):
    """0238r: Arme schraeg nach oben, Griffe in den Haenden."""
    dx, dy = x + 61, y - 188
    t = lade("0238r", 5.2, dx, dy, ohne=[[(1058, 148), (1077, 176), (1400, 40), (1400, -50), (1100, -50)], [(-5, 280), (8, 292), (21, 316), (10, 330), (-5, 340)]])
    t = t.nur(P([(-50, -50), (1400, -50), (1400, 600), (720, 600), (720, 735), (695, 752), (640, 772), (610, 778), (515, 752), (480, 600), (-50, 600)], dx, dy))
    al, ar = P([(445, 515), (75, 345)], dx, dy), P([(715, 490), (1025, 185)], dx, dy)
    sl, sr = al[0], ar[0]
    nl, nr = P([links], x, y)[0], P([rechts], x, y)[0]
    k = [tuple(np.array(q, float) for q in b) for b in (
        (sl, al[1], sl, nl), (sr, ar[1], sr, nr))]
    f = P([(580, 300), (590, 740), (500, 640), (520, 720), (690, 700), (560, 520), (650, 520), (640, 300)], dx, dy)
    for a, b in ((0, 1), (2, 3), (5, 6), (4, 6), (0, 7)):
        k.append(tuple(np.array(q, float) for q in (f[a], f[b], f[a], f[b])))
    return t.biege(k).strich()


@uebung("cable-y-raise", "0094, 0238, 0018")
def cable_y_raise():
    x, y = 300, 350
    a, b = Blatt(), Blatt()
    a.lege(stand_beine(x, y), haende_vorn(x, y))
    a.linie(P([(660, 806), (1150, 1150)], x, y), 7).linie(P([(792, 786), (180, 1230)], x, y), 7)
    t = arme_y(x, y).linie(P([(478, 402), (500, 418), (522, 436), (556, 470)], x, y))
    b.lege(stand_unten(x, y), t)
    b.linie(P([(128, 176), (1150, 1150)], x, y), 7).linie(P([(1118, 124), (180, 1230)], x, y), 7)
    return a, b


@uebung("incline-dumbbell-y-raise", "0073 und 0024")
def incline_dumbbell_y_raise():
    o = []
    for bild in "SF":
        b = Blatt()
        k = liege_koerper()
        arm = liege_arm((725, 290), (590, 440)) if bild == "S" else liege_arm((1010, 180), (1215, 160))
        fern = arm.schieb(45, 5) if bild == "S" else arm.schieb(30, -75).ohne(P([(0, -500), (985, -500), (985, 500), (0, 500)], SX, SY))
        b.lege(fern.dreh(SW, SM).strich())
        schraegbank(b)
        b.lege(k.dreh(SW, SM).strich()).lege(arm.dreh(SW, SM).strich())
        o.append(b)
    return o


# --- Sitzend, halb von vorn (Unterkoerper und Sitz 0003F); Bund bei x 470..655, y 815
def sitz_unten(x, y):
    t = lade("0003F", .55, x, y).nur(P([(420, 820), (465, 806), (520, 824), (600, 826), (650, 812), (662, 795), (690, 820), (1100, 820), (1100, 1640), (560, 1640), (440, 1290), (505, 1205),
                                        (505, 1100), (420, 1000)], x, y))
    return t.strich()


def sitz_lehne(b, x, y, kopf=330):
    """Steile Lehne hinter dem Ruecken samt Strebe."""
    b.bogenrohr(P([(385, 700), (240, 1290), (520, 1290)], x, y), 36, rund=False)
    b.rundeck(P([(470, 1075), (332, 1040), (300, kopf + 60), (340, kopf), (610, kopf - 40), (655, kopf + 20), (668, 900)], x, y), 40)


def arme_kopf(x, y):
    """0193r: Haende hinter dem Kopf, Ellenbogen nach oben. Bund wie sitz_unten."""
    dx, dy = x + 4, y + 62
    k = 5.1 / 5.5
    q = lambda *p: [(a * k, c * k) for a, c in p]
    t = lade("0193r", 5.1, dx, dy, ohne=[q((0, 0), (412, 0), (412, 396), (424, 440), (424, 480), (0, 700)), q((817, 280), (1300, 280), (1300, 560), (800, 560), (806, 420), (816, 400))])
    t = t.nur(P(q((380, 250), (850, 250), (850, 560), (740, 650), (715, 830), (610, 842), (505, 812), (470, 760), (400, 560)), dx, dy))
    t.linie(P(q((412, 398), (420, 420), (424, 450)), dx, dy), 10)
    t.linie(P(q((676, 326), (660, 345)), dx, dy), 9).linie(P(q((515, 350), (536, 380)), dx, dy), 9)
    return t.strich()


@uebung("katana-cable-triceps-extension", "0193, 0238, 0003")
def katana():
    x, y = 500, 300
    a, b = Blatt(), Blatt()
    for bl in (a, b):
        u = (560, 420) if bl is a else None
        if bl is a:
            bl.linie(P([(540, 330), (1090, 1090)], x, y), 7).linie(P([(620, 330), (40, 1150)], x, y), 7)
        else:
            bl.linie(P([(120, 315), (1090, 1090)], x, y), 7).linie(P([(925, 290), (40, 1150)], x, y), 7)
        sitz_lehne(bl, x, y)
        bl.lege(sitz_unten(x, y))
    a.lege(arme_kopf(x, y))
    b.lege(arme_y(x - 105, y + 250, (240, 10), (1010, -30)).linie(P([(420, 675), (440, 700), (462, 740)], x, y)))
    return a, b


def arme_seit(x, y, links=None, rechts=None, hanteln=False):
    """0018F: Arme seitlich gehoben. Faeuste bei (150, 370) und (1030, 165); links, rechts = neue Faustmitten."""
    o = [[(400, 565), (580, 573), (800, 573), (800, 1300), (400, 1300)]]
    if not hanteln:
        o += [[(30, 240), (184, 240), (182, 314), (160, 328), (105, 350), (105, 372), (122, 408), (150, 422), (172, 420), (172, 500), (30, 500)],
              [(166, 280), (296, 280), (296, 500), (166, 500), (174, 418), (174, 330)],
              [(900, 145), (960, 138), (1000, 118), (1040, 116), (1200, 90), (1200, 0), (900, 0)], [(1034, 100), (1200, 60), (1200, 300), (1036, 300), (1033, 205)],
              [(946, 230), (953, 226), (972, 203), (1003, 186), (1033, 206), (1036, 260), (946, 260)]]
    t = lade("0018F", .63, x, y, ohne=o)
    if not hanteln:
        t.linie(P([(160, 331), (180, 322), (215, 316), (250, 315), (300, 310)], x, y)).linie(P([(170, 412), (205, 405), (245, 390), (300, 384)], x, y))
        t.linie(P([(1000, 127), (1040, 125), (1062, 140), (1070, 168), (1060, 198), (1034, 206)], x, y)).linie(P([(1046, 150), (1050, 170), (1044, 188)], x, y), 7)
        t.dazu(P([(160, 331), (300, 312), (300, 384), (170, 412)], x, y), P([(990, 130), (1040, 127), (1065, 150), (1060, 195), (1034, 204), (1000, 175)], x, y))
    t = t.nur(P([(0, 0), (1250, 0), (1250, 400), (800, 400), (775, 545), (750, 565), (735, 574), (680, 588), (620, 586), (570, 568), (560, 500), (400, 500), (0, 520)], x, y))
    if links or rechts:
        k = []
        for alt, neu in (((480, 325), (150, 370)), links), (((770, 255), (1030, 165)), rechts):
            k.append([np.array(q, float) for q in P([alt[0], alt[1], alt[0], neu or alt[1]], x, y)])
        for a, c in (((600, 100), (620, 540)), ((540, 330), (590, 540)), ((735, 330), (740, 540)), ((540, 300), (720, 300)), ((640, 60), (660, 200))):
            k.append([np.array(q, float) for q in P([a, c, a, c], x, y)])
        t = t.biege(k)
    return t.strich()


def arm_haengt_r(x, y):
    """0008S: Rumpf mit haengenden Armen, linke Bildseite haelt den Griff (Kabel ab (235, 770) + Versatz)."""
    dx, dy = x + 276, y + 21
    t = lade("0008S", .89, dx, dy, ohne=[[(180, 772), (215, 770), (270, 772), (285, 765), (285, 900), (150, 900)]])
    return t.nur(P([(0, 0), (600, 0), (600, 700), (487, 690), (450, 715), (360, 735), (280, 758), (260, 775), (200, 775), (150, 700)], dx, dy)).strich()


@uebung("cable-lateral-raise", "0008 und 0018")
def cable_lateral_raise():
    x, y = 300, 250
    a, b = Blatt(), Blatt()
    a.lege(stand_unten(x, y), arm_haengt_r(x, y)).linie(P([(530, 775), (1180, 1170)], x, y), 7)
    t = arme_seit(x, y)
    rest = arm_haengt_r(x, y).nur(P([(682, 252), (700, 228), (1000, 228), (1000, 800), (735, 700), (720, 560)], x, y))
    t = t.nur(P([(0, 0), (720, 0), (720, 190), (698, 225), (680, 250), (688, 290), (740, 310), (735, 700), (0, 700)], x, y))
    b.lege(stand_unten(x, y), t, rest)
    griff(b, P([(145, 368)], x, y)[0], P([(1180, 1170)], x, y)[0], 95)
    b.lege(t.nur(P([(0, 200), (560, 200), (500, 500), (0, 500)], x, y)))
    return a, b


def arme_hoch(x, y):
    """0004F: Arme gestreckt ueber Kopf, Faeuste ohne Stange bei (490, -60) und (770, -90)."""
    dx, dy = x - 22, y - 340
    t = lade("0004F", .63, dx, dy, ohne=[[(0, 0), (445, 0), (446, 276), (462, 306), (470, 306), (440, 340), (0, 420)], [(546, 300), (545, 250), (735, 215), (732, 262), (738, 285)],
                                         [(842, 180), (1300, 0), (1300, 300), (840, 268)], [(470, 280), (505, 282), (500, 310), (463, 304)]])
    t = t.nur(P([(420, 0), (900, 0), (900, 620), (800, 830), (790, 895), (760, 912), (700, 930), (620, 922), (590, 895), (585, 838), (420, 600)], dx, dy))
    return t.linie(P([(447, 285), (447, 300), (456, 325), (460, 345)], dx, dy)).strich()


@uebung("overhead-cable-triceps-extension", "0193, 0004, 0018")
def overhead_cable_triceps_extension():
    x, y = 300, 550
    a, b = Blatt(), Blatt()
    a.linie(P([(700, 150), (1100, 1080)], x, y), 7).lege(stand_unten(x, y), arme_kopf(x + 104, y - 250))
    k = P([(630, 120)], x, y)[0]
    b.linie([k, P([(1100, 1080)], x, y)[0]], 7)
    for h in ((490, -60), (770, -92)):
        b.rohr(k, P([h], x, y)[0], 20)
    b.ellipse(k, 16, 16).lege(stand_unten(x, y), arme_hoch(x, y))
    return a, b


# --- Klimmzuege: 0091 von vorn, 0087 von hinten
def scheibe(b, m, r):
    """Hantelscheibe von vorn."""
    b.ellipse(m, r, r).ellipse(m, r * .8, r * .8, 0, 6).ellipse(m, r * .2, r * .2)


@uebung("weighted-pull-up", "0091")
def weighted_pull_up():
    o = []
    for name, dy, bund, m in (("0091S", 0, [(478, 748), (570, 766), (682, 744)], (575, 1010)), ("0091F", 53, [(386, 522), (480, 538), (585, 512)], (478, 790))):
        x, y = 300 + (0 if dy == 0 else 82), 100 - dy
        b = Blatt()
        b.lege(lade(name, .5, x, y).strich())
        g = P(bund, x, y)
        # Guertel, zwei Kettenstraenge, Scheibe vor den Oberschenkeln
        b.decke(np.vstack([kurve([(a, c - 4) for a, c in g]), kurve([(a, c + 44) for a, c in g])[::-1]]))
        b.linie([(a, c - 4) for a, c in g]).linie([(a, c + 44) for a, c in g])
        b.linie([(g[0][0], g[0][1] - 4), (g[0][0] - 3, g[0][1] + 44)]).linie([(g[2][0], g[2][1] - 4), (g[2][0] + 4, g[2][1] + 44)])
        mx, my = P([m], x, y)[0]
        for v in (-1, 1):
            p, q = np.array([g[1][0] + 75 * v, g[1][1] + 38.0]), np.array([mx, my - 25.0])
            n = 9
            w = np.degrees(np.arctan2(*(q - p)[::-1]))
            for i in range(n):
                b.ellipse(p + (q - p) * (i + .5) / n, np.hypot(*(q - p)) / n * .62, 7, w, 5)
        scheibe(b, (mx, my), 105)
        for v in (-1, 1):
            p, q = np.array([g[1][0] + 75 * v, g[1][1] + 38.0]), np.array([mx, my - 14.0])
            b.linie([p + (q - p) * .56, q], 7)
        o.append(b)
    return o


@uebung("band-assisted-pull-up", "0091")
def band_assisted_pull_up():
    o = []
    for name, dy, oben, knie in (("0091S", 0, (690, 84), (655, 1165)), ("0091F", 53, (608, 137), (590, 926))):
        x, y = 300 + (0 if dy == 0 else 82), 100 - dy
        b = Blatt()
        k = lade(name, .5, x, y).strich()
        b.lege(k)
        (ax, ay), (kx, ky) = P([oben, knie], x, y)
        # Band: um die Stange gelegt, unten um das Knie
        l, r = [(ax - 13, ay - 20), (kx - 62, ky - 90)], [(ax + 13, ay - 20), (kx + 40, ky - 105)]
        m = (ax, ay + 70)
        b.decke([(ax - 13, ay - 20), (ax + 13, ay - 20), (ax + 13, ay + 70), (ax - 13, ay + 70)])
        b.rundeck([(ax - 15, ay - 26), (ax + 15, ay - 26), (ax + 15, ay + 60), (ax - 15, ay + 60)], 10)
        for v, z in ((-1, (kx - 78, ky - 60)), (1, (kx + 50, ky - 78))):
            b.rohr((ax + 9 * v, ay + 58), z, 15, 7)
        b.bogenrohr([(kx - 78, ky - 66), (kx - 58, ky - 8), (kx - 8, ky + 14), (kx + 36, ky - 14), (kx + 50, ky - 84)], 17, 7)
        o.append(b)
    return o


@uebung("assisted-pull-up-machine", "0087")
def assisted_pull_up_machine():
    o = []
    for name, dx, dy, knie in (("0087S", 0, 0, (505, 1235)), ("0087F", 5, -22, (500, 912))):
        x, y = 400 + dx, 150 + dy
        b = Blatt()
        for sx, oy in ((430, 262), (1240, 128)):              # Saeulen
            b.rundeck([(sx - 22, 80), (sx + 22, 80), (sx + 22, 1720), (sx - 22, 1720)], 10)
        b.rohr((408, 1720), (1262, 1720), 40)
        b.rundeck([(300, 700), (408, 700), (408, 1700), (300, 1700)], 14)   # Gewichtsblock
        for h in range(1100, 1690, 60):
            b.linie([(312, h), (396, h)], 7)
        kx, ky = P([knie], x, y)[0]
        b.rohr((1218, ky + 70), (kx + 60, ky + 70), 34)
        b.rundeck([(kx - 120, ky - 10), (kx + 190, ky - 30), (kx + 215, ky + 26), (kx + 205, ky + 62), (kx - 120, ky + 80), (kx - 130, ky + 30)], 18)
        b.linie([(kx - 122, ky + 36), (kx + 212, ky + 14)], 7)
        t = lade(name, .5, x, y).strich()
        b.lege(t)
        o.append(b)
    return o


def kurzhantel(b, m, w, laenge=150, r=54, breite=46, vorn=True):
    """Kurzhantel schraeg von der Seite: zwei Scheiben als Ellipsen, w = Richtung der Stange."""
    e = np.array([np.cos(np.radians(w)), np.sin(np.radians(w))])
    m = np.array(m, float)
    b.rohr(m - e * laenge / 2, m + e * laenge / 2, 22)
    for v in (-1, 1):
        b.ellipse(m + e * laenge / 2 * v, breite * .62, r, w)


@uebung("seated-bent-over-rear-delt-raise", "0035")
def seated_bent_over_rear_delt_raise():
    o = []
    a = Blatt()
    x, y = 400, 100
    s = lade("0035S", .5, x, y, ohne=[[(0, 800), (150, 830), (270, 828), (274, 845), (270, 860), (180, 884), (20, 960), (0, 960)],
                                      [(537, 815), (900, 830), (900, 900), (560, 862), (534, 845)]])
    s.linie(P([(270, 822), (282, 845), (290, 868)], x, y)).linie(P([(545, 812), (530, 850)], x, y))
    # Haende hinter den Waden, davor sieht man nur die Scheiben
    for m in ((252, 806), (560, 800)):
        for d in (-14, 12):
            a.ellipse((x + m[0] + d * .5, y + m[1] + d), 58, 74, 0)
    a.lege(s.strich())
    b = Blatt()
    x2, y2 = x - 304, y + 5
    t = lade("0035F", .5, x2, y2, ohne=[[(86, 312), (130, 312), (180, 342), (235, 338), (262, 368), (340, 372), (340, 395), (480, 575), (488, 598), (478, 625), (440, 640), (320, 560), (60, 420), (80, 395)],
                                        [(1060, 600), (930, 630), (912, 598), (1080, 470), (1200, 400), (1245, 365), (1300, 305), (1340, 305), (1350, 330), (1350, 385), (1230, 435)]])
    t.linie(P([(338, 384), (290, 380), (230, 382), (170, 398), (110, 408), (86, 388)], x2, y2)).linie(P([(1175, 351), (1240, 362), (1300, 374), (1345, 386), (1362, 355)], x2, y2))
    for m in ((98, 318), (1355, 303)):
        b.ellipse(P([m], x2, y2)[0], 54, 66)
    b.lege(t.strich())
    for m in ((122, 394), (1330, 380)):
        p = P([m], x2, y2)[0]
        b.ellipse(p, 60, 74)
    o = [a, b]
    return o


@uebung("bent-over-dumbbell-row", "0026")
def bent_over_dumbbell_row():
    x, y = 300, 200
    q = lambda *p: P(p, x, y)
    ganz, unten = lade("0026S", .95, x, y), lade("0026F", .95, x, y)
    # Beine aus dem Bild ohne verdeckende Scheibe, Gesaess aus dem anderen
    beine = ganz.nur(q((570, 640), (690, 600), (700, 660), (770, 668), (880, 690), (884, 850), (905, 880), (905, 1130), (1000, 1200), (1000, 1340), (400, 1340), (400, 1100), (520, 1000), (520, 700)))
    beine = beine.ohne(q((884, 660), (910, 660), (910, 830), (886, 812)))
    beine.dazu(q((600, 640), (900, 560), (900, 800), (720, 800), (690, 760), (560, 790)))
    po = unten.nur(q((900, 470), (1000, 470), (1000, 760), (890, 835), (872, 825), (900, 740), (870, 735), (870, 700), (925, 600), (930, 520))).dazu(q((800, 520), (920, 490), (970, 600), (880, 800), (780, 760)))
    a, b = Blatt(), Blatt()
    for bl, t, f, n in ((a, unten, (455, 862), (702, 962)), (b, ganz, (482, 530), (758, 618))):
        if bl is b:
            rumpf = t.nur(q((300, 0), (700, 0), (1000, 300), (1000, 470), (905, 480), (905, 530), (820, 620), (822, 655), (780, 675), (745, 668), (700, 640), (690, 598), (540, 545), (520, 580), (420, 580), (430, 450), (300, 300)))
            rumpf = rumpf.ohne(q((200, 240), (400, 240), (400, 440), (200, 440)), q((250, 420), (436, 470), (424, 512), (250, 460)), q((536, 512), (700, 566), (694, 603), (532, 548)), q((816, 600), (900, 630), (900, 690), (800, 645), (806, 622)))
            rumpf.linie(q((533, 535), (524, 556), (512, 572))).linie(q((806, 610), (800, 640), (782, 660))).linie(q((694, 575), (690, 600), (706, 632)))
            rumpf.linie(q((560, 508), (600, 540), (650, 590), (690, 600)), 7, True)
        else:
            rumpf = t.nur(q((300, 0), (700, 0), (1000, 400), (920, 500), (925, 540), (790, 610), (790, 860), (778, 960), (770, 1000), (740, 1016), (690, 1000), (630, 960), (636, 920), (680, 860), (640, 620), (570, 560),
                            (562, 720), (520, 880), (506, 925), (470, 918), (380, 912), (380, 860), (430, 790), (420, 300), (300, 300)))
            rumpf = rumpf.ohne(q((200, 770), (396, 832), (384, 862), (200, 800)), q((512, 858), (640, 902), (632, 950), (505, 905)), q((768, 950), (860, 980), (860, 1040), (752, 990), (762, 970)))
            rumpf.linie(q((512, 868), (516, 890), (505, 912))).linie(q((766, 955), (764, 985), (748, 1000))).linie(q((640, 915), (630, 938), (640, 960)))
        bl.lege(beine.strich(), po.strich())
        paare = []
        for h in (f, n):
            m = np.array(q(h)[0], float)
            bl.ellipse(m + (78, -14), 44, 68, -8)
            paare.append(m + (-78, 14))
        fern = q((380, 440), (545, 440), (545, 940), (380, 940))
        bl.lege(rumpf.strich())
        for m in paare:
            bl.ellipse(m, 48, 72, -8).muskel([m + (18, -44), m + (28, 0), m + (18, 44)], w=7)
    return a, b


# --- Am Latzug von hinten: Unterkoerper und Sitz 0093S, Oberkoerper 0087
RK = .43 / .45


def latzug_unten(x, y):
    q = [(a * RK, c * RK) for a, c in [(60, 855), (180, 850), (243, 850), (252, 935), (268, 962), (330, 978), (400, 962), (436, 925), (520, 900), (560, 1400), (0, 1400), (0, 855)]]
    t = lade("0093S", .43, x, y, ohne=[[(0, 0), (75, 0), (75, 838), (55, 900), (0, 930)], [(75, 0), (90, 0), (90, 829), (75, 829)]])
    return t.nur(P(q, x, y)).strich()


def ruecken(name, x, y):
    """Oberkoerper 0087 so, dass der Bund auf latzug_unten(x, y) sitzt; dazu die Verschiebung."""
    bund = {"S": (530, 838), "F": (522, 530)}[name]
    dx, dy = round(x + 318 - bund[0]), round(y + 930 - bund[1])
    g = {"S": [(100, 0), (900, 0), (900, 500), (720, 520), (705, 620), (650, 700), (622, 790), (616, 818), (560, 838), (500, 845), (455, 830), (436, 812), (400, 600), (100, 500)],
         "F": [(100, 0), (900, 0), (900, 380), (640, 400), (605, 480), (612, 500), (570, 526), (510, 537), (460, 526), (436, 505), (400, 440), (250, 480), (100, 400)]}[name]
    return lade("0087" + name, .5, dx, dy).nur(P(g, dx, dy)), dx, dy


@uebung("behind-the-neck-lat-pulldown", "0087 und 0093")
def behind_the_neck_lat_pulldown():
    o = []
    x, y = 700, 500
    for name in "SF":
        b = Blatt()
        b.linie([(x + 42, 420), (x + 42, y + 890)]).linie([(x + 82, 420), (x + 82, y + 890)])
        t, dx, dy = ruecken(name, x, y)
        t = t.ohne(P([(808, 0), (1200, 0), (1200, 200), (808, 200)], dx, dy))
        b.lege(latzug_unten(x, y))
        m = P([(470, 158) if name == "S" else (500, 178)], dx, dy)[0]
        if name == "S":
            b.linie([(m[0], 420), m], 8).lege(t.strich())
        else:
            b.lege(t.strich())
            b.rohr(*P([(276, 216), (716, 141)], dx, dy), 20, 7, enden=False)
            b.linie([(m[0], 420), (m[0], m[1] - 10)], 8)
        # Enden der Stange
        for p in (P([(100, 222 if name == "S" else 246)], dx, dy)[0], P([(800, 106 if name == "S" else 134)], dx, dy)[0]):
            v = -1 if p[0] < x + 300 else 1
            b.rohr((p[0] - v * 14, p[1] + v * 2), (p[0] + v * 70, p[1] + 34 - v * 8), 22, 7)
        o.append(b)
    return o


@uebung("machine-high-row", "0087 und 0093")
def machine_high_row():
    o = []
    x, y = 700, 550
    for name in "SF":
        b = Blatt()
        t, dx, dy = ruecken(name, x, y)
        weg = {"S": ([(0, 180), (182, 180), (200, 215), (190, 240), (0, 260)], [(284, 150), (690, 60), (698, 100), (694, 140), (284, 220)], [(784, 60), (1000, 40), (1000, 140), (784, 140)]),
               "F": ([(0, 200), (182, 200), (198, 235), (190, 262), (0, 290)], [(284, 180), (436, 160), (452, 184), (490, 188), (496, 202), (284, 236)], [(566, 158), (700, 130), (700, 170), (572, 196)], [(574, 150), (690, 100), (698, 160), (604, 188), (600, 172), (560, 176)],
                     [(788, 90), (1000, 60), (1000, 160), (788, 156)])}[name]
        t = t.ohne(*[P(p, dx, dy) for p in weg])
        if name == "S":
            l, r = P([(236, 205), (742, 118)], dx, dy)
        else:
            l, r = P([(236, 232), (745, 144)], dx, dy)
        # Gestell: Saeule, Querbalken oben, zwei Hebel
        b.rundeck([(x + 32, 420), (x + 92, 420), (x + 92, y + 890), (x + 32, y + 890)], 10)
        b.rundeck([(x + 20, 410), (x + 520, 360), (x + 520, 404), (x + 20, 454)], 10)
        for g, d in ((l, (x + 60 + 70, 422)), (r, (x + 440, 388))):
            b.rohr(d, g, 30)
            b.ellipse(d, 24, 24).ellipse(d, 7, 7)
            e = np.array([.985, -.17])
            b.rohr(np.array(g) - e * 84, np.array(g) + e * 84, 26)
        b.lege(latzug_unten(x, y)).lege(t.strich())
        if name == "F":
            b.linie(P([(436, 182), (455, 190), (492, 197)], dx, dy)).linie(P([(562, 164), (556, 172), (549, 186), (560, 200)], dx, dy))
        o.append(b)
    return o


@uebung("one-arm-lat-pulldown", "0093")
def one_arm_lat_pulldown():
    o = []
    x, y = 700, 100
    for name in "SF":
        b = Blatt()
        t = lade("0093" + name, .45, x, y + (0 if name == "S" else 14), ohne=[[(52, 205), (84, 205), (92, 222), (92, 245), (52, 250)]] if name == "S" else [[(60, 512), (94, 512), (98, 565), (60, 565)], [(105, 510), (128, 510), (124, 558), (108, 560)]])
        if name == "S":
            f = lade("0093F", .45, x + 4, y + 24)
            arm = f.nur(P([(478, 588), (560, 588), (560, 860), (432, 860), (425, 800), (440, 740), (425, 660)], x + 4, y + 24))
            t = t.ohne(P([(75, 0), (600, 0), (600, 860), (437, 860), (440, 800), (400, 760), (395, 595), (398, 560), (402, 500), (385, 440), (340, 412), (320, 412), (240, 440), (236, 420), (212, 330), (192, 235), (186, 195), (112, 190), (112, 0)], x, y))
            hand = P([(140, 212)], x, y)[0]
        else:
            t = t.ohne(P([(112, 0), (340, 0), (325, 480), (349, 496), (339, 515), (336, 540), (346, 556), (340, 575), (330, 588), (316, 585), (312, 555), (222, 560), (222, 500), (112, 495)], x, y + 14))
            t.linie(P([(356, 488), (342, 510), (337, 528), (344, 552), (358, 568)], x, y + 14)).linie(P([(362, 564), (346, 584), (326, 604), (306, 618)], x, y + 14))
            hand = P([(178, 541)], x, y + 14)[0]
        e = np.array([.99, -.11 if name == "S" else -.04])
        m = np.array(hand)
        k = m + (6, -120)
        b.linie([(k[0] + 4, y + (15 if name == "S" else 29)), k], 8)
        for v in (-1, 1):
            b.rohr(m + e * 62 * v, k + (7 * v, 0), 14, 6)
        b.ellipse(k, 12, 12, 0, 7)
        b.rohr(m - e * 78, m + e * 78, 25, 8)
        b.lege(t.strich())
        if name == "F":
            q = np.array([.04, .99]) * 12.5
            k = m - e * 50
            b.eck([m - e * 84 - q, k - q, k + q, m - e * 84 + q], 8)
        if name == "S":
            b.lege(arm.strich()).linie(P([(395, 590), (400, 606), (440, 616), (486, 622)], x, y))
        o.append(b)
    return o


@uebung("one-arm-seated-cable-row", "0025")
def one_arm_seated_cable_row():
    o = []
    x, y = 300, 300
    unten = lade("0025S", .75, x, y, ohne=[[(797, 395), (1500, 395), (1500, 500), (797, 500)]])
    unten = unten.nur(P([(100, 604), (215, 615), (300, 560), (330, 545), (420, 500), (640, 500), (800, 560), (860, 510), (1120, 510), (1120, 950), (0, 950), (0, 690), (100, 690)], x, y)).strich()
    roh = rudern_oben("S", x, y)
    arm = roh.nur(P([(300, 320), (430, 352), (590, 398), (640, 396), (670, 350), (790, 340), (790, 520), (560, 520), (300, 440)], x, y))
    for bild in "SF":
        b = Blatt()
        t = rudern_oben(bild, x, y)
        if bild == "S":
            t = t.ohne(P([(334, 250), (720, 250), (690, 339), (668, 346), (640, 360), (628, 384), (590, 380), (500, 340), (460, 334), (425, 338), (400, 312), (360, 300)], x, y))
            t.linie(P([(318, 254), (334, 268), (350, 290), (356, 318)], x, y))
            hand, z = (715, 425), (1080, 440)
            fern = arm.dreh(30, P([(280, 380)], x, y)[0], P([(330, 330)], x, y)[0], .92)
        else:
            t = t.ohne(P([(331, 382), (345, 325), (386, 325), (386, 352), (362, 370), (351, 405), (340, 394)], x, y))
            hand, z = (430, 430), (1080, 440)
            fern = arm.dreh(26, P([(280, 380)], x, y)[0], P([(170, 338)], x, y)[0], .92)
        (h, z) = P([hand, z], x, y)
        b.lege(fern.strich()).lege(t.strich())
        griff(b, h, z, 95, 66)
        b.lege(t.nur(P([(hand[0] - 60, 330), (900, 330), (900, 510), (hand[0] - 60, 510)], x, y)).strich())
        b.lege(unten)
        o.append(b)
    return o


if __name__ == "__main__":
    main()
