#!/bin/sh
# Start im Flatpak (das Startarchiv für den schnellen Start liegt im Paket, siehe startarchiv.sh)
exec /app/lib/romeserver/bin/romeserver "$@"
