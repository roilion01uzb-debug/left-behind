#!/usr/bin/env python3
"""0.8.2 sounds: the eight creatures, the regions' ambience, Steve breathing, the new items, five region pieces and
the Quiet Lake disc. Synthesised here like the rest (no samples); the disc also uses Steve's recorded lines.

Usage: python3 tools/make_sounds_082.py [music | disc]
"""
import json
import os
import sys

import numpy as np
import soundfile as sf
from scipy import signal

sys.path.insert(0, os.path.dirname(__file__))
from make_sounds import (SR, ROOT, bell, bp, fade, formant_noise, hp, lp, music_box, noise, note, pad, place,  # noqa: E402
                         reverb, save, t, thump, campfire)


# ------------------------------------------------------------------ helpers
def env(n, attack=0.02, release=0.2):
    e = np.ones(n)
    a, r = max(1, int(SR * attack)), max(1, int(SR * release))
    e[:a] = np.linspace(0, 1, a)
    e[-r:] *= np.linspace(1, 0, r) ** 1.5
    return e


def voice(seconds, f0s, formants, rng, rough=0.0, breath=0.15, vibrato=0.0):
    """A creature's voice: a buzzing source following a pitch curve, through a few resonances."""
    n = int(SR * seconds)
    f0 = np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(f0s)), f0s)
    tt = np.arange(n) / SR
    if vibrato:
        f0 = f0 * (1 + vibrato * np.sin(2 * np.pi * 5.5 * tt))
    if rough:
        f0 = f0 * (1 + rough * 0.06 * lp(rng.standard_normal(n), 60) / 0.2)
    phase = 2 * np.pi * np.cumsum(f0) / SR
    src = signal.sawtooth(phase) * (1 + rough * 0.5 * lp(rng.standard_normal(n), 120))
    out = np.zeros(n)
    for f, g in formants:
        out += bp(src, f * 0.82, f * 1.18) * g
    out += breath * bp(rng.standard_normal(n), 400, 5000)
    return out * env(n, 0.03, min(0.25, seconds * 0.4))


def mix(*parts):
    """Adds sounds of slightly different lengths (rounding), padding the short ones with silence."""
    n = max(len(x) for x in parts)
    out = np.zeros(n)
    for x in parts:
        out[: len(x)] += x
    return out


def click(rng, lo=1500, hi=7000, length=0.012, decay=350):
    c = bp(noise(length + 0.01, rng), lo, hi)
    return c * np.exp(-np.arange(len(c)) / SR * decay)


def clacks(seconds, count, rng, lo=700, hi=4000, gain=1.0):
    out = np.zeros(int(SR * seconds))
    for _ in range(count):
        place(out, click(rng, lo, hi, rng.uniform(0.01, 0.04), rng.uniform(80, 300)), rng.uniform(0, seconds - 0.05), gain * rng.uniform(0.3, 1.0))
    return out


def rumble(seconds, rng, cutoff=160):
    return lp(noise(seconds, rng), cutoff)


def chirp(f0, f1, seconds):
    tt = t(seconds)
    f = np.linspace(f0, f1, len(tt))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.hanning(len(tt))


def ogg(path):
    """Reads one of the recorded voice lines."""
    import subprocess
    import tempfile
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", path, "-ac", "1", "-ar", str(SR), tmp.name], check=True)
        x, _ = sf.read(tmp.name)
    os.unlink(tmp.name)
    return x


# ------------------------------------------------------------------ creatures
def mossback(rng, kind):
    if kind == "ambient":
        p = rng.uniform(0.9, 1.1)
        out = voice(1.3, [105 * p, 112 * p, 96 * p], [(380, 1.0), (760, 0.45), (2200, 0.08)], rng, rough=0.15, breath=0.35)
        return fade(reverb(lp(out, 2200), 0.8, 0.15, rng), 0.02, 0.3)
    if kind == "hurt":
        out = voice(0.45, [170, 240, 150], [(500, 1.0), (1100, 0.5), (2600, 0.15)], rng, rough=0.5, breath=0.4)
        return fade(out, 0.005, 0.12)
    out = voice(1.8, [150, 130, 90, 62], [(420, 1.0), (800, 0.4), (2300, 0.1)], rng, rough=0.4, breath=0.5)
    return fade(reverb(out, 1.2, 0.2, rng), 0.01, 0.6)


def stoneback(rng, kind):
    if kind == "ambient":
        n = 1.1
        grind = rumble(n, rng, 260) * (0.5 + 0.5 * np.sin(2 * np.pi * 5 * t(n)))
        hum = voice(n, [72, 68], [(220, 1.0), (500, 0.3)], rng, breath=0.05) * 0.4
        return fade(grind + hum, 0.05, 0.3)
    if kind == "hurt":
        out = np.zeros(int(SR * 0.6))
        place(out, click(rng, 1200, 6000, 0.03, 120), 0.0, 1.0)
        place(out, thump(0.4, 160, 90, 12), 0.0, 0.7)
        place(out, voice(0.35, [140, 110], [(300, 1.0), (700, 0.3)], rng, rough=0.4), 0.05, 0.4)
        return fade(out, 0.001, 0.15)
    if kind == "death":
        out = clacks(1.8, 14, rng, 500, 3500) + rumble(1.8, rng, 200) * 0.6
        return fade(reverb(out, 1.0, 0.2, rng), 0.01, 0.5)
    if kind == "hide":
        out = np.zeros(int(SR * 0.7))
        place(out, thump(0.5, 110, 60, 10, rng, 0.3), 0.08, 1.0)
        place(out, rumble(0.3, rng, 300) * np.hanning(int(SR * 0.3)), 0.0, 0.6)
        return fade(out, 0.001, 0.2)
    out = np.zeros(int(SR * 0.9))
    for i in range(4):
        k = int(SR * rng.uniform(0.08, 0.14))
        scrape = bp(rng.standard_normal(k), 250, 2400) * np.hanning(k)
        place(out, scrape, 0.05 + i * 0.2 + rng.uniform(-0.02, 0.02), rng.uniform(0.6, 1.0))
    return fade(out, 0.005, 0.1)


def amberwing(rng, kind):
    if kind == "flutter":
        n = rng.uniform(0.5, 0.8)
        rate = rng.uniform(26, 34)
        tt = t(n)
        wings = bp(noise(n, rng), 1200, 6500) * (0.5 + 0.5 * np.sin(2 * np.pi * rate * tt)) ** 3
        chime = bell(rng.uniform(2200, 2800), n, rng, 0.5) * 0.12
        return fade((wings + chime) * np.hanning(len(tt)) ** 0.5, 0.02, 0.1)
    out = np.zeros(int(SR * 0.8))
    place(out, bell(2600, 0.7, rng, 1.4), 0.0, 0.7)
    place(out, bell(2750, 0.6, rng, 1.4), 0.03, 0.5)
    place(out, click(rng, 3000, 9000, 0.02, 200), 0.0, 0.6)
    return fade(out, 0.001, 0.2)


def bramblefox(rng, kind):
    if kind == "ambient":
        out = np.zeros(int(SR * 0.9))
        at = 0.02
        for _ in range(rng.integers(3, 7)):
            f = rng.uniform(560, 760)
            place(out, voice(rng.uniform(0.05, 0.09), [f, f * 1.45, f * 1.2], [(950, 1.0), (2300, 0.6), (3400, 0.2)], rng, breath=0.1), at, rng.uniform(0.5, 1.0))
            at += rng.uniform(0.08, 0.15)
        return fade(out, 0.002, 0.08)
    if kind == "hurt":
        out = voice(0.28, [900, 1350, 700], [(1100, 1.0), (2600, 0.6), (3800, 0.2)], rng, rough=0.4, breath=0.2)
        return fade(out, 0.002, 0.08)
    out = voice(0.9, [760, 620, 420], [(900, 1.0), (2200, 0.5)], rng, rough=0.2, breath=0.3, vibrato=0.03)
    return fade(out, 0.01, 0.3)


def cairn(rng, kind):
    if kind == "ambient":
        out = clacks(1.0, 6, rng, 600, 3000, 0.7) + rumble(1.0, rng, 120) * 0.5
        return fade(out, 0.02, 0.3)
    if kind == "wake":
        n = 2.8
        tt = t(n)
        grind = rumble(n, rng, 180) * np.linspace(0.2, 1.0, len(tt)) ** 1.5
        groan = voice(n, [42, 48, 58, 52], [(160, 1.0), (380, 0.5), (900, 0.1)], rng, rough=0.8, breath=0.2) * 0.8
        out = grind + groan + clacks(n, 22, rng, 500, 3500, 0.6)
        return fade(reverb(out, 2.0, 0.3, rng, tone=1800), 0.1, 0.6)
    if kind == "windup":
        n = 1.3
        rise = rumble(n, rng, 220) * np.linspace(0.3, 1.0, int(SR * n)) ** 2
        creak = voice(n, [60, 75, 95], [(250, 1.0), (600, 0.4)], rng, rough=1.0, breath=0.1) * 0.6
        return fade(rise + creak + clacks(n, 8, rng, 800, 3000, 0.4), 0.05, 0.1)
    if kind == "slam":
        out = np.zeros(int(SR * 1.8))
        place(out, thump(1.2, 90, 32, 5, rng, 1.2), 0.0, 1.0)
        place(out, lp(noise(0.5, rng), 900) * np.exp(-t(0.5) * 9), 0.0, 0.8)
        place(out, clacks(1.2, 18, rng, 600, 4000, 0.5), 0.05, 1.0)
        return fade(reverb(out, 1.6, 0.25, rng, tone=1500), 0.001, 0.4)
    if kind == "step":
        out = np.zeros(int(SR * 0.5))
        place(out, thump(0.4, 70, 40, 14, rng, 0.4), 0.0, 1.0)
        place(out, bp(noise(0.12, rng), 300, 2500) * np.exp(-t(0.12) * 30), 0.01, 0.4)
        return fade(out, 0.001, 0.1)
    if kind == "hurt":
        out = np.zeros(int(SR * 0.7))
        place(out, click(rng, 1000, 6000, 0.04, 60), 0.0, 1.0)
        place(out, clacks(0.6, 6, rng, 1500, 5000, 0.5), 0.02, 1.0)
        place(out, voice(0.4, [55, 45], [(200, 1.0), (450, 0.4)], rng, rough=1.0), 0.0, 0.5)
        return fade(out, 0.001, 0.15)
    n = 2.8
    out = clacks(n, 60, rng, 400, 3500) * np.linspace(1.0, 0.3, int(SR * n)) + rumble(n, rng, 140) * np.linspace(1.0, 0.0, int(SR * n))
    return fade(reverb(out, 1.8, 0.3, rng, tone=1600), 0.01, 0.8)


def burrower(rng, kind):
    if kind == "ambient":
        n = rng.uniform(0.4, 0.7)
        out = np.zeros(int(SR * n))
        rate = rng.uniform(14, 24)
        for i in range(int(n * rate)):
            place(out, click(rng, 2000, 7000, 0.008, 500), i / rate + rng.uniform(0, 0.01), rng.uniform(0.5, 1.0))
        return fade(out, 0.002, 0.05)
    if kind == "dig":
        n = 1.3
        churn = rumble(n, rng, 420) * (0.4 + 0.6 * np.abs(np.sin(2 * np.pi * 7 * t(n))))
        grit = bp(noise(n, rng), 300, 1200) * 0.15
        return fade(lp(churn + grit, 700), 0.1, 0.3)
    if kind == "emerge":
        out = np.zeros(int(SR * 1.2))
        place(out, lp(noise(0.6, rng), 1500) * np.exp(-t(0.6) * 6), 0.0, 1.0)
        place(out, clacks(0.6, 12, rng, 500, 3000), 0.0, 0.6)
        place(out, voice(0.6, [1100, 1400, 900], [(1800, 1.0), (3200, 0.6)], rng, rough=1.0, breath=0.5), 0.15, 0.6)
        return fade(out, 0.001, 0.2)
    if kind == "hurt":
        out = hp(noise(0.4, rng), 2500) * env(int(SR * 0.4), 0.01, 0.2)
        place(out, click(rng, 2000, 7000), 0.0, 0.8)
        place(out, click(rng, 2000, 7000), 0.06, 0.6)
        return fade(out, 0.001, 0.1)
    n = 1.4
    out = hp(noise(n, rng), 2000) * np.linspace(1, 0, int(SR * n)) ** 2 * 0.7
    at = 0.0
    gap = 0.03
    while at < n - 0.05:
        place(out, click(rng, 1500, 6000, 0.008, 500), at, 0.8)
        at += gap
        gap *= 1.18
    return fade(out, 0.002, 0.3)


def thornboar(rng, kind):
    if kind == "ambient":
        f = rng.uniform(85, 110)
        out = voice(rng.uniform(0.25, 0.4), [f, f * 1.1, f * 0.9], [(480, 1.0), (1150, 0.4), (2500, 0.1)], rng, rough=0.8, breath=0.3)
        return fade(out, 0.005, 0.08)
    if kind == "snort":
        out = np.zeros(int(SR * 0.7))
        for i in range(2):
            k = int(SR * 0.18)
            burst = (bp(rng.standard_normal(k), 300, 1800) + 0.6 * bp(rng.standard_normal(k), 900, 1100)) * np.exp(-np.linspace(0, 6, k))
            place(out, burst, 0.02 + i * 0.25, 1.0 - 0.3 * i)
        return fade(out, 0.001, 0.08)
    if kind == "charge":
        n = 1.6
        out = voice(1.0, [260, 420, 520, 380], [(700, 1.0), (1600, 0.6), (3000, 0.2)], rng, rough=1.0, breath=0.5)
        out = np.pad(out, (0, int(SR * n) - len(out)))
        for i in range(10):
            place(out, thump(0.15, 90, 50, 30, rng, 0.3), 0.05 + i * 0.15, 0.5)
        return fade(out, 0.005, 0.3)
    if kind == "hurt":
        out = voice(0.35, [600, 950, 700], [(900, 1.0), (2200, 0.6)], rng, rough=0.7, breath=0.3)
        return fade(out, 0.002, 0.1)
    out = voice(1.3, [720, 600, 420, 260], [(850, 1.0), (2000, 0.5)], rng, rough=0.8, breath=0.4)
    return fade(out, 0.005, 0.5)


def owl(rng, kind):
    if kind == "hoot":
        out = np.zeros(int(SR * 3.2))
        base = rng.uniform(300, 340)
        for at, length, f, g in ((0.0, 0.45, base, 1.0), (0.75, 0.25, base * 0.96, 0.7), (1.05, 0.9, base * 0.9, 0.9)):
            tt = t(length)
            tone = np.sin(2 * np.pi * f * tt * (1 - 0.04 * tt / length)) + 0.15 * np.sin(4 * np.pi * f * tt)
            tone += 0.25 * bp(noise(length, rng), f * 0.8, f * 1.4)
            place(out, tone * env(len(tt), 0.08, length * 0.6), at, g)
        return fade(reverb(lp(out, 1800), 3.0, 0.45, rng, tone=2200), 0.01, 0.8)
    if kind == "screech":
        n = 1.3
        out = voice(n, [1100, 1250, 1000, 850], [(1800, 1.0), (3200, 0.8), (5000, 0.4)], rng, rough=1.2, breath=1.2)
        out += hp(noise(n, rng), 3000) * env(int(SR * n), 0.02, 0.6) * 0.5
        return fade(reverb(out, 2.0, 0.35, rng, tone=4000), 0.01, 0.4)
    if kind == "hurt":
        out = voice(0.3, [1200, 900], [(1800, 1.0), (3200, 0.6)], rng, rough=1.0, breath=0.8)
        return fade(out, 0.002, 0.08)
    out = voice(1.4, [1100, 800, 500], [(1600, 1.0), (3000, 0.6)], rng, rough=1.0, breath=1.0)
    return fade(reverb(out, 1.5, 0.3, rng), 0.005, 0.5)


# ------------------------------------------------------------------ ambience
def birds(rng):
    n = 4.0
    out = np.zeros(int(SR * n))
    for _ in range(rng.integers(5, 9)):
        at = rng.uniform(0, n - 0.6)
        f = rng.uniform(2600, 4200)
        for k in range(rng.integers(2, 5)):
            place(out, chirp(f, f * rng.uniform(0.7, 1.4), rng.uniform(0.04, 0.09)), at + k * rng.uniform(0.07, 0.12), rng.uniform(0.3, 0.8))
    return fade(reverb(out, 1.5, 0.35, rng, tone=6000, tail=False), 0.2, 0.6)


def crickets(rng):
    n = 6.0
    tt = t(n)
    out = np.zeros(len(tt))
    for voice_i in range(3):
        f = rng.uniform(4200, 5200)
        carrier = np.sin(2 * np.pi * f * tt)
        pulses = (np.sin(2 * np.pi * rng.uniform(28, 34) * tt) > 0.2).astype(float)
        groups = (np.sin(2 * np.pi * rng.uniform(1.2, 2.0) * tt + rng.uniform(0, 6)) > 0.3).astype(float)
        out += carrier * lp(pulses * groups, 400) * rng.uniform(0.3, 0.7)
    return fade(out, 0.5, 1.0)


def leaves(rng):
    n = 4.0
    gusts = 0.3 + 0.7 * (0.5 + 0.5 * np.sin(2 * np.pi * rng.uniform(0.2, 0.4) * t(n) + rng.uniform(0, 6))) ** 2
    out = bp(noise(n, rng), 900, 7000) * gusts
    return fade(out, 0.6, 1.0)


def embers(rng):
    n = 4.0
    out = campfire(n, rng) + rumble(n, rng, 90) * 0.6
    return fade(out, 0.4, 0.8)


def void_wind(rng):
    n = 6.0
    tt = t(n)
    src = noise(n, rng)
    out = np.zeros(len(tt))
    for _ in range(3):
        center = rng.uniform(300, 800)
        sweep = center * (1 + 0.25 * np.sin(2 * np.pi * rng.uniform(0.05, 0.15) * tt + rng.uniform(0, 6)))
        # A slowly moving narrow band: wind through nothing.
        chunk = int(SR * 0.25)
        for i in range(0, len(tt) - chunk, chunk):
            f = sweep[i]
            out[i:i + chunk] += bp(src[i:i + chunk], f * 0.95, f * 1.05) * np.hanning(chunk)
    out += rumble(n, rng, 70) * 0.5
    return fade(reverb(out, 2.5, 0.4, rng, tone=1500, tail=False), 1.0, 1.5)


def steve_breathing(rng):
    n = 4.6
    out = np.zeros(int(SR * n))
    at = 0.1
    for _ in range(2):
        breath_in = formant_noise(0.9, rng, [(320, 870, 2250), (400, 1100, 2400)], breathy=1.3) * np.linspace(0.2, 1.0, int(SR * 0.9)) ** 1.5
        breath_out = formant_noise(1.1, rng, [(500, 900, 2400), (450, 850, 2300)], breathy=1.0) * np.linspace(1.0, 0.0, int(SR * 1.1)) ** 1.2
        shake = 1 + 0.15 * np.sin(2 * np.pi * 9 * t(1.1))
        place(out, breath_in, at, 0.6)
        place(out, breath_out * shake, at + 1.0, 0.5)
        at += 2.2
    return fade(lp(out, 3500), 0.05, 0.3)


# ------------------------------------------------------------------ items
def chalk_scrape(rng):
    n = rng.uniform(0.3, 0.45)
    tt = t(n)
    stick = 0.5 + 0.5 * np.sin(2 * np.pi * rng.uniform(35, 50) * tt) ** 2
    out = bp(noise(n, rng), 2000, 8000) * stick * np.hanning(len(tt)) ** 0.6
    return fade(out, 0.005, 0.05)


def gear_fit(rng):
    out = np.zeros(int(SR * 1.8))
    for i in range(5):
        place(out, bell(rng.uniform(3000, 4200), 0.15, rng, 1.6) * 0.4, 0.05 + i * 0.09, 0.7)
        place(out, click(rng, 2500, 8000, 0.006, 600), 0.05 + i * 0.09, 0.7)
    place(out, thump(0.4, 180, 90, 14, rng, 0.8), 0.55, 0.9)
    place(out, rumble(0.5, rng, 600) * np.hanning(int(SR * 0.5)), 0.6, 0.5)
    place(out, hp(noise(0.5, rng), 3000) * np.linspace(1, 0, int(SR * 0.5)) ** 2, 0.8, 0.25)
    return fade(reverb(out, 0.8, 0.2, rng), 0.001, 0.3)


def bandage(rng):
    out = np.zeros(int(SR * 1.0))
    for i in range(3):
        k = int(SR * 0.22)
        place(out, bp(rng.standard_normal(k), 900, 7000) * np.hanning(k), 0.05 + i * 0.28, 0.8)
    return fade(out, 0.005, 0.1)


def disc_listens(rng):
    out = np.zeros(int(SR * 3.0))
    for i, s in enumerate((3, 7, 10, 15)):
        place(out, bell(note(s), 2.2, rng, 0.8), 0.6 + i * 0.12, 0.5)
    swell = pad(3.0, [261.6, 392.0, 523.3], rng, 0.4) * np.linspace(0, 1, int(SR * 3.0)) ** 2
    out += swell
    return fade(reverb(out, 2.5, 0.5, rng, tone=6000, tail=False), 0.3, 0.8)


# ------------------------------------------------------------------ region music
def music_world(seed):
    """Paradise: the home tune in a walk, the tape clean, a little brighter than the dream."""
    rng = np.random.default_rng(seed)
    melody = [(3, 1), (7, 1), (10, 2), (12, 1), (10, 1), (7, 2), (None, 2), (5, 1), (7, 1), (8, 2), (7, 1), (5, 1), (3, 3), (None, 2),
              (3, 1), (7, 1), (10, 2), (15, 1), (14, 1), (12, 2), (None, 2), (10, 1), (8, 1), (7, 1), (5, 1), (3, 4), (None, 3),
              (12, 2), (10, 1), (7, 2), (8, 1), (10, 3), (None, 2), (7, 1), (5, 1), (3, 1), (2, 1), (3, 5), (None, 3)]
    bass = [-21, -21, -16, -16, -26, -26, -21, -21, -18, -18, -16, -16, -21, -21]
    box = music_box(seed, melody, bass, 62, wow=12, flutter=1.2, harmony=-5, lowpass=7200, hiss=0.003, crackles=1, gain=0.7,
                    bass_gain=0.4, space=4.0)
    return fade(mix(box, pad(len(box) / SR, [65.4, 98.0, 130.8], rng, 0.12)), 0.05, 4.0)


def music_garden(seed):
    """Rana's Garden: a small waltz, the only piece with a smile in it."""
    rng = np.random.default_rng(seed)
    melody = [(7, 1), (10, 1), (12, 1), (14, 2), (12, 1), (10, 2), (7, 1), (8, 3), (None, 3),
              (5, 1), (8, 1), (10, 1), (12, 2), (10, 1), (8, 2), (5, 1), (7, 3), (None, 3),
              (7, 1), (10, 1), (12, 1), (15, 2), (14, 1), (12, 2), (10, 1), (8, 1), (7, 1), (5, 1), (3, 3), (None, 3),
              (10, 1), (8, 1), (7, 1), (5, 2), (3, 1), (2, 2), (3, 1), (3, 6)]
    bass = [-21, -14, -16, -16, -23, -18, -21, -21, -21, -14, -16, -16, -23, -21]
    box = music_box(seed, melody, bass, 84, bar=3, wow=8, flutter=1.0, harmony=-3, double=12, lowpass=8000, hiss=0.003, crackles=1,
                    gain=0.72, bass_gain=0.38, space=3.0)
    return fade(mix(box, pad(len(box) / SR, [130.8, 196.0], rng, 0.08)), 0.05, 3.5)


def music_woods(seed):
    """The Woods: the theme low and far apart, notes missing, wind between them."""
    rng = np.random.default_rng(seed)
    melody = [(-5, 2), (-12, 2), (-9, 3), (None, 3), (-10, 2), (-12, 4), (None, 4), (-4, 2), (-5, 2), (-9, 2), (-10, 3), (None, 4),
              (-12, 2), (-17, 6), (None, 4), (-5, 2), (-7, 2), (-9, 3), (-10, 1), (-12, 6), (None, 4)]
    bass = [-36, None, -31, None, -33, None, -36, None, -31, -29, None, -36]
    box = music_box(seed, melody, bass, 48, wow=34, flutter=3.0, drop_every=7, lowpass=4200, hiss=0.007, crackles=4, gain=0.75,
                    bass_gain=0.45, space=5.5)
    n = len(box) / SR
    wind = bp(noise(n, rng), 300, 900) * (0.4 + 0.6 * (0.5 + 0.5 * np.sin(2 * np.pi * 0.07 * np.arange(int(SR * n)) / SR))) * 0.05
    return fade(mix(box, pad(n, [55.0, 82.4], rng, 0.18), wind), 0.5, 4.0)


def music_bridge(seed):
    """The Floating Remains: high notes with a long way between them, as if each one were an island."""
    rng = np.random.default_rng(seed)
    melody = [(15, 2), (22, 2), (19, 4), (None, 2), (17, 2), (15, 2), (10, 4), (None, 3), (12, 2), (19, 2), (17, 3), (15, 1), (14, 4), (None, 3),
              (15, 2), (22, 2), (24, 4), (None, 2), (22, 1), (19, 1), (17, 2), (15, 6), (None, 4)]
    bass = [-9, None, -14, None, -16, None, -9, None, -11, None, -9]
    box = music_box(seed, melody, bass, 56, wow=22, flutter=2.0, harmony=-12, lowpass=7000, hiss=0.004, crackles=2, gain=0.62,
                    bass_gain=0.3, space=7.0)
    return fade(mix(box, pad(len(box) / SR, [130.8, 196.0, 261.6], rng, 0.1)), 0.3, 5.0)


def music_hell(seed):
    """The Place Without Morning: the theme slowed until it sags, a tritone under it, the tape giving out."""
    rng = np.random.default_rng(seed)
    melody = [(-5, 3), (-12, 3), (-9, 3), (-10, 6), (None, 3), (-5, 3), (-12, 3), (-7, 3), (-9, 6), (None, 3),
              (-4, 3), (-5, 3), (-9, 3), (-10, 3), (-12, 3), (-13, 6), (None, 3), (-12, 9)]
    bass = [-30, -30, -36, -36, -30, -30, -37, -37, -30, -36]
    box = music_box(seed, melody, bass, 44, wow=40, flutter=4.0, harmony=-6, drift=2.5, lowpass=3600, hiss=0.01, crackles=9,
                    gain=0.8, bass_gain=0.5, space=4.5)
    n = len(box) / SR
    return fade(mix(box, pad(n, [43.65, 61.7], rng, 0.22), rumble(n, rng, 80) * 0.05), 0.5, 4.0)


# ------------------------------------------------------------------ the Quiet Lake disc
def lake_water(seconds, rng):
    tt = t(seconds)
    lap = lp(noise(seconds, rng), 500) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.23 * tt)) ** 2 * 0.25
    out = lap
    for _ in range(int(seconds * 0.6)):
        place(out, chirp(rng.uniform(900, 1400), rng.uniform(1800, 2600), 0.03) * 0.15, rng.uniform(0, seconds - 0.1))
    return out


def quiet_lake_disc(seed):
    """The disc: the lake as it sounded, a music box playing the home tune slowly, and Steve remembering."""
    rng = np.random.default_rng(seed)
    melody = [(10, 2), (3, 1), (7, 3), (None, 3), (10, 2), (3, 1), (8, 3), (None, 3), (12, 1), (10, 1), (7, 1), (5, 3), (None, 4),
              (3, 6), (None, 3), (15, 2), (10, 1), (7, 3), (None, 2), (14, 2), (12, 1), (10, 3), (None, 3),
              (8, 1), (7, 1), (5, 1), (3, 2), (-2, 1), (3, 6), (None, 3), (10, 2), (3, 1), (7, 3), (None, 3), (3, 8)]
    bass = [-21, None, -16, None, -26, None, -21, None, -21, -16, None, -21, None, -21]
    box = music_box(seed, melody, bass, 50, wow=20, flutter=2.0, lowpass=6000, hiss=0.005, crackles=2, gain=0.5, bass_gain=0.3, space=4.5)
    total = 96.0
    out = np.zeros(int(SR * total))
    place(out, box[: len(out)], 0.0, 1.0)
    out = mix(out, lake_water(total, rng))[: len(out)]
    for i in range(6):
        place(out, birds(np.random.default_rng(seed + 10 + i)) * 0.25, 8 + i * 14.0)
    # Steve's lines, if they have been recorded (tools/make_voice.py).
    voice_dir = os.path.join(ROOT, "src/main/resources/assets/leftbehind_voice/sounds/steve")
    sys.path.insert(0, os.path.dirname(__file__))
    from make_voice import fnv
    java = open(os.path.join(ROOT, "src/main/java/dev/leftbehind/dream/QuietLake.java")).read()
    import re
    block = java[java.index("LINES = List.of("):java.index(");", java.index("LINES = List.of("))]
    lines = [m.replace('\\"', '"') for m in re.findall(r'"((?:[^"\\]|\\.)*)"', block)]
    at = 6.0
    found = 0
    for line in lines:
        path = os.path.join(voice_dir, fnv(line) + ".ogg")
        if not os.path.exists(path):
            print("no recording yet for:", line)
            continue
        v = ogg(path)
        v = lp(v, 6000)
        place(out, v, at, 0.9)
        found += 1
        at += len(v) / SR + 5.5
    print(f"disc: {found}/{len(lines)} lines")
    return fade(out, 1.0, 6.0)


def main(args):
    if args == ["music"]:
        music()
        return
    if args == ["disc"]:
        save("records/quiet_lake", quiet_lake_disc(8201), quality=4, peak=0.75)
        return
    rng = np.random.default_rng(820)
    for i in range(1, 4):
        save(f"entity/mossback/ambient_{i}", mossback(rng, "ambient"), peak=0.7)
    for i in range(1, 3):
        save(f"entity/mossback/hurt_{i}", mossback(rng, "hurt"), peak=0.75)
    save("entity/mossback/death", mossback(rng, "death"), peak=0.75)
    for i in range(1, 3):
        save(f"entity/stoneback/ambient_{i}", stoneback(rng, "ambient"), peak=0.6)
        save(f"entity/stoneback/hurt_{i}", stoneback(rng, "hurt"), peak=0.75)
    save("entity/stoneback/death", stoneback(rng, "death"), peak=0.75)
    save("entity/stoneback/hide", stoneback(rng, "hide"), peak=0.7)
    for i in range(1, 4):
        save(f"entity/stoneback/dig_{i}", stoneback(rng, "dig"), peak=0.6)
    for i in range(1, 4):
        save(f"entity/amberwing/flutter_{i}", amberwing(rng, "flutter"), peak=0.5)
    save("entity/amberwing/hurt", amberwing(rng, "hurt"), peak=0.6)
    for i in range(1, 4):
        save(f"entity/bramblefox/ambient_{i}", bramblefox(rng, "ambient"), peak=0.65)
    for i in range(1, 3):
        save(f"entity/bramblefox/hurt_{i}", bramblefox(rng, "hurt"), peak=0.7)
    save("entity/bramblefox/death", bramblefox(rng, "death"), peak=0.7)
    for i in range(1, 3):
        save(f"entity/cairn/ambient_{i}", cairn(rng, "ambient"), peak=0.6)
    save("entity/cairn/wake", cairn(rng, "wake"), peak=0.85)
    save("entity/cairn/windup", cairn(rng, "windup"), peak=0.8)
    for i in range(1, 3):
        save(f"entity/cairn/slam_{i}", cairn(rng, "slam"), peak=0.95)
    for i in range(1, 4):
        save(f"entity/cairn/step_{i}", cairn(rng, "step"), peak=0.8)
    for i in range(1, 3):
        save(f"entity/cairn/hurt_{i}", cairn(rng, "hurt"), peak=0.8)
    save("entity/cairn/death", cairn(rng, "death"), peak=0.85)
    for i in range(1, 4):
        save(f"entity/burrower/ambient_{i}", burrower(rng, "ambient"), peak=0.6)
        save(f"entity/burrower/dig_{i}", burrower(rng, "dig"), peak=0.7)
    save("entity/burrower/emerge", burrower(rng, "emerge"), peak=0.9)
    for i in range(1, 3):
        save(f"entity/burrower/hurt_{i}", burrower(rng, "hurt"), peak=0.7)
    save("entity/burrower/death", burrower(rng, "death"), peak=0.75)
    for i in range(1, 4):
        save(f"entity/thornboar/ambient_{i}", thornboar(rng, "ambient"), peak=0.7)
    for i in range(1, 3):
        save(f"entity/thornboar/snort_{i}", thornboar(rng, "snort"), peak=0.75)
        save(f"entity/thornboar/hurt_{i}", thornboar(rng, "hurt"), peak=0.75)
    save("entity/thornboar/charge", thornboar(rng, "charge"), peak=0.9)
    save("entity/thornboar/death", thornboar(rng, "death"), peak=0.8)
    for i in range(1, 3):
        save(f"entity/hollow_owl/hoot_{i}", owl(rng, "hoot"), peak=0.75)
    save("entity/hollow_owl/screech", owl(rng, "screech"), peak=0.9)
    save("entity/hollow_owl/hurt", owl(rng, "hurt"), peak=0.75)
    save("entity/hollow_owl/death", owl(rng, "death"), peak=0.8)
    for i in range(1, 4):
        save(f"dream/birds_{i}", birds(np.random.default_rng(830 + i)), peak=0.45)
    for i in range(1, 3):
        save(f"dream/crickets_{i}", crickets(np.random.default_rng(840 + i)), peak=0.35)
        save(f"dream/leaves_{i}", leaves(np.random.default_rng(850 + i)), peak=0.4)
        save(f"dream/embers_{i}", embers(np.random.default_rng(860 + i)), peak=0.45)
        save(f"dream/void_wind_{i}", void_wind(np.random.default_rng(870 + i)), quality=3, peak=0.5)
        save(f"dream/steve_breathing_{i}", steve_breathing(np.random.default_rng(880 + i)), peak=0.55)
        save(f"item/chalk_{i}", chalk_scrape(np.random.default_rng(890 + i)), peak=0.6)
    save("item/gear_fit", gear_fit(np.random.default_rng(895)), peak=0.8)
    save("item/bandage", bandage(np.random.default_rng(896)), peak=0.6)
    save("item/disc_listens", disc_listens(np.random.default_rng(897)), peak=0.7)
    music()


def music():
    save("music/world", music_world(8211), quality=4, peak=0.7)
    save("music/garden", music_garden(8221), quality=4, peak=0.7)
    save("music/woods", music_woods(8231), quality=4, peak=0.7)
    save("music/bridge", music_bridge(8241), quality=4, peak=0.68)
    save("music/hell", music_hell(8251), quality=4, peak=0.72)


if __name__ == "__main__":
    main(sys.argv[1:])
