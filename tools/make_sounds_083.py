#!/usr/bin/env python3
"""0.8.3 sounds: the witnesses (a gift, being taken, being let go), Black Steve's hammer and the bridge supports, the
Cartographer's maps, the torn canvas, the locket, and two pieces: "Don't Close Your Eyes" (an encounter) and
"The Rose She Left" (after one of them is freed). Synthesised like the rest, no samples.

Usage: python3 tools/make_sounds_083.py [music]
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from make_sounds import (SR, bell, bp, creak, fade, hp, lp, music_box, noise, note, pad, place, reverb, save, t,  # noqa: E402
                         thump, heartbeat)
from make_sounds_082 import clacks, click, env, mix, rumble, voice  # noqa: E402


# ------------------------------------------------------------------ small pieces
def breath(seconds, rng, lo=500, hi=4500, inhale=False):
    n = int(SR * seconds)
    shape = np.linspace(0, 1, n) ** (1.6 if inhale else 0.4)
    shape = shape if inhale else shape[::-1]
    return bp(rng.standard_normal(n), lo, hi) * shape * np.hanning(n) ** 0.3


def tear(seconds, rng, lo=900, hi=7000, grains=220):
    """Paper or cloth giving way: many tiny clicks close together, getting denser."""
    out = np.zeros(int(SR * seconds))
    for i in range(grains):
        at = seconds * (i / grains) ** 0.8 + rng.uniform(-0.004, 0.004)
        place(out, click(rng, lo, hi, rng.uniform(0.004, 0.012), rng.uniform(300, 900)), max(0.0, min(at, seconds - 0.03)),
              rng.uniform(0.3, 1.0))
    return out + bp(noise(seconds, rng), lo, hi) * np.linspace(0.05, 0.2, int(SR * seconds))


def wood_crack(rng, gain=1.0):
    out = np.zeros(int(SR * 0.5))
    place(out, click(rng, 600, 5000, 0.03, 60), 0.0, gain)
    place(out, thump(0.35, 220, 90, 14, rng, 0.4), 0.0, gain * 0.6)
    return out


def metal(freq, seconds, rng, decay=5.0):
    tt = t(seconds)
    out = np.zeros_like(tt)
    for ratio, amp in ((1.0, 1.0), (2.32, 0.6), (3.87, 0.4), (5.2, 0.25), (7.1, 0.12)):
        out += amp * np.sin(2 * np.pi * freq * ratio * (1 + rng.uniform(-0.003, 0.003)) * tt) * np.exp(-decay * ratio ** 0.5 * tt)
    out[: int(SR * 0.002)] *= np.linspace(0, 1, int(SR * 0.002))
    return out


# ------------------------------------------------------------------ the witnesses
def gift(rng):
    """Something put in your hands: cloth, then two soft notes, a third apart."""
    out = np.zeros(int(SR * 2.2))
    place(out, bp(noise(0.25, rng), 1500, 6000) * np.hanning(int(SR * 0.25)), 0.0, 0.25)
    place(out, bell(note(3), 1.9, rng, 0.6), 0.15, 0.6)
    place(out, bell(note(7), 1.8, rng, 0.6), 0.32, 0.45)
    place(out, bell(note(15), 1.4, rng, 0.3), 0.5, 0.2)
    return fade(reverb(out, 1.8, 0.35, rng, tone=4500), 0.005, 0.6)


def possession_take(rng):
    """A breath drawn in backwards, a cluster closing, then nothing."""
    out = np.zeros(int(SR * 3.6))
    swell = breath(1.6, rng, 300, 3500)[::-1]
    swell = swell * np.linspace(0.2, 1.0, len(swell)) ** 2
    place(out, swell, 0.0, 0.8)
    tt = t(2.0)
    cluster = sum(np.sin(2 * np.pi * f * tt) for f in (196.0, 207.6, 277.2, 293.7)) * np.exp(-1.4 * tt) / 4
    place(out, cluster, 1.55, 0.7)
    place(out, thump(0.9, 90, 32, 4, rng, 0.2), 1.55, 1.0)
    place(out, hp(noise(0.06, rng), 4000) * np.exp(-t(0.06) * 60), 1.55, 0.4)
    return fade(reverb(out, 2.6, 0.4, rng, tone=3000), 0.2, 0.8)


def possession_freed(rng):
    """His hold breaks: a long breath out, and a bell that finally resolves upward."""
    out = np.zeros(int(SR * 4.0))
    place(out, breath(1.8, rng, 400, 3800), 0.0, 0.6)
    for i, s in enumerate((-2, 3, 7, 10, 15)):
        place(out, bell(note(s), 3.0, rng, 0.7), 0.35 + i * 0.16, 0.5 - i * 0.05)
    shimmer = bp(noise(3.0, rng), 6000, 11000) * np.linspace(0.12, 0, int(SR * 3.0))
    place(out, shimmer, 0.4, 0.4)
    return fade(reverb(out, 3.0, 0.45, rng, tone=6000), 0.02, 1.0)


def falter(rng):
    """Staggering: a gasp, a low groan that wobbles, knees on the ground."""
    out = np.zeros(int(SR * 2.0))
    place(out, breath(0.35, rng, 700, 5000, inhale=True), 0.0, 0.7)
    groan = voice(1.1, [150, 120, 135, 95], [(500, 1.0), (1000, 0.4), (2500, 0.1)], rng, rough=0.5, breath=0.4, vibrato=0.04)
    place(out, groan, 0.3, 0.6)
    place(out, thump(0.4, 120, 55, 12, rng, 0.5), 1.15, 0.9)
    place(out, thump(0.4, 110, 50, 12, rng, 0.5), 1.3, 0.7)
    return fade(reverb(out, 1.2, 0.2, rng), 0.005, 0.4)


def seen(rng):
    """Beast Boy, looked at: air through teeth, swelling."""
    n = 1.1
    hiss = bp(noise(n, rng), 3500, 9000) * np.linspace(0.2, 1.0, int(SR * n)) ** 1.5
    return fade(hiss * np.hanning(int(SR * n)) ** 0.2, 0.05, 0.15)


def caught(rng):
    """Caught looking: a snap of breath and feet scrambling away."""
    out = np.zeros(int(SR * 1.4))
    place(out, bp(noise(0.12, rng), 2500, 9000) * np.exp(-t(0.12) * 25), 0.0, 0.9)
    place(out, click(rng, 800, 4000, 0.03, 90), 0.02, 0.8)
    for i in range(7):
        k = int(SR * rng.uniform(0.04, 0.07))
        step = bp(rng.standard_normal(k), 200, 2200) * np.hanning(k)
        place(out, step, 0.12 + i * 0.09 + rng.uniform(-0.01, 0.01), 0.7 * (1 - i / 9))
    return fade(reverb(out, 0.8, 0.15, rng), 0.002, 0.2)


def push(rng):
    out = np.zeros(int(SR * 0.8))
    whoosh = bp(noise(0.35, rng), 300, 2500) * np.hanning(int(SR * 0.35))
    place(out, whoosh, 0.0, 0.6)
    place(out, thump(0.4, 140, 60, 14, rng, 0.6), 0.2, 1.0)
    place(out, voice(0.25, [180, 140], [(600, 1.0), (1300, 0.4)], rng, rough=0.3, breath=0.5), 0.15, 0.4)
    return fade(out, 0.005, 0.2)


def hammer_windup(rng):
    """The hammer dragged up off the planks: iron scraping wood, a grunt as it comes over his shoulder."""
    out = np.zeros(int(SR * 2.0))
    n = int(SR * 1.3)
    scrape = bp(rng.standard_normal(n), 400, 3000) * (0.5 + 0.5 * (np.random.default_rng(1).random(n) > 0.6))
    scrape *= np.linspace(0.3, 1.0, n) * np.hanning(n) ** 0.3
    place(out, lp(scrape, 2600), 0.0, 0.5)
    place(out, voice(0.7, [110, 145, 125], [(450, 1.0), (900, 0.45), (2400, 0.1)], rng, rough=0.6, breath=0.35), 1.1, 0.8)
    place(out, metal(320, 0.6, rng, 9), 1.25, 0.15)
    return fade(out, 0.05, 0.25)


def hammer_block(rng):
    """Iron on iron: a short ringing clang."""
    out = np.zeros(int(SR * 1.4))
    place(out, metal(rng.uniform(410, 470), 1.3, rng, 4.0), 0.0, 1.0)
    place(out, hp(noise(0.03, rng), 2500) * np.exp(-t(0.03) * 150), 0.0, 0.8)
    return fade(reverb(out, 1.0, 0.2, rng, tone=6000), 0.001, 0.3)


# ------------------------------------------------------------------ the bridge
def support_break(rng):
    """A beam splitting: cracks, splinters, a thud, a piece falling a long way."""
    out = np.zeros(int(SR * 3.2))
    place(out, wood_crack(rng, 1.0), 0.0)
    place(out, wood_crack(rng, 0.8), 0.07)
    place(out, clacks(0.9, 16, rng, 900, 5500, 0.6), 0.05)
    place(out, thump(0.6, 160, 50, 7, rng, 0.5), 0.12, 1.0)
    for i in range(3):
        place(out, click(rng, 400, 2500, 0.05, 40), 1.0 + i * 0.35 + rng.uniform(0, 0.1), 0.25 / (i + 1))
    return fade(reverb(out, 2.2, 0.3, rng, tone=3500), 0.001, 0.8)


def support_mend(rng):
    """Three hammer taps into a beam, then it takes the weight again."""
    out = np.zeros(int(SR * 2.4))
    for i in range(3):
        place(out, thump(0.25, 260, 140, 18, rng, 0.6), 0.05 + i * 0.32, 0.9)
        place(out, metal(560, 0.3, rng, 12), 0.05 + i * 0.32, 0.12)
    place(out, creak(int(rng.integers(0, 10_000)))[: int(SR * 1.2)], 1.1, 0.5)
    return fade(out, 0.002, 0.3)


def collapse(rng):
    """The deck going: every plank cracking at once, a roar, then pieces falling away into nothing."""
    seconds = 7.0
    out = np.zeros(int(SR * seconds))
    for i in range(14):
        place(out, wood_crack(rng, rng.uniform(0.5, 1.0)), rng.uniform(0.0, 1.8) * (i / 14) ** 0.5)
    place(out, clacks(2.5, 60, rng, 700, 5000, 0.7), 0.1)
    roar = rumble(4.5, rng, 180) * np.exp(-t(4.5) * 0.6) * 1.4
    place(out, roar, 0.2, 1.0)
    place(out, thump(1.5, 80, 30, 2.5, rng, 0.4), 0.3, 1.0)
    for i in range(10):
        at = 2.0 + i * 0.4 + rng.uniform(0, 0.2)
        place(out, lp(click(rng, 300, 2000, 0.05, 30), 2000 - i * 150), at, 0.5 * (1 - i / 11))
    return fade(reverb(out, 3.5, 0.45, rng, tone=2500), 0.001, 1.5)


# ------------------------------------------------------------------ maps, canvas, locket
def redrawn(rng):
    """Someone else's pen going over the map, fast: scratches, a page lifted and put down."""
    out = np.zeros(int(SR * 1.8))
    for i in range(14):
        k = int(SR * rng.uniform(0.04, 0.12))
        stroke = bp(rng.standard_normal(k), 2500, 8000) * np.hanning(k) * (0.6 + 0.4 * np.sin(np.linspace(0, rng.uniform(6, 14), k)))
        place(out, stroke, 0.05 + i * 0.075 + rng.uniform(-0.01, 0.01), rng.uniform(0.4, 0.9))
    for at, length in ((1.2, 0.2), (1.38, 0.25)):
        r = hp(rng.standard_normal(int(SR * length)), 2500) * np.hanning(int(SR * length))
        place(out, r, at, 0.6)
    return fade(out, 0.002, 0.15)


def canvas_mend(rng):
    """A strip pressed back into place: cloth settling, and the painting's chord, warm."""
    out = np.zeros(int(SR * 3.0))
    place(out, bp(noise(0.4, rng), 800, 5000) * np.hanning(int(SR * 0.4)), 0.0, 0.3)
    for i, s in enumerate((-9, -5, -2, 3)):
        place(out, bell(note(s), 2.6, rng, 0.5), 0.25 + i * 0.05, 0.4)
    place(out, pad(2.6, [110.0, 164.8, 220.0], rng, 0.5), 0.2, 1.0)
    return fade(reverb(out, 2.2, 0.35, rng, tone=4000), 0.01, 0.9)


def canvas_tear(rng):
    """Far away, someone's face torn out of a painting."""
    out = np.zeros(int(SR * 2.4))
    place(out, tear(0.9, rng, 1200, 7000), 0.0, 0.8)
    tt = t(1.8)
    low = np.sin(2 * np.pi * 73.4 * tt) * np.exp(-1.5 * tt) + 0.5 * np.sin(2 * np.pi * 77.8 * tt) * np.exp(-1.5 * tt)
    place(out, low, 0.6, 0.6)
    return fade(reverb(out, 2.5, 0.45, rng, tone=3000), 0.005, 0.8)


def locket_open(rng):
    """A small hinge, then the first three notes of the theme on the smallest music box there is."""
    out = np.zeros(int(SR * 2.6))
    place(out, click(rng, 2500, 9000, 0.008, 600), 0.0, 0.8)
    place(out, click(rng, 2000, 8000, 0.008, 700), 0.05, 0.5)
    for i, s in enumerate((15, 19, 22)):
        place(out, bell(note(s), 1.6, rng, 1.2), 0.3 + i * 0.32, 0.45)
    return fade(reverb(out, 1.4, 0.25, rng, tone=6000), 0.001, 0.6)


# ------------------------------------------------------------------ music
def music_possession(seed):
    """Don't Close Your Eyes: the home tune bent a tritone, a heartbeat under it that won't slow down."""
    rng = np.random.default_rng(seed)
    melody = [(3, 1), (2, 1), (3, 1), (9, 3), (None, 1), (8, 1), (3, 1), (2, 4), (None, 2),
              (3, 1), (2, 1), (3, 1), (10, 3), (None, 1), (9, 1), (8, 1), (3, 4), (None, 2),
              (15, 2), (14, 1), (9, 2), (8, 1), (3, 3), (None, 1), (2, 1), (-3, 1), (2, 1), (3, 5), (None, 3)] * 2
    bass = [-21, -21, -15, -15, -21, -21, -16, -16, -21, -15, -16, -15, -21, -21] * 2
    box = music_box(seed, melody, bass, 84, wow=38, flutter=4.5, harmony=-6, drop_every=11, lowpass=5200, hiss=0.008,
                    crackles=6, gain=0.75, bass_gain=0.45, space=3.5)
    n = len(box) / SR
    beats = np.zeros(int(SR * n))
    at, gap = 0.4, 0.86
    while at < n - 1.5:
        place(beats, heartbeat(), at, 0.5)
        at += gap
        gap = max(0.6, gap - 0.004)
    drone = pad(n, [69.3, 98.0, 103.8], rng, 0.2)
    high = sum(np.sin(2 * np.pi * f * t(n)) for f in (1661.2, 1674.0)) * 0.012 * (0.5 + 0.5 * np.sin(2 * np.pi * 0.05 * t(n)))
    return fade(mix(box, beats, drone, high), 1.0, 4.0)


def music_rose(seed):
    """The Rose She Left: the garden tune slow and close, in a major key for once, nothing wrong with the tape."""
    rng = np.random.default_rng(seed)
    melody = [(0, 2), (4, 1), (7, 2), (9, 1), (7, 3), (None, 1), (5, 1), (4, 1), (2, 1), (4, 4), (None, 2),
              (0, 2), (4, 1), (7, 2), (12, 1), (11, 3), (None, 1), (9, 1), (7, 1), (5, 1), (7, 4), (None, 2),
              (9, 2), (7, 1), (4, 2), (5, 1), (7, 3), (None, 1), (4, 1), (2, 1), (-1, 1), (0, 6), (None, 4)] * 2
    bass = [-24, -24, -19, -19, -20, -20, -17, -17, -24, -24, -19, -19, -22, -24] * 2
    box = music_box(seed, melody, bass, 58, wow=8, flutter=1.0, harmony=-8, double=12, lowpass=7600, hiss=0.003, crackles=1,
                    gain=0.7, bass_gain=0.38, space=4.5)
    n = len(box) / SR
    return fade(mix(box, pad(n, [65.4, 98.0, 130.8, 164.8], rng, 0.14)), 0.4, 5.0)


def music():
    save("music/possession", music_possession(8311), quality=4, peak=0.72)
    save("music/rose", music_rose(8321), quality=4, peak=0.68)


def main(args):
    if args == ["music"]:
        music()
        return
    rng = np.random.default_rng(830)
    save("witness/gift", gift(rng), peak=0.7)
    save("witness/possession_take", possession_take(rng), peak=0.9)
    save("witness/possession_freed", possession_freed(rng), peak=0.8)
    for i in range(1, 3):
        save(f"witness/falter_{i}", falter(rng), peak=0.8)
    save("witness/seen", seen(rng), peak=0.6)
    save("witness/caught", caught(rng), peak=0.85)
    for i in range(1, 3):
        save(f"witness/push_{i}", push(rng), peak=0.8)
    save("witness/hammer_windup", hammer_windup(rng), peak=0.85)
    for i in range(1, 3):
        save(f"witness/hammer_block_{i}", hammer_block(rng), peak=0.75)
    for i in range(1, 3):
        save(f"block/bridge_support/break_{i}", support_break(rng), peak=0.95)
    save("block/bridge_support/mend", support_mend(rng), peak=0.75)
    for i in range(1, 4):
        save(f"block/bridge_support/creak_{i}", creak(8330 + i), peak=0.7)
    save("block/bridge_support/collapse", collapse(rng), quality=4, peak=0.95)
    for i in range(1, 3):
        save(f"block/old_map/redrawn_{i}", redrawn(rng), peak=0.6)
    save("block/torn_canvas/mend", canvas_mend(rng), peak=0.7)
    save("block/torn_canvas/tear", canvas_tear(rng), peak=0.8)
    save("item/locket_open", locket_open(rng), peak=0.65)
    music()


if __name__ == "__main__":
    main(sys.argv[1:])
