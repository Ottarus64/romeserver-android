#!/usr/bin/env python3
"""Setzt die Website zusammen: bauen.py <Zielordner> <signiert 0|1>. Nummer und Neuerungen kommen aus VERSION.
Benutzt von linux.yaml (neue Version) und seite.yaml (nur die Seite geändert)."""
import html, pathlib, re, shutil, sys

ziel, sig = pathlib.Path(sys.argv[1]), sys.argv[2] == "1"
hier = pathlib.Path(__file__).parent
zeilen = (hier.parent.parent / "VERSION").read_text(encoding="utf-8").splitlines()
v = zeilen[0].strip()

punkte = []
for z in zeilen[1:]:
    m = re.match(r"\s*[-•]\s*(?:(Android|Linux): )?(.+)", z)
    if m:
        nur = f"<small>{m[1]}</small>" if m[1] else ""
        punkte.append(f"      <li>{nur}{html.escape(m[2].strip(), quote=False)}</li>")

t = (hier / "index.html").read_text(encoding="utf-8")
t = t.replace("@APK@", f"https://github.com/Ottarus64/romeserver-android/releases/download/n-{v}/Romeserver-{v}.apk")
t = t.replace("@VERSION@", v).replace("@NOTES@", "\n".join(punkte))
# ohne Signatur lehnt Flatpak die systemweite Installation ab (Bazaar, GNOME Software): Knopf weglassen, der Befehl geht
if not sig:
    t = re.sub(r"<!--sig-->.*?<!--/sig-->", "", t, flags=re.S)
ziel.mkdir(parents=True, exist_ok=True)
(ziel / "index.html").write_text(t, encoding="utf-8")
shutil.copytree(hier / "bilder", ziel / "bilder", dirs_exist_ok=True)
shutil.copy(hier.parent / "at.romeserver.Romeserver.svg", ziel / "icon.svg")
