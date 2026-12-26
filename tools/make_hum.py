#!/usr/bin/env python3
"""
Prepares the breath of humming that Steve hums with (sounds/steve/hum.ogg and hum/breath.json).

The recording is "Deep Humming Noise" by retropttam (freesound.org/s/177276, CC BY 3.0): one man, one long note. It is
cleaned, darkened a little towards Steve's own voice and marked at every beat of the vocal cords, so that the game can move
it to the notes of a tune without ever looping it (client/hum/Hummer). No music is in here: the tune is picked out of the
disc in the player's own game.

    python tools/make_hum.py        needs numpy, scipy, librosa, soundfile and ffmpeg
"""
import json
import os
import subprocess

import librosa
import numpy as np
import soundfile as sf
from scipy.ndimage import gaussian_filter1d
from scipy.signal import butter, fftconvolve, firwin2, sosfiltfilt

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCE = os.path.join(ROOT, "tools/hum/deep_humming.mp3")
OUT = os.path.join(ROOT, "src/main/resources/assets/leftbehind/hum")
OGG = os.path.join(ROOT, "src/main/resources/assets/leftbehind/sounds/steve/hum.ogg")
RATE = 24000
SILENCE = (0.3, 1.4)   # seconds of room tone before he starts
HUM = (2.3, 9.2)
# How much each frequency is turned down (Hz, dB): a closed mouth, and a chest like Steve's.
SHADE = [(0, 0), (450, 0), (700, -3), (1000, -6), (1500, -7), (2300, -6), (3000, -9), (4500, -14), (12000, -20)]
HOP = 120


def main():
    x, _ = librosa.load(SOURCE, sr=RATE, mono=True)
    # The hiss of the room, measured where he's quiet.
    noise = np.abs(librosa.stft(x[int(SILENCE[0] * RATE):int(SILENCE[1] * RATE)], n_fft=1024, hop_length=256)).mean(1, keepdims=True)
    spec = librosa.stft(x, n_fft=1024, hop_length=256)
    x = librosa.istft(spec * np.maximum(1 - 1.6 * noise / (np.abs(spec) + 1e-9), 0.06), hop_length=256, length=len(x))
    x = x[int(HUM[0] * RATE):int(HUM[1] * RATE)].astype(float)
    x = sosfiltfilt(butter(2, 60, "high", fs=RATE, output="sos"), x)
    f, g = zip(*SHADE)
    x = fftconvolve(x, firwin2(1025, np.array(f) / (RATE / 2), 10 ** (np.array(g) / 20)), "same")

    f0, _, _ = librosa.pyin(x, fmin=60, fmax=300, sr=RATE, frame_length=2048, hop_length=HOP, fill_na=np.nan)
    at = np.arange(len(f0))
    ok = ~np.isnan(f0)
    f0 = gaussian_filter1d(np.interp(at, at[ok], f0[ok]), 2)
    slow = gaussian_filter1d(f0, 30)
    loud = np.sqrt(np.convolve(x ** 2, np.hanning(960) / 480, "same"))
    loud /= np.median(loud)

    # One mark per beat, on the top of the ground tone.
    ground = sosfiltfilt(butter(3, [50, 2.6 * np.median(f0)], "band", fs=RATE, output="sos"), x)
    period = lambda n: RATE / np.interp(n / HOP, at, f0)
    marks = [int(np.argmax(ground[:int(period(0)) + 1]))]
    while True:
        p = period(marks[-1])
        a, b = int(marks[-1] + 0.8 * p), int(marks[-1] + 1.2 * p)
        if b >= len(x) - 400:
            break
        marks.append(a + int(np.argmax(ground[a:b])))
    marks = [m for m in marks if m > 400]
    own = [float(np.clip(12 * np.log2(np.interp(m / HOP, at, f0) / np.interp(m / HOP, at, slow)), -0.4, 0.4)) for m in marks]

    os.makedirs(OUT, exist_ok=True)
    wav = os.path.join(OUT, "breath.wav")
    sf.write(wav, x / np.abs(x).max() * 0.8, RATE)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "5", OGG], check=True)
    os.remove(wav)
    json.dump({"rate": RATE, "marks": marks, "sway": [round(v, 3) for v in own], "loud": [round(float(loud[m]), 3) for m in marks]},
              open(os.path.join(OUT, "breath.json"), "w"), separators=(",", ":"))
    print(len(marks), "beats,", round(len(x) / RATE, 1), "s at", round(float(np.median(f0))), "Hz")


if __name__ == "__main__":
    main()
