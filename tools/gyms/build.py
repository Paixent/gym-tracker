#!/usr/bin/env python3
"""Packt die Gym-Liste für die App.

    python3 build.py gyms-dach.json ../../core/data/src/main/assets/gyms/dach.bin

Eingabe: JSON-Liste aus [Breite, Länge, "Name"]. Koordinaten werden auf 5 Stellen gerundet (rund 1 m).

Aufbau der Ausgabe, alle Zahlen vorzeichenlos und Big Endian wie in DataInputStream:

    u32  Zahl der Blöcke
    je Block: u32 kleinste Breite, u32 Ende der gepackten Daten (ab Dateianfang)
    je Block: zlib-Daten mit bis zu 512 Gyms, nach Breite sortiert
        je Gym: u16 Breite minus vorige Breite, u24 Länge, u8 Bytes im Namen, Name in UTF-8

Breite und Länge stehen in 1/100000 Grad. Das erste Gym eines Blocks hat dessen kleinste Breite.
"""
import json
import struct
import sys
import zlib

BLOCK = 512


def packen(gyms):
    bloecke = []
    for i in range(0, len(gyms), BLOCK):
        teil, vorige, roh = gyms[i:i + BLOCK], gyms[i][0], bytearray()
        for breite, laenge, name in teil:
            text = name.encode()
            roh += struct.pack(">H", breite - vorige) + laenge.to_bytes(3, "big") + struct.pack(">B", len(text)) + text
            vorige = breite
        bloecke.append((teil[0][0], zlib.compress(roh, 9)))
    kopf, ende = struct.pack(">I", len(bloecke)), 4 + 8 * len(bloecke)
    for breite, daten in bloecke:
        ende += len(daten)
        kopf += struct.pack(">II", breite, ende)
    return kopf + b"".join(daten for _, daten in bloecke)


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    with open(sys.argv[1], encoding="utf8") as datei:
        gyms = sorted((round(breite * 1e5), round(laenge * 1e5), name) for breite, laenge, name in json.load(datei))
    if len(set(gyms)) != len(gyms):
        sys.exit("Doppelte Einträge: Die App unterscheidet Gyms nach Koordinaten und Name.")
    daten = packen(gyms)
    with open(sys.argv[2], "wb") as datei:
        datei.write(daten)
    print(f"{len(gyms)} Gyms, {len(daten) / 1000:.0f} KB")


main()
