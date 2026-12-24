#!/bin/sh
# Startarchiv der App anlegen (beim Bauen des Pakets): Java merkt sich darin fertig geladene Klassen und startet damit
# mehrfach schneller. Aufruf: startarchiv.sh ORDNER-DER-APP – muss am endgültigen Ort und mit der mitgelieferten Laufzeit laufen.
set -e
APP="$1"
AOT="$APP/lib/romeserver.aot"
# Java vergleicht die Zeitstempel der Dateien; Flatpak setzt beim Installieren alle auf 0 – also schon hier
find "$APP/lib" -type f -exec touch -d @0 {} +
JAVA_TOOL_OPTIONS="-XX:AOTMode=record -XX:AOTConfiguration=$AOT.config" "$APP/bin/romeserver" --vorwaermen
JAVA_TOOL_OPTIONS="-XX:AOTMode=create -XX:AOTConfiguration=$AOT.config -XX:AOTCache=$AOT" "$APP/bin/romeserver"
rm -f "$AOT.config"
test -s "$AOT"
# ab jetzt startet die App mit dem Archiv (passt es einmal nicht, startet Java einfach ohne)
echo 'java-options=-XX:AOTCache=$APPDIR/../romeserver.aot' >> "$APP/lib/app/romeserver.cfg"
ls -la "$AOT"
