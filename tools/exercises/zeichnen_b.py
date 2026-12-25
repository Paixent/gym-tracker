#!/usr/bin/env python3
"""Setzt fehlende Uebungszeichnungen aus Teilen von Everkinetic-Zeichnungen zusammen.

    python3 zeichnen_b.py [ID ...]     schreibt quellen/eigene/<id>_1.svg und _2.svg

Alle Vorlagen stehen unter CC BY-SA 4.0 (github.com/everkinetic/data), die Ergebnisse
sind Bearbeitungen und stehen unter derselben Lizenz. Welche Vorlagen in einer Zeichnung
stecken, steht als Kommentar in jeder erzeugten SVG-Datei.

Arbeitsweise: Eine Vorlage wird auf einheitlichen Massstab (stehender Koerper rund 1600
Pixel) und einheitliche Strichstaerke gebracht. Ein Teil besteht aus Linien und der von
ihnen umschlossenen Flaeche. Beim Zeichnen von hinten nach vorn loescht die Flaeche, was
dahinter liegt. Neue Geraete und Uebergaenge entstehen aus Linien gleicher Staerke.

Outdoor-cycling braucht keine Bearbeitung, dort verweisen die Daten direkt auf road-bike.
"""
import functools
import os
import sys

import numpy as np
import potrace
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage as ndi

import bilder

EK, EIGEN = bilder.EK, bilder.EIGEN
STRICH = 9.0                    # Strichstaerke in Zeicheneinheiten
Image.MAX_IMAGE_PIXELS = None


# ------------------------------------------------------------------ Grundlagen
def pfad(ref):
    """ai:0142-F, unk:639a, svg:0281-R (R = relaxation, T = tension), eigen:name_1"""
    art, name = ref.split(":")
    if art == "ai":
        return f"{EK}/src/images-ai/{name}.ai.png"
    if art == "unk":
        return f"{EK}/src/images-png-unknown/{name}.svg.png"
    if art == "alt":
        return f"{EK}/src/images-png/{name}.svg.png"
    if art == "svg":
        return f"{EK}/dist/svg/{name[:-1]}{dict(R='relaxation', T='tension')[name[-1]]}.svg"
    return f"{EIGEN}/{name}.svg"


def strich_auf(m, w):
    """Linien auf Staerke w bringen (duenner oder dicker)."""
    st = bilder.strichstaerke(m)
    t = m > 0.5
    r = (w - st) / 2
    if r > 0:
        return ndi.distance_transform_edt(~t) <= r + 0.3
    d = ndi.distance_transform_edt(t)
    return d > -r


@functools.lru_cache(maxsize=40)
def vorlage(ref, f=0.6, strich=STRICH):
    p = pfad(ref)
    if p.endswith(".svg"):
        m = bilder.saeubern(bilder.lade_svg(p))
        if f != 1:
            b = Image.fromarray((m * 255).astype(np.uint8))
            m = np.asarray(b.resize((round(b.width * f), round(b.height * f)), Image.LANCZOS)) / 255.0
    else:
        m = bilder.saeubern(bilder.lade_png(p, f))
    m = np.pad(m.astype(np.float32), 20)          # Rand, damit Umrisse nicht am Blattrand enden
    return strich_auf(m, strich) if strich else m > 0.5


def flaeche(poly, form):
    b = Image.new("1", (form[1], form[0]))
    ImageDraw.Draw(b).polygon([(float(x), float(y)) for x, y in poly], fill=1)
    return np.asarray(b).copy()


def kurve(pts, n=16):
    """Catmull-Rom-Kurve (zentripetal waere feiner, reicht hier) durch die Punkte."""
    if len(pts) < 3:
        a, b = np.array(pts[0], float), np.array(pts[-1], float)
        return a + (b - a) * np.linspace(0, 1, n)[:, None]
    p = np.array(pts, float)
    p = np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    o = []
    for a, b, c, d in zip(p, p[1:], p[2:], p[3:]):
        t = np.linspace(0, 1, n, endpoint=False)[:, None]
        o.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t**2 + (3 * b - a - 3 * c + d) * t**3))
    return np.vstack(o + [p[-2:-1]])


def strichzug(m, k, w=STRICH, spitz=False):
    """Dichten Linienzug k mit runder Feder in die Maske m zeichnen."""
    k = np.asarray(k, float)
    lae = np.r_[0, np.cumsum(np.hypot(*np.diff(k, axis=0).T))]
    n = max(2, int(lae[-1] / 1.5))
    s = np.linspace(0, lae[-1], n)
    x, y = np.interp(s, lae, k[:, 0]), np.interp(s, lae, k[:, 1])
    b = Image.fromarray(m)
    d = ImageDraw.Draw(b)
    for i in range(n):
        t = i / (n - 1)
        r = w / 2 * (1 if not spitz else 0.3 + 0.7 * np.sin(np.pi * t))
        d.ellipse((x[i] - r, y[i] - r, x[i] + r, y[i] + r), fill=1)
    return np.asarray(b).copy()


def konturen(maske):
    o = []
    for c in potrace.Bitmap(~maske).trace(turdsize=12, alphamax=1.0, opttolerance=0.2):
        p, st = [], np.array([c.start_point.x, c.start_point.y])
        for s in c.segments:
            e = np.array([s.end_point.x, s.end_point.y])
            if s.is_corner:
                k = np.array([s.c.x, s.c.y])
                p += [st + (k - st) * t for t in np.linspace(0, 1, 8, endpoint=False)]
                p += [k + (e - k) * t for t in np.linspace(0, 1, 8, endpoint=False)]
            else:
                a, b = np.array([s.c1.x, s.c1.y]), np.array([s.c2.x, s.c2.y])
                for t in np.linspace(0, 1, 10, endpoint=False):
                    p.append((1 - t)**3 * st + 3 * (1 - t)**2 * t * a + 3 * (1 - t) * t * t * b + t**3 * e)
            st = e
        o.append(np.array(p))
    return o


def rot(p, w):
    """w in Grad, positiv = im Uhrzeigersinn (y zeigt nach unten)."""
    w = np.radians(np.asarray(w, float))
    c, s = np.cos(w), np.sin(w)
    p = np.asarray(p, float)
    return np.stack([p[..., 0] * c - p[..., 1] * s, p[..., 0] * s + p[..., 1] * c], -1)


def sanft(x):
    t = np.clip(x, 0, 1)
    return t * t * (3 - 2 * t)


# ----------------------------------------------------------------------- Teile
class Teil:
    """Linien L und verdeckende Flaechen F als Polygonlisten."""

    def __init__(self, L, F):
        self.L, self.F = L, F

    def um(self, f):
        return Teil([f(p) for p in self.L], [f(p) for p in self.F])

    def setz(self, von=(0, 0), nach=(0, 0), w=0, s=1, spiegel=False):
        """Punkt von -> nach, um ihn drehen (w), skalieren (s Zahl oder (sx, sy)), spiegeln."""
        von, nach = np.array(von, float), np.array(nach, float)
        k = np.array([s, s] if np.isscalar(s) else s, float) * ([-1, 1] if spiegel else [1, 1])
        return self.um(lambda p: rot((p - von) * k, w) + nach)

    def schieb(self, dx, dy):
        return self.um(lambda p: p + (dx, dy))

    def biege(self, um, w, richtung, weich=60, bereich=None):
        """Alles jenseits von um (in Richtung richtung) um w Grad drehen, weicher Uebergang."""
        return self.kette([(um, w, richtung, weich)], bereich)

    def kette(self, gelenke, bereich=None):
        """Mehrere Gelenke (um, w, richtung, weich) nacheinander biegen, das koerperfernste zuerst.

        weich ist der halbe Uebergang in Einheiten, negativ = als Anteil des Winkels.

        bereich (Vieleck) begrenzt auf ein Glied, geprueft an der Ausgangslage.
        """
        def f(p):
            a = np.ones(len(p))
            if bereich is not None:
                b = Image.new("1", (4000, 4000))
                ImageDraw.Draw(b).polygon([tuple(map(float, q)) for q in bereich], fill=1)
                i = np.clip(p.astype(int), 0, 3999)
                a = np.asarray(b)[i[:, 1], i[:, 0]]
            for um, w, r, weich in gelenke:
                um, r = np.array(um, float), np.array(r, float)
                d = (p - um) @ (r / np.hypot(*r))
                if weich < 0:           # Uebergang nach Winkel um das Gelenk statt nach Abstand
                    d = d / np.maximum(1, np.hypot(*(p - um).T))
                t = sanft(d / (2 * abs(weich)) + 0.5) * a
                p = um + rot(p - um, w * t)
            return p
        return self.um(f)

    def plus(self, *andere):
        return Teil(sum((t.L for t in andere), list(self.L)), sum((t.F for t in andere), list(self.F)))


def teil(ref, poly=None, weg=(), neu=(), zu=(), loch=(), f=0.6, strich=STRICH, auf=0, voll=()):
    """Teil aus einer Vorlage schneiden.

    poly  Ausschnitt (Vieleck), weg = Vielecke loeschen, neu = Kurven ergaenzen,
    zu    unsichtbare Kurven, die nur den Umriss schliessen, loch = Punkte in Loechern,
    voll  zusaetzliche verdeckende Vielecke, auf = Barthaare am Umriss entfernen (Radius)
    """
    m = vorlage(ref, f, strich).copy()
    for w in weg:
        m &= ~flaeche(w, m.shape)
    for k in neu:
        sp = isinstance(k, dict)
        m = strichzug(m, kurve(k["p"] if sp else k), spitz=sp)
    h = m.copy()
    for k in zu:
        h = strichzug(h, kurve(k), 4)
    s = ndi.binary_fill_holes(h)
    if loch:
        lab, _ = ndi.label(~h)
        for x, y in loch:
            if lab[int(y), int(x)]:
                s &= lab != lab[int(y), int(x)]
    if auf:
        s = ndi.binary_opening(s, ndi.iterate_structure(ndi.generate_binary_structure(2, 1), auf))
    for v in voll:
        s |= flaeche(v, m.shape)
    if poly is not None:
        g = flaeche(poly, m.shape)
        m &= g
        s &= g
    return Teil(konturen(m), konturen(s))


# ----------------------------------------------------------------- Zeichenblatt
class Blatt:
    def __init__(self, b=1800, h=1800, o=(0, 0)):
        """b, h = Groesse, o = Verschiebung des Ursprungs."""
        self.b, self.h, self.o = b, h, np.array(o, float)
        self.m = np.zeros((h, b), bool)       # Linien
        self.v = np.zeros((h, b), bool)       # von Flaechen bedeckt

    def _f(self, poly):
        return flaeche(np.asarray(poly, float) + self.o, self.m.shape)

    def _z(self, k, w, spitz=False):
        self.m = strichzug(self.m, np.asarray(k, float) + self.o, w, spitz)

    def decke(self, poly):
        g = self._f(poly)
        self.m &= ~g
        self.v |= g
        return self

    def male(self, t, decken=True):
        if decken:
            s = np.zeros_like(self.m)
            for p in t.F:
                s ^= self._f(p)
            self.m &= ~s
            self.v |= s
        l = np.zeros_like(self.m)
        for p in t.L:
            l ^= self._f(p)
        self.m |= l
        return self

    def linie(self, pts, w=STRICH, spitz=False, gerade=False):
        k = np.array(pts, float) if gerade else kurve(pts)
        self._z(k, w, spitz)
        return self

    def form(self, pts, w=STRICH, gerade=True, decken=True):
        """Geschlossene Form: verdeckt und bekommt einen Umriss."""
        p = np.array(list(pts) + [pts[0]], float)
        if not gerade:
            q = np.array(list(pts), float)
            q = np.vstack([q[-2:], q, q[:2]])
            k = kurve(q)
            n = 16
            p = k[n * 2:n * (2 + len(pts)) + 1]
        if decken:
            self.decke(p)
        self._z(p, w)
        return self

    def ellipse(self, m, rx, ry=None, w=0, strich=STRICH, decken=True, teil=(0, 360)):
        ry = rx if ry is None else ry
        t = np.radians(np.linspace(*teil, 120))
        p = rot(np.stack([rx * np.cos(t), ry * np.sin(t)], -1), w) + np.array(m, float)
        if decken:
            self.decke(p)
        self._z(p, strich)
        return self

    def rohr(self, pts, d=26, strich=STRICH, decken=True, zu=(True, True), gerade=True):
        """Rohr oder Stange: zwei parallele Linien entlang pts."""
        k = np.array(pts, float) if gerade else kurve(pts)
        t = np.diff(k, axis=0)
        t /= np.maximum(1e-6, np.hypot(*t.T))[:, None]
        n = np.vstack([t[:1], t[:-1] + t[1:], t[-1:]])
        n /= np.maximum(1e-6, np.hypot(*n.T))[:, None]
        q = np.r_[1, 1 / np.maximum(0.5, np.sqrt((1 + (t[:-1] * t[1:]).sum(1)) / 2)), 1]
        n = np.stack([-n[:, 1], n[:, 0]], -1) * (q * d / 2)[:, None]
        a, b = k + n, k - n
        if decken:
            self.decke(np.vstack([a, b[::-1]]))
        self._z(a, strich)
        self._z(b, strich)
        for j, e in zip(zu, (0, -1)):
            if j:
                self._z(np.array([a[e], b[e]]), strich)
        return self

    def loesche(self, poly):
        """Linien loeschen, ohne als Flaeche zu gelten."""
        self.m &= ~self._f(poly)
        return self

    def hinter(self, anderes):
        """Ein anderes Blatt hinter das bisher Gezeichnete legen."""
        self.m |= anderes.m & ~self.v
        self.v |= anderes.v
        return self


def fertig(m):
    """Haarfeine Reste und einzelne Kruemel entfernen."""
    g = ndi.binary_opening(np.pad(m, 4), np.hypot(*np.mgrid[-1:2, -1:2]) < 1.2)[4:-4, 4:-4]
    lab, n = ndi.label(g, np.ones((3, 3)))
    f = ndi.sum_labels(g, lab, np.arange(n + 1))
    return g & (f >= 110)[lab]


def als_svg(maske, ziel, vorlagen):
    d = []
    f = lambda p: f"{p.x:.0f} {p.y:.0f}"
    g = np.asarray(Image.fromarray((maske * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2))) > 110
    for c in potrace.Bitmap(~g).trace(turdsize=40, alphamax=1.0, opttolerance=0.4):
        d.append("M" + f(c.start_point))
        for s in c.segments:
            d.append(f"L{f(s.c)}L{f(s.end_point)}" if s.is_corner else f"C{f(s.c1)} {f(s.c2)} {f(s.end_point)}")
        d.append("z")
    H, B = maske.shape
    open(ziel, "w").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{B}" height="{H}" viewBox="0 0 {B} {H}">\n'
        f"<!-- Bearbeitung der Everkinetic-Zeichnungen {vorlagen}, CC BY-SA 4.0 -->\n"
        f'<g fill="#333" fill-rule="evenodd"><path d="{"".join(d)}"/></g>\n</svg>\n')


UEBUNGEN = {}


def uebung(name, vorlagen, bilder=2):
    """Funktion f(n) -> Blatt fuer Bild n (1 = Start, 2 = Ende) anmelden."""
    def d(f):
        UEBUNGEN[name] = (f, vorlagen, bilder)
        return f
    return d


# --------------------------------------------------------------------- Uebungen

def kreise(*l):
    """Kleine Vielecke um Punkte (x, y, r), zum Loeschen einzelner Tupfen."""
    return [[(x + r * np.cos(t), y + r * np.sin(t)) for t in np.linspace(0, 6.3, 14)] for x, y, r in l]


@uebung("swimming", "swimming", 1)
def swimming(n):
    bl = Blatt(1900, 1200)
    t = teil("ai:swimming", weg=kreise((88, 610, 22), (137, 640, 20), (158, 602, 22), (208, 568, 28), (217, 614, 20),
                                       (252, 607, 20), (274, 663, 17), (384, 657, 15), (458, 593, 22)),
             neu=[[(203, 668), (212, 640), (235, 626), (290, 614)]])
    bl.male(t.setz((340, 800), (930, 640), 78))
    u = Blatt(1900, 1200)
    for x0, y0, b in ((60, 480, 380), (1290, 520, 560), (1140, 330, 430), (700, 960, 520), (1330, 960, 420), (150, 900, 260)):
        k = round(b / 130)
        u.linie([(x0 + i * b / (4 * k), y0 + (0, -15, 0, 15)[i % 4]) for i in range(4 * k + 1)], 8)
    bl.hinter(u)
    return bl


def boden(bl, pts, grasbueschel=()):
    bl.linie(pts, 7)
    for x, y in grasbueschel:
        for dx, h, k in ((-16, 34, -14), (0, 50, 2), (15, 38, 14)):
            bl.linie([(x + dx * 0.5, y), (x + dx * 0.7, y - h * 0.5), (x + dx + k, y - h)], 6)


@uebung("outdoor-walking", "walking", 1)
def outdoor_walking(n):
    bl = Blatt(1100, 1500)
    bl.male(teil("ai:walking").schieb(60, 0))
    u = Blatt(1100, 1500)
    boden(u, [(20, 1392), (300, 1396), (620, 1390), (1080, 1394)], [(520, 1390), (1010, 1392)])
    bl.hinter(u)
    return bl


@uebung("hiking", "walking", 1)
def hiking(n):
    bl = Blatt(1400, 1600)
    vorn = [(500, 700), (700, 700), (1000, 1000), (1000, 1500), (560, 1500), (505, 900)]
    k = teil("ai:walking").kette([((840, 1210), 14, (0.2, 1), 40), ((645, 1000), 42, (0.35, 1), 55),
                                  ((520, 800), -34, (0.45, 1), 70)], vorn).schieb(230, 90)
    u = Blatt(1400, 1600)
    ruck = [(610, 395), (560, 372), (500, 380), (455, 425), (425, 520), (418, 640), (440, 730), (490, 770), (580, 775), (680, 760), (680, 400)]
    u.form(ruck, gerade=False)
    u.linie([(432, 560), (470, 570), (540, 572)])
    u.rohr([(930, 520), (1235, 1290)], 15)
    u.linie([(180, 1466), (560, 1464), (700, 1440), (790, 1370), (900, 1345), (1080, 1325), (1240, 1300), (1370, 1240)], 7)
    u.linie([(640, 1452), (690, 1400), (770, 1385)], 6)
    bl.male(k)
    bl.rohr([(612, 385), (640, 425), (655, 480), (640, 560), (612, 610)], 24, gerade=False, zu=(False, False))
    bl.loesche([(724, 968), (790, 968), (797, 985), (800, 1020), (724, 1020)])
    bl.linie([(716, 985), (730, 1005), (760, 1004), (803, 991)])
    bl.hinter(u)
    return bl


def hantel_hand():
    """Haengende Faust mit laengs gesehener Kurzhantel, Ursprung am Handgelenk."""
    return teil("ai:0024-S new", [(700, 1004), (1100, 1004), (1100, 1200), (700, 1200)], f=1.1, strich=10.5,
                neu=[[(849, 960), (854, 1010)], [(928, 960), (937, 1010)]], voll=[[(849, 1004), (937, 1004), (940, 1030), (849, 1030)]]).setz((888, 975), (0, 0), s=0.88)


def bank_quer(bl, x0, x1, oben, unten, tiefe=(70, -40)):
    """Flachbank vom Kopfende gesehen."""
    d = np.array(tiefe, float)
    m = (x0 + x1) / 2
    e = lambda *p: [np.array(q, float) for q in p]
    for v in (0.8 * d, 0 * d):
        bl.form([q + v for q in e((m - 16, oben + 40), (m + 16, oben + 40), (m + 16, unten - 26), (m - 16, unten - 26))])
        bl.form([q + v for q in e((x0 + 5, unten - 26), (x1 - 5, unten - 26), (x1 - 5, unten), (x0 + 5, unten))])
    bl.form([np.array((x0, oben)), np.array((x1, oben)), np.array((x1, oben)) + d, np.array((x0, oben)) + d])
    bl.form([np.array((x1, oben)), np.array((x1, oben)) + d, np.array((x1, oben + 40)) + d, np.array((x1, oben + 40))])
    bl.form([(x0, oben), (x1, oben), (x1, oben + 40), (x0, oben + 40)])


ARM_FERN_0111 = [(698, 400), (720, 380), (850, 60), (1000, 60), (1000, 650), (712, 640), (707, 590), (712, 500), (706, 450)]
HAND_0111 = [(512, 900), (560, 888), (598, 895), (645, 940), (645, 1080), (600, 1096), (512, 1080)]
STANDBEIN_0111 = [(465, 1322), (482, 1340), (520, 1364), (560, 1368), (592, 1356), (610, 1346), (780, 1400), (780, 1700), (400, 1700)]


@uebung("bulgarian-split-squat", "0111, 0262 und 0024")
def bulgarian(n):
    o = (120, 40)
    bl = Blatt(1200, 1800, o)
    hinten = [(0, 900), (405, 900), (420, 1000), (452, 1096), (560, 1110), (668, 1096), (720, 1400), (0, 1400)]
    weg = [ARM_FERN_0111, HAND_0111, STANDBEIN_0111] + kreise((703, 424, 19), (713, 518, 9))
    k = teil("ai:0111-F", weg=weg + [hinten])
    bein = teil("ai:0111-F", hinten, weg=weg + ([[(430, 1090), (566, 1107), (580, 1250), (500, 1250), (482, 1160)]] if n == 1 else []))
    if n == 1:
        bl.male(teil("svg:0262-T", [(900, 1050), (1300, 1050), (1300, 1800), (930, 1800)], f=1.27).setz((1070, 1050), (600, 1050), -10))
        bein = bein.kette([((530, 1300), -46, (-1, 0.1), 60), ((560, 1070), 12, (0, 1), 40)])
        bank_quer(b := Blatt(1200, 1800, o), -90, 140, 1362, 1660)
    else:
        bl.male(teil("svg:0262-R", [(880, 1000), (1300, 1000), (1300, 1800), (800, 1800), (800, 1200), (850, 1200)], f=1.27).schieb(-230, -205))
        bl.linie([(756, 886), (770, 930), (757, 1015)])
        bank_quer(b := Blatt(1200, 1800, o), 0, 230, 1140, 1452)
    bl.male(bein)
    if n == 1:
        bl.linie([(458, 1090), (440, 1145), (395, 1190), (350, 1205)])
    bl.male(k)
    bl.male(hantel_hand().schieb(560, 895))
    if n == 1:
        b.male(hantel_hand().schieb(640, 870))
    return bl.hinter(b)


# Kniebeugen: Beine aus 0138, Startbild so verschoben, dass die Fuesse stehen bleiben
BEINE_F = [(300, 640), (560, 640), (582, 652), (625, 668), (680, 675), (740, 668), (775, 650), (790, 625), (1000, 640), (1000, 1700), (300, 1700)]
BEINE_S = [(300, 600), (560, 600), (611, 622), (640, 640), (690, 648), (740, 645), (790, 625), (812, 595), (1000, 600), (1000, 1300), (300, 1300)]


@uebung("bodyweight-squat", "0138 und 0198")
def bodyweight_squat(n):
    bl = Blatt(1200, 1800, (0, 0 if n == 1 else 350))
    bl.male(teil("ai:0138-F new", BEINE_F) if n == 1 else teil("ai:0138-S new", BEINE_S))
    ober = teil("svg:0198-R", [(200, 100), (1100, 100), (1100, 800), (780, 860), (740, 880), (680, 888), (620, 882), (560, 868), (200, 860)], f=1.17)
    return bl.male(ober.setz((665, 885), (682, 668)) if n == 1 else ober.setz((665, 885), (712, 644), -7))


def ohne_stange_0138(bild, auch=None, zu=()):
    """0138 (Frontkniebeuge, Arme verschraenkt) ohne Hantel. auch = weiteres Vieleck loeschen."""
    d = np.array((0, 0) if bild == "F" else (55, -30), float)
    v = lambda *p: (np.array(p, float) + d - 20) * 0.6 + 20
    weg = [v((0, 0), (640, 0), (640, 2000), (0, 2000)) if bild == "F" else v((-200, 0), (640, 0), (640, 850), (-200, 850)),
           v((600, 440), (888, 466), (903, 480), (900, 494), (735, 494), (712, 512), (708, 522), (600, 522)), v((915, 474), (952, 476), (950, 491), (915, 491)),
           v((1042, 476), (1322, 492), (1330, 512), (1165, 508), (1060, 499), (1042, 499)),
           v((1336, 470), (1700, 470), (1700, 552), (1418, 552), (1405, 535), (1336, 530)),
           v((1196, 514), (1480, 524), (1480, 552), (1410, 550), (1335, 542), (1265, 539), (1200, 536)),
           v((1440, 0), (2500, 0), (2500, 900), (1440, 900)), v((1300, 0), (2500, 0), (2500, 460), (1380, 460))]
    return teil(f"ai:0138-{bild} new", weg=weg + ([auch] if auch else []), zu=zu, neu=[v((1318, 486), (1345, 498), (1385, 514), (1412, 540), (1424, 585))])


@uebung("jump-squat", "0138")
def jump_squat(n):
    bl = Blatt(1200, 2000, (0, 660 if n == 1 else 0))
    if n == 1:
        bl.male(ohne_stange_0138("S"))
        boden(bl, [(330, 1212), (700, 1216), (1000, 1210)])
        return bl
    k = ohne_stange_0138("F")
    k = k.kette([((628, 1425), -48, (-1, 0.5), 25)], [(400, 1340), (668, 1340), (690, 1500), (400, 1500)])
    k = k.kette([((800, 1450), -22, (-0.4, 1), 25)], [(672, 1380), (900, 1380), (900, 1600), (672, 1600)])
    bl.male(k)
    boden(bl, [(330, 1872), (700, 1876), (1000, 1870)])
    for x, y in ((560, 1700), (680, 1730), (800, 1700)):
        bl.linie([(x, y), (x, y + 75)], 7)
    return bl


@uebung("single-leg-extension", "0142")
def single_leg_extension(n):
    bl = Blatt(1200, 1700, (0, 0))
    if n == 1:
        return bl.male(teil("ai:0142-F").schieb(90, 0))
    links = [[(360, 848), (478, 826), (548, 830), (578, 850), (594, 880), (598, 912), (560, 923), (520, 920), (470, 936), (400, 998), (380, 1012),
              (330, 1032), (300, 990)],
             [(0, 960), (340, 960), (400, 1003), (362, 1042), (325, 1072), (308, 1120), (318, 1170), (340, 1200), (392, 1212), (385, 1232),
              (330, 1250), (290, 1343), (0, 1343)]]
    bl.male(teil("ai:0142-S", weg=links))
    bein = teil("ai:0142-F", [(180, 1186), (200, 1000), (235, 880), (340, 822), (455, 822), (512, 915), (508, 930), (470, 955), (440, 938), (400, 943),
                              (372, 975), (364, 1012), (352, 1030), (350, 1060), (362, 1120), (338, 1214)], voll=[[(212, 1100), (500, 930), (360, 990), (330, 1210)]])
    fuss = teil("ai:0142-F", [(50, 1375), (135, 1366), (175, 1372), (250, 1394), (295, 1398), (290, 1420), (214, 1441), (160, 1480), (125, 1530), (50, 1530)],
                weg=[[(110, 1318), (300, 1366), (300, 1396), (110, 1348)]],
                voll=[[(160, 1340), (285, 1370), (240, 1400), (120, 1400)]])
    t = Blatt(1200, 1700, (90, 0))
    t.decke([(212, 1170), (200, 1240), (180, 1300), (150, 1360), (282, 1380), (285, 1320), (305, 1260), (330, 1200)])
    t.linie([(213, 1178), (201, 1240), (182, 1300), (162, 1345), (146, 1372)])
    t.linie([(330, 1203), (306, 1260), (287, 1320), (282, 1362), (283, 1398)])
    t.male(bein).male(fuss)
    t.linie([(180, 1306), (162, 1345), (128, 1384)])
    t.linie([(287, 1330), (282, 1362), (282, 1398)])
    bl.m = t.m | (bl.m & ~t.v)
    rolle = teil("ai:0142-F", [(80, 1160), (200, 1180), (330, 1210), (366, 1232), (330, 1300), (345, 1375), (325, 1392), (250, 1378), (80, 1340)],
                 weg=[[(150, 1100), (230, 1100), (236, 1187), (160, 1172)], [(270, 1100), (345, 1100), (345, 1206), (290, 1201), (270, 1195)],
                      [(130, 1352), (180, 1347), (240, 1365), (292, 1382), (292, 1420), (130, 1420)]], voll=[[(170, 1190), (330, 1225), (300, 1375), (120, 1325)]])
    bl.male(rolle.schieb(5, -178))
    vorn = [(395, 1000), (500, 922), (560, 925), (600, 905), (700, 850), (830, 900), (830, 1060), (690, 1090), (620, 1240), (520, 1290), (480, 1390),
            (390, 1370), (375, 1212), (335, 1203), (306, 1130), (320, 1070), (365, 1040)]
    return bl.male(teil("ai:0142-S", vorn, voll=[[(500, 940), (560, 960), (540, 1040), (420, 1040), (400, 1015)]]))


def wadenbeine(n):
    """Beine aus 0281 (Fersen unten, Fersen oben), Ursprung in der Mitte des Hosensaums."""
    if n == 1:
        p = [(515, 1096), (540, 1098), (570, 1117), (620, 1130), (665, 1130), (680, 1114), (715, 1114), (760, 1117), (835, 1098), (960, 1098), (960, 1640),
             (945, 1668), (930, 1698), (850, 1703), (755, 1725), (742, 1752), (700, 1768), (560, 1768), (490, 1745), (470, 1600)]
        return teil("svg:0281-R", p, f=1.2, neu=[[(826, 1090), (822, 1130), (816, 1160)]], zu=[[(530, 1100), (830, 1100)]]).setz((680, 1108), (0, 0))
    p = [(560, 1088), (598, 1097), (640, 1115), (690, 1123), (738, 1121), (748, 1107), (770, 1103), (820, 1105), (896, 1087), (930, 1088), (905, 1630),
         (917, 1662), (914, 1700), (880, 1722), (830, 1716), (803, 1698), (765, 1668), (712, 1625), (698, 1700), (700, 1719), (716, 1745), (710, 1764),
         (640, 1782), (580, 1772), (558, 1760), (470, 1600)]
    return teil("svg:0281-T", p, f=1.2, zu=[[(590, 1090), (895, 1090)]]).setz((742, 1105), (0, 0), -5, (1, 1.05))


def tritt(bl, ecken, h=48):
    """Kleiner Block unter den Fussballen: vier Ecken der Oberseite, vordere beiden Kanten sichtbar."""
    a, b, c, d = [np.array(e, float) for e in ecken]
    t = np.array((0, h), float)
    bl.form([a, b, c, d])
    bl.form([d, c, c + t, d + t])
    bl.form([a, d, d + t, a + t])


@uebung("standing-dumbbell-calf-raise", "0130 und 0281")
def dumbbell_calf(n):
    bl = Blatt(1000, 1800, (100, 60))
    d = (0, 0) if n == 1 else (22, -48)
    tritt(bl, [(330, 1530), (650, 1435), (745, 1452), (425, 1556)])
    bl.male(wadenbeine(n).setz(nach=(362 + d[0], 922 + d[1]), s=(0.89, 0.93)))
    saum = [(0, 0), (900, 0), (900, 910), (500, 908), (440, 916), (375, 912), (372, 962), (320, 958), (260, 948), (215, 928), (0, 960)]
    return bl.male(teil("ai:0130-F new", saum).schieb(*d))


@uebung("smith-machine-calf-raise", "0281 und 0124")
def smith_calf(n):
    bl = Blatt(1600, 1900, (120, 0))
    d = (0, 0) if n == 1 else (0, -48)
    tritt(bl, [(630, 1755), (1000, 1645), (1110, 1665), (740, 1785)], 55)
    bl.male(wadenbeine(n).setz(nach=(680 + d[0], 1108 + d[1])))
    name, e = ("svg:0281-R", (0, 0)) if n == 1 else ("svg:0281-T", (-60, 38 - 50 + 2))
    k = np.array((0, 0) if n == 1 else (62, -10))
    saum = np.array([(335, 200), (935, 200), (935, 1110), (835, 1108), (760, 1121), (712, 1121), (700, 1116), (665, 1136), (620, 1134), (560, 1118), (500, 1100), (335, 1100)]) + k
    stange = [np.array(q) + k for q in ([(0, 470), (356, 470), (356, 570), (0, 570)], [(918, 440), (1200, 440), (1200, 560), (918, 560)])]
    bl.male(teil(name, saum, f=1.2, weg=stange, neu=[[(664, 1120), (690, 1110), (716, 1105)]] if n == 1 else (),
                 voll=[[(545, 505), (690, 465), (830, 470), (900, 490), (890, 700), (830, 830), (800, 1090), (540, 1090), (590, 840), (555, 720), (480, 780), (385, 560), (385, 490)]] if n == 1 else ()).schieb(*(np.array(d) - k)))
    u = Blatt(1600, 1900, (120, 0))
    for x, y in ((312, 519), (985, 499)):
        for q in (-27, 0, 27):
            u.linie([(x + q, 210), (x + q, 1800 if x < 500 else 1640)], 8)
        u.form([(x - 36, y - 115 + d[1]), (x + 36, y - 115 + d[1]), (x + 36, y + 115 + d[1]), (x - 36, y + 115 + d[1])])
    st = Blatt(1600, 1900, (120, 0))
    st.male(teil("svg:0281-T", [(0, 300), (356, 300), (356, 720), (0, 720)], f=1.2, weg=[[(357, 400), (500, 400), (500, 700), (357, 700)]]).schieb(-122, 12 + d[1]))
    st.male(teil("svg:0281-T", [(1052, 300), (1500, 300), (1500, 720), (1052, 720)], f=1.2, voll=[[(1080, 420), (1160, 360), (1240, 420), (1250, 540), (1190, 640), (1110, 620), (1070, 520)]]).schieb(30, 12 + d[1]))
    h = Blatt(1600, 1900, (120, 0))
    h.rohr([(200, 523 + d[1]), (1090, 496 + d[1])], 27)
    return bl.hinter(u).hinter(st).hinter(h)


@uebung("power-clean", "320 und 293")
def power_clean(n):
    bl = Blatt(1900, 1700)
    return bl.male(teil("unk:320a").schieb(60, 700)) if n == 1 else bl.male(teil("unk:293d").schieb(0, 200))


def gestell(bl, mitte, oben, unten, hoehe, halb=390, tief=62):
    """Power Rack von vorn, Ablagen in Hoehe der Stange. Rueckgabe: Teil, das vor der Stange liegt."""
    for v in (-1, 1):
        x = mitte + v * (halb - tief)
        bl.form([(x - 17, oben + 40), (x + 17, oben + 40), (x + 17, unten - 55), (x - 17, unten - 55)])
    bl.form([(mitte - halb + tief, oben + 40), (mitte + halb - tief, oben + 40), (mitte + halb - tief, oben + 72), (mitte - halb + tief, oben + 72)])
    for v in (-1, 1):
        x0, x1 = mitte + v * halb, mitte + v * (halb - tief)
        bl.form([(x0, hoehe), (x1, hoehe - 26), (x1, hoehe + 12), (x0, hoehe + 44)])


@uebung("rack-pull", "293")
def rack_pull(n):
    bl = Blatt(1800, 1700, (30, 60))
    d = (0, 130) if n == 1 else (10, 0)
    ablage, boden = 822 + 130, 1448
    bl.male(teil("unk:293b" if n == 1 else "unk:293c").schieb(*d))
    h = Blatt(1800, 1700, (30, 60))
    gestell(h, 873, -20, boden, ablage)
    bl.hinter(h)
    for v in (-1, 1):
        x = 873 + v * 390
        bl.form([(x - 23, -20), (x + 23, -20), (x + 23, boden), (x - 23, boden)])
        for y in range(40, boden - 60, 130):
            bl.ellipse((x, y), 7, strich=6)
        bl.form([(x - 60, boden - 22), (x + 60, boden - 22), (x + 60, boden + 14), (x - 60, boden + 14)])
    bl.form([(873 - 413, -20), (873 + 413, -20), (873 + 413, 22), (873 - 413, 22)])
    return bl


def spiegle(p, x):
    """Linke Haelfte eines Vielecks an der Senkrechten x zur ganzen Form ergaenzen."""
    return list(p) + [(2 * x - a, b) for a, b in reversed(p)]


@uebung("sumo-deadlift", "420, 430 und 293")
def sumo(n):
    bl = Blatt(1760, 1700, (600 if n == 1 else 562, 40 if n == 2 else 432))
    d = (0, 0) if n == 1 else (38, 62)
    if n == 1:
        sp = lambda q: [(560 - u, v) for u, v in q]
        rumpf = [(181, 744), (238, 718), (322, 718), (379, 744), (400, 800), (376, 850), (390, 1010), (170, 1010), (184, 850), (160, 800)]
        # Beine fuer den breiten Stand nach aussen setzen, Oberschenkel ergaenzen
        bein = [(0, 495), (99, 495), (108, 540), (115, 590), (120, 612), (150, 668), (172, 720), (175, 760), (180, 1010), (0, 1010)]
        for v in (0, 1):
            g = Blatt(bl.b, bl.h, bl.o)
            P = sp(bein) if v else bein
            q = sp if v else list
            g.male(teil("unk:420a", P, weg=[rumpf]).schieb(105 if v else -105, 0))
            g.linie(q([(-6, 512), (30, 494), (80, 488), (130, 496)]))
            g.linie(q([(58, 690), (90, 672), (150, 655)]))
            bl.m |= g.m
        bl.decke([(105, 440), (108, 540), (115, 590), (128, 625), (160, 690), (186, 745), (374, 745), (400, 690), (432, 625), (445, 590), (452, 540), (455, 440)])
        bl.male(teil("unk:420a", weg=[rumpf, bein, sp(bein)]))
    else:
        k = teil("unk:430b", spiegle([(0, 2000), (0, 560), (205, 560), (212, 577), (240, 578), (318, 584)], 318))
        k = k.kette([((250, 700), 13, (0, 1), 90)], [(0, 560), (318, 560), (318, 2000), (0, 2000)])
        k = k.kette([((386, 700), -13, (0, 1), 90)], [(318.01, 560), (800, 560), (800, 2000), (318.01, 2000)])
        bl.male(k)
        bl.loesche([(70, 560), (120, 560), (120, 592), (70, 592)]).loesche([(516, 560), (570, 560), (570, 592), (516, 592)])
        ober = [(40, 0), (40, 440), (92, 490), (101, 540), (108, 575), (118, 612), (148, 680), (176, 750), (242, 730), (240, 712), (212, 620), (200, 590),
                (190, 540), (165, 498), (200, 503), (240, 512), (280, 514)]
        arm = [(100, 480), (108, 560), (122, 608), (152, 680), (180, 742), (240, 722), (205, 620), (198, 590), (185, 520), (140, 480)]
        hueft = [(158, 512), (194, 512), (194, 602), (170, 602), (174, 560)]
        sp = lambda q: [(560 - u, v) for u, v in q]
        bl.male(teil("unk:420a", spiegle(ober, 280), weg=[hueft, sp(hueft)], voll=[arm, sp(arm)]).schieb(*d))
    y = 776 + d[1]
    x = 280 + d[0]
    bl.rohr([(x - 470, y), (x + 470, y)], 30)
    scheibe = teil("unk:293b", [(0, 600), (440, 600), (440, 1000), (0, 1000)], weg=[[(434, 700), (480, 700), (480, 900), (434, 900)]])
    links = scheibe.schieb(x - 873, y - 800)
    bl.male(links)
    bl.male(links.setz((x, 0), (x, 0), spiegel=True))
    faust = teil("unk:293b", [(548, 752), (634, 752), (655, 790), (655, 815), (640, 845), (548, 845)])
    faust = faust.setz((594, 752), (207 + d[0], 728 + d[1]))
    bl.male(faust)
    bl.male(faust.setz((x, 0), (x, 0), spiegel=True))
    return bl


def kabelturm(bl, x, oben, unten, rolle, zu=1):
    """Kabelzug von der Seite: Saeule bei x, Umlenkrolle in Hoehe rolle, zu = Seite des Uebenden."""
    bl.form([(x - 90, unten - 30), (x + 90, unten - 30), (x + 90, unten), (x - 90, unten)])
    bl.form([(x - 34, oben), (x + 34, oben), (x + 34, unten - 30), (x - 34, unten - 30)])
    bl.linie([(x - 8, oben), (x - 8, unten - 30)], 7)
    bl.linie([(x + 10, oben), (x + 10, unten - 30)], 7)
    bl.form([(x - 44, rolle - 44), (x + 44, rolle - 44), (x + 44, rolle + 44), (x - 44, rolle + 44)])
    bl.ellipse((x + zu * 62, rolle), 30)
    bl.ellipse((x + zu * 62, rolle), 9, strich=7)


def vorbeuge(bl):
    """0118 in der Vorbeuge ohne Hantel, die Haende reichen zwischen den Beinen nach hinten."""
    hantel = [[(0, 690), (380, 690), (402, 800), (514, 795), (522, 815), (528, 838), (497, 850), (400, 880), (390, 1060), (0, 1060)],
              [(628, 775), (692, 752), (712, 780), (700, 815), (632, 818)], [(745, 745), (790, 560), (1300, 400), (1300, 1000), (800, 1000), (756, 785)]]
    A = [(606, 340), (552, 396), (508, 480), (498, 600), (508, 720), (505, 780), (490, 835), (515, 872), (610, 877), (642, 830), (606, 720), (606, 640),
         (632, 560), (628, 525), (664, 480), (664, 440), (684, 402), (650, 380)]
    B = [(772, 320), (830, 302), (850, 300), (854, 360), (800, 400), (770, 500), (772, 560), (752, 700), (792, 780), (770, 830), (640, 835), (646, 776),
         (670, 740), (668, 660), (655, 600), (654, 520), (672, 470), (697, 408), (745, 368)]
    rest = [(612, 860), (522, 860), (522, 905)]
    t = teil("ai:0118-S", weg=hantel + [A, B], neu=[[(544, 393), (580, 450), (592, 520), (586, 620), (564, 740), (545, 830), (538, 885)],
                                                    [(652, 402), (668, 450), (662, 510), (659, 570), (655, 610), (644, 640)], [(625, 780), (616, 830), (612, 880)], [(447, 780), (443, 830), (450, 890)]])
    arm = lambda P, um: teil("ai:0118-S", P, weg=hantel, voll=[P]).setz(um, um, 22)
    bl.male(arm(B, (790, 310)))
    bl.male(t)
    bl.male(arm(A, (612, 330)))
    bein = [(338, 484), (480, 408), (544, 393), (580, 450), (592, 520), (586, 620), (564, 740), (545, 830), (538, 885), (450, 890), (443, 830), (432, 740), (478, 610)]
    gross = [(328, 484), (480, 398), (548, 384), (588, 450), (600, 520), (594, 620), (572, 740), (553, 830), (546, 885), (440, 890), (428, 740), (470, 612)]
    bl.decke(bein)
    bl.loesche([(639, 725), (690, 725), (690, 790), (639, 790)])
    bl.loesche([(380, 870), (418, 870), (418, 965), (380, 965)])
    for P in [gross]:
        l = Blatt(bl.b, bl.h, bl.o)
        l.male(t)
        bl.m |= l.m & l._f(P)
    return bl


@uebung("cable-pull-through", "0118")
def pull_through(n):
    if n == 1:
        o = (260, 560)
        bl = Blatt(1300, 1700, o)
        vorbeuge(bl)
        bl.loesche(kreise((631, 352, 14))[0]).loesche([(385, 870), (414, 870), (414, 960), (385, 960)])
        hand = (365, 815)
    else:
        o = (260, 0)
        bl = Blatt(1300, 1700, o)
        hantel = [[(0, 800), (380, 800), (404, 925), (515, 905), (526, 912), (548, 938), (530, 952), (510, 950), (420, 975), (400, 1190), (0, 1190)],
                  [(752, 868), (800, 640), (1300, 600), (1300, 1050), (800, 1050), (766, 888)]]
        t = teil("ai:0118-F", weg=hantel, neu=[[(524, 912), (545, 935), (520, 950)], [(436, 925), (440, 950), (446, 972)]])
        bl.male(t)
        hand = (650, 905)
    dy = 0 if n == 2 else -560
    k = Blatt(1300, 1700, o)
    kabelturm(k, -120, 60, 1620 + 0, 1470, 1) if n == 2 else kabelturm(k, -120, 60 - 560, 1060, 910, 1)
    k.linie([hand, (-58, 1470 + dy - 28)], 8)
    bl.hinter(k)
    return bl


FAUST_0118 = [(505, 745), (605, 730), (642, 800), (642, 840), (610, 878), (515, 875), (490, 838), (508, 790)]


def faust_seite():
    """Faust um eine waagrechte Stange aus 0118, Ursprung am Handgelenk."""
    return teil("ai:0118-S", FAUST_0118, weg=[[(380, 810), (512, 797), (520, 812), (528, 835), (500, 852), (380, 890)], [(631, 772), (700, 750), (700, 812), (637, 818)]],
                voll=[[(520, 740), (605, 735), (632, 800), (610, 865), (520, 865), (505, 835), (520, 800)]]).setz((560, 745), (0, 0))


@uebung("trap-bar-deadlift", "0130 und 0118")
def trap_bar(n):
    o = (330, 40 if n == 2 else 485)
    bl = Blatt(1450, 1750, o)
    v = lambda *p: np.array(p, float)
    if n == 1:
        L, R = v(168, 800), v(520, 752)
        weg = [[(0, 648), (147, 648), (160, 672), (140, 750), (128, 790), (130, 812), (150, 832), (180, 830), (190, 900), (0, 900)],
               [(130, 742), (190, 742), (218, 700), (270, 668), (340, 720), (338, 800), (300, 900), (252, 900), (238, 892), (180, 860), (150, 840), (125, 800)],
               [(612, 646), (700, 640), (700, 900), (560, 900), (520, 830), (522, 812), (540, 808), (575, 768), (614, 722), (619, 690)], [(405, 790), (398, 802), (400, 850), (430, 850), (436, 822)]]
        neu = [[(226, 690), (256, 728), (300, 752), (338, 760)], [(322, 762), (284, 800), (256, 850), (247, 900)], [(144, 636), (150, 664), (164, 686)], [(167, 636), (166, 680), (152, 730), (137, 775)]]
        voll = [[(555, 1170), (560, 1120), (640, 1080), (700, 1110), (740, 1180), (735, 1215), (705, 1270), (680, 1300), (640, 1420), (575, 1420), (590, 1250)],
                [(765, 1150), (830, 1070), (935, 1150), (932, 1200), (820, 1325), (795, 1380), (705, 1440), (740, 1310), (775, 1220)],
                [(525, 950), (570, 950), (590, 1050), (545, 1170), (540, 1200), (440, 1280), (500, 1190), (500, 1000)]]
        k = teil("ai:0130-S new", weg=weg, neu=neu, voll=[[(x - o[0], y - o[1]) for x, y in q] for q in voll])
    else:
        L, R = v(150, 862), v(497, 806)
        weg = [[(0, 690), (110, 690), (122, 710), (118, 780), (128, 850), (150, 885), (185, 880), (190, 920), (0, 920)],
               [(135, 800), (172, 800), (205, 770), (225, 735), (270, 718), (346, 780), (345, 850), (330, 900), (290, 940), (235, 938), (195, 915), (180, 890), (140, 875)],
               [(545, 680), (700, 680), (700, 920), (520, 920), (514, 800), (530, 740)]]
        neu = [[(222, 742), (208, 820), (200, 880), (198, 928)], [(198, 926), (240, 942), (270, 950)], [(543, 690), (548, 740), (538, 790), (520, 838)]]
        voll = [[(590, 650), (790, 650), (815, 760), (815, 960), (700, 980), (550, 970), (540, 900), (555, 760)],
                [(445, 650), (530, 650), (515, 780), (530, 840), (420, 890), (450, 800)]]
        k = teil("ai:0130-F new", weg=weg, neu=neu, voll=[[(x - o[0], y - o[1]) for x, y in q] for q in voll])
    f, w = v(150, 40), R - L
    BL, FL, BR, FR = L - 1.15 * f, L + 1.15 * f, R - 1.15 * f, R + 1.15 * f
    PL, PR = L - 0.42 * w, R + 0.42 * w
    u = w / np.hypot(*w)
    h = Blatt(1450, 1750, o)

    def scheibe(b, p, vorn):
        for t in ((26, 0) if vorn else (0, 26)):
            b.ellipse(p + u * t * (1 if vorn else 1), 78, 168, 4)
        b.ellipse(p, 60, 140, 4, strich=6, decken=False, teil=(-70, 70))

    h.rohr([PR, PR + 200 * u], 24)
    scheibe(h, PR + 70 * u, False)
    h.rohr([PL, BL, BR, PR], 24)
    h.rohr([BR, FR], 20)
    bl.male(k)
    if n == 1:
        bl.loesche(kreise((212, 888, 22))[0])
    bl.hinter(h)
    bl.rohr([BL, FL], 20)
    bl.rohr([PL, FL, FR, PR], 24)
    bl.rohr([PL, PL - 200 * u], 24)
    scheibe(bl, PL - 90 * u, True)
    bl.rohr([PL - 90 * u - (0, 0), PL - 200 * u], 24)
    bl.male(faust_seite().setz((0, 0), L + (8, -72), 0, 0.98, True))
    bl.loesche([L + q for q in ((-56, 50), (-34, 50), (-34, 66), (-56, 66))])
    return bl


@uebung("farmers-walk", "749 und walking")
def farmers_walk(n):
    if n == 1:
        return Blatt(1300, 1700, (260, 0)).male(teil("unk:749a").schieb(130, 25))
    bl = Blatt(1300, 1700, (260, 60))
    beine = [(300, 660), (384, 650), (460, 640), (560, 648), (640, 640), (1200, 900), (1200, 1500), (0, 1500), (0, 900), (300, 900)]
    bl.male(teil("ai:walking", beine))
    ober = [(0, 0), (700, 0), (700, 920), (500, 905), (478, 850), (468, 780), (448, 706), (420, 722), (330, 728), (215, 700), (205, 790), (225, 800), (260, 783),
            (330, 783), (365, 860), (340, 955), (230, 960), (195, 905), (150, 905), (0, 950)]
    return bl.male(teil("unk:749a", ober).setz((332, 716), (474, 652), s=0.93))


def kugel(bl, griff, w, r=78):
    """Kettlebell, griff = Mitte des Griffs, w = Richtung vom Griff zur Kugel in Grad (0 = nach unten)."""
    q = lambda x, y: np.array(griff, float) + rot((x, y), -w)
    bl.rohr([q(*p) for p in ((-46, 72), (-56, 20), (-40, -8), (0, -13), (40, -8), (56, 20), (46, 72))], 25, gerade=False)
    bl.ellipse(q(0, 118), r)
    return bl


@uebung("kettlebell-swing", "0118 und 0092")
def kettlebell_swing(n):
    if n == 1:
        bl = Blatt(1500, 1750, (400, 560))
        vorbeuge(bl)
        k = Blatt(1500, 1750, (400, 560))
        kugel(k, (355, 832), -62)
        return bl.hinter(k)
    bl = Blatt(1500, 1750, (400, 20))
    bl.male(teil("ai:0092-S new", weg=[[(520, 0), (640, 0), (640, 270), (596, 312), (575, 345), (548, 330), (541, 318), (528, 304)],
                                       [(547, 280), (800, 280), (800, 480), (553, 480), (553, 395), (548, 360)],
                                       [(425, 445), (415, 400), (430, 372), (452, 360), (470, 370), (486, 392), (470, 405), (450, 450)]],
                 neu=[[(402, 390), (430, 388), (455, 396), (482, 402)], [(541, 318), (551, 335), (552, 350), (545, 362)]], zu=[[(549, 340), (556, 405)]]))
    kugel(k := Blatt(1500, 1750, (400, 20)), (560, 352), 84)
    return bl.hinter(k)


def kniend(bl, huefte, knie, arm, fuss=0):
    """0104 (kniend) ohne Ball. Winkel in Grad: Oberkoerper, Oberschenkel, Arm gegen die Vorlage, Fuss."""
    armteil = [(885, 335), (905, 300), (960, 280), (1005, 380), (965, 500), (968, 530), (1000, 640), (1020, 735), (1080, 755), (1110, 820), (1110, 930), (1010, 925), (950, 800), (885, 650),
               (874, 520)]
    ball = [[(1012, 485), (1400, 485), (1400, 1080), (800, 1080), (715, 1040), (738, 960), (757, 838), (764, 834), (776, 834), (776, 660), (850, 640), (905, 560), (960, 530), (985, 512)],
            [(757, 845), (800, 845), (800, 1080), (738, 1040), (745, 940)]]
    um = [((250, 960), fuss, (-1, 0), 45), ((760, 590), huefte, (0.55, -0.83), 70), ((640, 970), knie, (0.707, -0.707), -0.45)]
    k = teil("ai:0104-F", weg=ball + [[(886, 560), (1000, 560), (1130, 960), (860, 960)], [(884, 380), (980, 380), (975, 515), (870, 600)]],
             neu=[[(884, 582), (925, 560), (965, 528), (1005, 498)], [(905, 440), (940, 452), (985, 440), (1005, 415)]]).kette(um)
    a = teil("ai:0104-F", armteil, voll=[[(890, 345), (1000, 380), (965, 500), (1000, 640), (1030, 760), (1090, 820), (1080, 900), (1010, 890), (950, 780), (890, 650), (880, 520)]])
    # der Arm folgt der Schulter und dreht sich selbst nur um arm
    s0 = np.array([[945.0, 360.0]])
    s1 = Teil(list(s0[None]), []).kette(um).L[0][0]
    bl.male(k)
    return bl.male(a.setz(s0[0], s1, arm))


def rolle(bl, m, r=48):
    """Rundes Polster vom Ende gesehen."""
    bl.ellipse(m, r)
    bl.ellipse(m, r * 0.32, strich=7)


@uebung("nordic-hamstring-curl", "0104")
def nordic(n):
    o = (120, 120)
    bl = Blatt(1750, 1450, o)
    kniend(bl, -25, 0, 0) if n == 1 else kniend(bl, -25, 56, 4)
    h = Blatt(1750, 1450, o)
    h.form([(60, 1044), (760, 1044), (760, 1100), (60, 1100)])
    for x in (150, 640):
        h.form([(x, 1100), (x + 40, 1100), (x + 40, 1230), (x, 1230)])
    h.form([(90, 1230), (740, 1230), (740, 1262), (90, 1262)])
    bl.hinter(h)
    bl.rohr([(330, 1070), (330, 890)], 26)
    rolle(bl, (330, 858), 56)
    return bl


@uebung("glute-ham-raise", "0104")
def ghr(n):
    o = (180, 160)
    bl = Blatt(1850, 1750, o)
    kniend(bl, -27, 76, 25, -60) if n == 1 else kniend(bl, -25, 2, 0, -60)
    h = Blatt(1850, 1750, o)
    h.rohr([(700, 1120), (700, 1480)], 34)
    h.rohr([(330, 1040), (330, 1480)], 34)
    h.rohr([(120, 1080), (330, 1250)], 26)
    h.form([(130, 860), (158, 860), (158, 1130), (130, 1130)])
    h.form([(200, 1480), (900, 1480), (900, 1518), (200, 1518)])
    h.ellipse((712, 1124), 108, 84)
    bl.hinter(h)
    rolle(bl, (350, 848), 50)
    rolle(bl, (350, 1078), 50)
    return bl


@uebung("reverse-hyperextension", "0105")
def reverse_hyper(n):
    o = (60, 120)
    bl = Blatt(1900, 1350, o)
    k = teil("ai:0105-S")
    if n == 1:
        k = k.kette([((720, 245), -82, (-1, 0), 95)])
    bl.male(k)
    h = Blatt(1900, 1350, o)
    h.form([(700, 330), (1210, 330), (1210, 392), (700, 392)])
    h.rohr([(1140, 392), (1140, 1080)], 40)
    h.rohr([(790, 392), (1000, 1080)], 34)
    h.form([(720, 1080), (1300, 1080), (1300, 1120), (720, 1120)])
    h.rohr([(1140, 520), (1640, 420), (1640, 215)], 30)
    # Pendel mit Polstern an den Knoecheln
    a, b, c = ((752, 658), (538, 622), (752, 658)) if n == 1 else ((320, 312), (306, 112), (320, 312))
    bl.hinter(h)
    p = Blatt(1900, 1350, o)
    p.rohr([(800, 470), a], 24)
    bl.hinter(p)
    for q in (b, c):
        rolle(bl, q, 44)
    return bl


@uebung("hip-thrust-machine", "0098 und 0118")
def hip_thrust_machine(n):
    import hip_thrust_zeichnen as H

    ring = [np.array([(r * np.cos(t), r * np.sin(t)) for t in np.linspace(0, 6.28, 40)]) for r in (6, 5)]
    alt, H.scheiben = H.scheiben, lambda: [(ring, ring[0])] * 2       # Koerper des Hip Thrust, ohne Hantelscheiben
    try:
        m = H.zeichnen(H.START if n == 1 else 0)[::2, ::2]
    finally:
        H.scheiben = alt
    bl = Blatt(1600, 1420)
    bl.m[:m.shape[0], :m.shape[1]] = m
    # Stange jenseits der fernen Hand entfernen, Oberschenkellinie schliessen
    N = np.array((852.0, 777.0) if n == 1 else (852.0, 646.0))
    F = N - (334, 117)
    if n == 1:
        bl.loesche([F + (-40, -30), F + (12, -40), F + (118, 0), F + (108, 60), F + (60, 45), F + (-12, 22)])
        bl.linie([(500, 690), (540, 692), (580, 698), (612, 706), (650, 722)])
    else:
        bl.loesche([F + (-40, -40), F + (110, 0), F + (106, 54), F + (60, 50), F + (-40, 30)])
    bl.v = ndi.binary_fill_holes(bl.m)
    P = np.array((1430.0, 850.0))
    # Polster ueber der Huefte
    r = (N - F) / np.hypot(*(N - F))
    q = np.array((-r[1], r[0]))
    a, b = F + r * 195, N - r * 24
    t = np.linspace(-90, 90, 20)
    ende = [b + 0.42 * 50 * np.cos(np.radians(w)) * r + 50 * np.sin(np.radians(w)) * q for w in t]
    kopf = [a - 0.42 * 50 * np.cos(np.radians(w)) * r - 50 * np.sin(np.radians(w)) * q for w in t]
    bl.form(ende + kopf)
    bl.ellipse(b, 21, 50, np.degrees(np.arctan2(r[1], r[0])))
    bl.rohr([N - (10, 0), P], 34)
    bl.male(faust_seite().setz((0, 78), N + (4, 0), 100 if n == 1 else 82, 0.8))
    h = Blatt(1600, 1420)
    h.form([(1405, 640), (1455, 640), (1455, 1190), (1405, 1190)])
    h.form([(1000, 1190), (1500, 1190), (1500, 1230), (1000, 1230)])
    h.form([(40, 1090), (420, 1060), (640, 1225), (180, 1275)])
    h.form([(180, 1275), (640, 1225), (640, 1260), (180, 1310)])
    h.form([(40, 1090), (180, 1275), (180, 1310), (40, 1125)])
    h.form([(640, 1232), (1080, 1198), (1080, 1226), (640, 1260)])
    bl.ellipse(P, 30)
    return bl.hinter(h)


# 0109 (Beckenheben) in Teile zerlegt: S = Huefte unten, F = Huefte oben
BEIN_NAH = dict(
    S=[(1048, 312), (1100, 222), (1200, 118), (1262, 76), (1340, 68), (1400, 110), (1452, 480), (1452, 555), (1560, 600), (1665, 600), (1665, 705),
       (1340, 735), (1305, 690), (1326, 600), (1338, 580), (1318, 470), (1272, 350), (1262, 330), (1220, 458)],
    F=[(1136, 170), (1220, 118), (1300, 92), (1340, 84), (1450, 80), (1480, 480), (1455, 575), (1560, 610), (1660, 610), (1660, 720), (1340, 750), (1305, 700),
       (1322, 610), (1312, 480), (1290, 380), (1292, 300), (1240, 372)])
BEIN_FERN = dict(
    S=[[(978, 292), (1080, 140), (1200, 20), (1310, 66), (1280, 74), (1258, 78), (1196, 118), (1098, 222), (1052, 290), (1030, 300)],
       [(1222, 410), (1262, 340), (1274, 360), (1318, 475), (1338, 580), (1324, 602), (1230, 640), (1200, 480)], [(1447, 470), (1550, 470), (1550, 575), (1454, 562)]],
    F=[[(1106, 130), (1240, 30), (1370, 84), (1300, 92), (1220, 117), (1136, 164), (1124, 150)],
       [(1240, 365), (1286, 300), (1286, 385), (1310, 480), (1318, 608), (1240, 660), (1200, 500), (1222, 380)], [(1445, 490), (1540, 490), (1540, 585), (1456, 576)]])
HUEFTE_0109 = dict(S=(1080, 400), F=(1150, 290))
KNIE_0109 = dict(S=(1330, 130), F=(1390, 150))
ARM_0109 = [(362, 590), (400, 600), (470, 530), (560, 580), (640, 580), (745, 640), (1000, 650), (1240, 700), (1240, 800), (1130, 815), (780, 800), (430, 740), (370, 660)]


def bein_0109(bild, huefte=0, knie=0, fuss=0):
    """Zugewandtes Bein, um Huefte und Knie gedreht (Grad, gegen die Vorlage)."""
    saum = dict(S=[(1052, 322), (1072, 306), (1160, 358), (1232, 440), (1205, 466), (1140, 392)],
                F=[(1140, 192), (1157, 170), (1215, 262), (1250, 350), (1228, 380), (1190, 292)])[bild]
    t = teil(f"ai:0109-{bild}", BEIN_NAH[bild], weg=BEIN_FERN[bild] + [saum, [(1200, 360), (1245, 222), (1320, 222), (1322, 262), (1290, 300), (1270, 345), (1225, 372)]] if bild == "S" else BEIN_FERN[bild] + [saum, [(1190, 300), (1300, 190), (1400, 190), (1402, 225), (1312, 312), (1302, 385), (1240, 372), (1236, 345), (1285, 290)]], voll=[BEIN_NAH[bild]])
    return t.kette([((1400, 640), fuss, (0.8, 0.6), 60), (KNIE_0109[bild], knie, (0.96, 0.28), -0.5)]).setz(HUEFTE_0109[bild], HUEFTE_0109[bild], huefte)


@uebung("single-leg-glute-bridge", "0109")
def single_leg_bridge(n):
    b = "S" if n == 1 else "F"
    o = (40, 260)
    bl = Blatt(1800, 1150, o)
    hose = dict(S=[(880, 420), (1010, 292), (1052, 304), (1215, 450), (1050, 660), (900, 660)], F=[(870, 260), (1100, 130), (1230, 365), (930, 480)])[b]
    bl.male(teil(f"ai:0109-{b}", weg=BEIN_FERN[b], voll=[BEIN_NAH[b], hose]))
    if n == 1:
        bl.linie([(1005, 290), (1030, 296), (1052, 304)])
    k = Blatt(1800, 1150, o)
    k.male((bein_0109("S", -52, -22) if n == 1 else bein_0109("F", -78, -12)).schieb(-45, -20))
    return bl.hinter(k)


@uebung("alternating-heel-touch", "0109")
def heel_touch(n):
    o = (40, 160)
    bl = Blatt(1800, 1050, o)
    um = [((880, 640), 17 * (n - 1), (-1, -0.1), 130)]
    naeher = [((1400, 640), 0, (0.8, 0.6), 60), (KNIE_0109["S"], 24, (0.96, 0.28), -0.5), ((1080, 480), -13, (0.8, -0.6), 90)]
    alles = teil("ai:0109-S", weg=[ARM_0109], neu=[[(372, 640), (400, 690), (500, 702), (700, 690), (905, 662), (1000, 672), (1060, 660)]]).kette(naeher).kette(um)
    bl.male(alles)
    s0 = np.array([[440.0, 640.0]])
    s1 = Teil([s0], []).kette(um).L[0][0]
    return bl.male(teil("ai:0109-S", ARM_0109, voll=[ARM_0109]).setz(s0[0], s1, 5 * (n - 1), 1 if n == 1 else 1.04))


@uebung("dead-bug", "0109 und 0105")
def dead_bug(n):
    o = (40, 420)
    bl = Blatt(1900, 1250, o)
    huefte = lambda w, k: [((1400, 640), -8, (0.8, 0.6), 60), (KNIE_0109["S"], k, (0.96, 0.28), -0.5), ((1010, 520), w, (0.75, -0.65), 100)]
    alles = teil("ai:0109-S", weg=[ARM_0109] + BEIN_FERN["S"], neu=[[(372, 640), (400, 690), (500, 702), (700, 690), (905, 662), (1000, 672), (1060, 662)],
                                                                    [(1005, 290), (1030, 296), (1052, 304)]],
                 voll=[BEIN_NAH["S"], [(880, 420), (1010, 292), (1052, 304), (1215, 450), (1200, 560), (1060, 660), (900, 660)]])
    bl.male(alles.kette(huefte(-30, -50)))
    # Gesaess und Kniekehle neu ziehen, dort sind die Linien vom Biegen zu dick
    b = lambda *q: [(x - 40, y - 420) for x, y in q]
    bl.loesche(b((1274, 700), (1300, 748), (1420, 800), (1420, 1010), (1205, 1150), (1190, 1085), (1270, 1040), (1335, 920), (1284, 760), (1260, 700)))
    bl.linie(b((1282, 738), (1318, 790), (1358, 850), (1371, 908), (1348, 980), (1290, 1048), (1190, 1108)), 12)
    bl.loesche(b((1185, 490), (1240, 490), (1240, 580), (1268, 598), (1268, 625), (1290, 716), (1262, 716), (1185, 610)))
    bl.linie(b((1282, 738), (1268, 682), (1240, 636), (1222, 598), (1213, 555), (1214, 512)), 11)
    bl.linie(b((1232, 616), (1262, 612), (1300, 602)), 9)
    bl.loesche(b((1535, 552), (1558, 552), (1575, 578), (1555, 580)))
    oben = [(470, 545), (560, 592), (650, 588), (745, 640), (850, 642), (1000, 664)]
    P = [(362, 590), (400, 600), (466, 536), (560, 580), (650, 576), (750, 628), (850, 630), (1010, 652)] + ARM_0109[7:]
    arm = teil("ai:0109-S", P, weg=[[(480, 500), (560, 580), (640, 570), (745, 628), (990, 640), (990, 654), (745, 652), (640, 602), (560, 604), (490, 570)]], neu=[oben], voll=[P]).setz((455, 640), (470, 600), -92, 0.92)
    bl.male(arm)
    k = Blatt(1900, 1250, o)
    k.male(arm.schieb(60, -40))
    if n == 1:
        k.male(bein_0109("S").kette(huefte(-30, -50)[1:]).schieb(-50, -25))
        k.linie(b((1610, 216), (1618, 198), (1636, 194), (1652, 206), (1662, 234)))
    else:
        # gestrecktes Bein: 0105 um 180 Grad gedreht (Bauchlage wird Rueckenlage)
        k.male(teil("ai:0105-S", [(60, 350), (60, 280), (170, 200), (205, 140), (250, 143), (310, 180), (380, 190), (450, 178), (550, 218), (640, 192), (630, 345)],
                    voll=[[(105, 330), (240, 150), (380, 195), (640, 200), (625, 325), (260, 255)]]).setz((640, 260), (1170, 560), 180, 1.2))
    return bl.hinter(k)


def stuetz(bild, w=0, um=(1600, 300), beine="nf"):
    """0077 (Liegestuetz, F oben, S unten), um die Fuesse gedreht; beine: n = nahes, f = fernes Bein."""
    return teil(f"ai:0077-{bild}").setz(um, um, w)


@uebung("incline-push-up", "0077")
def incline_push_up(n):
    o = (190, 300)
    bl = Blatt(2000, 1650, o)
    bl.male(stuetz("F" if n == 1 else "S", 14))
    k = Blatt(2000, 1650, o)
    p, a, b, t = [np.array(q, float) for q in ((165, 132), (515, 661), (-300, 135), (0, 290))]
    k.form([p, p + a, p + a + b, p + b])
    k.form([p + b, p + a + b, p + a + b + t, p + b + t])
    k.form([p + a, p + a + b, p + a + b + t, p + a + t])
    return bl.hinter(k)


# ------------------------------------------------------------- Mann von der Seite
# Gliederfigur aus Teilen von 0109 (Kopf, Rumpf, Arm) und 0105 (Hose, Beine). Blick nach rechts.
# Winkel in Grad gegen die Senkrechte, nach vorn positiv; Fuss: 0 = Sohle waagrecht, + = Zehen unten.
TAILLE = np.array((165.0, 900.0))
SCHULTER_M = np.array((60.0, 440.0))


def _strecke(p):
    """Oberschenkel der Bauchlage etwas laenger, dort ist er perspektivisch verkuerzt."""
    x = p[:, 0]
    return np.stack([np.where((x > 545) & (x < 760), 545 + (x - 545) * 1.8, np.where(x >= 760, x + 172, x)), p[:, 1]], -1)


def feder(k, w=STRICH):
    """Kurve als Polygon gleichmaessiger Breite (fuer Linien, die beim Biegen nicht dicker werden sollen)."""
    k = np.asarray(k, float)
    t = np.gradient(k, axis=0)
    n = np.stack([-t[:, 1], t[:, 0]], -1) / np.maximum(1e-6, np.hypot(*t.T))[:, None] * w / 2
    return np.vstack([k + n, (k - n)[::-1]])


def m_bein(huefte, knie, fuss, kipp=0, fern=False):
    P = [(652, 60), (890, 60), (905, 150), (885, 180), (890, 230), (915, 300), (900, 400), (60, 400), (60, 290), (165, 200), (205, 145), (250, 143), (290, 176), (330, 187),
         (420, 181), (520, 214), (585, 214), (620, 192)]
    weg = [[(600, 100), (730, 100), (770, 108), (770, 128), (735, 138), (735, 170), (712, 190), (636, 210), (630, 196), (600, 212)],
           [(172, 308), (166, 322), (205, 318), (240, 290), (246, 268), (205, 286)],
           [(600, 211), (628, 211), (640, 206), (636, 250), (648, 296), (660, 318), (636, 319), (608, 290)]]
    if huefte + kipp > 50:              # Hosenfalten wuerden sich in der Leiste stauen
        weg += [[(655, 268), (860, 240), (895, 250), (890, 294), (846, 309), (846, 345), (706, 345), (706, 311), (655, 311)]]
    if fern:
        P = [(690, 60), (690, 400)] + P[7:]
    neu = [[(618, 206), (650, 172), (700, 140), (772, 118)], [(150, 312), (175, 300), (215, 276), (245, 256)]]
    t = teil("ai:0105-S", P, weg=weg, neu=neu, zu=[[(629, 205), (616, 235), (618, 275), (632, 306), (652, 325)], [(585, 314), (615, 318), (650, 328), (690, 326)]], voll=[[(640, 180), (740, 125), (880, 150), (890, 300), (650, 320)],
             [(205, 152), (250, 156), (290, 186), (340, 201), (420, 193), (520, 225), (585, 226), (650, 205), (660, 322), (560, 318), (480, 293), (400, 287),
              (320, 265), (255, 252), (235, 285), (185, 306), (140, 306), (115, 326), (108, 300), (120, 262), (170, 215)]]).um(_strecke)
    g = [((228, 215), fuss - 42 + knie, (-1, 0), 26), ((540, 262), huefte - knie, (-1, 0), 50), ((872, 225), -huefte - kipp, (-1, 0), 85)]
    saum = [_strecke(kurve([(629, 205), (616, 235), (618, 275), (632, 306), (652, 325)]))]
    auf = lambda t: t.kette(g).setz((1067, 225), TAILLE, -90 + kipp, (1.12, 1.3))
    t = auf(t)
    if not fern:
        t.L += [feder(k) for k in auf(Teil(saum, [])).L]
    return t


def m_arm(ober, unter, faust=False, kipp=0):
    """Liste von Teilen: Arm mit offener Hand oder Faust."""
    oben = [(470, 545), (560, 592), (650, 588), (745, 640), (850, 642), (1000, 664)]
    P = [(362, 590), (400, 600), (466, 536), (560, 580), (650, 576), (750, 628), (850, 630), (1010, 652)]
    weg = [[(480, 500), (560, 580), (640, 570), (745, 628), (990, 640), (990, 654), (745, 652), (640, 602), (560, 604), (490, 570)]]
    kappe = [(398, 700), (380, 660), (385, 610), (420, 565), (470, 545)]        # Schulter hinten schliessen
    Q = P[:0] + [(370, 700), (362, 640), (375, 585), (425, 545), (466, 530)] + P[3:]
    if faust:
        Q = Q[:-1] + [(1005, 650), (1005, 752), (780, 800), (430, 740)]
        l = [teil("ai:0109-S", Q, weg=weg, neu=[oben, kappe], voll=[Q]), faust_seite().setz((0, 0), (1000, 702), -90, 1.02)]
    else:
        Q = Q + ARM_0109[7:-1]
        l = [teil("ai:0109-S", Q, weg=weg, neu=[oben, kappe], voll=[Q])]
    s = SCHULTER_M if not kipp else TAILLE + rot(SCHULTER_M - TAILLE, kipp)
    return [t.kette([((745, 695), ober - unter, (1, 0.08), 45)]).setz((440, 640), s, 90 - ober) for t in l]


def m_rumpf(kipp=0, kopf=0):
    o = teil("ai:0109-S", [(0, 300), (889, 300), (889, 700), (0, 800)], weg=[ARM_0109], neu=[[(366, 560), (372, 620), (400, 675), (500, 712), (600, 700), (720, 662), (820, 650), (905, 664)]],
             zu=[[(884, 400), (884, 700)]])
    if kopf:
        o = o.kette([((365, 540), kopf, (-1, 0), 40)])
    return o.setz((700, 700), (0, 700), 90).setz(TAILLE, TAILLE, kipp)


def mann(bl, kipp=0, bein=(0, 0, 0), arm=(0, 0), bein2=None, arm2=None, faust=False, kopf=0, ort=(0, 0), versatz=(42, -22), hinten=None, w=1.0):
    """Zeichnet die Figur auf bl. bein2, arm2 = abgewandte Seite. hinten(blatt) malt Geraet zwischen die Glieder."""
    ort = np.array(ort, float)
    m = lambda t, v=(0, 0): t.setz(TAILLE, TAILLE + ort + np.array(v, float), 0, w)
    if arm2:
        for t in m_arm(*arm2, faust, kipp):
            bl.male(m(t, (55, -8)))
    if bein2:
        bl.male(m(m_bein(*bein2, kipp, True), versatz))
    if hinten:
        hinten(bl)
    bl.male(m(m_rumpf(kipp, kopf)))
    bl.male(m(m_bein(*bein, kipp)))
    for t in m_arm(*arm, faust, kipp):
        bl.male(m(t))
    return bl


@uebung("wall-sit", "0109 und 0105", 1)
def wall_sit(n):
    o = (300, 100)
    bl = mann(Blatt(1500, 1900, o), 0, (90, 0, 0), (4, 4), (90, 0, 0))
    k = Blatt(1500, 1900, o)
    k.linie([(-58, 0), (-58, 1475)]).linie([(-58, 1475), (900, 1475)])
    return bl.hinter(k)


@uebung("captains-chair-leg-raise", "0109, 0105 und 0118")
def captains_chair(n):
    o = (450, 40)
    b = (0, 0, 35) if n == 1 else (86, 84, -50)
    bl = mann(Blatt(1800, 2200, o), 0, b, (6, 90), b, faust=True)
    bl.rohr([(-60, 853), (-60, 1010), (-200, 1010)], 26)
    bl.form([(-70, 835), (330, 835), (330, 890), (-70, 890)])
    k = Blatt(1800, 2200, o)
    k.rohr([(385, 870), (385, 640)], 30)
    k.rohr([(300, 862), (400, 862)], 26)
    k.form([(-105, 420), (-45, 420), (-45, 1180), (-105, 1180)])
    k.form([(-190, 330), (-140, 330), (-140, 2060), (-190, 2060)])
    for y in (560, 1010):
        k.rohr([(-140, y), (-105, y)], 30)
    k.form([(-330, 2060), (480, 2060), (480, 2100), (-330, 2100)])
    return bl.hinter(k)


@uebung("mountain-climber", "0077 und 0105")
def mountain_climber(n):
    o = (40, 60)
    bl = Blatt(1850, 1150, o)
    fern = [[(1050, 60), (1640, 60), (1622, 146), (1596, 158), (1560, 163), (1500, 150), (1450, 154), (1400, 172), (1350, 193), (1280, 205), (1240, 188), (1186, 174), (1176, 166), (1106, 166), (1080, 140), (1040, 112)],
            [(1510, 268), (1572, 262), (1592, 300), (1591, 330), (1556, 362), (1556, 394), (1500, 392)]]
    bl.male(teil("ai:0077-F", weg=fern if n == 2 else []))
    if n == 2:
        k = Blatt(1850, 1150, o)
        k.male(m_bein(28, -72, 30, 80).setz(TAILLE, (900, 215), 0, 1.0, True))
        k.loesche([(-40, -60), (1800, -60), (1800, 170), (1190, 175), (1190, 330), (900, 330), (-40, 330)])
        bl.hinter(k)
    return bl


@uebung("burpee", "0077, 0109 und 0105")
def burpee(n):
    if n == 1:
        return Blatt(1850, 2600, (40, 1560)).male(teil("ai:0077-F"))
    bl = Blatt(1850, 2600, (700, 480))
    mann(bl, 0, (4, -12, 50), (188, 184), (-6, -30, 45), (178, 176))
    for x in (60, 170, 280):
        bl.linie([(x, 2020), (x, 2090)], 7)
    return bl


def quader(bl, x0, x1, oben, unten, d=(90, -60)):
    d = np.array(d, float)
    e = [np.array(q, float) for q in ((x0, oben), (x1, oben), (x1, unten), (x0, unten))]
    bl.form([e[0], e[1], e[1] + d, e[0] + d])
    bl.form([e[1], e[1] + d, e[2] + d, e[2]])
    bl.form(e)


@uebung("box-jump", "0109 und 0105")
def box_jump(n):
    o = (400, 600)
    bl = Blatt(2300, 2300, o)
    if n == 1:
        mann(bl, 38, (72, -28, 0), (-42, -30), (72, -28, 0), (-36, -22))
    else:
        mann(bl, 30, (62, -26, 0), (72, 88), (62, -26, 0), (80, 96), ort=(600, -590))
    k = Blatt(2300, 2300, o)
    quader(k, 640, 1160, 1030, 1510)
    return bl.hinter(k)


@uebung("sled-push", "0109, 0105 und 0118")
def sled_push(n):
    o = (700, 0)
    bl = Blatt(2700, 1900, o)
    a, b = (-26, -62, 42), (56, -8, 0)
    if n == 2:
        a, b = b, a
    mann(bl, 52, a, (84, 84), b, (84, 84), faust=True, kopf=-18, ort=(0, -40))
    k = Blatt(2700, 1900, o)
    k.rohr([(1168, 520), (1168, 1600)], 30)
    k.rohr([(1215, 505), (1215, 1590)], 30)
    k.ellipse((1500, 1420), 26, 170, 0)
    for i in range(4):
        y = 1560 - 44 * i
        k.form([(1330, y - 40), (1690, y - 40), (1690, y), (1330, y)])
    k.rohr([(1510, 1388), (1510, 1270)], 30)
    k.rohr([(1168, 1130), (1420, 1575)], 26)
    k.form([(1060, 1570), (1760, 1570), (1850, 1500), (1870, 1520), (1780, 1625), (1060, 1625)])
    return bl.hinter(k)


@uebung("air-bike", "0109, 0105 und 0118", 1)
def air_bike(n):
    o = (300, 0)
    bl = Blatt(1700, 2050, o)
    mann(bl, 12, (78, 6, 0), (38, 82), (40, -14, 10), (60, 88), faust=True)
    k = Blatt(1700, 2050, o)
    kurbel = np.array((505.0, 1690.0))
    k.form([(300, 1778), (500, 1778), (500, 1802), (300, 1802)])
    k.rohr([kurbel, (405, 1785)], 24)
    k.rohr([kurbel, (610, 1595)], 24)
    k.form([(505, 1578), (715, 1578), (715, 1602), (505, 1602)])
    k.rohr([(682, 600), (675, 1000), (815, 1440)], 28)
    k.ellipse((815, 1440), 26)
    k.ellipse(kurbel, 66)
    k.ellipse(kurbel, 20, strich=7)
    # Windrad mit Gitter
    m = np.array((1080.0, 1500.0))
    r = Blatt(1700, 2050, o)
    r.ellipse(m, 270)
    r.ellipse(m, 236, strich=7)
    r.ellipse(m, 52)
    for w in range(0, 360, 30):
        e = np.array((np.cos(np.radians(w)), np.sin(np.radians(w))))
        r.linie([m + 52 * e, m + 236 * e], 7)
    k.hinter(r)
    k.rohr([(100, 1240), (150, 1790), (1080, 1810)], 40)
    k.form([(-40, 1212), (10, 1200), (210, 1205), (290, 1222), (280, 1246), (160, 1262), (-20, 1262)])
    k.rohr([(806, 490), (800, 1000), (940, 1290)], 28)
    k.rohr([(1080, 1240), (1080, 860)], 34)
    k.form([(1030, 700), (1160, 740), (1130, 880), (1000, 840)])
    for x in (60, 1050):
        k.rohr([(x + 60, 1810), (x + 60, 1890)], 34)
        k.form([(x - 60, 1890), (x + 180, 1890), (x + 180, 1930), (x - 60, 1930)])
    return bl.hinter(k)


@uebung("stairmaster-stepmill", "0109, 0105 und 0118", 1)
def stairmaster(n):
    o = (350, 0)
    bl = Blatt(1700, 2250, o)
    mann(bl, 10, (66, -8, 0), (30, 75), (-4, -14, 0), (40, 80), faust=True)
    k = Blatt(1700, 2250, o)
    d = np.array((70.0, -45.0))
    k.rohr([(612, 640), (612, 850), (700, 950), (890, 960)], 28)
    k.rohr([(724, 580), (724, 790), (890, 880)], 28)
    k.form([(740, 330), (920, 380), (890, 560), (710, 510)])
    k.form([(756, 362), (890, 400), (872, 508), (738, 472)], 7)
    for x0, x1, y in ((690, 860, 1450), (315, 690, 1658), (-60, 315, 1866)):
        p, q = np.array((x0, y), float), np.array((x1, y), float)
        k.form([p, q, q + d, p + d])
        k.form([p, q, q + (0, 208), p + (0, 208)])
    k.form([(840, 560), (910, 560), (1040, 1460), (1040, 2074), (840, 2074)])
    k.form([(-60, 2074), (1090, 2074), (1090, 2124), (-60, 2124)])
    return bl.hinter(k)


# --------------------------------------------------------------- von vorn gesehen
def spreiz(t, mitte, y0, links, rechts, hub=140, breit=50):
    """Beine einer Vorderansicht zur Seite stellen (Grad nach aussen), Hose zieht mit.

    mitte = Trennlinie zwischen den Beinen als Punkte (y, x).
    """
    ty, tx = np.array(mitte, float).T

    def f(p):
        x, y = p[:, 0], p[:, 1]
        mitte = np.interp(y, ty, tx)
        b = np.maximum(2, breit * (1 - (y - y0) / (hub + 20)))
        g = np.clip((mitte - x) / b, -1, 1)
        a = np.where(g > 0, links, rechts) * g * sanft((y - y0) / hub)
        um = np.stack([np.where(g > 0, tx[0] - breit, tx[0] + breit), np.full_like(y, y0)], -1)
        return um + rot(p - um, a)
    return t.um(f)


@uebung("jumping-jack", "749, 753 und 0104")
def jumping_jack(n):
    if n == 1:
        bl = Blatt(1400, 1900, (400, 180))
        weg = [[(0, 745), (138, 745), (148, 790), (222, 790), (232, 778), (346, 770), (349, 950), (204, 955), (180, 912), (100, 940), (0, 940)], [(470, 745), (640, 740), (640, 910), (490, 910), (478, 860)]]
        bl.male(teil("unk:749a", weg=weg, neu=[[(222, 780), (205, 860), (196, 930), (192, 975)], [(482, 780), (489, 860), (488, 960)]]))
        hand = teil("ai:0104-F", [(940, 760), (1012, 742), (1080, 750), (1115, 820), (1110, 930), (1010, 925), (950, 800)], voll=[[(950, 765), (1040, 750), (1090, 820), (1080, 890), (1010, 880)]])
        k = Blatt(1400, 1900, (400, 180))
        k.male(hand.setz((985, 750), (508, 752), -22, 0.88, True))
        bl.male(hand.setz((985, 750), (182, 790), 22, 0.95))
        return bl.hinter(k)
    bl = Blatt(1400, 1900, (240, 60))
    weg = [[(0, 120), (322, 120), (318, 165), (326, 205), (0, 240)], [(414, 110), (650, 70), (652, 135), (662, 165), (418, 200)], [(742, 60), (950, 60), (950, 160), (742, 150)]]
    schritt = [[(500, 1055), (514, 1048), (521, 1036)], [(544, 1050), (534, 1044), (527, 1036)], [(515, 1052), (512, 1088)], [(530, 1050), (536, 1088)],
               [(521, 1036), (527, 1036)], [(525, 944), (529, 990), (524, 1036)]]
    weg += [[(505, 950), (545, 950), (545, 1088), (505, 1088)]]
    fl = lambda t: spreiz(t, [(1040, 524), (1100, 524), (1150, 512), (1200, 488), (1350, 494), (1400, 492), (1450, 504), (1490, 511), (1550, 514)], 900, 17, 17)
    bl.male(fl(teil("unk:753a", weg=weg, zu=schritt)))
    for l in schritt:
        bl.linie(fl(Teil([kurve(l)], [])).L[0], 10, gerade=True)
    return bl


@uebung("cable-hip-abduction", "0135")
def hip_abduction(n):
    bl = Blatt(1900, 2000, (60, 0))
    P = [(938, 1094), (1135, 1094), (1160, 1900), (880, 1900), (884, 1770), (955, 1715), (1000, 1640), (1026, 1590), (1014, 1500), (984, 1400), (975, 1330), (956, 1230), (952, 1190), (933, 1100)]
    L = [(800, 1086), (860, 1092), (930, 1100), (948, 1190), (952, 1230), (979, 1330), (994, 1400), (1023, 1500), (1030, 1585), (998, 1632), (952, 1708), (884, 1762), (870, 1830), (700, 1830)]
    seil = [(385, 1335), (960, 1575), (950, 1600), (370, 1352)]
    w = 4 if n == 1 else 26
    mans = lambda q: [(1040, y) for y in ()]
    rest = [[(985, 1632), (1013, 1632), (1011, 1656), (985, 1656)], [(870, 1740), (912, 1752), (905, 1768), (892, 1790), (870, 1800)]]
    ganz = teil("ai:0135-F", weg=[L, seil] + rest, neu=[[(1046, 1524), (1080, 1536), (1122, 1520)], [(1042, 1592), (1080, 1610), (1130, 1592)]])
    bl.male(spreiz(ganz, [(1075, 945), (1100, 930), (1190, 948), (1230, 951), (1330, 978), (1400, 993), (1500, 1014), (1585, 1018), (1632, 984), (1708, 936), (1765, 868)], 960, 0, w, 130, 60))
    k = Blatt(1900, 2000, (60, 0))
    k.male(teil("ai:0135-F", P, weg=rest, voll=[P]).schieb(-95, 0))
    ankle = np.array((1010.0, 960.0)) + rot(np.array((1036.0, 1560.0)) - (1010, 960), -w)
    k.linie([(372, 1342), tuple(ankle)], 8)
    return bl.hinter(k)


@uebung("monster-walk", "0138")
def monster_walk(n):
    bl = Blatt(1300, 1900, (0, 20))
    li = 4 if n == 1 else 15
    mitte = [(930, 682), (1000, 682), (1100, 690), (1250, 700), (1400, 698), (1450, 668), (1550, 660)]
    fl = lambda t: spreiz(t, mitte, 800, li, 5)
    schritt = [[(664, 914), (675, 910)], [(675, 878), (675, 932)], [(675, 932), (704, 942)], [(684, 938), (678, 965), (670, 989)], [(694, 940), (702, 989)]]
    bl.male(fl(ohne_stange_0138("F", [(666, 882), (704, 882), (704, 986), (666, 986)], schritt)))
    for l in schritt:
        bl.linie(fl(Teil([kurve(l)], [])).L[0], 10, gerade=True)
    # zwei Baender: ueber den Knien und an den Knoecheln
    for l, r, h, z in (((552, 1050), (820, 1050), 34, 12), ((578, 1290), (848, 1300), 30, 8)):
        a, b = [fl(Teil([np.array([q, (q[0], q[1] + h)], float)], [])).L[0] for q in (l, r)]
        k = lambda i: kurve([a[i], a[i] * 0.8 + b[i] * 0.2 + (0, z), a[i] * 0.2 + b[i] * 0.8 + (0, z), b[i]])
        bl.decke(np.vstack([k(0), k(1)[::-1]]))
        for i in (0, 1):
            bl.linie([a[i], a[i] * 0.8 + b[i] * 0.2 + (0, z), a[i] * 0.2 + b[i] * 0.8 + (0, z), b[i]], 8)
    return bl


if __name__ == "__main__":
    os.makedirs(EIGEN, exist_ok=True)
    for i in sys.argv[1:] or UEBUNGEN:
        f, quellen, n = UEBUNGEN[i]
        for k in range(1, n + 1):
            als_svg(fertig(f(k).m), os.path.join(EIGEN, f"{i}_{k}.svg"), quellen)
        print(i)
