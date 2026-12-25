#!/usr/bin/env python3
"""Dread's sounds, mixed from real recordings. Nothing in here is calculated: no oscillators, no generated noise.

The recordings are CC0 (public domain) clips from Freesound, as collected in the FSD50K dataset, plus Herobrine's
whispered phrases (dread/tools/whispers/*.wav, a voice made for him, nobody's real voice). All the script does to them
is what a tape machine and a room can do: cut, slow down, play backwards, layer, filter, and place in a real stairwell
(the reverb is the recorded echo of a door slamming in one).

  python3 dread/tools/make_sounds.py                 everything
  python3 dread/tools/make_sounds.py screech bolt    only the sounds whose names contain these words

Clips are downloaded once into ~/.cache/dread-clips. Needs numpy, scipy, soundfile and ffmpeg.
Who recorded what: dread/CREDITS.md (written by this script).
"""
import csv
import json
import os
import subprocess
import sys
import tempfile
import urllib.request
from fractions import Fraction

import numpy as np
import soundfile as sf
from scipy.ndimage import uniform_filter1d
from scipy.signal import butter, fftconvolve, resample_poly, sosfiltfilt

SR = 44100
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..', '..')
DREAD = os.path.join(HERE, '..', 'src', 'client', 'resources', 'assets', 'dread', 'sounds')
MOD = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'leftbehind', 'sounds')
WHISPERS = os.path.join(HERE, 'whispers')
CACHE = os.environ.get('DREAD_CLIPS', os.path.expanduser('~/.cache/dread-clips'))
HUB = 'https://huggingface.co/datasets/Fhrozen/FSD50k/resolve/main/'
USED = set()
rng = np.random.default_rng(1666)
_info = {}


def info():
    if not _info:
        os.makedirs(CACHE, exist_ok=True)
        for split in ('dev', 'eval'):
            path = os.path.join(CACHE, split + '.json')
            if not os.path.exists(path):
                urllib.request.urlretrieve(HUB + f'metadata/{split}_clips_info_FSD50K.json', path)
            for k, v in json.load(open(path)).items():
                v['split'] = split
                _info[k] = v
    return _info


# ---- tape and scissors -----------------------------------------------------------------------------------------

def at_speed(x, rate):
    """To our sample rate, from a recording played at this rate."""
    f = Fraction(SR / rate).limit_denominator(160)
    return resample_poly(x, f.numerator, f.denominator, axis=0)


def clip(cid, start=0.0, length=None, speed=1.0, peak=1.0, rev=False, stereo=False):
    """A piece of a recording. speed 0.5 is half speed and an octave down, as on tape."""
    cid = str(cid)
    v = info()[cid]
    assert 'publicdomain/zero' in v['license'], (cid, v['license'])
    USED.add(cid)
    path = os.path.join(CACHE, cid + '.wav')
    if not os.path.exists(path):
        urllib.request.urlretrieve(HUB + f"clips/{v['split']}/{cid}.wav", path)
    x, sr = sf.read(path, always_2d=True)
    x = x[int(start * sr): None if length is None else int((start + length) * sr)]
    x = x if stereo else x.mean(1, keepdims=True)
    x = x - x.mean(0)
    x = at_speed(x, sr * speed)
    if rev:
        x = x[::-1]
    x = fade(x / (np.abs(x).max() + 1e-9) * peak, 0.004, 0.03)  # no clicks where the tape was cut
    return x if stereo else x[:, 0]


def said(name, speed=1.0, peak=1.0):
    x, sr = sf.read(os.path.join(WHISPERS, name + '.wav'))
    x = at_speed(x, sr * speed)
    x = hp(x, 90)
    return x / (np.abs(x).max() + 1e-9) * peak


def _filt(x, f, kind, order=2):
    return sosfiltfilt(butter(order, f, kind, fs=SR, output='sos'), x, axis=0)


def lp(x, f):
    return _filt(x, f, 'low')


def hp(x, f):
    return _filt(x, f, 'high')


def fade(x, a=0.01, b=0.1):
    x = x.copy()
    na, nb = min(int(SR * a), len(x)), min(int(SR * b), len(x))
    ra, rb = np.sin(np.linspace(0, np.pi / 2, na)) ** 2, np.cos(np.linspace(0, np.pi / 2, nb)) ** 2
    if x.ndim == 2:
        ra, rb = ra[:, None], rb[:, None]
    if na:
        x[:na] *= ra
    if nb:
        x[-nb:] *= rb
    return x


def shape(x, points):
    """Volume by hand, as (second, level) points."""
    t, v = zip(*points)
    e = np.interp(np.arange(len(x)) / SR, t, v)
    return x * (e[:, None] if x.ndim == 2 else e)


def mix(seconds, *layers, stereo=False):
    """Layers are (sound, start second, level[, pan -1..1])."""
    n = int(seconds * SR)
    out = np.zeros((n, 2)) if stereo else np.zeros(n)
    for layer in layers:
        x, at, level = layer[:3]
        pan = layer[3] if len(layer) > 3 else 0.0
        i = int(at * SR)
        if i < 0:
            x, i = x[-i:], 0
        x = x[: max(0, n - i)]
        if stereo:
            if x.ndim == 1:
                a = (pan + 1) * np.pi / 4
                x = np.stack([x * np.cos(a), x * np.sin(a)], 1) * 1.414
            out[i:i + len(x)] += x * level
        else:
            if x.ndim == 2:
                x = x.mean(1)
            out[i:i + len(x)] += x * level
    return out


def wide(x, ms=14):
    """One microphone into two: the far side hears it a moment later and duller, like a wall giving it back."""
    d = int(SR * ms / 1000)
    late = np.concatenate([np.zeros(d), x[:-d]])
    return np.stack([x + 0.35 * lp(late, 2500), 0.8 * x + 0.5 * late], 1)


_room = {}


def room(x, wet=0.3, tail=1.6, dark=None):
    """The echo of a stairwell: a door was slammed in it and recorded, and that is what the sound is played through."""
    if 'ir' not in _room:
        s = clip(372901, stereo=False)
        i = int(np.argmax(np.abs(s)))
        ir = s[i: i + int(2.6 * SR)]
        k = int(0.008 * SR)
        ir[:k] *= np.linspace(0, 1, k)  # the slam itself is in there too: keep the echo, not the slam
        _room['ir'] = hp(ir, 120) / np.sqrt(np.sum(hp(ir, 120) ** 2))
    ir = fade(_room['ir'][: int(tail * SR)], 0.0, tail * 0.6)
    if dark:
        ir = lp(ir, dark)
    one = lambda c: np.concatenate([c, np.zeros(len(ir) - 1)]) * (1 - wet) + fftconvolve(c, ir) * wet * 1.6
    return np.stack([one(x[:, 0]), one(x[:, 1])], 1) if x.ndim == 2 else one(x)


def before(x, tail=0.9, level=0.5):
    """The echo arrives before the sound: the sound backwards through the room, and backwards again."""
    e = room(x[::-1], 1.0, tail)[::-1]
    e = e / (np.abs(e).max() + 1e-9) * np.abs(x).max()
    pad = len(e) - len(x)
    out = e * level
    out[pad:] += x
    return out


def loop(x, cross=2.0):
    """The end folded over the start, so it goes round without a seam."""
    k = int(cross * SR)
    body = x[: len(x) - k].copy()
    a = np.sin(np.linspace(0, np.pi / 2, k))
    b = np.cos(np.linspace(0, np.pi / 2, k))
    if x.ndim == 2:
        a, b = a[:, None], b[:, None]
    body[:k] = body[:k] * a + x[len(x) - k:] * b
    return body


def onset(cid, rel=0.3):
    """Where a recording's first loud moment is, in seconds."""
    x = np.abs(clip(cid))
    return max(0.0, float(np.argmax(x > rel)) / SR - 0.01)


def norm(x, peak=0.85, loud=None):
    """To a peak; and with loud, to at most that average level, so quiet things stay quiet."""
    x = x / (np.abs(x).max() + 1e-9) * peak
    if loud:
        n = int(0.4 * SR)
        m = x if x.ndim == 1 else x.mean(1)
        r = np.sqrt(uniform_filter1d(m ** 2, n, mode='constant').max())
        x = x * min(1.0, loud / (r + 1e-9))
    return x


def soft(x, drive=1.0):
    """A tape pushed a little too hard: rounds the peaks."""
    return np.tanh(x * drive) / np.tanh(drive)


def save(folder, name, x, q=5):
    path = os.path.join(folder, name + '.ogg')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav') as f:
        sf.write(f.name, np.clip(x, -1, 1), SR, subtype='PCM_16')
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', f.name, '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', str(q), path], check=True)
    print(f'{name:28s} {len(x) / SR:5.2f}s {"stereo" if x.ndim == 2 else "mono"}')


# ---- the recordings -------------------------------------------------------------------------------------------
# A grand piano with dry ice pressed on its strings: the metal shrinks and screams. It is his voice when he has no words.
ICE_NAILS, ICE_NAILS2, ICE_BANSHEE, ICE_RIP, ICE_NOWAY, ICE_BAT, ICE_DOOR = 10362, 10360, 10347, 10340, 10338, 10339, 10344
GONG_LONG, GONG_HARD, GONG_ROLL, GONG_LOW = 316642, 375532, 375546, 375557
SCRAPE = (375550, 375551, 375552)
BASS_BOWED = 47429
CELLO_LOW, CELLO_D, CELLO_F, CELLO_C, CELLO_HIGH = 372860, 372858, 372862, 372857, 372863
SCREAM, SCREAM2, SHRIEK = 104031, 104030, 433735
CLOTH = 396429
DOOR_BIG, DOOR_METAL, DOOR_WOOD, DOOR_DRAG = 406197, 48980, 367221, 213392
WIND_HOUSE, WIND_ROOM, WIND_WHISTLE, WIND_ALLEY = 182899, 182923, 422863, 45642


# ---- the death stare -------------------------------------------------------------------------------------------

def stare_drone():
    """The pull. A gong rolled and played backwards sucks the air out for a second, and then cellos hold two notes that
    don't belong together while a double bass is bowed under them at half speed."""
    pull = fade(clip(GONG_LONG, 0.0, 2.4, 0.9, rev=True), 0.6, 0.02)
    low = clip(CELLO_LOW, 0.2, 6.5, 0.5)
    d, f, c = clip(CELLO_D, 0.2, 6.5, 0.5), clip(CELLO_F, 0.2, 6.0, 0.53), clip(CELLO_C, 0.2, 7.0, 0.5)
    bass = clip(BASS_BOWED, 3.0, 8.0, 0.5)
    roll = clip(GONG_ROLL, 3.0, 10.0, 0.6)
    bed = fade(clip(ICE_DOOR, 1.9, 5.0, 0.45), 1.5, 2.0)
    x = mix(7.4, (pull, -1.35, 0.75), (shape(low, [(0, 0), (1.1, 0.9), (5.5, 1), (7.4, 0)]), 0.0, 0.6, -0.2),
            (shape(d, [(0, 0), (1.0, 0.7), (5.5, 1), (7.4, 0)]), 0.1, 0.42, -0.7), (shape(f, [(0, 0), (2.0, 0.3), (5.0, 1), (7.4, 0)]), 0.2, 0.42, 0.7),
            (shape(c, [(0, 0), (3.0, 0.1), (5.5, 1), (7.4, 0)]), 0.0, 0.25, 0.3), (shape(lp(bass, 500), [(0, 0), (1.0, 1), (6, 1), (7.4, 0)]), 0.0, 0.5),
            (shape(roll, [(0, 0), (1.0, 0.3), (5.0, 1), (7.4, 0)]), 0.0, 0.3), (bed, 1.2, 0.3, 0.4), stereo=True)
    save(DREAD, 'stare_drone', norm(fade(soft(x, 1.3), 0.02, 0.7)))


def stare_screech():
    """Frozen piano strings, a real scream slowed until it isn't a person any more, and the room it happens in."""
    recipes = [((ICE_NAILS, 0.0, 0.8), (ICE_BANSHEE, 0.05, 0.75), (SCREAM, 0.1, 0.62)),
               ((ICE_NAILS2, 0.0, 0.75), (ICE_RIP, 0.0, 0.6), (SCREAM2, 0.1, 0.6)),
               ((ICE_NOWAY, 0.0, 0.8), (ICE_BANSHEE, 0.2, 0.6), (SHRIEK, 0.5, 0.6))]
    for i, (a, b, c) in enumerate(recipes, 1):
        first = clip(a[0], onset(a[0]), 3.0, a[2])
        second = clip(b[0], onset(b[0]), 2.6, b[2])
        voice = clip(c[0], onset(c[0]), 2.2, c[2])
        x = mix(3.4, (first, 0.0, 0.9, -0.3), (second, b[1], 0.7, 0.4), (shape(voice, [(0, 0.6), (0.4, 1), (2.4, 0.5), (3.4, 0)]), c[1], 0.55),
                (clip(GONG_HARD, 0.05, 3.0, 0.8), 0.0, 0.3), stereo=True)
        x = room(hp(x, 110), 0.35, 2.0)[: int(4.2 * SR)]
        save(DREAD, f'stare_screech_{i}', norm(fade(soft(x, 1.6), 0.002, 1.2)))


def stare_cut():
    """A cell door, a gong hit once under it, and then nothing."""
    x = mix(3.6, (clip(DOOR_BIG, onset(DOOR_BIG), 2.0, 0.7), 0.0, 1.0), (clip(DOOR_METAL, onset(DOOR_METAL), 1.1, 0.55), 0.0, 0.8),
            (lp(clip(GONG_LOW, 0.0, 5.0, 0.5), 900), 0.0, 0.6), stereo=False)
    save(DREAD, 'stare_cut', norm(fade(wide(room(soft(x, 1.8), 0.35, 2.2)[: int(3.6 * SR)]), 0.001, 1.6)))


def stare_fail():
    """You looked away: the strings let go."""
    x = mix(3.0, (clip(ICE_BAT, 0.0, 2.6, 0.7), 0.0, 0.8), (clip(383664, 0.0, 4.0, 0.7), 0.0, 0.9), (clip(SCRAPE[2], 0.5, 4.0, 0.7), 0.1, 0.4))
    save(DREAD, 'stare_fail', norm(fade(wide(room(x, 0.35, 1.8)[: int(3.2 * SR)]), 0.002, 1.2), 0.75))


# ---- lightning ------------------------------------------------------------------------------------------------

def bolt():
    """Real strikes that landed next to somebody holding a recorder."""
    takes = [(186907, 1.0), (354023, 1.0), (243778, 1.0), (253953, 0.95), (2689, 1.0)]
    for i, (cid, speed) in enumerate(takes, 1):
        x = clip(cid)
        at = float(np.argmax(np.abs(x))) / SR
        from_ = max(0.0, at - 0.12)
        s = clip(cid, from_, 5.0, speed)
        crack = clip(cid, max(0.0, at - 0.02), 0.5, 1.35)
        x = mix(5.0, (s, 0.0, 1.0), (hp(crack, 900), 0.1, 0.35), (lp(clip(DOOR_METAL, onset(DOOR_METAL), 1.1, 0.4), 160), 0.11, 0.6))
        save(DREAD, f'bolt_crack_{i}', norm(fade(soft(x, 1.8), 0.002, 1.8), 0.92))


# ---- something is there ---------------------------------------------------------------------------------------

def presence_bed():
    """What an empty house sounds like when it isn't: wind finding its way in, slowed, over a bass string bowed very softly."""
    a, b = clip(WIND_HOUSE, 0.0, 9.5, 0.55), clip(WIND_ROOM, 0.0, 4.4, 0.4)
    c, d = clip(WIND_WHISTLE, 0.0, 7.9, 0.5), clip(WIND_ALLEY, 0.0, 11.0, 0.6)
    bass = lp(clip(BASS_BOWED, 10.0, 14.0, 0.5), 260)
    x = mix(20.0, (fade(a, 2, 3), 0.0, 0.5), (fade(b, 2, 3), 9.0, 0.5), (fade(lp(c, 1200), 3, 4), 4.0, 0.22), (fade(lp(d, 900), 3, 5), 2.0, 0.22),
            (fade(lp(clip(WIND_HOUSE, 2.0, 7.0, 0.6), 700), 2, 3), 9.5, 0.4), (fade(bass, 3, 4), 0.0, 0.22))
    save(DREAD, 'presence_bed', norm(loop(x, 3.0), 0.6, 0.12), 4)


def presence_breath():
    """Somebody breathing out, close by, in no hurry. Four real breaths, a little slowed."""
    takes = [(318090, 0.76, 1.6, 0.8), (273979, 3.15, 1.3, 0.75), (340984, 0.27, 0.7, 0.6), (273979, 1.35, 1.2, 0.8)]
    for i, (cid, start, length, speed) in enumerate(takes, 1):
        x = hp(clip(cid, start, length, speed), 120)
        x = room(fade(x, 0.12, 0.35), 0.18, 0.9, 3500)
        save(DREAD, f'presence_breath_{i}', norm(fade(x, 0.02, 0.5), 0.7, 0.16))


def presence_far():
    """Things that happen in the next room, or the next tunnel: a door that was shut, a chair, a string."""
    things = [(DOOR_WOOD, 0.0, 3.0, 0.8), (DOOR_DRAG, 0.0, 1.8, 0.6), (164494, 0.0, 2.6, 0.7), (104367, 0.4, 3.0, 0.55), (175410, 0.0, 1.4, 0.6),
              (ICE_DOOR, 1.9, 4.0, 0.6), (ICE_BAT, 0.0, 2.4, 0.5), (315935, 0.0, 2.4, 0.6), (386173, 0.0, 0.8, 0.6), (172407, 0.5, 3.0, 0.6)]
    for i, (cid, start, length, speed) in enumerate(things, 1):
        x = lp(clip(cid, start, length, speed), 1700)
        x = room(fade(x, 0.8 if cid == ICE_DOOR else 0.02, 0.3), 0.72, 2.4, 1800)
        save(DREAD, f'presence_far_{i}', norm(fade(x, 0.01, 1.2), 0.7, 0.14), 4)


def presence_near():
    """Things that happen right behind you: cloth, one step on stone, a joint that cracks, a hand along a wall."""
    things = [mix(1.2, (clip(396429, 0.2, 1.2, 0.8), 0.0, 0.6)), mix(1.0, (clip(422762, 0.02, 0.28, 0.75), 0.05, 1.0), (clip(14186, 0.4, 0.8, 0.8), 0.25, 0.3)),
              mix(1.4, (clip(160828, onset(160828), 0.7, 0.7), 0.0, 0.8)), mix(1.8, (clip(390858, 0.0, 1.6, 0.85), 0.0, 0.9)),
              mix(1.0, (clip(422756, 0.02, 0.4, 0.7), 0.05, 1.0)), mix(1.6, (clip(377536, 0.88, 0.42, 0.55), 0.0, 0.7))]
    for i, x in enumerate(things, 1):
        x = room(fade(hp(x, 80), 0.01, 0.2), 0.15, 0.8, 4000)
        save(DREAD, f'presence_near_{i}', norm(fade(x, 0.005, 0.5), 0.75, 0.16))


def murmur():
    """Several people whispering in another room, some of it backwards. There are no words to find in it."""
    takes = [(193811, 1.0, 5.5, 0.86, False), (193810, 6.0, 5.0, 0.8, True), (193808, 3.0, 5.5, 0.84, False), (143902, 1.0, 6.0, 0.88, True), (316797, 4.0, 6.0, 0.85, False)]
    other = [193812, 193809, 193811, 193810, 144904]
    for i, ((cid, start, length, speed, rev), two) in enumerate(zip(takes, other), 1):
        a = clip(cid, start, length, speed, rev=rev)
        b = clip(two, 1.0, length, speed * 0.9, rev=not rev)
        x = mix(length / speed, (a, 0.0, 0.8), (lp(b, 3500), 0.4, 0.4))
        x = room(hp(fade(x, 1.4, 2.0), 150), 0.4, 1.8, 4500)
        save(DREAD, f'murmur_{i}', norm(fade(x, 1.0, 1.8), 0.7, 0.11), 4)


def appear():
    """He is there / he is gone: a gust, a breath taken in, cloth."""
    for i, (gasp, whoosh) in enumerate(((394732, 60002), (318090, 60023), (340984, 60005)), 1):
        breath = clip(gasp, onset(gasp, 0.15), 1.3, 0.85, rev=True)
        x = mix(1.9, (fade(hp(breath, 200), 0.5, 0.06), 0.0, 0.6), (clip(WIND_ALLEY, 2.0 + i, 1.0, 0.8), 0.2, 0.3), (clip(whoosh, 0.0, 0.4, 0.42), 0.55, 0.7),
                (clip(CLOTH, 0.75, 0.6, 0.7), 0.5, 0.35))
        x = room(fade(x, 0.15, 0.4), 0.3, 1.4, 5000)
        save(DREAD, f'vanish_{i}', norm(fade(x, 0.02, 0.9), 0.7, 0.2))


def frames():
    """The picture slips: cloth dragged slowly past, a string touched. Short, and never the same twice."""
    for i, (tear, string) in enumerate(((0.7, ICE_DOOR), (0.95, 10357), (0.8, 10349)), 1):
        x = mix(0.9, (fade(clip(CLOTH, tear, 0.45, 0.55), 0.15, 0.4), 0.0, 0.5), (fade(clip(string, onset(string), 0.6, 0.55), 0.01, 0.4), 0.05, 0.35))
        save(DREAD, f'frames_{i}', norm(fade(wide(room(x, 0.35, 1.0)), 0.01, 0.6), 0.55, 0.12))


# ---- what he says ---------------------------------------------------------------------------------------------

def whispers():
    """Close to one ear, a second mouth just behind it, and the echo arriving first."""
    for f in sorted(os.listdir(WHISPERS)):
        if not f.endswith('.wav'):
            continue
        name = f[:-4]
        x = fade(said(name), 0.02, 0.08)
        low = fade(said(name, 0.86), 0.02, 0.08)
        ghost = name.startswith(('ghost', 'presence'))
        n = max(len(low), len(x)) / SR + 0.1
        y = mix(n, (x, 0.0, 0.9), (lp(low, 4000), 0.035, 0.28))
        y = before(y, 0.8, 0.32 if ghost else 0.16)
        y = room(y, 0.16 if ghost else 0.1, 1.2, 5000)
        save(DREAD, 'whisper/' + name, norm(fade(y, 0.05, 0.6), 0.8, 0.2))


# ---- the command block ----------------------------------------------------------------------------------------

def write():
    """Every letter is chalk on slate."""
    src = clip(365892)
    e = uniform_filter1d(src ** 2, 1323)
    picks, i = [], int(0.5 * SR)
    while i < len(src) - SR and len(picks) < 10:
        if e[i] > 0.004 and e[i - 1323] < e[i] * 0.5:
            picks.append(i)
            i += int(0.6 * SR)
        i += 441
    print('  chalk strokes at', [round(p / SR, 2) for p in picks])
    for n, p in enumerate(picks, 1):
        x = clip(365892, p / SR - 0.02, 0.2, 0.85)
        y = room(fade(hp(x, 250), 0.004, 0.08), 0.22, 0.7, 5000)
        save(DREAD, f'command/write_{n}', norm(fade(y, 0.002, 0.4), 0.7, 0.2))


def wipe():
    """A palm across the slate."""
    for n, start in enumerate((0.88, 2.28, 3.22), 1):
        x = clip(377536, start, 0.42, 0.7)
        y = room(fade(hp(x, 180), 0.03, 0.2), 0.25, 0.9, 5000)
        save(DREAD, f'command/wipe_{n}', norm(fade(y, 0.01, 0.5), 0.75, 0.22))


def run():
    """It happens: stone set down on stone, a gong under it, a frozen string."""
    for n, (door, string) in enumerate(((DOOR_BIG, 10349), (DOOR_WOOD, ICE_BAT), (315935, ICE_DOOR)), 1):
        x = mix(2.6, (lp(clip(door, onset(door), 1.6, 0.6), 1400), 0.0, 1.0), (clip(GONG_LOW, 0.0, 4.0, 0.7), 0.0, 0.55), (fade(clip(string, onset(string), 1.6, 0.7), 0.005, 0.8), 0.02, 0.3))
        save(DREAD, f'command/run_{n}', norm(fade(room(soft(x, 1.4), 0.3, 1.8), 0.001, 1.4), 0.85))


def block():
    """The command block itself: a gong rolled so softly it only shimmers, going round and round; and stone turning when it opens."""
    x = mix(12.0, (fade(clip(GONG_ROLL, 6.0, 10.0, 0.75), 1.5, 2.0), 0.0, 0.7), (fade(clip(GONG_ROLL, 9.0, 8.0, 0.6), 2.0, 2.5), 0.0, 0.4), (fade(lp(clip(BASS_BOWED, 14.0, 7.0, 0.55), 300), 2, 2), 0.0, 0.3))
    save(DREAD, 'command/hum', norm(loop(x, 2.5), 0.5, 0.09), 4)
    for n, s in enumerate(SCRAPE, 1):
        y = mix(1.6, (clip(390858, 0.0, 1.6, 0.7 + n * 0.08), 0.0, 0.9), (clip(s, 0.6, 1.6, 0.9), 0.0, 0.35))
        save(DREAD, f'command/open_{n}', norm(fade(room(y, 0.25, 1.2), 0.02, 0.7), 0.7, 0.2))
    z = mix(3.4, (clip(160828, onset(160828), 1.6, 0.4), 0.0, 0.8), (clip(DOOR_BIG, onset(DOOR_BIG), 2.0, 0.5), 0.0, 0.8), (clip(320167, onset(320167), 1.4, 0.5), 0.05, 0.5),
            (clip(GONG_HARD, 0.05, 6.0, 0.55), 0.0, 0.6), (clip(ICE_NOWAY, onset(ICE_NOWAY), 2.5, 0.5), 0.1, 0.5))
    save(DREAD, 'command/shatter', norm(fade(room(soft(z, 1.6), 0.3, 2.2), 0.001, 1.8), 0.9))


# ---- Left Behind's own Herobrine sounds, same file names ------------------------------------------------------

def mod_herobrine():
    him = os.path.join(MOD, 'herobrine')
    # Far away he is a held string and a breath of wind.
    x = mix(11.0, (fade(lp(clip(ICE_DOOR, 1.9, 5.0, 0.5), 2200), 2.0, 4.0), 0.0, 0.5), (fade(clip(CELLO_F, 0.2, 6.0, 0.5), 3.0, 4.0), 0.5, 0.3), (fade(clip(CELLO_D, 0.2, 6.0, 0.5), 3.0, 4.0), 0.5, 0.26),
            (fade(lp(clip(WIND_HOUSE, 0.0, 9.0, 0.8), 900), 2.0, 3.0), 0.0, 0.35), (fade(clip(193810, 6.0, 4.0, 0.8, rev=True), 1.5, 2.0), 4.0, 0.12))
    save(him, 'presence', norm(fade(room(x, 0.35, 2.0, 3000)[: int(11 * SR)], 0.5, 3.0), 0.75, 0.16))
    x = mix(3.2, (clip(ICE_NAILS, onset(ICE_NAILS), 2.4, 0.75), 0.0, 0.8), (clip(383664, 0.0, 3.0, 0.8), 0.0, 0.8), (clip(CELLO_HIGH, 0.3, 2.6, 0.9), 0.0, 0.45), (clip(DOOR_METAL, onset(DOOR_METAL), 1.0, 0.6), 0.0, 0.6))
    save(him, 'sting', norm(fade(room(soft(x, 1.5), 0.3, 1.6)[: int(3.2 * SR)], 0.001, 1.4)))
    for i, (cid, start, length, speed) in enumerate(((318090, 0.76, 1.6, 0.88), (273979, 3.15, 1.3, 0.85), (340984, 0.27, 0.7, 0.66), (273979, 1.35, 1.2, 0.86)), 1):
        x = room(fade(hp(clip(cid, start, length, speed), 120), 0.1, 0.35), 0.15, 0.8, 3500)
        save(him, 'breath' if i == 1 else f'breath_{i}', norm(fade(x, 0.02, 0.4), 0.7, 0.16))
    x = mix(1.6, (fade(hp(clip(394732, 0.33, 1.2, 0.9, rev=True), 200), 0.3, 0.05), 0.0, 0.6), (clip(60023, 0.0, 0.4, 0.42), 0.4, 0.7), (clip(CLOTH, 0.75, 0.6, 0.7), 0.4, 0.35))
    save(him, 'vanish', norm(fade(room(x, 0.3, 1.2, 5000), 0.02, 0.8), 0.7, 0.2))
    x = mix(2.6, (clip(DOOR_BIG, onset(DOOR_BIG), 2.0, 0.75), 0.0, 1.0), (clip(ICE_RIP, onset(ICE_RIP), 1.6, 0.6), 0.0, 0.7), (fade(clip(340984, 0.27, 0.7, 0.6), 0.02, 0.4), 0.5, 0.4), (clip(GONG_LOW, 0.0, 3.0, 0.6), 0.0, 0.5))
    save(him, 'kill', norm(fade(room(soft(x, 1.6), 0.3, 1.8)[: int(2.8 * SR)], 0.001, 1.0)))
    # Steps: one shoe, stone floor, nobody hurrying.
    for i, (cid, start, length, speed) in enumerate(((422756, 0.02, 0.4, 0.8), (422762, 0.02, 0.28, 0.8), (166509, 0.0, 0.45, 0.75), (422856, 0.14, 0.5, 0.85), (422756, 0.48, 0.3, 0.75), (422856, 0.88, 0.5, 0.8)), 1):
        x = mix(0.9, (clip(cid, start, length, speed), 0.01, 1.0), (lp(clip(DOOR_WOOD, onset(DOOR_WOOD), 0.3, 0.6), 220), 0.02, 0.35))
        save(him, f'step_{i}', norm(fade(room(fade(x, 0.003, 0.1), 0.25, 0.9, 3500), 0.002, 0.5), 0.75, 0.2))
    chase(him)


def chase(him):
    """He is walking, you are running: a double bass plucked hard enough to hit the wood, never changing pace, while the
    cellos climb over it. 12.6 seconds, made to follow itself."""
    beat = 12.6 / 16
    layers = []
    for k in range(16):
        layers.append((clip(383664, 0.0, 1.6, 0.8 if k % 4 != 3 else 0.85), k * beat, 0.85 if k % 2 == 0 else 0.6))
        layers.append((lp(clip(373919, 0.05, 1.2, 0.8), 500), k * beat, 0.5 if k % 2 == 0 else 0.3))
    for at, cid, speed, level in ((0.0, CELLO_LOW, 0.8, 0.32), (0.0, CELLO_D, 0.8, 0.26), (3.1, CELLO_F, 0.84, 0.3), (6.3, CELLO_C, 0.84, 0.34), (6.3, CELLO_F, 0.9, 0.28), (9.4, CELLO_HIGH, 0.8, 0.34), (9.4, CELLO_C, 0.89, 0.3)):
        c = clip(cid, 0.3, 4.4, speed)
        layers.append((fade(c, 0.8, 1.6), at, level))
    layers += [(fade(clip(ICE_BAT, 0.0, 2.6, 0.7), 0.05, 1.0), 5.5, 0.3), (fade(clip(ICE_NAILS2, 0.5, 3.0, 0.7), 0.6, 1.2), 9.6, 0.3)]
    x = soft(room(mix(12.63, *layers), 0.22, 1.2)[: int(12.63 * SR)], 1.3)
    save(him, 'chase', norm(fade(x, 0.002, 0.25), 0.85))


def mod_presence():
    there = os.path.join(MOD, 'presence')
    a = mix(27.0, (fade(clip(WIND_HOUSE, 0.0, 9.5, 0.5), 3, 4), 0.0, 0.5), (fade(clip(WIND_ROOM, 0.0, 4.4, 0.35), 3, 4), 13.0, 0.5), (fade(lp(clip(WIND_WHISTLE, 0.0, 7.9, 0.45), 1000), 4, 5), 6.0, 0.16),
            (fade(lp(clip(WIND_HOUSE, 1.0, 8.0, 0.45), 700), 3, 4), 9.0, 0.4), (fade(lp(clip(BASS_BOWED, 0.0, 14.0, 0.52), 240), 4, 5), 0.0, 0.25))
    save(there, 'drone', norm(loop(a, 3.0), 0.6, 0.12), 4)
    for i, cid in enumerate((60002, 60023), 1):
        x = mix(1.1, (fade(clip(cid, 0.0, 0.4, 0.45), 0.1, 0.3), 0.05, 0.8), (clip(396429, 0.3, 0.8, 0.9), 0.15, 0.25))
        save(there, f'pass_{i}', norm(fade(room(x, 0.2, 0.8, 4000), 0.02, 0.5), 0.75, 0.2))
    for i, (cid, start, length, speed) in enumerate(((319231, 0.62, 0.6, 0.9), (82802, 0.86, 0.7, 0.85), (164472, 0.05, 0.5, 0.9), (322415, 0.15, 0.7, 0.85)), 1):
        x = fade(hp(clip(cid, start, length, speed), 150), 0.002, 0.15)
        save(there, f'twig_{i}', norm(fade(room(x, 0.12, 0.7, 3500), 0.001, 0.4), 0.8))
    for i, start in enumerate((2.5, 4.3, 0.4), 1):
        x = fade(hp(clip(411070, start, 1.9, 0.9), 200), 0.15, 0.5)
        save(there, f'rustle_{i}', norm(fade(room(x, 0.12, 0.7, 5000), 0.02, 0.5), 0.75, 0.18))
    haunt = os.path.join(MOD, 'haunt')
    # The world holds its breath: air drawn out of the room. And lets go again.
    x = mix(5.0, (fade(clip(GONG_LONG, 0.3, 3.2, 0.8, rev=True), 2.0, 0.05), 0.0, 0.35), (fade(lp(clip(WIND_HOUSE, 0.0, 6.0, 0.9, rev=True), 1500), 2.0, 0.3), 0.0, 0.5), (fade(hp(clip(318090, 0.8, 1.2, 0.6, rev=True), 200), 0.8, 0.1), 1.5, 0.25))
    save(haunt, 'hush', norm(fade(x, 0.8, 0.8), 0.7, 0.16))
    x = mix(4.0, (fade(clip(318090, 0.76, 1.6, 0.6), 0.1, 1.0), 0.0, 0.5), (fade(lp(clip(WIND_ROOM, 0.0, 3.0, 0.8), 1500), 0.3, 2.0), 0.2, 0.5), (fade(lp(clip(BASS_BOWED, 2.0, 2.0, 0.5), 300), 0.5, 2.0), 0.0, 0.3))
    save(haunt, 'let_go', norm(fade(room(x, 0.3, 1.4, 3500)[: int(4 * SR)], 0.05, 1.6), 0.7, 0.16))


ALL = [stare_drone, stare_screech, stare_cut, stare_fail, bolt, presence_bed, presence_breath, presence_far, presence_near, murmur, appear, frames, whispers,
       write, wipe, run, block, mod_herobrine, mod_presence]


def credits():
    """Everyone whose recordings are in here. They asked for nothing; they get thanked."""
    path = os.path.join(HERE, '..', 'CREDITS.md')
    rows = sorted((info()[c]['uploader'], info()[c]['title'].strip(), c) for c in USED)
    with open(path, 'w') as f:
        f.write('# Recordings\n\nDread\'s sounds, and Herobrine\'s in Left Behind, are mixed from these recordings. All of them are in the public domain (CC0), shared on\n'
                'Freesound and collected in the FSD50K dataset. Thank you.\n\n| Recorded by | Recording | Freesound |\n|---|---|---|\n')
        for who, title, cid in rows:
            f.write(f"| {who} | {title.replace('|', '/')} | [{cid}](https://freesound.org/s/{cid}/) |\n")
    print(len(rows), 'recordings credited')


if __name__ == '__main__':
    words = sys.argv[1:]
    for fn in ALL:
        if not words or any(w in fn.__name__ for w in words):
            fn()
    if not words:
        credits()
