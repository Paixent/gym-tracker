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
"""
import functools
import os
import sys

import numpy as np
import potrace
from PIL import Image, ImageDraw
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
                t = sanft(((p - um) @ (r / np.hypot(*r))) / (2 * weich) + 0.5) * a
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


def als_svg(maske, ziel, vorlagen):
    d = []
    f = lambda p: f"{p.x:.0f} {p.y:.0f}"
    g = np.asarray(Image.fromarray((maske * 255).astype(np.uint8)).filter(__import__("PIL.ImageFilter").ImageFilter.GaussianBlur(1.2))) > 110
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


def ohne_stange_0138(bild, unten=None):
    """0138 (Frontkniebeuge, Arme verschraenkt) ohne Hantel. unten: False = nur Oberkoerper."""
    d = np.array((0, 0) if bild == "F" else (55, -30), float)
    v = lambda *p: (np.array(p, float) + d - 20) * 0.6 + 20
    weg = [v((0, 0), (640, 0), (640, 2000), (0, 2000)) if bild == "F" else v((-200, 0), (640, 0), (640, 850), (-200, 850)),
           v((600, 440), (888, 466), (903, 480), (900, 494), (735, 494), (712, 512), (708, 522), (600, 522)), v((915, 474), (952, 476), (950, 491), (915, 491)),
           v((1042, 476), (1322, 492), (1330, 512), (1165, 508), (1060, 499), (1042, 499)),
           v((1336, 470), (1700, 470), (1700, 552), (1418, 552), (1405, 535), (1336, 530)),
           v((1196, 514), (1480, 524), (1480, 552), (1410, 550), (1335, 542), (1265, 539), (1200, 536)),
           v((1440, 0), (2500, 0), (2500, 900), (1440, 900)), v((1300, 0), (2500, 0), (2500, 460), (1380, 460))]
    return teil(f"ai:0138-{bild} new", weg=weg, neu=[v((1318, 486), (1345, 498), (1385, 514), (1412, 540), (1424, 585))])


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
    bl = Blatt(1760, 1700, (600, 40 if n == 2 else 520))
    d = (0, 0) if n == 1 else (38, 62)
    if n == 1:
        bl.male(teil("unk:420a", weg=[[(181, 744), (238, 718), (322, 718), (379, 744), (400, 800), (376, 850), (390, 1010), (170, 1010), (184, 850), (160, 800)]]))
    else:
        k = teil("unk:430b", spiegle([(0, 2000), (0, 560), (205, 560), (212, 577), (240, 578), (318, 584)], 318))
        k = k.kette([((250, 700), 6, (0, 1), 90)], [(0, 560), (318, 560), (318, 2000), (0, 2000)])
        k = k.kette([((386, 700), -6, (0, 1), 90)], [(318.01, 560), (800, 560), (800, 2000), (318.01, 2000)])
        bl.male(k)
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
    faust = teil("unk:293b", [(548, 752), (634, 752), (655, 790), (655, 815), (640, 845), (548, 845)], weg=[[(500, 780), (562, 780), (562, 822), (500, 822)]] * 0)
    faust = faust.setz((594, 752), (207 + d[0], 728 + d[1]))
    bl.male(faust)
    bl.male(faust.setz((x, 0), (x, 0), spiegel=True))
    return bl


if __name__ == "__main__":
    os.makedirs(EIGEN, exist_ok=True)
    for i in sys.argv[1:] or UEBUNGEN:
        f, quellen, n = UEBUNGEN[i]
        for k in range(1, n + 1):
            als_svg(f(k).m, os.path.join(EIGEN, f"{i}_{k}.svg"), quellen)
        print(i)
