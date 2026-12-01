#!/usr/bin/env python3
"""0.8.4 sounds: "After the Crossing", the piece for Steve by the water after a bad crossing ("You came back").
Synthesised like the rest, no samples.

Usage: python3 tools/make_sounds_084.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from make_sounds import SR, bp, fade, lp, music_box, noise, pad, save, t  # noqa: E402
from make_sounds_082 import mix  # noqa: E402


def water(n, rng):
    """Small waves at the edge of a lake: filtered noise that swells and falls back, never the same twice."""
    base = lp(noise(n, rng), 900) * 0.05
    out = np.zeros_like(base)
    at = 0.0
    while at < n:
        length = rng.uniform(2.2, 4.4)
        start = int(at * SR)
        end = min(len(out), start + int(length * SR))
        k = np.linspace(0, np.pi, end - start)
        out[start:end] += base[start:end] * np.sin(k) ** 2 * rng.uniform(0.6, 1.0)
        at += length * rng.uniform(0.55, 0.8)
    lap = bp(noise(n, rng), 1800, 4200) * 0.006 * (0.5 + 0.5 * np.sin(2 * np.pi * 0.21 * t(n)) ** 8)
    return out + lap


def music_after(seed):
    """After the Crossing: the home tune, very slow, minor and unsure, until the last phrase finds the major chord."""
    rng = np.random.default_rng(seed)
    melody = [(0, 3), (3, 1), (7, 3), (None, 1), (5, 2), (3, 1), (2, 4), (None, 3),
              (0, 3), (3, 1), (8, 3), (None, 1), (7, 2), (5, 1), (3, 5), (None, 3),
              (-2, 2), (0, 1), (3, 2), (2, 1), (0, 3), (None, 2), (-5, 2), (-2, 1), (0, 6), (None, 4),
              (0, 3), (4, 1), (7, 3), (None, 1), (9, 2), (7, 1), (4, 2), (2, 1), (0, 8), (None, 6)]
    bass = [-24, -24, -27, -27, -20, -20, -22, -22, -26, -24, -27, -29, -24, -24, -20, -24]
    box = music_box(seed, melody, bass, 50, wow=14, flutter=1.6, harmony=-9, double=12, lowpass=6400, hiss=0.004, crackles=2,
                    gain=0.66, bass_gain=0.34, space=5.0)
    n = len(box) / SR
    swell = pad(n, [65.4, 77.8, 98.0, 130.8], rng, 0.12)
    return fade(mix(box, swell, water(n, rng)), 2.5, 7.0)


def main(args):
    save("music/after", music_after(8411), quality=4, peak=0.66)


if __name__ == "__main__":
    main(sys.argv[1:])
