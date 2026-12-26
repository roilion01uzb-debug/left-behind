#!/usr/bin/env python3
"""Prepares what Steve's mouth is made of when he beatboxes: assets/leftbehind/sounds/steve/beatbox.ogg and beatbox/mouth.json.

    python tools/make_beatbox.py

The syllables (tools/beatbox/*.flac) are takes of his own voice saying "doo doo doo" and the like, made with the same model and
the same reference as his lines (tools/make_voice_natural.py). The drums (kick-, snare-, hat-*.flac) are recordings of real
mouths from the Beatbox Dataset by Max Ardito, MIT license, see CREDITS.md. The game puts them together: client/beatbox/Mouth.

mouth.json says where each sound is in the recording and, for the syllables, where every beat of the vocal cords falls, so
the game can sing them at any pitch without turning Steve into somebody else.
"""
import glob
import json
import os

import librosa
import numpy as np
import soundfile as sf
from scipy.ndimage import gaussian_filter1d
from scipy.signal import butter, sosfiltfilt

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
HERE = os.path.join(ROOT, "tools", "beatbox")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "leftbehind")
RATE = 24000
# The syllables: which take, from where to where in seconds.
SAID = {
    "doo": [("doo2", .40, .83), ("doo2", 1.30, 1.68), ("doo2", 2.00, 2.39), ("doo2", 2.70, 3.10), ("doo", 2.37, 2.75)],
    "dum": [("dun", .12, .39), ("dun", .47, .70), ("dun", 1.66, 1.93), ("dun", 1.23, 1.51)],
    "da": [("da", 1.30, 1.68), ("daa", .14, .34), ("daa", .52, .96)],
    "bah": [("bum", .66, .98), ("bah", .10, .54), ("bah2", .27, .43)],
    "boom": [("boom", .97, 1.32), ("boom", .48, .92), ("boom", 1.32, 1.75)],
}


def syllable(take, start, end):
    """The sound around the syllable, where the vocal cords beat in it, and how loud it is at each beat."""
    x, _ = librosa.load(os.path.join(HERE, take + ".flac"), sr=RATE)
    x = x[max(0, int((start - 0.03) * RATE)):int((end + 0.03) * RATE)].astype(float)
    x = sosfiltfilt(butter(2, 45, "high", fs=RATE, output="sos"), x)
    hop = 120
    f0, _, _ = librosa.pyin(x, fmin=55, fmax=350, sr=RATE, frame_length=2048, hop_length=hop, fill_na=np.nan)
    at = np.arange(len(f0))
    ok = ~np.isnan(f0)
    voiced = at[ok]
    f0 = gaussian_filter1d(np.interp(at, voiced, f0[ok]), 2)
    loud = np.sqrt(np.convolve(x ** 2, np.hanning(960) / 480, "same"))
    ground = sosfiltfilt(butter(3, [50, min(420, np.median(f0) * 2.6)], "band", fs=RATE, output="sos"), x)

    def period(n):
        return RATE / np.interp(n / hop, at, f0)
    first = int(voiced[0] * hop)
    marks = [first + int(np.argmax(ground[first:first + int(period(first)) + 1]))]
    while True:
        p = period(marks[-1])
        a, b = int(marks[-1] + 0.8 * p), int(marks[-1] + 1.2 * p)
        if b >= min(len(x) - int(p) - 2, voiced[-1] * hop):
            break
        marks.append(a + int(np.argmax(ground[a:b])))
    level = np.median(loud[marks[len(marks) // 5:4 * len(marks) // 5]])
    steady = np.median(loud[marks[2:len(marks) // 2]])
    return x / level * 0.16, marks, [round(float(loud[m] / steady), 3) for m in marks]


def drum(path):
    x, _ = librosa.load(path, sr=RATE)
    name = os.path.basename(path)
    size = np.abs(x)
    x = x[max(0, int(np.argmax(size > 0.06 * size.max())) - 60):]
    if name.startswith("hat"):
        x = x[:int(0.10 * RATE)]
    high = {"kick": 5000, "hat": 9500}.get(name.split("-")[0])
    if high:
        x = sosfiltfilt(butter(2, high, "low", fs=RATE, output="sos"), x)
    x = x.copy()
    end = int(0.015 * RATE)
    x[-end:] *= np.linspace(1, 0, end)
    x[:20] *= np.linspace(0, 1, 20)
    return x / np.abs(x).max() * 0.8


def main():
    tape, out = [np.zeros(1200)], {"syllables": {}, "drums": {}}
    where = 1200

    def add(x):
        nonlocal where
        at = where
        tape.append(np.concatenate((x, np.zeros(1200))))
        where += len(x) + 1200
        return at
    for kind, takes in SAID.items():
        out["syllables"][kind] = []
        for take in takes:
            x, marks, loud = syllable(*take)
            at = add(x)
            out["syllables"][kind].append({"at": at, "length": len(x), "marks": marks, "loud": loud})
    for path in sorted(glob.glob(os.path.join(HERE, "*-*.flac"))):
        x = drum(path)
        out["drums"].setdefault(os.path.basename(path).split("-")[0], []).append({"at": add(x), "length": len(x)})
    x = np.concatenate(tape).astype(np.float32)
    sf.write(os.path.join(ASSETS, "sounds", "steve", "beatbox.ogg"), x, RATE, format="OGG", subtype="VORBIS")
    os.makedirs(os.path.join(ASSETS, "beatbox"), exist_ok=True)
    with open(os.path.join(ASSETS, "beatbox", "mouth.json"), "w") as f:
        json.dump(out, f, separators=(",", ":"))
    back, _ = librosa.load(os.path.join(ASSETS, "sounds", "steve", "beatbox.ogg"), sr=None)
    print(f"{len(x) / RATE:.1f} s, peak {np.abs(x).max():.2f}, comes back {len(back) - len(x)} samples longer,"
          f" off by {np.abs(back[:len(x)] - x[:len(back)]).max():.3f}")


if __name__ == "__main__":
    main()
