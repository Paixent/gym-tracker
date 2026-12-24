"""Zeichnet den Hip Thrust (Start und Ende) als SVG aus Teilen zweier Everkinetic-Zeichnungen.

Koerper: 0098 (Ueberzug auf dem Ball), Ball und Arme entfernt, Arm neu angelegt.
Hantelscheiben: 0026 (Langhantelrudern). Bank, Stange und Uebergaenge neu gezeichnet.
Bearbeitung einer CC-BY-SA-4.0-Vorlage, das Ergebnis steht daher unter CC BY-SA 4.0.
Ergebnis: quellen/eigene/barbell-hip-thrust_1.svg (Huefte unten) und _2.svg (Huefte oben).
"""
import os

import numpy as np
import potrace
from PIL import Image, ImageDraw
from scipy import ndimage as ndi

from bilder import EIGEN, HIER, dateien, lade_png

S = 2                         # Rechenaufloesung: 1 Zeicheneinheit = 2 Pixel
B, H = 1500, 1330             # Zeichenflaeche in Einheiten
OX, OY = 40, 40               # Verschiebung der Vorlage auf der Zeichenflaeche
STRICH = 8.5                  # Strichstaerke neuer Linien
START = 26                    # Neigung des Oberkoerpers im Startbild in Grad


def vorlage(ref, i, breite):
    pf = os.path.join(HIER, "quellen", dateien(ref)[i])
    with Image.open(pf) as b:
        f = breite * S / b.width
    return lade_png(pf, f) > 0.5


def flaeche(poly, form):
    b = Image.new("1", (form[1], form[0]))
    ImageDraw.Draw(b).polygon([(x * S, y * S) for x, y in poly], fill=1)
    return np.asarray(b).copy()


def kurve(pts, n=24):
    """Catmull-Rom-Kurve durch die Punkte."""
    p = np.array([pts[0]] + list(pts) + [pts[-1]], float)
    o = []
    for a, b, c, d in zip(p, p[1:], p[2:], p[3:]):
        t = np.linspace(0, 1, n, endpoint=False)[:, None]
        o.append(0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t**2 + (3 * b - a - 3 * c + d) * t**3))
    return np.vstack(o + [p[-1:]])


class Blatt:
    """Zeichenflaeche: neue Flaechen verdecken alte Linien (von hinten nach vorn zeichnen)."""

    def __init__(self):
        self.m = np.zeros((H * S, B * S), bool)

    def decke(self, poly):
        self.m &= ~flaeche(poly, self.m.shape)

    def linie(self, pts, w=STRICH, spitz=False):
        k = kurve(pts)
        n = len(k)
        b = Image.fromarray(self.m)
        d = ImageDraw.Draw(b)
        for i, (x, y) in enumerate(np.vstack([np.linspace(p, q, 6, endpoint=False) for p, q in zip(k, k[1:])])):
            t = i / (6 * n)
            r = w * S / 2 * (1 if not spitz else 0.35 + 0.65 * np.sin(np.pi * min(1, max(0, t))))
            d.ellipse((x * S - r, y * S - r, x * S + r, y * S + r), fill=1)
        self.m = np.asarray(b).copy()

    def eck(self, pts, w=STRICH, decken=True, zu=True):
        if decken:
            self.decke(pts)
        b = Image.fromarray(self.m)
        d = ImageDraw.Draw(b)
        q = [(x * S, y * S) for x, y in pts] + ([(pts[0][0] * S, pts[0][1] * S)] if zu else [])
        d.line(q, fill=1, width=round(w * S), joint="curve")
        for x, y in q:
            r = w * S / 2
            d.ellipse((x - r, y - r, x + r, y + r), fill=1)
        self.m = np.asarray(b).copy()

    def polys(self, liste):
        """Gefuellte Flaechen (aeussere und innere Konturen, gerade/ungerade)."""
        t = np.zeros_like(self.m)
        for p in liste:
            t ^= flaeche(p, self.m.shape)
        self.m |= t


def konturen(maske):
    """Maske -> Liste dichter Polygone in Zeicheneinheiten."""
    o = []
    for c in potrace.Bitmap(~maske).trace(turdsize=20, alphamax=1.0, opttolerance=0.2):
        p, st = [], np.array([c.start_point.x, c.start_point.y])
        for s in c.segments:
            e = np.array([s.end_point.x, s.end_point.y])
            if s.is_corner:
                k = np.array([s.c.x, s.c.y])
                p += [st + (k - st) * t for t in np.linspace(0, 1, 6, endpoint=False)]
                p += [k + (e - k) * t for t in np.linspace(0, 1, 6, endpoint=False)]
            else:
                a, b = np.array([s.c1.x, s.c1.y]), np.array([s.c2.x, s.c2.y])
                for t in np.linspace(0, 1, 10, endpoint=False):
                    p.append((1 - t)**3 * st + 3 * (1 - t)**2 * t * a + 3 * (1 - t) * t * t * b + t**3 * e)
            st = e
        o.append(np.array(p) / S)
    return o


# ------------------------------------------------------------ Vorlagen zerlegen
def koerper():
    m = np.zeros((H * S, B * S), bool)
    v = vorlage("ek:0098", 1, 1400)
    m[OY * S:OY * S + v.shape[0], OX * S:OX * S + v.shape[1]] = v
    weg = [
        # Arme und Medizinball
        [(880, 0), (1300, 0), (1300, 230), (1196, 300), (1196, 455), (1183, 478), (1176, 512), (1184, 548), (1206, 580),
         (1206, 625), (1160, 668), (1098, 668), (1088, 640), (1118, 625), (1078, 560), (1070, 504), (1078, 482),
         (1040, 465), (1000, 462), (960, 466), (925, 470), (880, 470)],
        # Ball
        [(800, 722), (890, 721), (940, 731), (1000, 737), (1060, 735), (1115, 724), (1160, 704), (1192, 686),
         (1203, 697), (1225, 703), (1262, 703), (1400, 740), (1400, 1100), (780, 1100)],
        [(1244, 700), (1300, 699), (1300, 760), (1244, 760)],
    ]
    for p in weg:
        m &= ~flaeche([(x + OX, y + OY) for x, y in p], m.shape)
    return m


def scheiben():
    """Nahe und ferne Scheibe mit Stangenende aus 0026 als Polygone, Ursprung = Nabe."""
    v = vorlage("ek:0026", 1, 882)
    scheibe = ndi.iterate_structure(ndi.generate_binary_structure(2, 1), 14)
    o = []
    for kasten, stange, nabe in (
            ([(585, 620), (900, 620), (900, 900), (585, 900)], [(690, 735), (850, 780), (850, 830), (690, 790)], (717, 763)),
            ([(20, 430), (275, 430), (275, 700), (20, 700)], [(20, 500), (85, 500), (100, 560), (20, 545)], (199, 568))):
        t = v & flaeche(kasten, v.shape)
        voll = ndi.binary_fill_holes(t)
        rund = ndi.binary_opening(voll, scheibe)
        rund = ndi.binary_dilation(rund, iterations=3)
        t &= rund | flaeche(stange, v.shape)
        aussen = [q - nabe for q in konturen(np.pad(ndi.binary_fill_holes(t), 0))]
        o.append(([q - nabe for q in konturen(t)], max(aussen, key=len)))
    return o


# ---------------------------------------------------------------- Gelenkkette
def dreh(p, m, w):
    """Punkte p um m drehen, w in Grad, im Uhrzeigersinn (y zeigt nach unten)."""
    w = np.radians(w)
    c, s = np.cos(w), np.sin(w)
    d = np.asarray(p, float) - m
    return np.stack([d[..., 0] * c - d[..., 1] * s, d[..., 0] * s + d[..., 1] * c], -1)


def sanft(x, a, b):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


V = np.array([OX, OY], float)
DREHPUNKT, HUEFTE, KNIE, KNOECHEL = (np.array(p, float) + V for p in ((985, 722), (700, 650), (398, 700), (400, 1085)))
FERN = np.array([-130.0, -45.0])   # Versatz der abgewandten Koerperseite


class Haltung:
    """Bewegt Punkte der Vorlage: Oberkoerper dreht um die Bankkante, Fuesse bleiben stehen."""

    def __init__(self, winkel):
        self.wo = -winkel
        self.hn = DREHPUNKT + dreh(HUEFTE, DREHPUNKT, self.wo)
        ls, lo = np.linalg.norm(KNIE - KNOECHEL), np.linalg.norm(KNIE - HUEFTE)
        d = np.linalg.norm(self.hn - KNOECHEL)
        a = (ls**2 - lo**2 + d**2) / (2 * d)
        e = (self.hn - KNOECHEL) / d
        self.kn = KNOECHEL + a * e + np.sqrt(ls**2 - a**2) * np.array([e[1], -e[0]])
        gr = lambda v: np.degrees(np.arctan2(v[1], v[0]))
        self.wt = gr(self.hn - self.kn) - gr(HUEFTE - KNIE)
        self.ws = gr(self.kn - KNOECHEL) - gr(KNIE - KNOECHEL)

    def eben(self, p):
        """Bewegung in der Koerperebene (ohne Tiefe)."""
        p = np.asarray(p, float)
        x, y = p[:, 0], p[:, 1]
        # um die Huefte: Oberschenkel <-> Rumpf
        d = p - HUEFTE
        c = d[:, 0] / np.maximum(1, np.hypot(d[:, 0], d[:, 1]))
        w = sanft((1 + c) / 2, 0.12, 0.88)
        o1 = self.hn + dreh_v(p, HUEFTE, self.wt + (self.wo - self.wt) * w)
        # um das Knie: Unterschenkel <-> Oberschenkel
        d = p - KNIE
        c = (d[:, 0] - d[:, 1]) / np.sqrt(2) / np.maximum(1, np.hypot(d[:, 0], d[:, 1]))
        w = sanft(c, -0.55, 0.55)
        o2 = self.kn + dreh_v(p, KNIE, self.ws + (self.wt - self.ws) * w)
        # Knoechel: Fuss bleibt stehen
        w = sanft(-(y - OY), -1130, -1040)[:, None]
        o2 = np.where((y > KNIE[1] + 150)[:, None], p + (KNOECHEL + dreh(p, KNOECHEL, self.ws) - p) * w, o2)
        return np.where((x > (HUEFTE[0] + KNIE[0]) / 2)[:, None], o1, o2)

    def __call__(self, p):
        p = np.asarray(p, float)
        t = tiefe(p)[:, None] * FERN
        return self.eben(p - t) + t


def dreh_v(p, m, w):
    w = np.radians(w)
    c, s = np.cos(w), np.sin(w)
    d = p - m
    return np.stack([d[:, 0] * c - d[:, 1] * s, d[:, 0] * s + d[:, 1] * c], -1)


NAHES_BEIN = [(160, 1300), (160, 1105), (300, 1085), (338, 1040), (322, 760), (318, 712), (345, 668), (420, 625), (496, 602),
              (560, 602), (560, 1300)]


def tiefe(p):
    """0 = zugewandte, 1 = abgewandte Koerperseite."""
    x, y = p[:, 0] - OX, p[:, 1] - OY
    b = Image.new("1", (B, H))
    ImageDraw.Draw(b).polygon([(a + OX, c + OY) for a, c in NAHES_BEIN], fill=1)
    n = np.asarray(b)[np.clip(p[:, 1].astype(int), 0, H - 1), np.clip(p[:, 0].astype(int), 0, B - 1)]
    bein = np.where(n, 0.0, 1.0)
    rumpf = 1 - sanft(y, 545, 640)
    kopf = 0.5
    r = rumpf + (kopf - rumpf) * sanft(x, 1000, 1180)
    return np.where(x < 480, bein, bein * 0 + r)


# ------------------------------------------------------------------- Zeichnen
def raum(u, d, h):
    """Bankkoordinaten: u laengs zum Koerper, d zum Betrachter hin, h ueber dem Boden."""
    return np.array([u + 0.37 * d, 1162 - h + 0.17 * d]) + V


def bank(bl):
    ho, dk, l, r = 446, 52, 972, 1240       # Oberkante, Polsterdicke, links, rechts
    vorn, hinten = 235, -640
    m = (l + r) / 2
    for d in (-430, 150):                    # T-Fuss hinten, dann vorn
        a, b = m - 120, m + 120
        bl.eck([raum(a, d - 45, 30), raum(b, d - 45, 30), raum(b, d, 30), raum(b, d, 0), raum(a, d, 0), raum(a, d, 30)])
        bl.eck([raum(a, d, 30), raum(b, d, 30), raum(b, d, 0), raum(a, d, 0)])
        bl.eck([raum(m - 24, d - 14, ho - dk), raum(m + 24, d - 14, ho - dk), raum(m + 24, d - 14, 30), raum(m - 24, d - 14, 30)])
    bl.eck([raum(l, hinten, ho), raum(r, hinten, ho), raum(r, vorn, ho), raum(l, vorn, ho)])
    bl.eck([raum(l, hinten, ho), raum(l, vorn, ho), raum(l, vorn, ho - dk), raum(l, hinten, ho - dk)])
    bl.eck([raum(l, vorn, ho), raum(r, vorn, ho), raum(r, vorn, ho - dk), raum(l, vorn, ho - dk)])


ARM_L = [(1092, 175), (1090, 205), (1080, 250), (1077, 310), (1086, 360), (1081, 400), (1085, 440), (1085, 493)]
ARM_R = [(1158, 182), (1156, 240), (1168, 300), (1171, 350), (1165, 400), (1180, 440), (1182, 503)]
ARM_INNEN = [[(1131, 243), (1113, 300), (1113, 342)], [(1152, 312), (1145, 345), (1129, 370)],
             [(1104, 368), (1108, 388), (1104, 405)], [(1125, 400), (1150, 440), (1150, 478), (1128, 490), (1132, 520), (1150, 552)]]
SCHULTER = np.array([1150.0, 600.0]) + V


def zeichnen(winkel):
    h = Haltung(winkel)
    bl = Blatt()
    k = koerper()
    # Schulterlinie schliessen, dann Umriss fuellen: verdeckt alles dahinter
    kb = Blatt()
    kb.m = k
    kb.linie([(x + OX, y + OY) for x, y in ((1078, 493), (1110, 492), (1150, 496), (1184, 508))], 7.5)
    voll = ndi.binary_fill_holes(kb.m)
    voll = ndi.binary_opening(voll, ndi.iterate_structure(ndi.generate_binary_structure(2, 1), 16))
    kb.m &= ndi.binary_dilation(voll, iterations=2)
    linien = [h(p) for p in konturen(kb.m)]
    umriss = h(max(konturen(voll), key=len))

    schub = h.hn - HUEFTE
    nabe_n, nabe_f = np.array([812.0, 604.0]) + V + schub, np.array([478.0, 489.0]) + V + schub
    (nah, nah_u), (fern, fern_u) = scheiben()
    g = 1.18
    r = (nabe_n - nabe_f) / np.linalg.norm(nabe_n - nabe_f)
    q = np.array([-r[1], r[0]]) * 13.5

    bank(bl)
    # abgewandte Scheibe, Stange, abgewandter Arm mit Hand
    bl.decke(fern_u * g + nabe_f)
    bl.polys([p * g + nabe_f for p in fern])
    st = lambda a, b: [nabe_f + r * a - q, nabe_f + r * b - q, nabe_f + r * b + q, nabe_f + r * a + q]
    lang = np.linalg.norm(nabe_n - nabe_f)
    bl.decke(st(0, lang))
    bl.linie([nabe_f + r * 2 - q, nabe_f + r * lang - q], 7)
    bl.linie([nabe_f + r * 2 + q, nabe_f + r * lang + q], 7)
    hand = nabe_f + r * 168
    sf = h(np.array([[960.0, 520.0]]) + V)[0]
    a = (sf - hand) / np.linalg.norm(sf - hand)
    n = np.array([-a[1], a[0]])
    pt = lambda t, s: hand + a * t + n * s
    oben = [pt(24, -30), pt(60, -25), pt(130, -38), pt(200, -40), pt(270, -34), pt(340, -40)]
    unten = [pt(24, 28), pt(60, 22), pt(130, 32), pt(200, 36), pt(270, 36), pt(340, 40)]
    if np.cross(np.append(a, 0), np.append(n, 0))[2] < 0:
        oben, unten = unten, oben
    bl.decke(oben + unten[::-1])
    bl.linie(oben)
    bl.linie(unten)

    def faust():
        f = [hand + p for p in np.array([(34, -26), (12, -37), (-14, -36), (-34, -22), (-38, 2), (-28, 25), (-4, 36), (20, 33), (36, 14)])]
        bl.decke(kurve(f + f[:1]))
        bl.linie(f + f[:1], 7.5)
        for x in (-18, 0, 17):
            bl.linie([hand + (x - 2, -20), hand + (x - 6, -2), hand + (x - 3, 16)], 5.5, True)

    faust()
    # Koerper
    bl.decke(umriss)
    bl.polys(linien)
    if winkel == START:  # Huefte gebeugt: Falten in der Leiste glaetten, Stange liegt auf dem Schoss
        for p in ([(506, 676), (548, 684), (640, 722), (704, 770), (698, 783), (640, 756), (600, 730), (560, 712), (540, 748), (518, 745)],
                  [(537, 850), (570, 850), (574, 866), (560, 892), (538, 892)]):
            bl.decke(p)
        bl.linie([(490, 696), (520, 696), (548, 701), (580, 713), (604, 731), (615, 752)])
        bl.linie([(496, 685), (512, 685), (530, 692)])
        bl.linie([(528, 847), (546, 859), (565, 873)])
        bl.linie([(553, 866), (552, 880), (572, 888)])
        bl.decke(st(95, lang))
        bl.linie([nabe_f + r * 95 - q, nabe_f + r * lang - q], 7)
        bl.linie([nabe_f + r * 95 + q, nabe_f + r * lang + q], 7)
        faust()

    # zugewandter Arm, haengt am Rumpf und zeigt zur Stange
    s = h.eben(SCHULTER[None])[0]
    ziel = nabe_n + (-45, 0)
    w = np.degrees(np.arctan2(*(ziel - s)[::-1])) + 90
    arm = lambda ps: s + 0.94 * dreh(np.array(ps, float) + V, SCHULTER, w)
    rumpf = lambda ps: h.eben(np.array(ps, float) + V)
    kappe_o = rumpf([(1096, 553), (1140, 530), (1180, 520)])
    kappe_u = rumpf([(1098, 676), (1140, 684), (1178, 673)])
    lo, ro = arm(ARM_L), arm(ARM_R)
    bl.decke(np.vstack([kurve(lo), kurve(np.vstack([lo[-1:], kappe_u])), rumpf([(1190, 640), (1190, 560)]),
                        kurve(np.vstack([ro[-1:], kappe_o]))[::-1], kurve(ro)[::-1]]))
    bl.linie(np.vstack([lo, kappe_u]))
    bl.linie(np.vstack([ro, kappe_o]))
    for l in ARM_INNEN:
        bl.linie(arm(l), 8, True)

    # zugewandte Scheibe
    bl.decke(nah_u * g + nabe_n)
    bl.polys([p * g + nabe_n for p in nah])
    return bl.m


def als_svg(maske, pfad):
    d = []
    f = lambda p: f"{p.x / S:.1f} {p.y / S:.1f}"
    for c in potrace.Bitmap(~maske).trace(turdsize=30, alphamax=1.0, opttolerance=0.4):
        d.append("M" + f(c.start_point))
        for s in c.segments:
            d.append(f"L{f(s.c)}L{f(s.end_point)}" if s.is_corner else f"C{f(s.c1)} {f(s.c2)} {f(s.end_point)}")
        d.append("z")
    open(pfad, "w").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{B}" height="{H}" viewBox="0 0 {B} {H}">\n'
        "<!-- Bearbeitung der Everkinetic-Zeichnungen 0098 und 0026, CC BY-SA 4.0 -->\n"
        f'<g fill="#333" fill-rule="evenodd"><path d="{"".join(d)}"/></g>\n</svg>\n')


if __name__ == "__main__":
    os.makedirs(EIGEN, exist_ok=True)
    for nr, winkel in ((1, START), (2, 0)):
        als_svg(zeichnen(winkel), os.path.join(EIGEN, f"barbell-hip-thrust_{nr}.svg"))
