#!/bin/bash
# Signierschlüssel aus FLATPAK_GPG_KEY in $GNUPGHOME einlesen; gibt die Schlüssel-Nummer aus.
# Verzeiht, was beim Einfügen ins Secret schiefgeht: Leerzeichen am Rand, verlorene Umbrüche, fehlende Kopf-/Fußzeile, Base64.
# Meldet Fehler so, dass man weiß, was zu tun ist – ohne je etwas vom Inhalt zu zeigen.
set -u
B='-----BEGIN PGP PRIVATE KEY BLOCK-----'; E='-----END PGP PRIVATE KEY BLOCK-----'
fail() { echo "::error::FLATPAK_GPG_KEY: $1" >&2; exit 1; }
raw=$(printf '%s' "${FLATPAK_GPG_KEY:-}" | tr -d '\r')
flat=$(printf '%s' "$raw" | tr -s ' \t\n' ' ')
case "$flat" in
  *"BEGIN PGP PUBLIC KEY"*) fail "Das ist der öffentliche Schlüssel. Gebraucht wird die Ausgabe von: gpg --armor --export-secret-keys Romeserver" ;;
  *"--export-secret-keys"*|*"--quick-gen-key"*) fail "Hier steht der Befehl statt des Schlüssels. Eingefügt werden muss der Inhalt der Datei flatpak-key.txt" ;;
esac
try() { gpg --batch --quiet --import >/dev/null 2>&1; gpg --batch --list-secret-keys --with-colons 2>/dev/null | awk -F: '/^sec/ {print $5; exit}'; }
id=$(printf '%s\n' "$raw" | sed 's/^[ \t]*//; s/[ \t]*$//' | try)
# Umbrüche verloren oder Kopfzeile fehlt: nur die Base64-Zeichen nehmen und als Rohdaten einlesen (Prüfsumme „=xxxx“ weglassen)
if [ -z "$id" ]; then
  body=${flat//$B/}; body=${body//$E/}
  body=$(printf '%s' "$body" | sed -E 's/(Version|Comment|Hash): [^ ]*//g; s/ +//g')
  body=$(printf '%s' "$body" | sed -E 's/(=*)=[A-Za-z0-9+\/]{4}$/\1/')
  id=$(printf '%s' "$body" | base64 -d 2>/dev/null | try)
fi
# ganzer Text noch einmal in Base64 (base64 -w0 flatpak-key.txt)
[ -n "$id" ] || id=$(printf '%s' "$flat" | tr -d ' ' | base64 -d 2>/dev/null | try)
if [ -z "$id" ]; then
  # nur Umfang und Form, nichts vom Inhalt
  n=${#raw}
  if [ "$n" -lt 400 ]; then fail "Der Text ist viel zu kurz ($n Zeichen) – ein Schlüssel hat mehrere Tausend. Bitte den ganzen Inhalt von flatpak-key.txt einfügen."; fi
  has() { case "$flat" in *"$1"*) echo ja ;; *) echo nein ;; esac; }
  fail "Nicht lesbar ($n Zeichen, Anfangszeile: $(has "$B"), Endzeile: $(has "$E")) – vermutlich unvollständig kopiert."
fi
echo "$id"
