#!/bin/sh
# Start im Flatpak (das Startarchiv für den schnellen Start liegt im Paket, siehe startarchiv.sh)
# mpv verlangt Zahlen mit Punkt; die Vorgabe aus dem Paket geht beim Neustart nach einem Update verloren (das Portal
# startet mit der Umgebung des Systems)
export LC_NUMERIC=C
exec /app/lib/romeserver/bin/romeserver "$@"
