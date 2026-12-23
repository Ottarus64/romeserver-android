"""Ton zum Romeserver-Intro, komplett gerechnet (keine fremden Klänge): python ton.py ziel.wav"""
import sys, wave
import numpy as np
R, D = 48000, 7.0
t = np.arange(int(R * D)) / R; rng = np.random.default_rng(3)
Z = 78 / 24 + .06                      # Zünden (Bild 78 in intro.py)
def weich(x): x = np.clip(x, 0, 1); return x * x * (3 - 2 * x)
def band(x, tief, hoch):
    F = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / R)
    return np.fft.irfft(F / (1 + (tief / np.maximum(f, 1)) ** 4) / (1 + (f / hoch) ** 4), len(x))
def ab(s, k): u = t - s; return np.where(u > 0, np.exp(-np.maximum(u, 0) * k), 0) * weich(u / .012)
L, Rr = np.zeros_like(t), np.zeros_like(t)
def dazu(x, pan=0.):
    global L, Rr
    L += x * np.sqrt((1 - pan) / 2) * 1.414; Rr += x * np.sqrt((1 + pan) / 2) * 1.414
# tiefer Grund
for fr, a in ((36.7, .16), (73.4, .12), (110.1, .05)):
    dazu(a * np.sin(2 * np.pi * fr * t + .6 * np.sin(2 * np.pi * .3 * t)) * weich(t / 1.6) * (1 - .5 * weich((t - Z) / 2)))
# Lichtstreif wandert von links nach rechts
r1 = band(rng.standard_normal(len(t)), 500, 2600); h = np.exp(-((t - 1.5) / .62) ** 2) * .16 / r1.std() * .35
p = np.clip((t - 1.5) / 1.2, -1, 1) * .7; L += r1 * h * np.sqrt(1 - p); Rr += r1 * h * np.sqrt(1 + p)
# Sog bis zum Zünden
an = np.clip((t - 1.7) / (Z - 1.7), 0, 1) ** 3 * (1 - weich((t - Z + .03) / .06))
for s in (-.5, .5): r2 = band(rng.standard_normal(len(t)), 900, 6000); dazu(r2 / r2.std() * .075 * an, s)
dazu(.09 * an * np.sin(2 * np.pi * np.cumsum(110 * 2 ** (np.clip((t - 1.7) / (Z - 1.7), 0, 1) * 1.0)) / R))
# Einschlag: Tiefton fällt ab, kurzer Körper
u = np.maximum(t - Z, 0); dazu(.62 * np.sin(2 * np.pi * (41 * u + 55 / 14 * (1 - np.exp(-14 * u)))) * ab(Z, 1.9))
r3 = band(rng.standard_normal(len(t)), 60, 420); dazu(r3 / r3.std() * .12 * ab(Z, 9))
# warmer Akkord D–A–D–Fis–A–E, leicht verstimmt und breit
for n, fr in enumerate((146.8, 220., 293.7, 370., 440., 659.3)):
    hk = weich((t - Z) / .35) * np.exp(-np.maximum(t - Z, 0) * .55)
    for v, s in ((.9985, -.6), (1.0015, .6)):
        w = sum(np.sin(2 * np.pi * fr * v * o * t + n) / o ** 2.2 for o in (1, 2, 3)); dazu(.045 * w * hk, s)
# je Buchstabe ein leises Glöckchen
for n, fr in enumerate((587.3, 659.3, 740., 880., 987.8, 1174.7, 1318.5, 1480., 1760., 2349.3)):
    s = (86 + n * 1.7 + 6) / 24
    dazu(.028 * (np.sin(2 * np.pi * fr * t) + .35 * np.sin(2 * np.pi * fr * 2.76 * t) * ab(s, 9)) * ab(s, 3.2), -.6 + n * .13)
# Raum: Faltung mit ausklingendem Rauschen
def hall(x):
    k = rng.standard_normal(int(R * 2.2)); k *= np.exp(-np.arange(len(k)) / R * 3.2); k = band(k, 180, 4200); k /= np.sqrt((k ** 2).sum())
    n = len(x) + len(k); return np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(k, n), n)[:len(x)]
L, Rr = L + .28 * hall(L), Rr + .28 * hall(Rr)
m = np.stack([L, Rr], 1) * (weich(t / .3) * (1 - weich((t - 6.0) / 1.0)))[:, None]
m = np.tanh(m / np.abs(m).max() * 1.25); m *= .42 / np.abs(m).max()   # etwas Luft nach oben, damit es nicht lauter als der Film ist
with wave.open(sys.argv[1], "wb") as w:
    w.setnchannels(2); w.setsampwidth(2); w.setframerate(R); w.writeframes((m * 32767).astype("<i2").tobytes())
