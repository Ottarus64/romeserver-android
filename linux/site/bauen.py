#!/usr/bin/env python3
"""Setzt die Website zusammen: bauen.py <Zielordner>. Die Nummer kommt aus VERSION.
Benutzt von linux.yaml (neue Version) und seite.yaml (nur die Seite geändert)."""
import pathlib, shutil, sys

ziel = pathlib.Path(sys.argv[1])
hier = pathlib.Path(__file__).parent
v = (hier.parent.parent / "VERSION").read_text(encoding="utf-8").splitlines()[0].strip()

t = (hier / "index.html").read_text(encoding="utf-8")
t = t.replace("@APK@", f"https://github.com/Ottarus64/romeserver-android/releases/download/n-{v}/Romeserver-{v}.apk").replace("@VERSION@", v)
ziel.mkdir(parents=True, exist_ok=True)
(ziel / "index.html").write_text(t, encoding="utf-8")
# alte Bilder nicht liegen lassen
shutil.rmtree(ziel / "bilder", ignore_errors=True)
shutil.copytree(hier / "bilder", ziel / "bilder")
shutil.copy(hier.parent / "at.romeserver.Romeserver.svg", ziel / "icon.svg")
