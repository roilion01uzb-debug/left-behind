#!/usr/bin/env python3
"""Dread's sounds and screen textures. Everything is synthesised here (no samples), so it can be remade and tuned.

  sounds/stare_drone      the daunting swell under the stare (stereo, in your head)
  sounds/stare_screech    his screech: metallic FM shriek, a torn throat, a scream's vowels, bending down
  sounds/stare_cut        the cut to black: a sub thump, then ringing ears
  sounds/heartbeat        two beats, felt more than heard
  sounds/bolt_crack       lightning right beside you: the snap, the ripping, the rolling boom (mono, placed)
  sounds/presence_breath  something breathing slowly in the dark (mono, placed)
  sounds/presence_hum     a low held hum that loops (mono, placed)
  sounds/frames_glitch    the picture skipping: a chopped digital stutter
  sounds/vanish           air pulled backwards into nothing (mono, placed)
  textures/gui/vignette.png, grain_0..3.png

Usage: python3 dread/tools/make_assets.py
"""
import os
import subprocess
import tempfile
import wave

import numpy as np
from PIL import Image
from scipy.signal import butter, fftconvolve, sosfilt

SR = 44100
HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'src', 'client', 'resources', 'assets', 'dread')
rng = np.random.default_rng(1666)


def t(sec):
    return np.arange(int(SR * sec)) / SR


def noise(sec, r=rng):
    return r.standard_normal(int(SR * sec))


def lp(x, f, order=4):
    return sosfilt(butter(order, f, 'low', fs=SR, output='sos'), x)


def hp(x, f, order=4):
    return sosfilt(butter(order, f, 'high', fs=SR, output='sos'), x)


def bp(x, lo, hi, order=3):
    return sosfilt(butter(order, [lo, hi], 'band', fs=SR, output='sos'), x)


def env(n, points):
    """Piecewise-linear envelope through (time, level) points."""
    tt = np.arange(n) / SR
    ts, vs = zip(*points)
    return np.interp(tt, ts, vs)


def reverb(x, seconds=2.0, mix=0.3, tone=5000, r=rng, pre=0.012):
    n = int(SR * seconds)
    tail = r.standard_normal(n) * np.exp(-np.linspace(0, 7, n))
    tail = lp(tail, tone, 2)
    tail[: int(SR * pre)] = 0
    tail /= np.sqrt(np.sum(tail ** 2)) + 1e-9
    wet = fftconvolve(x, tail)
    wet = np.concatenate([wet, np.zeros(max(0, len(x) + n - len(wet)))])[: len(x) + n]
    dry = np.concatenate([x, np.zeros(n)])
    return dry * (1 - mix) + wet * mix * 3.0


def fade(x, a=0.005, b=0.05):
    x = x.copy()
    na, nb = int(SR * a), int(SR * b)
    if na:
        x[:na] *= np.linspace(0, 1, na)
    if nb:
        x[-nb:] *= np.linspace(1, 0, nb)
    return x


def norm(x, peak=0.89):
    m = np.max(np.abs(x)) + 1e-9
    return x / m * peak


def save(name, x, stereo=False):
    path = os.path.join(ASSETS, 'sounds', name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = np.asarray(x)
    if stereo and data.ndim == 1:
        data = np.stack([data, data], axis=1)
    ch = 2 if data.ndim == 2 else 1
    pcm = (np.clip(data, -1, 1) * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(ch)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm.tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '5', path], check=True)
    os.remove(tmp)
    print('wrote', name, f'{len(data) / SR:.2f}s', 'stereo' if ch == 2 else 'mono')


def widen(x, ms=11, r=rng):
    """Mono to a wide stereo image: decorrelated copies a few milliseconds apart."""
    d = int(SR * ms / 1000)
    left = x + 0.25 * np.concatenate([np.zeros(d), x[:-d]])
    right = x + 0.25 * np.concatenate([np.zeros(d * 2), x[:-d * 2]])
    return np.stack([left, right], axis=1)


# --- the stare --------------------------------------------------------------------------------------------------

def stare_drone():
    """Builds hard over the first second (the lock), then holds: a sub falling away under you, a dissonant low
    cluster opening up through a filter, a growling saw throbbing at 7 Hz, and metal ringing far inside it."""
    sec = 7.0
    tt = t(sec)
    n = len(tt)
    sub_f = 40 - 10 * np.clip(tt / 5.0, 0, 1)
    sub = np.sin(2 * np.pi * np.cumsum(sub_f) / SR) * env(n, [(0, 0), (0.9, 0.9), (5.5, 0.8), (7, 0)])
    cluster = np.zeros(n)
    for f, a in ((55.0, 1.0), (58.27, 0.8), (82.41, 0.6), (87.31, 0.5), (110.0, 0.35), (116.54, 0.3)):
        ph = 2 * np.pi * np.cumsum(f * (1 + 0.004 * np.sin(2 * np.pi * rng.uniform(0.1, 0.3) * tt))) / SR
        saw = 2 * ((ph / (2 * np.pi)) % 1.0) - 1
        cluster += a * saw
    # The filter opens with the swell, so it brightens and grows teeth as it builds.
    out = np.zeros(n)
    blocks = 64
    edges = np.linspace(0, n, blocks + 1).astype(int)
    for i in range(blocks):
        a, b = edges[i], edges[i + 1]
        mid = (a + b) / 2 / SR
        cutoff = 160 + 1700 * min(1.0, mid / 1.1) * (1 - 0.4 * max(0.0, (mid - 4.5) / 2.5))
        seg = lp(cluster[max(0, a - 2048):b], cutoff, 2)
        out[a:b] = seg[-(b - a):]
    out *= env(n, [(0, 0), (1.0, 0.7), (1.3, 0.55), (5.0, 0.5), (7, 0)])
    growl = np.tanh(3 * np.sin(2 * np.pi * np.cumsum(np.full(n, 41.2)) / SR)) * (0.5 + 0.5 * np.sin(2 * np.pi * 7.0 * tt)) ** 2
    growl = lp(growl, 600) * env(n, [(0, 0), (0.6, 0.0), (1.1, 0.5), (5, 0.4), (7, 0)])
    swell = bp(noise(sec), 300, 4000) * env(n, [(0, 0), (0.95, 0.5), (1.02, 0.0), (7, 0)]) ** 2
    metal = sum(np.sin(2 * np.pi * f * tt + rng.uniform(0, 6)) * a for f, a in ((211.0, 0.3), (347.4, 0.25), (529.3, 0.2), (893.1, 0.1)))
    metal *= env(n, [(0, 0), (1.0, 0.0), (3.0, 0.3), (6.0, 0.2), (7, 0)]) * (0.6 + 0.4 * np.sin(2 * np.pi * 0.7 * tt))
    x = 0.9 * sub + 0.55 * out + 0.4 * growl + 0.6 * swell + 0.15 * metal
    x = reverb(x, 2.5, 0.25, 3000)[: n]
    return widen(norm(fade(x, 0.01, 0.6)))


def stare_screech():
    """A shriek that tears: an FM metal scream falling from a high pitch, a distorted throat under it, breathy
    noise shaped into a scream's vowels, and an irregular shake in the pitch."""
    sec = 3.0
    tt = t(sec)
    n = len(tt)
    jitter = lp(noise(sec), 12) * 0.035 + 0.012 * np.sin(2 * np.pi * 9.3 * tt)
    pitch = (1900 * np.exp(-tt * 0.32) + 500) * (1 + jitter)
    ph = 2 * np.pi * np.cumsum(pitch) / SR
    mod = np.sin(ph * 1.414) * (5.5 + 2.5 * np.sin(2 * np.pi * 0.8 * tt))
    fm = np.sin(ph + mod)
    throat_ph = 2 * np.pi * np.cumsum(pitch * 0.125) / SR
    throat = np.tanh(6 * (2 * ((throat_ph / (2 * np.pi)) % 1.0) - 1))
    throat = bp(throat, 200, 3500)
    # A scream's vowels: "eee" opening to "aaah", as formant bands sweeping down.
    breath = noise(sec)
    f1 = np.interp(tt, [0, 0.4, 3], [700, 950, 820])
    f2 = np.interp(tt, [0, 0.4, 3], [2600, 1500, 1250])
    vowel = np.zeros(n)
    edges = np.linspace(0, n, 48 + 1).astype(int)
    for i in range(48):
        a, b = edges[i], edges[i + 1]
        m = (a + b) // 2
        seg = breath[max(0, a - 1024):b]
        v = bp(seg, f1[m] * 0.8, f1[m] * 1.25, 2) + 0.7 * bp(seg, f2[m] * 0.85, f2[m] * 1.18, 2) + 0.3 * bp(seg, 3200, 4200, 2)
        vowel[a:b] = v[-(b - a):]
    shape = env(n, [(0, 0), (0.03, 1.0), (0.25, 0.85), (1.8, 0.75), (3.0, 0)])
    x = (0.55 * fm + 0.35 * throat + 0.9 * vowel / (np.std(vowel) * 4 + 1e-9)) * shape
    x = np.tanh(2.2 * x)  # torn: driven into distortion
    x = hp(x, 140)
    x = reverb(x, 2.2, 0.3, 6000)[: n]
    return widen(norm(fade(x, 0.002, 0.5)), ms=7)


def stare_cut():
    sec = 3.0
    tt = t(sec)
    n = len(tt)
    f = 52 * np.exp(-tt * 2.0) + 26
    thump = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-tt * 3.2)
    click = hp(noise(0.02), 1500) * np.exp(-np.arange(int(SR * 0.02)) / SR * 300)
    click = np.concatenate([click, np.zeros(n - len(click))]) * 0.4
    ring = np.sin(2 * np.pi * 3760 * tt) * 0.06 * env(n, [(0, 0), (0.25, 1), (3.0, 0)])
    rumble = lp(noise(sec), 90) * np.exp(-tt * 2.5) * 0.8
    x = thump + click + ring + rumble
    return widen(norm(fade(x, 0.001, 0.3)), ms=3)


def heartbeat():
    sec = 1.2
    n = int(SR * sec)
    x = np.zeros(n)
    for at, gain in ((0.02, 1.0), (0.3, 0.7)):
        m = int(SR * 0.22)
        tt = np.arange(m) / SR
        beat = np.sin(2 * np.pi * (60 * np.exp(-tt * 8) + 38) * tt) * np.exp(-tt * 22)
        beat += lp(rng.standard_normal(m), 120) * np.exp(-tt * 30) * 0.6
        i = int(SR * at)
        x[i:i + m] += beat * gain
    return widen(norm(lp(x, 220)), ms=2)


# --- lightning ----------------------------------------------------------------------------------------------------

def bolt_crack():
    """Close lightning: a snap like the air splitting, a ripping crackle a quarter-second long, then the boom,
    which rolls in lumps as the sound comes back from the length of the channel."""
    sec = 4.5
    tt = t(sec)
    n = len(tt)
    x = np.zeros(n)
    snap_n = int(SR * 0.006)
    x[:snap_n] += rng.standard_normal(snap_n) * 1.6
    rip_n = int(SR * 0.3)
    grains = np.zeros(rip_n)
    for _ in range(500):
        i = int(rng.uniform(0, 1) ** 1.6 * rip_n)
        m = int(SR * rng.uniform(0.0005, 0.004))
        if i + m < rip_n:
            grains[i:i + m] += rng.standard_normal(m) * rng.uniform(0.3, 1.0)
    grains = hp(grains, 900) * np.exp(-np.arange(rip_n) / SR * 8)
    x[:rip_n] += grains * 1.2
    lumps = np.ones(n)
    for _ in range(9):
        c = rng.uniform(0.15, 3.0)
        lumps += rng.uniform(0.4, 1.3) * np.exp(-((tt - c) / rng.uniform(0.08, 0.3)) ** 2)
    boom = lp(noise(sec), 160, 4) * 3.0 + lp(noise(sec), 450, 2) * 0.6
    boom *= lumps * env(n, [(0, 0), (0.04, 1.0), (1.0, 0.6), (4.5, 0)])
    sub = np.sin(2 * np.pi * np.cumsum(45 * np.exp(-tt * 0.8) + 25) / SR) * np.exp(-tt * 1.5) * 0.7
    x += boom * 0.8 + sub
    x = reverb(x, 3.0, 0.3, 2500)[: n]
    return norm(fade(x, 0.0005, 0.6))


# --- presence --------------------------------------------------------------------------------------------------

def presence_breath():
    sec = 3.2
    tt = t(sec)
    n = len(tt)
    air = noise(sec)
    inhale = bp(air, 700, 2600, 2) * env(n, [(0, 0), (0.9, 0.55), (1.15, 0), (3.2, 0)])
    exhale = bp(air, 300, 1400, 2) * env(n, [(0, 0), (1.35, 0), (1.5, 1.0), (2.6, 0.35), (3.1, 0)])
    growl = np.sin(2 * np.pi * 68 * tt + 2 * np.sin(2 * np.pi * 31 * tt)) * env(n, [(0, 0), (1.4, 0), (1.6, 0.25), (2.4, 0.1), (3.0, 0)])
    wet = np.sin(2 * np.pi * 2.0 * tt) ** 8 * bp(air, 2500, 6000, 2) * 0.15 * env(n, [(0, 0), (1.4, 0), (2.0, 1), (3.2, 0)])
    x = inhale * 0.8 + exhale + growl * 0.6 + wet
    x = reverb(x, 1.8, 0.35, 3500)[: n]
    return norm(fade(x, 0.05, 0.3), 0.7)


def presence_hum():
    sec = 12.0
    total = sec + 2.0
    tt = t(total)
    out = np.zeros(len(tt))
    for f, a in ((46.0, 0.6), (46.4, 0.5), (92.3, 0.25), (69.1, 0.2), (138.5, 0.06)):
        ph = 2 * np.pi * np.cumsum(f * (1 + 0.002 * np.sin(2 * np.pi * rng.uniform(0.03, 0.08) * tt))) / SR
        out += a * np.sin(ph)
    air = lp(noise(total), 300) * 0.35 * (0.7 + 0.3 * np.sin(2 * np.pi * 0.09 * tt))
    whine = np.sin(2 * np.pi * 1975 * tt) * 0.004 * np.sin(2 * np.pi * 0.05 * tt) ** 6
    x = out + air + whine
    # Crossfade the tail into the head so it loops without a seam.
    k = int(SR * 2.0)
    body = x[:len(x) - k].copy()
    ramp = np.linspace(0, 1, k)
    body[:k] = body[:k] * ramp + x[len(x) - k:] * (1 - ramp)
    return norm(body, 0.75)


def frames_glitch():
    sec = 0.5
    n = int(SR * sec)
    x = np.zeros(n)
    i = 0
    while i < n:
        m = int(SR * rng.uniform(0.012, 0.05))
        kind = rng.integers(0, 3)
        tt = np.arange(m) / SR
        if kind == 0:
            seg = np.sign(np.sin(2 * np.pi * rng.choice([110, 220, 440, 880, 1760]) * tt)) * 0.5
        elif kind == 1:
            seg = rng.standard_normal(m) * 0.6
        else:
            seg = np.zeros(m)
        x[i:i + m] = seg[: max(0, min(m, n - i))]
        i += m
    x = np.round(x * 8) / 8  # crushed
    x *= env(n, [(0, 1), (0.4, 0.8), (0.5, 0)])
    return widen(norm(bp(x, 200, 7000), 0.6), ms=4)


def vanish():
    sec = 1.3
    tt = t(sec)
    n = len(tt)
    air = noise(sec)
    out = np.zeros(n)
    edges = np.linspace(0, n, 40 + 1).astype(int)
    for i in range(40):
        a, b = edges[i], edges[i + 1]
        f = 300 + 4200 * ((a + b) / 2 / n) ** 2
        seg = bp(air[max(0, a - 1024):b], f * 0.7, min(f * 1.5, 18000), 2)
        out[a:b] = seg[-(b - a):]
    out *= env(n, [(0, 0), (1.15, 1.0), (1.2, 0)]) ** 2
    drop = np.sin(2 * np.pi * np.cumsum(90 * np.exp(-np.maximum(tt - 1.15, 0) * 6)) / SR) * env(n, [(0, 0), (1.15, 0), (1.17, 0.8), (1.3, 0)])
    x = out + drop
    return norm(fade(x, 0.01, 0.01), 0.7)


# --- textures -----------------------------------------------------------------------------------------------------

def textures():
    gui = os.path.join(ASSETS, 'textures', 'gui')
    os.makedirs(gui, exist_ok=True)
    w, h = 512, 288
    yy, xx = np.mgrid[0:h, 0:w]
    dx = (xx - w / 2) / (w / 2)
    dy = (yy - h / 2) / (h / 2)
    r = np.sqrt(dx ** 2 * 0.85 + dy ** 2)
    a = np.clip((r - 0.45) / 0.85, 0, 1) ** 1.6
    img = np.zeros((h, w, 4), np.uint8)
    img[..., 3] = (a * 255).astype(np.uint8)
    Image.fromarray(img, 'RGBA').save(os.path.join(gui, 'vignette.png'))
    for i in range(4):
        r2 = np.random.default_rng(100 + i)
        v = r2.random((128, 128))
        img = np.zeros((128, 128, 4), np.uint8)
        light = v > 0.5
        img[..., 0:3] = np.where(light[..., None], 255, 0)
        img[..., 3] = (np.abs(v - 0.5) * 2 * 150).astype(np.uint8)
        Image.fromarray(img, 'RGBA').save(os.path.join(gui, f'grain_{i}.png'))
    g = 128
    yy, xx = np.mgrid[0:g, 0:g]
    rr = np.sqrt(((xx - g / 2 + 0.5) / (g / 2)) ** 2 + ((yy - g / 2 + 0.5) / (g / 2)) ** 2)
    glow = np.zeros((g, g, 4), np.uint8)
    glow[..., 0:3] = 255
    glow[..., 3] = (np.clip(1 - rr, 0, 1) ** 2.2 * 255).astype(np.uint8)
    Image.fromarray(glow, 'RGBA').save(os.path.join(gui, 'glow.png'))
    print('wrote textures')


if __name__ == '__main__':
    save('stare_drone', stare_drone(), stereo=True)
    save('stare_screech', stare_screech(), stereo=True)
    save('stare_cut', stare_cut(), stereo=True)
    save('heartbeat', heartbeat(), stereo=True)
    save('bolt_crack', bolt_crack())
    save('presence_breath', presence_breath())
    save('presence_hum', presence_hum())
    save('frames_glitch', frames_glitch(), stereo=True)
    save('vanish', vanish())
    textures()
