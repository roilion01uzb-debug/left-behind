#!/usr/bin/env python3
"""Dread's sounds, mixed from real recordings. Nothing in here is calculated: no oscillators, no generated noise.

The recordings are CC0 (public domain) clips from Freesound, as collected in the FSD50K dataset, plus Herobrine's
phrases (dread/tools/lines/*.wav, a voice made for him, nobody's real voice). What the script does to them is what a
tape machine and a room can do: cut, slow down, play backwards, layer, filter, and place in a real stairwell (the reverb
is the recorded echo of a door slamming in one). His voice also borrows a throat singer: the shape of each word is laid
over the singer's note. Nobody breathes and nobody whispers in here.

  python3 dread/tools/make_sounds.py                 everything
  python3 dread/tools/make_sounds.py screech bolt    only the sounds whose names contain these words
  python3 dread/tools/make_sounds.py credits         only the list of who recorded what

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
from concurrent.futures import ProcessPoolExecutor
from fractions import Fraction

import numpy as np
import soundfile as sf
from scipy.ndimage import uniform_filter1d
from scipy.signal import butter, fftconvolve, istft, resample_poly, sosfiltfilt, stft

SR = 44100
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..', '..')
DREAD = os.path.join(HERE, '..', 'src', 'client', 'resources', 'assets', 'dread', 'sounds')
MOD = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'leftbehind', 'sounds')
LINES = os.path.join(HERE, 'lines')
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


def said(name):
    x, sr = sf.read(os.path.join(LINES, name + '.wav'))
    x = hp(at_speed(x, sr), 60)
    return x / (np.abs(x).max() + 1e-9)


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
# A man singing one note from deep in the throat, and three others holding a low note in an empty room. That is him.
THROAT, DIDGERIDOO = 220058, 275278
SUNG = (401003, 401002, 401007)
SUNG_AT = {401003: 2.6, 401002: 2.1, 401007: 2.2}
STONE, EARTH, RUMBLE, BOOM_FAR, IMPACT, BLAST, BLAST2 = 390858, 366090, 431390, 147584, 430977, 401628, 434430
BELL_CHURCH, BELL_BONG, BOWL, THUNDER = 55044, 402382, 271370, 243780
GATE, GATE2, BONE, BONE2 = 399453, 399449, 160828, 257926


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


def presence_knock():
    """Somebody knocks, slowly, from inside the ground. Always the same knuckles, never the same count."""
    for i, times in enumerate(((0.0, 0.85, 1.7), (0.0, 1.1), (0.0, 0.7, 1.4, 2.6), (0.0,)), 1):
        layers = []
        for k, at in enumerate(times):
            layers.append((lp(clip(DOOR_WOOD, onset(DOOR_WOOD), 0.5, 0.5 + 0.02 * (k % 2)), 420), at, 1.0 - 0.08 * k))
            layers.append((lp(clip(BOOM_FAR, 0.0, 1.6, 0.8), 140), at, 0.5))
        x = room(mix(times[-1] + 1.4, *layers), 0.55, 2.2, 1100)
        save(DREAD, f'presence_knock_{i}', norm(fade(x, 0.003, 1.2), 0.8, 0.2), 4)


def presence_chant():
    """Men holding one low note, half as fast as they sang it, somewhere under you. It has gone before you are sure of it."""
    for i, (one, two, speed) in enumerate(((401003, 401007, 0.62), (401002, 401003, 0.55), (401007, 401002, 0.6), (THROAT, 401007, 0.6)), 1):
        a = clip(one, SUNG_AT.get(one, 3.0), 4.4, speed)
        b = clip(two, SUNG_AT.get(two, 3.0), 4.2, speed * 0.943)  # half a tone under: they don't agree
        x = mix(7.5, (fade(a, 2.2, 2.8), 0.0, 0.8), (fade(b, 2.6, 2.6), 0.4, 0.55), (fade(lp(clip(DIDGERIDOO, 0.3, 4.4, 0.62), 300), 2.5, 2.5), 0.2, 0.25))
        save(DREAD, f'presence_chant_{i}', norm(fade(room(lp(x, 900), 0.7, 2.5, 1300), 1.0, 2.4), 0.7, 0.13), 4)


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


def appear():
    """He is there / he is gone: a gust, cloth, and something heavy set down a long way off."""
    for i, whoosh in enumerate((60002, 60023, 60005), 1):
        drawn = fade(clip(SUNG[i - 1], SUNG_AT[SUNG[i - 1]], 0.8, 0.7, rev=True), 0.7, 0.05)
        x = mix(1.9, (lp(drawn, 700), 0.0, 0.4), (clip(WIND_ALLEY, 2.0 + i, 1.0, 0.8), 0.2, 0.3), (clip(whoosh, 0.0, 0.4, 0.42), 0.55, 0.7),
                (clip(CLOTH, 0.75, 0.6, 0.7), 0.5, 0.35), (lp(clip(BOOM_FAR, 0.0, 1.4, 1.0), 200), 0.95, 0.5))
        x = room(fade(x, 0.15, 0.4), 0.3, 1.4, 5000)
        save(DREAD, f'vanish_{i}', norm(fade(x, 0.02, 0.9), 0.7, 0.2))


def sign():
    """You have seen him. Always the same thing, so that one day it is enough to hear it: a church bell runs backwards into
    nothing, and out of the nothing comes one low sung note with the ground under it."""
    for i, (sung, bell, start) in enumerate(((401003, BELL_CHURCH, 0.0), (401002, BELL_BONG, 0.4), (401007, BELL_CHURCH, 3.0)), 1):
        pull = fade(lp(clip(bell, start, 1.5, 0.8, rev=True), 2600), 1.2, 0.02)
        note = clip(sung, SUNG_AT[sung], 2.8, 0.62)
        under = clip(THROAT, 3.2, 2.6, 0.62)
        x = mix(5.6, (pull, 0.0, 0.55), (lp(clip(BOOM_FAR, 0.0, 3.0, 0.7), 180), 1.86, 0.9), (fade(note, 0.05, 2.6), 1.9, 0.6), (fade(lp(under, 1200), 0.1, 2.4), 1.92, 0.42),
                (fade(clip(BASS_BOWED, 3.0, 2.0, 0.5), 0.3, 2.0), 1.9, 0.2))
        save(DREAD, f'sign_{i}', norm(fade(wide(room(soft(x, 1.2), 0.42, 2.4, 3000)[: int(6.2 * SR)]), 0.05, 2.2), 0.85, 0.22))


def frames():
    """The picture slips: cloth dragged slowly past, a string touched. Short, and never the same twice."""
    for i, (tear, string) in enumerate(((0.7, ICE_DOOR), (0.95, 10357), (0.8, 10349)), 1):
        x = mix(0.9, (fade(clip(CLOTH, tear, 0.45, 0.55), 0.15, 0.4), 0.0, 0.5), (fade(clip(string, onset(string), 0.6, 0.55), 0.01, 0.4), 0.05, 0.35))
        save(DREAD, f'frames_{i}', norm(fade(wide(room(x, 0.35, 1.0)), 0.01, 0.6), 0.55, 0.12))


# ---- what he says ---------------------------------------------------------------------------------------------

def eq(x, points):
    """Louder and softer by pitch, as (frequency, dB) points."""
    f, g = zip(*points)
    fr = np.maximum(np.fft.rfftfreq(len(x), 1 / SR), 10)
    return np.fft.irfft(np.fft.rfft(x) * 10 ** (np.interp(np.log(fr), np.log(f), g) / 20), len(x))


def deeper(x, semitones, pace=1.0):
    """A bigger man, in no more of a hurry than this."""
    with tempfile.TemporaryDirectory() as t:
        a, b = os.path.join(t, 'a.wav'), os.path.join(t, 'b.wav')
        sf.write(a, x, SR)
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', a, '-af', f'rubberband=tempo={pace}:pitch={2 ** (semitones / 12):.5f}:formant=shifted', b], check=True)
        return sf.read(b)[0]


def mouth(x, fine=44):
    """The shape a mouth gives to a sound, without the sound."""
    c = np.fft.irfft(np.log(np.abs(x) + 1e-7), axis=0)
    c[fine:-fine] = 0
    return np.exp(np.fft.rfft(c, axis=0).real)


def spoken_by(voice, thing):
    """The words of one recording in the throat of another."""
    n, h = 2048, 256
    _, _, v = stft(voice, SR, nperseg=n, noverlap=n - h)
    _, _, t = stft(np.resize(thing, len(voice)), SR, nperseg=n, noverlap=n - h)
    _, y = istft(t / mouth(t) * mouth(v), SR, nperseg=n, noverlap=n - h)
    y = y[: len(voice)]
    level = lambda z: np.sqrt(uniform_filter1d(z ** 2, 1600) + 1e-10)
    return y * np.minimum(level(voice) / (level(y) + level(voice).max() * 0.01), 8)


def even(x):
    return x / (np.sqrt(np.mean(x[np.abs(x) > 0.02 * np.abs(x).max()] ** 2)) + 1e-9) * 0.12


def scattered(x):
    """The same words from three places at once, never quite together: he isn't standing anywhere."""
    t = np.arange(len(x)) / SR
    y = x.copy()
    for late, sway, slow, level in ((0.021, 0.004, 0.31, 0.45), (0.037, 0.006, 0.23, 0.4)):
        y += level * np.interp(np.arange(len(x)) - (late + sway * np.sin(2 * np.pi * slow * t + late * 99)) * SR, np.arange(len(x)), x, left=0)
    return y


CHEST = [(40, -24), (80, -6), (150, -5), (300, 0), (700, 5), (2200, 6), (4500, 1), (7000, -14), (12000, -50)]


def his_voice(x, far=0.0, pace=1.0):
    """A deep man in a cave: himself, a throat singer saying the same words, and a drone under both. The echo comes first.
    far is how much rock there is between you. His own voice is well above the rest: with less of it the words drown."""
    x = even(eq(deeper(x, -3, pace), CHEST))
    singer = np.resize(loop(clip(THROAT, 1.5, 9.5), 1.5), len(x))
    drone = np.resize(loop(clip(DIDGERIDOO, 0.3, 4.6), 0.8), len(x))
    a = even(eq(spoken_by(x, singer), CHEST))
    b = even(lp(spoken_by(x, drone + 0.3 * singer), 900))
    y = mix(len(x) / SR + 0.2, (x, 0.0, 1.0), (scattered(a), 0.012, 0.6), (b, 0.03, 0.35))
    y = before(y, 1.3, 0.3)
    if far:
        y = lp(y, 3800 - 1900 * far)
    return room(y, 0.2 + 0.24 * far, 2.4, 3800 - 1600 * far)


def line(name):
    far = 0.4 if name.startswith('ghost') else 0.2 if name.startswith('presence') else 0.0
    y = norm(fade(his_voice(fade(said(name), 0.01, 0.06), far), 0.05, 0.9), 0.85, 0.2)
    if name.startswith('mod_'):
        save(os.path.join(MOD, 'herobrine'), 'whisper_' + name[4:], y)
    else:
        save(DREAD, 'whisper/' + name, y)


def lines():
    """What he says. Alive he is in the room with you; as a ghost there is rock in between."""
    USED.update({str(THROAT), str(DIDGERIDOO), '372901'})
    with ProcessPoolExecutor(4) as pool:
        list(pool.map(line, sorted(f[:-4] for f in os.listdir(LINES) if f.endswith('.wav'))))


# ---- what he does to the world ----------------------------------------------------------------------------------

def debris():
    """The ground lets go of itself: rock under strain, getting louder. And then all of it is thrown."""
    for i, (at, speed) in enumerate(((0.0, 0.8), (1.0, 0.7), (0.5, 0.9)), 1):
        earth = clip(EARTH, at, 3.0, speed)
        x = mix(3.6, (shape(fade(earth, 0.5, 0.6), [(0, 0.25), (2.2, 1), (3.6, 0.7)]), 0.0, 0.8), (fade(clip(RUMBLE, 0.0, 2.6, 0.75), 0.6, 0.5), 0.0, 0.55),
                (fade(clip(STONE, 0.0, 1.6, 0.6), 0.1, 0.4), 0.3, 0.4), (fade(clip(STONE, 0.2, 1.4, 0.5 + 0.06 * i), 0.1, 0.4), 1.5, 0.5), (clip(BONE, 1.4 + i, 1.2, 0.5), 0.9, 0.3))
        save(DREAD, f'debris_rise_{i}', norm(fade(room(soft(x, 1.3), 0.25, 1.4, 3500)[: int(4 * SR)], 0.3, 0.9), 0.85, 0.22))
    for i, (whoosh, hit) in enumerate(((60002, IMPACT), (60023, BLAST), (60005, IMPACT)), 1):
        x = mix(3.0, (fade(clip(whoosh, 0.0, 0.4, 0.38), 0.15, 0.3), 0.0, 0.9), (fade(clip(WIND_ALLEY, 3.0, 1.0, 1.1), 0.1, 0.5), 0.05, 0.3), (clip(hit, onset(hit), 2.2, 0.85), 0.42, 0.9),
                (clip(320167, onset(320167), 1.4, 0.6 + 0.08 * i), 0.5, 0.5), (clip(STONE, 0.0, 1.4, 0.9), 0.75, 0.35))
        save(DREAD, f'debris_throw_{i}', norm(fade(room(soft(x, 1.5), 0.25, 1.4)[: int(3.2 * SR)], 0.01, 1.2)))


def crack():
    """Lake ice splitting, slowed down until it is bedrock, one break after another coming your way. Then it opens."""
    ice = ((263905, 0.4), (177214, 1.0), (262635, 0.0), (263925, 0.4), (329744, 5.0))
    for i in range(3):
        layers = [(fade(clip(EARTH, 0.2 + i, 1.8, 0.95), 0.2, 0.5), 0.0, 0.7)]
        for k in range(8):
            cid, at = ice[(i + k * 2) % 5]
            layers.append((clip(cid, at + 0.07 * k, 0.45, 0.34 + 0.05 * ((k + i) % 3)), 0.05 + 0.15 * k, 0.45 + 0.06 * k))
        x = soft(mix(2.0, *layers), 1.6)
        save(DREAD, f'crack_run_{i + 1}', norm(fade(room(x, 0.25, 1.4, 5000)[: int(2.6 * SR)], 0.004, 0.9)))
    for i, (hit, speed) in enumerate(((BLAST, 0.8), (BLAST2, 0.85), (IMPACT, 0.7)), 1):
        x = mix(4.0, (clip(hit, onset(hit), 2.4, speed), 0.0, 1.0), (fade(clip(EARTH, 0.0, 3.0, 0.75), 0.01, 1.5), 0.0, 0.8), (clip(DOOR_BIG, onset(DOOR_BIG), 2.0, 0.45), 0.02, 0.5),
                (clip(320167, onset(320167), 1.4, 0.7), 0.25, 0.4), (fade(clip(THROAT, 3.0, 2.0, 0.45), 0.2, 2.5), 0.15, 0.3))
        save(DREAD, f'crack_open_{i}', norm(fade(room(soft(x, 1.8), 0.3, 2.0)[: int(4.4 * SR)], 0.001, 1.8), 0.92))


def rift():
    """The air is cloth, and somebody very strong pulls it apart; behind it a cemetery gate. It shuts like a cell."""
    for i, (gate, start, string) in enumerate(((GATE, 0.2, ICE_RIP), (GATE2, 0.0, ICE_NOWAY), (GATE, 1.2, ICE_BANSHEE)), 1):
        x = mix(2.8, (fade(clip(CLOTH, 0.6, 0.9, 0.36), 0.05, 0.6), 0.0, 0.8), (fade(clip(gate, start, 1.6, 0.5), 0.25, 1.4), 0.1, 0.5), (fade(clip(string, onset(string), 1.4, 0.5), 0.05, 1.2), 0.08, 0.35),
                (lp(clip(BOOM_FAR, 0.0, 2.4, 0.9), 200), 0.02, 0.7))
        save(DREAD, f'rift_open_{i}', norm(fade(room(soft(x, 1.4), 0.35, 1.8, 6000)[: int(3.2 * SR)], 0.01, 1.2)))
    for i, door in enumerate((DOOR_BIG, DOOR_METAL), 1):
        x = mix(2.0, (fade(clip(CLOTH, 0.6, 0.6, 0.6, rev=True), 0.5, 0.02), 0.0, 0.7), (clip(door, onset(door), 1.0, 0.6), 0.98, 0.9))
        save(DREAD, f'rift_shut_{i}', norm(fade(room(x, 0.35, 1.6, 5000)[: int(2.8 * SR)], 0.02, 1.0), 0.8, 0.22))


def sky():
    """Something up there opens its eyes: thunder that doesn't end, and under it men who have held the same note for a very long time."""
    note = {**SUNG_AT, THROAT: 3.0}
    for i, start in enumerate((2.0, 10.5), 1):
        chant = [(fade(clip(c, note[c], 5.0, v), 2.0, 3.5), when, level, pan) for c, v, when, level, pan in
                 ((401003, 0.55, 0.6, 0.5, -0.6), (401002, 0.52, 0.8, 0.45, 0.6), (401007, 0.49, 1.0, 0.45, 0.0), (THROAT, 0.5, 1.4, 0.35, 0.2))]
        x = mix(10.5, (fade(clip(THUNDER, start, 7.0, 0.75), 0.8, 3.5), 0.0, 0.8, -0.2), (fade(clip(GONG_ROLL, 3.0, 9.0, 0.8), 2.0, 4.0), 0.0, 0.3, 0.4), (lp(clip(BLAST2, 0.0, 2.8, 0.6), 160), 1.2, 0.8), *chant, stereo=True)
        save(DREAD, f'sky_open_{i}', norm(fade(room(soft(x, 1.2), 0.4, 2.6, 3000)[: int(11.5 * SR)], 0.4, 3.5), 0.88, 0.22))


def frost():
    """Ice finding its way across a window. Small, dry, and nearer than you'd like."""
    for i, (cid, start, length, speed) in enumerate(((329744, 4.8, 1.6, 0.8), (329744, 6.2, 1.6, 0.75), (263905, 0.3, 1.2, 0.8), (177214, 0.7, 1.2, 0.8), (329744, 1.0, 1.4, 0.7)), 1):
        x = fade(hp(clip(cid, start, length, speed), 300), 0.15, 0.6)
        save(DREAD, f'frost_{i}', norm(fade(room(x, 0.12, 0.8, 5000), 0.02, 0.6), 0.6, 0.05), 4)


def glass():
    """A window with you behind it. The weight comes first, the pane goes a moment later."""
    for i, (pane, bits) in enumerate(((389793, 389804), (430702, 173600), (401619, 389793)), 1):
        near = hp(clip(pane, onset(pane, 0.2), 1.6, 0.95), 1500)
        x = mix(2.6, (lp(clip(IMPACT, onset(IMPACT), 1.4, 0.8), 400), 0.0, 0.6), (clip(pane, onset(pane, 0.2), 1.6, 0.75), 0.02, 0.7),
                (near / np.abs(near).max(), 0.02, 0.7), (hp(clip(bits, onset(bits, 0.2), 1.2, 0.8), 1200), 0.1, 0.6), (clip(377805, 0.1, 1.0, 0.6), 0.5, 0.18))
        save(DREAD, f'glass_{i}', norm(fade(wide(room(soft(lp(x, 11000), 1.4), 0.18, 1.0)[: int(2.8 * SR)]), 0.001, 1.0), 0.85))


def turn():
    """Your own neck, from the inside."""
    for i, start in enumerate((1.2, 6.2, 8.0), 1):
        x = mix(1.6, (lp(clip(BONE, start, 1.0, 0.55), 3000), 0.0, 1.0), (lp(clip(BONE2, onset(BONE2), 0.4, 0.45), 2500), 0.35, 0.5), (fade(clip(STONE, 0.1, 1.0, 0.7), 0.1, 0.4), 0.05, 0.35), (fade(clip(SCRAPE[i - 1], 0.6, 1.0, 0.6), 0.2, 0.6), 0.0, 0.2))
        save(DREAD, f'turn_{i}', norm(fade(wide(room(x, 0.15, 0.8, 4000)), 0.005, 0.6), 0.8, 0.22))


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
    # Far away he is a held string, some wind, and somebody holding a note in it.
    x = mix(11.0, (fade(lp(clip(ICE_DOOR, 1.9, 5.0, 0.5), 2200), 2.0, 4.0), 0.0, 0.5), (fade(clip(CELLO_F, 0.2, 6.0, 0.5), 3.0, 4.0), 0.5, 0.3), (fade(clip(CELLO_D, 0.2, 6.0, 0.5), 3.0, 4.0), 0.5, 0.26),
            (fade(lp(clip(WIND_HOUSE, 0.0, 9.0, 0.8), 900), 2.0, 3.0), 0.0, 0.35), (fade(lp(clip(401002, SUNG_AT[401002], 3.0, 0.6), 700), 2.0, 2.4), 3.5, 0.3))
    save(him, 'presence', norm(fade(room(x, 0.35, 2.0, 3000)[: int(11 * SR)], 0.5, 3.0), 0.75, 0.16))
    x = mix(3.2, (clip(ICE_NAILS, onset(ICE_NAILS), 2.4, 0.75), 0.0, 0.8), (clip(383664, 0.0, 3.0, 0.8), 0.0, 0.8), (clip(CELLO_HIGH, 0.3, 2.6, 0.9), 0.0, 0.45), (clip(DOOR_METAL, onset(DOOR_METAL), 1.0, 0.6), 0.0, 0.6))
    save(him, 'sting', norm(fade(room(soft(x, 1.5), 0.3, 1.6)[: int(3.2 * SR)], 0.001, 1.4)))
    # Behind you: not a breath. One low note from the back of a throat, and something heavy shifting its weight.
    for i, (start, speed) in enumerate(((3.0, 0.62), (4.6, 0.58), (6.4, 0.66), (8.0, 0.6)), 1):
        x = mix(2.6, (fade(lp(clip(THROAT, start, 1.3, speed), 1600), 0.25, 1.1), 0.0, 0.8), (fade(clip(STONE, 0.1 * i, 1.0, 0.55), 0.1, 0.5), 0.3, 0.3), (fade(lp(clip(DIDGERIDOO, 0.5, 1.2, 0.6), 260), 0.3, 0.9), 0.0, 0.3))
        save(him, 'breath' if i == 1 else f'breath_{i}', norm(fade(room(x, 0.25, 1.2, 2600), 0.05, 0.9), 0.7, 0.17))
    x = mix(1.8, (fade(lp(clip(401003, SUNG_AT[401003], 0.8, 0.7, rev=True), 700), 0.7, 0.05), 0.0, 0.35), (clip(60023, 0.0, 0.4, 0.42), 0.45, 0.7), (clip(CLOTH, 0.75, 0.6, 0.7), 0.4, 0.35), (lp(clip(BOOM_FAR, 0.0, 1.0, 1.0), 200), 0.8, 0.5))
    save(him, 'vanish', norm(fade(room(x, 0.3, 1.2, 5000), 0.02, 0.8), 0.7, 0.2))
    x = mix(2.6, (clip(DOOR_BIG, onset(DOOR_BIG), 2.0, 0.75), 0.0, 1.0), (clip(ICE_RIP, onset(ICE_RIP), 1.6, 0.6), 0.0, 0.7), (clip(BONE, 1.2, 0.8, 0.5), 0.35, 0.5), (clip(GONG_LOW, 0.0, 3.0, 0.6), 0.0, 0.5))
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
    x = mix(5.0, (fade(clip(GONG_LONG, 0.3, 3.2, 0.8, rev=True), 2.0, 0.05), 0.0, 0.35), (fade(lp(clip(WIND_HOUSE, 0.0, 6.0, 0.9, rev=True), 1500), 2.0, 0.3), 0.0, 0.5), (fade(lp(clip(401007, SUNG_AT[401007], 1.6, 0.6, rev=True), 500), 2.0, 0.1), 1.2, 0.2))
    save(haunt, 'hush', norm(fade(x, 0.8, 0.8), 0.7, 0.16))
    x = mix(4.0, (fade(clip(BOWL, 0.0, 4.0, 0.5), 0.05, 3.0), 0.0, 0.25), (fade(lp(clip(WIND_ROOM, 0.0, 3.0, 0.8), 1500), 0.3, 2.0), 0.2, 0.5), (fade(lp(clip(BASS_BOWED, 2.0, 2.0, 0.5), 300), 0.5, 2.0), 0.0, 0.3))
    save(haunt, 'let_go', norm(fade(room(x, 0.3, 1.4, 3500)[: int(4 * SR)], 0.05, 1.6), 0.7, 0.16))


ALL = [stare_drone, stare_screech, stare_cut, stare_fail, bolt, presence_bed, presence_knock, presence_chant, presence_far, presence_near, appear, sign, frames, lines,
       write, wipe, run, block, debris, crack, rift, sky, frost, glass, turn, mod_herobrine, mod_presence]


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


def work(name, keep=True):
    """One of ALL, in a process of its own. Gives back which recordings it used."""
    global save
    if not keep:
        save = lambda *a, **k: None
    next(fn for fn in ALL if fn.__name__ == name)()
    return USED


if __name__ == '__main__':
    words = sys.argv[1:]
    only_credits = words == ['credits']
    names = [fn.__name__ for fn in ALL if not words or only_credits or any(w in fn.__name__ for w in words)]
    with ProcessPoolExecutor(4) as pool:
        for used in pool.map(work, names, [not only_credits] * len(names)):
            USED |= used
    if not words or only_credits:
        credits()
