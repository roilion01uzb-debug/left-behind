#!/usr/bin/env python3
"""0.9 music: the last six pieces, synthesised like the rest (no samples).

  music/four      "The Four"      a witness remembers themselves: four music boxes that find each other
  music/stay      "Stay"          the false home turns, and the hunt at the end: the home tune, held under and sinking
  music/next      "Next Time"     the Middle: his motif, slow and huge, over a held chord that won't resolve
  music/tomorrow  "Tomorrow"      the True ending, the morning after: the home tune in a major key, finally
  music/left      "Left Behind"   one music box, every other note missing
  music/nothing   "Nothing Left"  the theme coming apart until there's only hiss, then not even that

Usage: python3 tools/make_sounds_09.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from make_sounds import SR, bell, fade, hp, lp, music_box, noise, note, pad, place, reverb, save, t  # noqa: E402
from make_sounds_082 import mix  # noqa: E402

# The home tune ("Left Behind"), as (semitones from A4, beats).
HOME = [(7, 1), (0, 1), (3, 1), (2, 2), (None, 1), (7, 1), (0, 1), (5, 1), (3, 2), (None, 1),
        (8, 1), (7, 1), (3, 1), (2, 1), (0, 1), (-1, 1), (0, 3), (None, 2),
        (12, 1), (7, 1), (3, 1), (2, 2), (None, 1), (10, 1), (8, 1), (7, 1), (3, 2), (None, 1),
        (5, 1), (3, 1), (2, 1), (0, 1), (-1, 1), (-5, 1), (-12, 4)]
HOME_BASS = [-24, -24, -19, -19, -28, -28, -24, -24, -24, -24, -19, -19, -28, -29, -24, -24]


def major(melody):
    """The same tune with its minor thirds, sixths and sevenths raised: what it sounds like on a good day."""
    lift = {3: 4, 8: 9, 10: 11, -2: -1, 15: 16, -9: -8}
    return [(None if s is None else lift.get(s, s), b) for s, b in melody]


def birds(seconds, rng, count):
    """A few small birds, far off: quick rising chirps."""
    out = np.zeros(int(SR * seconds))
    for _ in range(count):
        at = rng.uniform(1.0, seconds - 2.0)
        f0 = rng.uniform(2600, 4200)
        for k in range(rng.integers(2, 5)):
            n = int(SR * rng.uniform(0.05, 0.09))
            tt = np.arange(n) / SR
            f = f0 * (1 + 0.5 * tt / tt[-1])
            chirp = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * tt / tt[-1]) ** 2
            place(out, chirp, at + k * rng.uniform(0.11, 0.17), 0.05)
    return out


def drone(seconds, freqs, rng, level=0.2, wobble=0.15):
    """A low held chord that leans: each voice drifts a little sharp and flat, slowly."""
    tt = t(seconds)
    out = np.zeros(len(tt))
    for f in freqs:
        bend = 1 + 0.004 * np.sin(2 * np.pi * rng.uniform(0.03, 0.07) * tt + rng.uniform(0, 6.28))
        phase = 2 * np.pi * np.cumsum(f * bend) / SR
        out += (np.sin(phase) + 0.3 * np.sin(2 * phase) + 0.12 * np.sin(3 * phase)) / len(freqs)
    breathe = 0.7 + wobble * np.sin(2 * np.pi * 0.06 * tt)
    return lp(out * breathe * level, 1400)


def heartbeat(seconds, bpm, rng, level=0.4):
    out = np.zeros(int(SR * seconds))
    beat = 60 / bpm
    at = 0.5
    while at < seconds - 1:
        for off, g in ((0.0, 1.0), (0.24, 0.7)):
            n = int(SR * 0.16)
            tt = np.arange(n) / SR
            thump = np.sin(2 * np.pi * (52 - 18 * tt / tt[-1]) * tt) * np.exp(-tt * 24)
            place(out, thump, at + off, level * g)
        at += beat * rng.uniform(0.97, 1.03)
    return lp(out, 200)


# ---------------------------------------------------------------- The Four
def music_four(seed):
    """Four music boxes, each with its own scrap of the home tune, starting apart and ending in time with each other."""
    rng = np.random.default_rng(seed)
    beat = 60 / 72
    phrases = [HOME[0:5], HOME[5:10], HOME[10:18], HOME[18:23]]
    total = 62.0
    out = np.zeros(int(SR * total))
    voices = [0, 12, 7, -5]      # Rana high, Black Steve low, Beast Boy bright, the Cartographer under
    for v, (shift, phrase) in enumerate(zip(voices, phrases)):
        at = 1.0 + v * 6.5
        loose = 0.12 * (1 - v / 4)
        while at < total - 16:
            for semis, beats in major(phrase):
                if semis is not None:
                    place(out, bell(note(semis + shift), 2.4, rng, 0.8 + 0.1 * v), at + rng.uniform(-loose, loose), 0.42)
                at += beats * beat
            at += 2 * beat
    # Together, at the end: the whole first line, all four at once.
    at = total - 15.0
    for semis, beats in major(HOME[:18]):
        if semis is not None:
            for shift in voices:
                place(out, bell(note(semis + shift), 2.8, rng, 0.85), at + rng.uniform(0, 0.015), 0.3)
        at += beats * beat * 0.75
    out = reverb(out, 3.8, 0.42, rng, tone=5200, tail=False)
    warm = pad(total, [110.0, 138.6, 164.8, 220.0], rng, 0.14)
    hiss = hp(rng.standard_normal(len(out)), 3000) * 0.004
    return fade(lp(mix(out, warm), 6800) + hiss, 2.0, 5.0)


# ---------------------------------------------------------------- Stay
def music_stay(seed):
    """The home tune under water: slowed, minor, sinking a little lower every bar, with a heart under it that speeds up."""
    rng = np.random.default_rng(seed)
    box = music_box(seed, HOME + HOME[:18], HOME_BASS, 54, wow=40, flutter=4.0, harmony=-1, drift=2.5, lowpass=3600,
                    hiss=0.008, crackles=6, gain=0.6, bass_gain=0.5, space=5.5)
    n = len(box) / SR
    under = drone(n, [55.0, 58.3, 82.4], rng, 0.32, wobble=0.3)
    beat = np.zeros(int(SR * n))
    half = n / 2
    place(beat, heartbeat(half, 58, rng, 0.35), 0.0)
    place(beat, heartbeat(n - half, 84, rng, 0.5), half)
    return fade(mix(box, under, beat), 3.0, 6.0)


# ---------------------------------------------------------------- Next Time
def music_next(seed):
    """The Middle: four notes of his, very slow and very large, over a chord that keeps almost resolving."""
    rng = np.random.default_rng(seed)
    total = 96.0
    out = np.zeros(int(SR * total))
    motif = [(-12, 0.0), (-9, 2.4), (-13, 4.8), (-17, 7.6)]
    at = 2.0
    k = 0
    while at < total - 14:
        lift = [0, 0, 1, 0, 3, 0, 1, -2][k % 8]
        for semis, off in motif:
            place(out, bell(note(semis + lift), 6.0, rng, 0.5), at + off, 0.7)
            place(out, bell(note(semis + lift - 12), 6.0, rng, 0.3), at + off + 0.03, 0.45)
        at += 12.0
        k += 1
    out = reverb(out, 7.0, 0.55, rng, tone=3000, tail=False)
    held = drone(total, [41.2, 61.7, 87.3, 98.0], rng, 0.4, wobble=0.25)
    # The chord tries to resolve at the end and doesn't quite.
    tail = drone(12.0, [41.2, 61.7, 82.4, 103.8], rng, 0.35)
    end = np.zeros(int(SR * total))
    place(end, fade(tail, 4.0, 4.0), total - 13.0)
    air = lp(noise(total, rng), 500) * 0.03
    return fade(mix(out, held, end, air), 6.0, 8.0)


# ---------------------------------------------------------------- Tomorrow
def music_tomorrow(seed):
    """The morning after: the home tune in a major key, unhurried, with somebody's harmony under it for the first time."""
    rng = np.random.default_rng(seed)
    tune = major(HOME) + [(None, 2)] + major(HOME[:18]) + [(12, 2), (7, 1), (4, 1), (0, 6)]
    bass = [-24, -24, -19, -19, -27, -27, -24, -24, -24, -24, -19, -19, -27, -29, -24, -24, -24, -19, -24, -24]
    box = music_box(seed, tune, bass, 70, wow=8, flutter=1.0, harmony=-8, double=12, lowpass=8000, hiss=0.002, crackles=1,
                    gain=0.7, bass_gain=0.36, space=4.0)
    n = len(box) / SR
    warm = pad(n, [110.0, 138.6, 164.8, 220.0, 277.2], rng, 0.13)
    return fade(mix(box, warm, birds(n, rng, 14)), 3.0, 8.0)


# ---------------------------------------------------------------- Left Behind
def music_left(seed):
    """One music box in an empty house: the home tune with every few notes missing, and nobody to wind it again."""
    rng = np.random.default_rng(seed)
    box = music_box(seed, HOME + [(None, 3)] + HOME[:10] + [(0, 6)], HOME_BASS[::2], 48, wow=22, flutter=2.0, drop_every=3,
                    drift=0.6, lowpass=5200, hiss=0.006, crackles=3, gain=0.75, bass_gain=0.3, space=6.0)
    n = len(box) / SR
    room = lp(noise(n, rng), 300) * 0.02
    return fade(mix(box, room), 1.5, 9.0)


# ---------------------------------------------------------------- Nothing Left
def music_nothing(seed):
    """The theme, and then less of it: notes fall out, the tape sinks, the hiss takes over, and then there's nothing."""
    rng = np.random.default_rng(seed)
    total = 58.0
    box = music_box(seed, HOME + HOME[:18], HOME_BASS, 64, wow=50, flutter=6.0, drop_every=2, drift=9.0, lowpass=4200,
                    hiss=0.0, crackles=0, gain=0.7, bass_gain=0.4, space=4.5)
    out = np.zeros(int(SR * total))
    place(out, box[: min(len(box), len(out))], 0.0)
    tt = t(total)
    n = len(out)
    # It comes apart: the music fades into the hiss over the first forty seconds, then the hiss fades too.
    keep = np.clip(1 - tt / 40.0, 0, 1) ** 1.5
    hiss = hp(rng.standard_normal(n), 1200) * 0.06 * np.clip(tt / 30.0, 0, 1) * np.clip((total - 4 - tt) / 10.0, 0, 1)
    crackle = np.zeros(n)
    for _ in range(int(total * 14)):
        i = rng.integers(0, n - 1)
        crackle[i] = rng.uniform(-0.4, 0.4) * min(1.0, i / (SR * 20))
    crackle *= np.clip((total - 6 - tt) / 8.0, 0, 1)
    low = drone(total, [32.7, 34.6], rng, 0.3, wobble=0.4) * np.clip((total - 10 - tt) / 12.0, 0, 1)
    return fade(out * keep + hiss + lp(crackle, 4000) + low, 0.5, 3.0)


def main(args):
    save("music/four", music_four(9001), quality=4, peak=0.66)
    save("music/stay", music_stay(9002), quality=4, peak=0.7)
    save("music/next", music_next(9003), quality=4, peak=0.72)
    save("music/tomorrow", music_tomorrow(9004), quality=4, peak=0.66)
    save("music/left", music_left(9005), quality=4, peak=0.64)
    save("music/nothing", music_nothing(9006), quality=4, peak=0.7)


if __name__ == "__main__":
    main(sys.argv[1:])
