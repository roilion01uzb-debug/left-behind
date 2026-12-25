#!/usr/bin/env python3
"""0.9.8 sounds: the two that frame every haunting, so you learn them. Synthesised like the rest, no samples.

  haunt/hush     the air going out of the world: wind and insects are pulled away to nothing, one low tone is left
  haunt/let_go   the air coming back: a long soft breath of wind, a leaf or two, and it's just a night again

Usage: python3 tools/make_sounds_098.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from make_sounds import SR, bp, fade, lp, noise, reverb, save, t  # noqa: E402


def hush(seed):
    """What you'd hear if the night were sucked out through a door: it rises for a second and a half, stops dead, and
    what's left is a tone so low you feel it before you hear it."""
    rng = np.random.default_rng(seed)
    n = 5.0
    tt = t(n)
    cut = 1.6
    k = np.clip(tt / cut, 0, 1)
    pull = np.where(tt < cut, k ** 3, 0.0)
    air = bp(noise(n, rng), 300, 2600) * pull * 0.5 + bp(noise(n, rng), 3500, 9000) * pull ** 2 * 0.2
    # Crickets, thinning out until the last one stops in the middle of itself.
    chirp = np.sin(2 * np.pi * 4300 * tt) * (np.sin(2 * np.pi * 31 * tt) > 0.2) * (np.sin(2 * np.pi * 2.3 * tt) > 0.4)
    chirp = bp(chirp * np.where(tt < cut - 0.12, 0.06 * (1 - k * 0.6), 0.0), 3600, 5200)
    # The stop: a soft pressure in the ears.
    thud = np.sin(2 * np.pi * np.cumsum(58 - 18 * np.clip((tt - cut) * 3, 0, 1)) / SR) * np.where(tt >= cut, np.exp(-(tt - cut) * 3.0), 0) * 0.7
    after = np.clip((tt - cut) / 0.5, 0, 1) * np.clip((n - tt) / 1.4, 0, 1)
    low = (np.sin(2 * np.pi * 41.2 * tt) * 0.5 + np.sin(2 * np.pi * 41.55 * tt) * 0.4 + np.sin(2 * np.pi * 82.6 * tt) * 0.08) * after * 0.5
    # A ringing you're not sure is there.
    ring = np.sin(2 * np.pi * 6100 * tt) * after * 0.006
    return fade(air + chirp + thud + low + ring, 0.05, 0.4)


def let_go(seed):
    rng = np.random.default_rng(seed)
    n = 4.0
    tt = t(n)
    swell = np.sin(np.pi * np.clip(tt / n, 0, 1) ** 0.6) ** 1.5
    wind = lp(noise(n, rng), 900) * swell * 0.6 + bp(noise(n, rng), 1500, 5000) * swell ** 2 * 0.12
    leaves = np.zeros(len(tt))
    for _ in range(60):
        i = int(rng.uniform(0.15, 0.8) * len(tt))
        length = int(SR * rng.uniform(0.003, 0.01))
        leaves[i:i + length] += (rng.standard_normal(length) * np.hanning(length) * rng.uniform(0.1, 0.5))[: len(tt) - i]
    tone = (np.sin(2 * np.pi * 220 * tt) + 0.6 * np.sin(2 * np.pi * 329.6 * tt)) * swell * 0.03
    return fade(reverb(wind + bp(leaves, 2000, 8000) * 0.6 + tone, seconds=1.4, mix=0.3, rng=rng)[: len(tt)], 0.2, 0.8)


def main(args):
    save("haunt/hush", hush(9801), peak=0.8)
    save("haunt/let_go", let_go(9802), peak=0.6)


if __name__ == "__main__":
    main(sys.argv[1:])
