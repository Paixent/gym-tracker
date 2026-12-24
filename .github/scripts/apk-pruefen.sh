#!/usr/bin/env bash
# Prüft Unterschrift, Paketname und Version einer fertigen APK.
# Aufruf: apk-pruefen.sh <APK> <Version>. Mit GYM_CERT_SHA256 wird auch das Zertifikat verglichen.
set -euo pipefail

apk=$1
version=$2
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -name '[0-9]*' | sort -V | tail -1)
fail() { echo "::error::$1"; exit 1; }
normalize() { tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]'; }

certificates=$("$tools/apksigner" verify --print-certs "$apk") || fail "Die APK ist nicht gültig unterschrieben."
actual=$(sed -n 's/.*certificate SHA-256 digest: //p' <<< "$certificates" | sort -u)
[[ $(grep -c . <<< "$actual") == 1 ]] || fail "Die APK muss genau ein Zertifikat haben, gefunden: '$actual'."
if [[ -n ${GYM_CERT_SHA256:-} ]]; then
  [[ $(normalize <<< "$GYM_CERT_SHA256") == "$(normalize <<< "$actual")" ]] ||
    fail "Falscher Schlüssel: Das Zertifikat hat $actual, erwartet wird GYM_CERT_SHA256. Mit dieser APK gäbe es keine Updates mehr."
else
  echo "::warning::Die Variable GYM_CERT_SHA256 ist nicht gesetzt. Ihr Wert für diesen Schlüssel wäre $actual"
fi

IFS=. read -r major minor patch <<< "$version"
code=$((major * 1000000 + minor * 1000 + patch))
badging=$("$tools/aapt2" dump badging "$apk")
expected="package: name='io.github.paixent.gymtracker' versionCode='$code' versionName='$version'"
[[ $badging == "$expected"* ]] || fail "Falsches Paket: $(head -1 <<< "$badging")"
if grep -q '^application-debuggable' <<< "$badging"; then fail "Die APK ist eine Debug-Version."; fi
echo "APK in Ordnung: Version $version, Zertifikat $actual"
