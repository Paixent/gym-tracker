#!/bin/sh
# Holt die Everkinetic-Zeichnungen (rund 250 MB, fester Stand) nach quellen/everkinetic.
# Nur noetig, um Bilder neu zu erzeugen; fuer "build.py --nur-daten" reichen die Dateinamen daraus ebenfalls.
set -e
cd "$(dirname "$0")"
STAND=446bb9a3d0c3beb6b84f7c9d77dfc8af707a2ab6
ZIEL=quellen/everkinetic
mkdir -p quellen
if [ -L "$ZIEL" ] && [ ! -e "$ZIEL" ]; then rm "$ZIEL"; fi      # toter Verweis
if [ -e "$ZIEL" ]; then echo "$ZIEL ist schon da"; exit 0; fi
git clone --quiet --filter=blob:none --no-checkout https://github.com/everkinetic/data.git "$ZIEL"
git -C "$ZIEL" sparse-checkout set --no-cone /LICENSE.md /README.md /dist/svg/ /dist/exercises.json \
    /src/images-ai/ /src/images-png-unknown/ /src/images-svg/
git -C "$ZIEL" checkout --quiet "$STAND"
echo "fertig: $ZIEL ($(git -C "$ZIEL" rev-parse HEAD))"
