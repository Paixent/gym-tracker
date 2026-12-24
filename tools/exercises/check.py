#!/usr/bin/env python3
"""Prueft out/exercises.json, die Bilder und die Suche. Ende mit Code 1, wenn etwas nicht stimmt.

    python3 check.py
"""
import json
import os
import re
import sys

import numpy as np
from PIL import Image

HIER = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HIER, "out")
FELDER = ["id", "nameDe", "nameEn", "aliases", "equipment", "tracking", "primary", "secondary", "unilateral", "stepsDe",
          "images", "source", "popularity"]
GERAET = set("LANGHANTEL KURZHANTEL SZ_STANGE KABEL MASCHINE KETTLEBELL KOERPERGEWICHT BAND SMITH CARDIO SONSTIGES".split())
ERFASSUNG = set("GEWICHT_WDH KOERPERGEWICHT_WDH ZEIT STRECKE".split())
MUSKEL = set("BRUST RUECKEN_LAT RUECKEN_OBERER RUECKEN_UNTERER TRAPEZ SCHULTER_VORNE SCHULTER_SEITE SCHULTER_HINTEN BIZEPS "
             "TRIZEPS UNTERARME BAUCH SEITLICHE_BAUCHMUSKELN GESAESS BEINE_VORNE BEINE_HINTEN ADDUKTOREN ABDUKTOREN "
             "WADEN".split())
QUELLE = {"EVERKINETIC", "FREE_EXERCISE_DB", "OWN"}
BILD, RAND, THUMB = 512, 24, 160
GRENZE = 8_000_000

# Suchbegriff -> erlaubte Treffer (ids). Der beste Treffer muss dabei sein.
SUCHE = {
    "Bankdrücken|bench press|Flachbankdrücken|Langhantel Bankdrücken|bankdrucken|bankdrüken|Bnakdrücken":
        "barbell-bench-press",
    "Schrägbankdrücken|incline bench press|schragbankdrücken":
        "incline-barbell-bench-press",
    "Brustpresse|chest press|machine chest press":
        "machine-chest-press",
    "Butterfly|pec deck|buterfly|butterfly machine":
        "pec-deck",
    "Fliegende|dumbbell fly|flys":
        "dumbbell-fly",
    "Dips|dip":
        "chest-dips triceps-dips",
    "Liegestütze|push-up|pushups|liegestutze|Liegestütz":
        "push-up",
    "Klimmzüge|pull-up|pullups|klimzüge|Klimmzug":
        "pull-up",
    "Latzug|lat pulldown|lat pull down|Latziehen|Latzug zur Brust":
        "wide-grip-lat-pulldown",
    "Rudern am Kabel|seated cable row|cable row|Kabelrudern":
        "seated-cable-row",
    "Langhantelrudern|barbell row|bent over row|langhantel rudern":
        "barbell-row",
    "Kreuzheben|deadlift|dead lift|kreutzheben":
        "barbell-deadlift",
    "Rumänisches Kreuzheben|romanian deadlift|RDL|rumanisches kreuzheben":
        "romanian-deadlift",
    "Kniebeuge|squat|Kniebeugen|kniebeuge langhantel":
        "barbell-back-squat",
    "Frontkniebeuge|front squat":
        "barbell-front-squat",
    "Beinpresse|leg press|beinprese":
        "leg-press",
    "Beinstrecker|leg extension|Beinstreker":
        "leg-extension",
    "Beinbeuger|leg curl":
        "lying-leg-curl seated-leg-curl",
    "Ausfallschritte|lunges|lunge|Ausfallschrit":
        "dumbbell-lunge barbell-lunge",
    "Bulgarische Kniebeuge|bulgarian split squat|bulgarian squat":
        "bulgarian-split-squat",
    "Wadenheben|calf raise":
        "standing-calf-raise-machine",
    "Hip Thrust|hipthrust|barbell hip thrust":
        "barbell-hip-thrust",
    "Schulterdrücken|shoulder press|overhead press|schulterdrucken":
        "dumbbell-shoulder-press standing-barbell-overhead-press",
    "Seitheben|lateral raise|side raise|seithebn":
        "dumbbell-lateral-raise",
    "Frontheben|front raise":
        "dumbbell-front-raise",
    "Reverse Butterfly|reverse fly|rear delt fly|reverse pec deck":
        "reverse-pec-deck cable-rear-delt-fly",
    "Face Pull|facepull|face pulls":
        "face-pull",
    "Shrugs|shrug|Schulterheben":
        "barbell-shrugs",
    "Bizepscurls|biceps curl|bicep curl|bizeps curl|Bizepscurl":
        "barbell-biceps-curl dumbbell-biceps-curl alternating-dumbbell-curl cable-biceps-curl",
    "Hammercurls|hammer curl|Hammer Curls":
        "dumbbell-hammer-curl",
    "SZ-Curls|ez bar curl|sz curl":
        "ez-bar-curl",
    "Trizepsdrücken am Kabel|triceps pushdown|tricep pushdown|trizepsdrucken kabel":
        "cable-triceps-pushdown",
    "French Press|skull crusher|frenchpress|lying triceps extension":
        "skull-crusher",
    "Crunches|crunch|Chrunches":
        "crunch",
    "Beinheben|leg raise|leg raises":
        "hanging-leg-raise flat-bench-leg-raise",
    "Plank|Unterarmstütz|planks":
        "plank",
    "Russian Twist|russian twists|rusian twist":
        "russian-twist",
    "Laufband|treadmill|laufbnad":
        "treadmill-running",
    "Rudergerät|rowing machine|rower|rudergerat":
        "rowing-machine",
}


# ----------------------------------------------------- einfache tolerante Suche
def norm(t):
    t = t.lower()
    for a, b in (("ä", "a"), ("ö", "o"), ("ü", "u"), ("ß", "ss"), ("ae", "a"), ("oe", "o"), ("ue", "u"), ("é", "e")):
        t = t.replace(a, b)
    return re.sub(r"[^a-z0-9]+", " ", t).strip()


def abstand(a, b, grenze):
    """Tippfehler-Abstand (mit Buchstabendreher), bricht oberhalb von grenze ab."""
    if abs(len(a) - len(b)) > grenze:
        return grenze + 1
    vor2, vor = None, list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        z = [i]
        for j, y in enumerate(b, 1):
            w = min(vor[j] + 1, z[-1] + 1, vor[j - 1] + (x != y))
            if vor2 and j > 1 and x == b[j - 2] and a[i - 2] == y:
                w = min(w, vor2[j - 2] + 1)
            z.append(w)
        if min(z) > grenze:
            return grenze + 1
        vor2, vor = vor, z
    return vor[-1]


def wortpunkte(q, w):
    if q == w:
        return 0
    if w.startswith(q):
        return 1
    if len(q) > 3 and q in w:
        return 2
    g = 0 if len(q) < 4 else 1 if len(q) < 8 else 2
    return 3 + abstand(q, w, g) if g and abstand(q, w, g) <= g else None


def suche(index, text):
    """[(Punkte, Haeufigkeit, id)], kleiner ist besser."""
    q = norm(text)
    treffer = []
    for i, pop, namen in index:
        best = None
        for rang, n in enumerate(namen):
            if n == q or n.replace(" ", "") == q.replace(" ", ""):
                p = 0
            else:
                w = n.split()
                ps = [min((v for v in (wortpunkte(t, x) for x in w) if v is not None), default=None) for t in q.split()]
                g = 1 if len(q) < 8 else 2
                a = abstand(q.replace(" ", ""), n.replace(" ", ""), g)
                if None not in ps:
                    p = 1 + sum(ps) + 0.1 * max(0, len(w) - len(ps))
                    if a <= g:
                        p = min(p, 1.5 + a)
                elif len(q) > 3 and a <= g:
                    p = 1.5 + a
                else:
                    continue
            p += 0 if rang == 0 else 0.3      # Hauptname vor Alias
            best = p if best is None else min(best, p)
        if best is not None:
            treffer.append((round(best, 2), pop, i))
    return sorted(treffer)


# ---------------------------------------------------------------------- Pruefen
fehler, warnung = [], []


def ist(bedingung, text):
    if not bedingung:
        fehler.append(text)


def alpha(pfad, groesse):
    b = Image.open(pfad)
    name = os.path.basename(os.path.dirname(pfad)) + "/" + os.path.basename(pfad)
    ist(b.format == "WEBP" and b.mode == "RGBA" and b.size == (groesse, groesse), f"{name}: Format {b.format} {b.mode} {b.size}")
    a = np.asarray(b.convert("RGBA"))
    ist((a[..., :3][a[..., 3] > 0] == 255).all(), f"{name}: Linien nicht rein weiss")
    m = a[..., 3]
    anteil = (m > 128).mean()
    ist(0.008 < anteil < 0.30, f"{name}: Linienanteil {anteil:.3f} unplausibel (leer oder zugelaufen)")
    ist(m[0].max() == m[-1].max() == m[:, 0].max() == m[:, -1].max() == 0, f"{name}: beruehrt den Bildrand")
    return m


def kasten(m):
    ys, xs = np.where((m > 40).any(1))[0], np.where((m > 40).any(0))[0]
    return xs[0], ys[0], xs[-1] + 1, ys[-1] + 1


def main():
    pfad = os.path.join(OUT, "exercises.json")
    roh = open(pfad, "rb").read().decode("utf8")
    d = json.loads(roh)
    ist(set(d) == {"version", "exercises"} and d["version"] == 1, "Kopf der Datei")
    ist("\n" not in roh and '": ' not in roh[:2000], "Datei ist nicht kompakt")
    ex = d["exercises"]

    for e in ex:
        n = e.get("nameDe", "?")
        ist(list(e) == FELDER, f"{n}: Felder {list(e)}")
        ist(re.fullmatch(r"[a-z0-9]+(-[a-z0-9]+)*", e["id"]), f"{n}: id {e['id']}")
        ist(e["equipment"] in GERAET, f"{n}: equipment")
        ist(e["tracking"] in ERFASSUNG, f"{n}: tracking")
        ist(e["source"] in QUELLE, f"{n}: source")
        ist(e["popularity"] in (1, 2, 3), f"{n}: popularity")
        ist(isinstance(e["unilateral"], bool), f"{n}: unilateral")
        ist(set(e["primary"] + e["secondary"]) <= MUSKEL, f"{n}: Muskel unbekannt")
        ist(e["primary"], f"{n}: kein Hauptmuskel")
        ist(len(set(e["primary"] + e["secondary"])) == len(e["primary"] + e["secondary"]), f"{n}: Muskel doppelt")
        ist(2 <= len(e["stepsDe"]) <= 5, f"{n}: {len(e['stepsDe'])} Schritte")
        ist(all(s and s == s.strip() and s[-1] in ".!" for s in e["stepsDe"]), f"{n}: Schritt leer oder ohne Punkt")
        ist(e["aliases"] and all(a.strip() == a and a for a in e["aliases"]), f"{n}: aliases")
        ist(len({a.lower() for a in e["aliases"]}) == len(e["aliases"]), f"{n}: Alias doppelt")
        for s in e["stepsDe"]:
            if len(s) > 190:
                warnung.append(f"{n}: Schritt mit {len(s)} Zeichen")
    for feld in ("id", "nameDe", "nameEn"):
        w = [e[feld].lower() for e in ex]
        ist(len(set(w)) == len(w), f"{feld} doppelt: {sorted({x for x in w if w.count(x) > 1})}")
    from build import sortierung
    ist(ex == sorted(ex, key=lambda e: sortierung(e["nameDe"])), "nicht nach nameDe sortiert")

    # Bilder
    soll = {"img": set(), "thumb": set()}
    for e in ex:
        if e["images"] is None:
            continue
        ist(list(e["images"]) == ["start", "end"] and e["images"]["start"], f"{e['id']}: images")
        ms = []
        for nr, v in enumerate(e["images"].values(), 1):
            if v:
                ist(v == f"{e['id']}_{nr}.webp", f"{e['id']}: Dateiname {v}")
                soll["img"].add(v)
                p = os.path.join(OUT, "img", v)
                if os.path.exists(p):
                    ms.append(alpha(p, BILD))
                else:
                    fehler.append(f"fehlt: img/{v}")
        if ms:                          # Start + Ende zusammen fuellen den gemeinsamen Rahmen, mittig
            x0, y0, x1, y1 = kasten(np.max(ms, axis=0))
            ist(abs(max(x1 - x0, y1 - y0) - (BILD - 2 * RAND)) <= 6, f"{e['id']}: Rahmen {x0, y0, x1, y1}")
            ist(abs(x0 + x1 - BILD) <= 8 and abs(y0 + y1 - BILD) <= 8, f"{e['id']}: nicht mittig {x0, y0, x1, y1}")
        if len(ms) == 2:
            ist((ms[0] != ms[1]).mean() > 0.002, f"{e['id']}: Start und Ende gleich")
            k = [kasten(m) for m in ms]
            g = [np.hypot(b[2] - b[0], b[3] - b[1]) for b in k]
            if max(g) / min(g) > 1.6:
                warnung.append(f"{e['id']}: Start und Ende sehr verschieden gross ({g[0]:.0f}, {g[1]:.0f})")
        v = e["id"] + ".webp"
        soll["thumb"].add(v)
        p = os.path.join(OUT, "thumb", v)
        if os.path.exists(p):
            alpha(p, THUMB)
        else:
            fehler.append(f"fehlt: thumb/{v}")
    groesse = {"json": os.path.getsize(pfad)}
    for o, s in soll.items():
        da = set(os.listdir(os.path.join(OUT, o)))
        ist(da <= s, f"{o}: ueberzaehlige Dateien {sorted(da - s)[:5]}")
        groesse[o] = sum(os.path.getsize(os.path.join(OUT, o, f)) for f in da)
    ist(sum(groesse.values()) < GRENZE, f"zu gross: {sum(groesse.values())}")

    # Suche
    index = [(e["id"], e["popularity"], [norm(x) for x in [e["nameDe"], e["nameEn"]] + e["aliases"]]) for e in ex]
    name = {e["id"]: e["nameDe"] for e in ex}
    zeilen = []
    for begriffe, erlaubt in SUCHE.items():
        erlaubt = erlaubt.split()
        for i in erlaubt:
            if i not in name:
                fehler.append(f"Suche: id {i} gibt es nicht")
        for b in begriffe.split("|"):
            t = suche(index, b)
            if not t:
                fehler.append(f"Suche '{b}': kein Treffer")
                continue
            ist(t[0][2] in erlaubt, f"Suche '{b}': bester Treffer {t[0][2]}")
            zeilen.append(f"  {b:28s} {', '.join(name[i] for _, _, i in t[:3])}")
    if "-v" in sys.argv:
        print("\n".join(zeilen))

    # Zusammenfassung
    zaehl = lambda f: {k: sum(f(e) == k for e in ex) for k in sorted({f(e) for e in ex}, key=str)}
    bilder = zaehl(lambda e: 0 if not e["images"] else 2 if e["images"]["end"] else 1)
    print(f"{len(ex)} Uebungen; zwei Bilder {bilder.get(2, 0)}, ein Bild {bilder.get(1, 0)}, kein Bild {bilder.get(0, 0)}")
    print("Geraet:", zaehl(lambda e: e["equipment"]))
    print("Quelle:", zaehl(lambda e: e["source"]))
    print("Erfassung:", zaehl(lambda e: e["tracking"]))
    print("Haeufigkeit:", zaehl(lambda e: e["popularity"]))
    print("Groesse:", groesse, "zusammen", sum(groesse.values()), "Byte")
    print(len(zeilen), "Suchbegriffe geprueft")
    for w in warnung:
        print("Hinweis:", w)
    for f in fehler:
        print("FEHLER:", f)
    print("OK" if not fehler else f"{len(fehler)} Fehler")
    sys.exit(bool(fehler))


if __name__ == "__main__":
    main()
