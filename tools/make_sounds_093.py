#!/usr/bin/env python3
"""0.9.3 sounds: the presence in the trees, and the screen-edge shape. Synthesised like the rest, no samples.

  presence/drone      a low held drone that loops, for when something is near and you can't find it
  presence/twig_1..4  a dry twig snapping under a weight, somewhere behind you
  presence/rustle_1..3  a tree's leaves shaken hard, as if something went through it
  presence/pass_1..2  a rush of air past one side of your head

Usage: python3 tools/make_sounds_093.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from make_sounds import SR, bp, fade, hp, loopable, lp, noise, reverb, save, t  # noqa: E402


def drone(seed, seconds=24.0):
    """Two low tones a hair apart, so they beat slowly, a fifth under them, wind through branches far off, and a
    breath-like swell every few seconds. Loops without a seam."""
    rng = np.random.default_rng(seed)
    total = seconds + 2.0
    tt = t(total)
    out = np.zeros(len(tt))
    for f, a in ((55.0, 0.5), (55.35, 0.45), (36.7, 0.35), (82.4, 0.16), (110.2, 0.06)):
        drift = 1 + 0.003 * np.sin(2 * np.pi * rng.uniform(0.02, 0.05) * tt + rng.uniform(0, 6.28))
        phase = 2 * np.pi * np.cumsum(f * drift) / SR
        out += a * (np.sin(phase) + 0.25 * np.sin(2 * phase))
    swell = 0.65 + 0.35 * np.sin(2 * np.pi * (1 / 6.5) * tt) ** 2
    out *= swell
    wind = lp(noise(total, rng), 420) * 0.25 * (0.6 + 0.4 * np.sin(2 * np.pi * 0.07 * tt + 1.3))
    leaves = bp(noise(total, rng), 1800, 5200) * 0.025 * (0.5 + 0.5 * np.sin(2 * np.pi * 0.11 * tt) ** 4)
    whine = np.sin(2 * np.pi * 1318.5 * tt) * 0.006 * np.sin(2 * np.pi * 0.05 * tt) ** 8
    x = lp(out, 900) + wind + leaves + whine
    return loopable(x, 2.0)


def twig(seed):
    """A snap: a hard click, a woody crack ringing for a few hundredths of a second, sometimes a second smaller
    break right after, and the trees around it giving it back."""
    rng = np.random.default_rng(seed)
    n = 1.4
    out = np.zeros(int(SR * n))
    hits = [(0.05, 1.0)] + ([(0.05 + rng.uniform(0.06, 0.16), rng.uniform(0.35, 0.6))] if rng.random() < 0.7 else [])
    for at, gain in hits:
        length = int(SR * 0.09)
        tt = np.arange(length) / SR
        crack = bp(rng.standard_normal(length), rng.uniform(900, 1400), rng.uniform(3200, 5200)) * np.exp(-tt * rng.uniform(55, 80))
        click = hp(rng.standard_normal(length), 2500) * np.exp(-tt * 900) * 0.8
        body = np.sin(2 * np.pi * rng.uniform(380, 620) * tt) * np.exp(-tt * 70) * 0.35
        i = int(SR * at)
        out[i:i + length] += (crack + click + body) * gain
    # A few leaves stirred by it.
    stir = bp(noise(n, rng), 2500, 7000) * 0.05 * np.exp(-np.linspace(0, 5, int(SR * n)))
    return fade(reverb(out + stir, seconds=1.2, mix=0.32, rng=rng, tone=4500)[: int(SR * n)], 0.001, 0.3)


def rustle(seed):
    """Leaves shaken hard: lots of tiny dry ticks bunched into a burst that swells and dies, with the branches
    creaking low under it."""
    rng = np.random.default_rng(seed)
    n = 2.2
    count = int(SR * n)
    grains = np.zeros(count)
    env_at = np.linspace(0, 1, count)
    shape = np.clip(np.sin(np.pi * np.clip(env_at / 0.75, 0, 1)), 0, 1) ** 0.7
    for _ in range(900):
        i = int(rng.uniform(0, 0.8) * count)
        if rng.random() > shape[min(i, count - 1)]:
            continue
        length = int(SR * rng.uniform(0.002, 0.012))
        g = rng.standard_normal(length) * np.hanning(length) * rng.uniform(0.2, 1.0)
        end = min(count, i + length)
        grains[i:end] += g[: end - i]
    grains = bp(grains, 1600, 8000)
    hiss = bp(noise(n, rng), 1200, 6000) * 0.18 * shape
    creak_t = t(n)
    creak = np.sin(2 * np.pi * np.cumsum(140 + 30 * np.sin(2 * np.pi * 1.3 * creak_t)) / SR) * 0.05 * shape
    return fade(reverb(grains + hiss + lp(creak, 600), seconds=1.0, mix=0.25, rng=rng)[:count], 0.01, 0.4)


def pass_by(seed):
    """Something big moving fast just past your shoulder: air pushed through a filter that opens and closes."""
    rng = np.random.default_rng(seed)
    n = 1.1
    count = int(SR * n)
    src = noise(n, rng)
    out = np.zeros(count)
    step = int(SR * 0.02)
    for i in range(0, count - step, step):
        k = i / count
        centre = 300 + 2600 * np.sin(np.pi * k) ** 2
        part = bp(src[i:i + step * 3][:step * 3] if i + step * 3 <= count else src[i:], centre * 0.6, centre * 1.4)
        out[i:i + len(part)] += part[: count - i] * np.hanning(len(part))[: count - i] * 0.5
    env = np.sin(np.pi * np.linspace(0, 1, count)) ** 2
    low = lp(noise(n, rng), 160) * 0.6 * env
    return fade(out * env + low, 0.02, 0.2)


def main(args):
    save("presence/drone", drone(9301), quality=4, peak=0.7)
    for i in range(4):
        save(f"presence/twig_{i + 1}", twig(9310 + i), peak=0.9)
    for i in range(3):
        save(f"presence/rustle_{i + 1}", rustle(9320 + i), peak=0.8)
    for i in range(2):
        save(f"presence/pass_{i + 1}", pass_by(9330 + i), peak=0.75)


if __name__ == "__main__":
    main(sys.argv[1:])
