#!/usr/bin/env python3
"""Baut die Uebungsbibliothek aus daten/*.txt und den Zeichnungen in quellen/.

    python3 build.py              alles (Daten, Bilder, Quellenliste)
    python3 build.py --nur-daten  nur out/exercises.json und quellen.json
    python3 build.py ID [ID ...]  Daten und nur die Bilder dieser Uebungen

Aufbau eines Eintrags in daten/*.txt:

    QUELLE | nameDe | nameEn | GERAET ERFASSUNG pN [1s] | PRIMAER > SEKUNDAER | [Bild] [Schalter]
    ~ Alias; Alias
    - Schritt // Schritt

QUELLE   0042 (Everkinetic), fed:Name (free-exercise-db) oder own
Bild     ohne Angabe die Everkinetic-Zeichnung gleicher Nummer, sonst Verweis nach bilder.dateien
Schalter x = Start und Ende tauschen, t1/t2 = Vorschaubild aus Start/Ende, @unten/@oben/... = woran
         ausgerichtet wird, v=dx,dy = von Hand verschieben, weg=x0,y0,x1,y1 = Stoerlinie loeschen
         (Promille), kein = ohne Bild
"""
import glob
import json
import os
import re
import sys
import unicodedata
from multiprocessing import Pool

import bilder as B

HIER = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HIER, "out")
GERAET = dict(LH="LANGHANTEL", KH="KURZHANTEL", SZ="SZ_STANGE", KA="KABEL", MA="MASCHINE", KB="KETTLEBELL",
              KG="KOERPERGEWICHT", BD="BAND", SM="SMITH", CA="CARDIO", SO="SONSTIGES")
ERFASSUNG = dict(G="GEWICHT_WDH", K="KOERPERGEWICHT_WDH", Z="ZEIT", S="STRECKE")
MUSKEL = dict(BR="BRUST", LAT="RUECKEN_LAT", RO="RUECKEN_OBERER", RU="RUECKEN_UNTERER", TZ="TRAPEZ",
              SV="SCHULTER_VORNE", SS="SCHULTER_SEITE", SH="SCHULTER_HINTEN", BI="BIZEPS", TRI="TRIZEPS",
              UA="UNTERARME", BA="BAUCH", SB="SEITLICHE_BAUCHMUSKELN", GE="GESAESS", BV="BEINE_VORNE",
              BH="BEINE_HINTEN", AD="ADDUKTOREN", AB="ABDUKTOREN", WA="WADEN")


def slug(t):
    t = unicodedata.normalize("NFKD", t).encode("ascii", "ignore").decode().lower().replace("'", "")
    return re.sub(r"[^a-z0-9]+", "-", t).strip("-")


def sortierung(t):
    t = t.lower().replace("ä", "a").replace("ö", "o").replace("ü", "u").replace("ß", "ss")
    return re.sub(r"[^a-z0-9 ]", "", t), t


def lies():
    eintraege = []
    for pf in sorted(glob.glob(os.path.join(HIER, "daten", "*.txt"))):
        for block in re.split(r"\n\s*\n", open(pf, encoding="utf8").read().strip()):
            z = block.strip().split("\n")
            if len(z) != 3 or z[1][0] != "~" or z[2][0] != "-":
                sys.exit(f"{pf}: Eintrag nicht lesbar:\n{block}")
            f = [x.strip() for x in z[0].split("|")]
            quelle, de, en, art, musk = f[:5]
            rest = f[5] if len(f) > 5 else ""
            art = art.split()
            prim, sek = [[MUSKEL[m] for m in t.split()] for t in musk.split(">")]
            alias, gesehen = [], {sortierung(de)[1], sortierung(en)[1]}
            for a in z[1][1:].split(";"):
                a = a.strip()
                if a and sortierung(a)[1] not in gesehen:
                    gesehen.add(sortierung(a)[1])
                    alias.append(a)
            # Bildangaben
            opt = dict(ref=None, tausch=False, thumb=2, anker=None, versatz=None, weg=[])
            rest = " " + rest + " "
            kein = " kein " in rest
            m = re.search(r" ((?:ek|svg|ai|ai1|unk|alt|web|eigen1?):.*?)(?= x | t[12] | @| v=| weg=| $)", rest)
            if m:
                opt["ref"] = m.group(1).strip()
                rest = rest.replace(m.group(0), " ", 1)
            elif quelle.isdigit() and not kein:
                opt["ref"] = "ek:" + quelle
            for t in rest.split():
                if t == "x":
                    opt["tausch"] = True
                elif t in ("t1", "t2"):
                    opt["thumb"] = int(t[1])
                elif t[0] == "@":
                    opt["anker"] = t[1:]
                elif t.startswith("v="):
                    opt["versatz"] = tuple(int(v) for v in t[2:].split(","))
                elif t.startswith("weg="):
                    opt["weg"].append(tuple(int(v) for v in t[4:].split(",")))
                elif t != "kein":
                    sys.exit(f"{de}: unbekannter Schalter {t}")
            i = slug(en)
            zahl = len(B.dateien(opt["ref"])) if opt["ref"] else 0
            eintraege.append((dict(
                id=i, nameDe=de, nameEn=en, aliases=alias, equipment=GERAET[art[0]], tracking=ERFASSUNG[art[1]],
                primary=prim, secondary=sek, unilateral="1s" in art, stepsDe=[s.strip() for s in z[2][1:].split("//")],
                images=None if not zahl else dict(start=f"{i}_1.webp", end=f"{i}_2.webp" if zahl == 2 else None),
                source="EVERKINETIC" if quelle.isdigit() else "FREE_EXERCISE_DB" if quelle.startswith("fed:") else "OWN",
                popularity=int(art[2][1])), quelle, opt))
    return sorted(eintraege, key=lambda e: sortierung(e[0]["nameDe"]))


def male(auftrag):
    i, opt = auftrag
    try:
        ms = B.lade_paar(opt["ref"], versatz=opt["versatz"], anker=opt["anker"])
        ms = [B.saeubern(m, opt["weg"]) for m in ms]
        if opt["tausch"]:
            ms = ms[::-1]
        r = B.rahmen(ms)
        for n, m in enumerate(ms, 1):
            B.speichern(B.zuschneiden(m, r, B.BILD, B.RAND, B.STRICH_BILD), os.path.join(OUT, "img", f"{i}_{n}.webp"))
        t = ms[min(opt["thumb"], len(ms)) - 1]
        B.speichern(B.zuschneiden(t, B.rahmen([t]), B.THUMB, B.THUMB_RAND, B.STRICH_THUMB),
                    os.path.join(OUT, "thumb", f"{i}.webp"))
        return i, None
    except Exception as e:          # noqa: BLE001 - Fehler sammeln und am Ende zeigen
        return i, repr(e)


def quellenliste(eintraege):
    """Herkunft je Uebung: Textquelle, verwendete Zeichnungen, Aenderungen."""
    o = {}
    for e, quelle, opt in eintraege:
        d = dict(text={"EVERKINETIC": f"Everkinetic {quelle}", "FREE_EXERCISE_DB": f"free-exercise-db {quelle[4:]}",
                       "OWN": "eigener Text"}[e["source"]])
        if opt["ref"]:
            d["bilder"] = B.dateien(opt["ref"])
            d["bildlizenz"] = "CC BY-SA 4.0"
        o[e["id"]] = d
    return o


def main():
    arg = sys.argv[1:]
    e = lies()
    os.makedirs(os.path.join(OUT, "img"), exist_ok=True)
    os.makedirs(os.path.join(OUT, "thumb"), exist_ok=True)
    ids = [x[0]["id"] for x in e]
    for liste, was in ((ids, "id"), ([x[0]["nameDe"] for x in e], "nameDe")):
        doppelt = sorted({v for v in liste if liste.count(v) > 1})
        if doppelt:
            sys.exit(f"Doppelte {was}: {doppelt}")
    with open(os.path.join(OUT, "exercises.json"), "w", encoding="utf8") as f:
        json.dump(dict(version=1, exercises=[x[0] for x in e]), f, ensure_ascii=False, separators=(",", ":"))
    with open(os.path.join(HIER, "quellen.json"), "w", encoding="utf8") as f:
        json.dump(quellenliste(e), f, ensure_ascii=False, indent=1)
    print(len(e), "Uebungen")
    if "--nur-daten" in arg:
        return
    auftraege = [(x[0]["id"], x[2]) for x in e if x[2]["ref"] and (not arg or x[0]["id"] in arg)]
    if not arg:                     # veraltete Bilder entfernen
        soll = {v for x in e if x[0]["images"] for v in x[0]["images"].values() if v}
        for d, s in (("img", soll), ("thumb", {i + ".webp" for i, _ in auftraege})):
            for f in os.listdir(os.path.join(OUT, d)):
                if f not in s:
                    os.remove(os.path.join(OUT, d, f))
    with Pool(os.cpu_count()) as p:
        fehler = [r for r in p.imap_unordered(male, auftraege, chunksize=2) if r[1]]
    print(len(auftraege), "Bildsaetze,", len(fehler), "Fehler")
    for r in fehler:
        print("  ", *r)
    sys.exit(bool(fehler))


if __name__ == "__main__":
    main()
