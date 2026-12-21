#!/bin/sh
# Start im Flatpak: schnellerer Start ab dem zweiten Mal (Klassen-Archiv im Zwischenspeicher)
mkdir -p "${XDG_CACHE_HOME:-$HOME/.cache}/romeserver"
export JDK_JAVA_OPTIONS="-XX:+AutoCreateSharedArchive -XX:SharedArchiveFile=${XDG_CACHE_HOME:-$HOME/.cache}/romeserver/app-@VERSION@.jsa -Xshare:auto"
exec /app/lib/romeserver/bin/romeserver "$@"
