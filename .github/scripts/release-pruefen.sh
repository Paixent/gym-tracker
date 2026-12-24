#!/usr/bin/env bash
# Prüft vor einem Release, ob Tag, version.txt, CHANGELOG.md und Geheimnisse zusammenpassen.
# Aufruf: release-pruefen.sh <Tag> <Datei für die Neuigkeiten>
set -euo pipefail

tag=$1
notes=$2
version=$(tr -d '[:space:]' < version.txt)
failed=0
fail() { echo "::error::$1"; failed=1; }

[[ $version =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$ ]] ||
  fail "In version.txt steht '$version'. Erwartet wird zum Beispiel 1.2.3, jeweils höchstens 999."
[[ $tag == "v$version" ]] ||
  fail "Der Tag heißt $tag, in version.txt steht aber $version. Richtig wäre der Tag v$version."

awk -v version="$version" '$1 == "##" { inside = ($2 == version); next } inside' CHANGELOG.md |
  sed -e '/./,$!d' > "$notes"
grep -q '[^[:space:]]' "$notes" ||
  fail "In CHANGELOG.md fehlt der Abschnitt '## $version' oder er ist leer."

for name in GYM_KEYSTORE_BASE64 GYM_KEYSTORE_PASSWORD GYM_KEY_ALIAS GYM_KEY_PASSWORD; do
  [[ -n ${!name:-} ]] || fail "Das Secret $name fehlt. Wie es angelegt wird, steht in docs/release.md."
done

[[ $failed == 0 ]] || exit 1
echo "version=$version" >> "${GITHUB_OUTPUT:-/dev/stdout}"
