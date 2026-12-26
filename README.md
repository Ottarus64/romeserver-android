# Romeserver Nativ

Native Android-App für den Romeserver (Jellyfin) – Kotlin und Jetpack Compose.
Design und Bedienung folgen der bisherigen Romeserver-App (WebView + romeserver-extras): ruhig, dunkel, Akzent Terrakotta, nichts springt, nichts flackert.

## Aufbau

| Ordner | Inhalt |
|---|---|
| `app/src/main/java/at/romeserver/nativ/design` | Designsystem: Farben, Schrift, Rundungen, Bewegungskurven, Grundbausteine (Karten, Reihen, Knöpfe) |
| `…/data` | Jellyfin-Zugriff (offizielles Jellyfin-Kotlin-SDK) und Sitzung; nach außen nur schlanke eigene Modelle |
| `…/ui` | App-Rahmen: Leiste unten (schwebende Kapsel), Bereiche, Zurück-Verhalten |
| `…/feature/*` | Bildschirme (Start, Anmeldung, …) – jeweils zustandslose `…Content`-Funktion plus `…Route` mit ViewModel |
| `app/src/test` | Bildschirmfotos ohne Gerät (Robolectric) |
| `linux/site` | Website zum Herunterladen (Android und Linux); `bauen.py` setzt sie zusammen, der Ablauf „Seite“ veröffentlicht sie ohne neue App-Version |

## Bauen

Jeder Push auf `main` baut in GitHub Actions:

1. **Bildschirmfotos** aller Bildschirme → Branch `shots` (dort als PNG ansehen)
2. **APK** – mit Signierschlüssel als Release `n-0.1.x`, sonst als Debug-APK im Lauf

Signierschlüssel nur als Repository-Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) – nie im Repository.

Die App-ID `at.romeserver.nativ` läuft während des Umbaus neben der bisherigen App (`at.romeserver.app`).
