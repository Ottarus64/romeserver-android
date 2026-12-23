"""Ton zum Romeserver-Intro, komplett gerechnet (keine fremden Klänge): python ton.py ziel.wav
Gestrichenes Glas, das sich mit dem Licht bewegt, dann ein ruhiges Zwei-Ton-Motiv: Dreieck leuchtet (A), Zeichen steht (D)."""
import sys, wave
import numpy as np
R, D = 48000, 7.0
n = int(R * D); t = np.arange(n) / R; rng = np.random.default_rng(5)
A, B = 80 / 24, 106 / 24               # passend zu den Lichtfüllungen in intro.py
def weich(x): x = np.clip(x, 0, 1); return x * x * x * (x * (6 * x - 15) + 10)
def band(x, tief, hoch):
    F = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / R)
    return np.fft.irfft(F / (1 + (tief / np.maximum(f, 1)) ** 4) / (1 + (f / hoch) ** 4), len(x))
def zufall(hz):   # langsame Schwankung um 0
    k = int(D * hz) + 4; return np.interp(t * hz, np.arange(k), rng.standard_normal(k))
m = np.zeros((n, 2)); trocken = np.zeros((n, 2))
def dazu(ziel, x, pan=0.):
    w = (pan + 1) * np.pi / 4; ziel[:, 0] += x * np.cos(w) * 1.414; ziel[:, 1] += x * np.sin(w) * 1.414
# Glasfläche: jeder Ton aus drei leicht schwebenden Stimmen, öffnet sich langsam
for fr, a, s, pan in ((73.42, .20, .0, 0), (110., .13, .3, -.25), (146.83, .10, .5, .3), (220., .060, 1.0, -.5), (329.63, .040, 1.5, .55), (440., .024, 2.0, -.7), (587.33, .017, 2.4, .7), (987.77, .007, 2.8, 0)):
    h = weich((t - s) / 2.0) * (1 - .55 * weich((t - B) / 1.6))
    for v in (-1, 0, 1):
        ph = 2 * np.pi * np.cumsum(fr * (1 + v * .0016 + .0006 * zufall(3))) / R + rng.uniform(0, 6)
        dazu(m, a / 2 * h * (np.sin(ph) + .18 * np.sin(2 * ph) + .05 * np.sin(3 * ph)) * (1 + .18 * np.clip(zufall(1.3), -1.5, 1.5)), np.clip(pan + v * .3, -1, 1))
# Luft: ganz leise, wandert mit der Kamerafahrt
luft = band(rng.standard_normal(n), 1800, 7000); luft /= luft.std()
dazu(m, .012 * luft * weich(t / 2.2) * (1 - weich((t - 3.4) / 1.4)), -.2)
# feine Glaspunkte, während das Licht fließt
for s, fr, a, pan in ((.75, 1760., .016, -.6), (1.45, 2637., .011, .5), (2.05, 1975.5, .014, .2), (2.7, 2960., .010, -.4)):
    u = np.maximum(t - s, 0); dazu(m, a * weich((t - s) / .02) * np.exp(-u * 3.5) * (np.sin(2 * np.pi * fr * u) + .3 * np.sin(2 * np.pi * fr * 2.71 * u) * np.exp(-u * 8)), pan)
# Motiv: weich angeschlagen (Filzklavier trifft Glas), kein Knall
def ton(s, fr, a, k, pan=0.):
    u = np.maximum(t - s, 0); h = weich((t - s) / .028)
    x = sum(np.sin(2 * np.pi * fr * o * (1 + .0004 * o * o) * u) * np.exp(-u * k * (1 + .7 * (o - 1))) * g for o, g in ((1, 1), (2, .34), (3, .13), (4, .05), (5.4, .03)))
    x = x + .5 * np.sin(2 * np.pi * fr * 1.002 * u) * np.exp(-u * k * .6)
    dazu(trocken, a * h * x, pan)
ton(A, 440., .10, 1.5, -.12); ton(A, 220., .055, 1.3, -.12)
ton(B, 587.33, .115, 1.05, .1); ton(B, 293.66, .075, 1.0, .1); ton(B, 146.83, .075, .9); ton(B, 369.99, .030, 1.0, -.35); ton(B, 880., .022, 1.3, .4)
# tiefe Wärme unter dem zweiten Ton
dazu(trocken, .15 * np.sin(2 * np.pi * 73.42 * t) * weich((t - B + .12) / .3) * np.exp(-np.maximum(t - B, 0) * 1.1))
# Raum
summe = m + trocken; hall = np.zeros_like(summe); L = int(R * 3.2)
for c in (0, 1):
    k = band(rng.standard_normal(L), 160, 5200) * np.exp(-np.arange(L) / R * 2.1) * weich(np.arange(L) / R / .03); k /= np.sqrt((k ** 2).sum())
    hall[:, c] = np.fft.irfft(np.fft.rfft(summe[:, c], n + L) * np.fft.rfft(k, n + L), n + L)[:n]
aus = (summe + .42 * hall) * (weich(t / .5) * (1 - weich((t - 5.7) / 1.3)))[:, None]
aus *= .40 / np.abs(aus).max()
with wave.open(sys.argv[1], "wb") as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(R)
    w.writeframes((aus * 32767 + rng.uniform(-.5, .5, aus.shape)).astype("<i2").tobytes())
