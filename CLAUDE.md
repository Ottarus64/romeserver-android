# Arbeitsregeln für dieses Repository

- Mit dem Besitzer auf Deutsch kommunizieren; Kommentare im Code auf Deutsch, kurz und mit dem Warum.
- Qualität: ruhiger Apple/Material-Look wie die bisherige Romeserver-App, schnell, kein Flackern, nichts springt. Details selbst entscheiden und prüfen.
- Maßstab für Aussehen und Verhalten ist die bisherige App (Repo `Ottarus64/jellyfin-android`, Branch `romeserver`, plus Web-Theme romeserver-extras).
- Bildschirme als zustandslose `…Content`-Composables bauen, damit sie in `ScreensTest` ohne Server fotografiert werden können; jeder neue Bildschirm bekommt dort ein Foto.
- Nach jedem Push: Lauf „Bauen“ abwarten, Branch `shots` holen und die Fotos ansehen, bevor etwas als fertig gilt.
- Keine API-Schlüssel im Code. Signierschlüssel nie ins Repository, nur GitHub Secrets.
- Eine Nummer für Android und Linux: Datei `VERSION` (erste Zeile Nummer, darunter die Neuerungen als „- …“). Ein Push prüft nur; veröffentlicht wird erst, wenn dort eine neue Nummer steht (3.1, 3.2 …). Vorher am Emulator und mit einer Testversion ausprobieren. Zeilen mit „Android: “ oder „Linux: “ vorne erscheinen nur dort. Die Übersicht „Was ist neu“ steht in `update/WhatsNew.kt`; sie kommt nach jedem großen Update (3.4, 3.5 …) einmal von selbst: dafür dort `ID` auf die neue Nummer setzen und den Inhalt neu schreiben (`BigUpdateTest` prüft das). Kleine Ausgaben (3.4.1) behalten sie.
- Versionen neuer Bibliotheken nur festschreiben, wenn sie in CI nachweislich auflösen (siehe `shots/versionen.txt`).
- Commits enden mit den Zeilen `Co-Authored-By:` und `Claude-Session:` wie in den bisherigen Commits.
