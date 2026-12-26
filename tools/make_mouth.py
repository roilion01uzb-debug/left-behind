#!/usr/bin/env python3
"""How Steve's mouth moves with each recording: assets/leftbehind_voice/mouth.json.

A speech recogniser (wav2vec2-base-960h, Apache-2.0, run locally) already knows the words of every line, so it is only
asked when each letter is said. Letters become mouth shapes: shut for m, b and p and whenever he is silent, round for o,
u and w, wide for a, and so on. Run it after make_voice_natural.py has recorded something. It only does what is new or
was recorded again (--all does everything); all of Steve takes about ten minutes.

  python3 tools/make_mouth.py --model <folder> [--all] [--jobs 3] [--show "a line"]

The folder holds model_quantized.onnx and vocab.json from huggingface.co/Xenova/wav2vec2-base-960h.
Needs numpy, scipy, soundfile and onnxruntime.

The file: {"<voice>": {"<hash of the line>": "<ticks>:<shapes>"}}, one shape for every 25 milliseconds.
  0 shut, 1 a little open, 2 open, 3 wide open, 4 round
A recording whose length doesn't fit any more is not used by the game (LipSync), which then goes by loudness.
"""
import argparse
import concurrent.futures as cf
import json
import os
import re
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
import make_voice as mv  # noqa: E402
import make_voice_natural as mn  # noqa: E402

OUT = os.path.join(mv.ASSETS, "mouth.json")
VOICES = ("steve",)  # the ones with a face that moves
STEP = 0.025
SHUT, SMALL, OPEN, WIDE, ROUND = range(5)
#: Lips are where they need to be a moment before the sound comes.
AHEAD = 0.03
VOWELS = set("AEIOUY")
_model = None


def letters(text, voice):
    """What he says as the recogniser spells it: capitals, apostrophes and | between words."""
    s = re.sub(r"\[[a-z]+\]", " ", mn.spoken(text, voice)).upper().replace("’", "'")
    s = re.sub(r"[^A-Z']+", "|", s)
    return "|" + re.sub(r"\|+", "|", s).strip("|") + "|"


def when(x, chars, folder):
    """The time (seconds) of every character, by the likeliest way through the recogniser's own output."""
    global _model
    if _model is None:
        import onnxruntime as ort
        o = ort.SessionOptions()
        o.intra_op_num_threads = 1
        _model = (ort.InferenceSession(os.path.join(folder, "model_quantized.onnx"), o, providers=["CPUExecutionProvider"]),
                  json.load(open(os.path.join(folder, "vocab.json"))))
    net, vocab = _model
    y = (x - x.mean()) / (x.std() + 1e-7)
    out = net.run(None, {net.get_inputs()[0].name: y[None].astype(np.float32)})[0][0]
    p = out - np.log(np.exp(out - out.max(1, keepdims=True)).sum(1, keepdims=True)) - out.max(1, keepdims=True)
    # Blanks between all characters: states 2i+1 are characters, even ones are blanks.
    ids = [0]
    for c in chars:
        ids += [vocab[c], 0]
    ids = np.array(ids)
    T, S = len(p), len(ids)
    if T < len(chars):
        return None
    score = np.full(S, -1e9)
    score[0], score[1] = p[0, ids[0]], p[0, ids[1]]
    back = np.zeros((T, S), np.int8)
    same = np.zeros(S, bool)
    same[3:] = (ids[3:] == ids[1:-2]) & (ids[3:] != 0)
    for t in range(1, T):
        one = np.concatenate([[-1e9], score[:-1]])
        two = np.concatenate([[-1e9, -1e9], score[:-2]])
        two[ids == 0] = -1e9
        two[same] = -1e9
        best = np.stack([score, one, two])
        back[t] = best.argmax(0)
        score = best.max(0) + p[t, ids]
    s = S - 1 if score[S - 1] > score[S - 2] else S - 2
    at = [[] for _ in chars]
    for t in range(T - 1, -1, -1):
        if s % 2:
            at[s // 2].append(t)
        s -= int(back[t, s])
    if any(not a for a in at):
        return None
    # Each frame looks at 25 ms of sound, every 20 ms.
    return [np.mean(a) * 0.02 + 0.0125 for a in at]


def shape(chars, i, loud):
    """The mouth for one letter in its word, given how loud it is there (0 to 1), or None if it is silent."""
    c, before, after = chars[i], chars[i - 1], chars[i + 1]
    pair = c + after
    if c == "|" or c == "'":
        return None
    if c in "MBP":
        return SMALL if pair == "PH" else SHUT
    if c == "W":
        return ROUND
    if c == "H" or before == c or pair in ("GH", "KN"):
        return None
    if c == "U" and before == "Q":
        return ROUND
    if c not in VOWELS:
        return SMALL
    # Vowels. A last e isn't said, unless it's all there is ("me", "the").
    j = i
    while chars[j - 1] != "|":
        j -= 1
    end = i
    while chars[end + 1] != "|":
        end += 1
    word = "".join(chars[j:end + 1])
    if c == "E" and i == end and any(v in VOWELS for v in word[:-1]):
        return None
    if c == "Y" and i == j:
        return SMALL
    # "one", "come", "some", "love", "just", "up", "but": an open mouth, not a round one.
    if c == "O" and word in ("COME", "SOME", "DONE", "LOVE", "OTHER", "NOTHING", "SOMETHING", "MOTHER", "GLOVE", "ABOVE", "DOESN'T", "DOES"):
        return OPEN
    if c == "U" and before not in "OAE" and after not in "|EAI" and word not in ("PUT", "PUSH", "PULL", "FULL"):
        return WIDE if loud > 0.6 else OPEN
    if c in "OU":
        return ROUND
    if c == "A":
        return WIDE if loud > 0.45 else OPEN
    if c == "E" and after == "E":
        return SMALL
    if before in "AO" and c in "IY":
        return SMALL
    return OPEN if loud > 0.4 else SMALL


def cues(path, text, voice, folder):
    import soundfile as sf
    from scipy.signal import resample_poly
    x, sr = sf.read(path, dtype="float32")
    if x.ndim > 1:
        x = x.mean(1)
    seconds = len(x) / sr
    g = np.gcd(sr, 16000)
    x = resample_poly(x, 16000 // g, sr // g)
    n = int(np.ceil(seconds / STEP))
    # Loudness around the middle of each step.
    pad = np.concatenate([np.zeros(200), x, np.zeros(1200)])
    rms = np.array([np.sqrt(np.mean(pad[int(i * STEP * 16000):int(i * STEP * 16000) + 800] ** 2)) for i in range(n)])
    loud = np.clip(rms / max(1e-5, np.percentile(rms, 95)), 0, 1)
    chars = letters(text, voice)
    if len(chars) < 3:
        return None
    at = when(x, chars, folder)
    if at is None:
        return None
    marks = []
    for i, c in enumerate(chars):
        if 0 < i < len(chars) - 1:
            s = shape(chars, i, float(loud[min(n - 1, int(at[i] / STEP))]))
            if s is not None:
                marks.append((at[i], s, c in VOWELS))
    line = np.zeros(n, int)
    for k, (t, s, vowel) in enumerate(marks):
        # From between the last letter and this one to between this one and the next; vowels take the larger share.
        a, b = t - 0.1, t + 0.18
        if k:
            t0, _, v0 = marks[k - 1]
            a = max(a, t0 + (t - t0) * (0.65 if v0 and not vowel else 0.35 if vowel and not v0 else 0.5))
        if k + 1 < len(marks):
            t1, _, v1 = marks[k + 1]
            b = min(b, t + (t1 - t) * (0.65 if vowel and not v1 else 0.35 if v1 and not vowel else 0.5))
        lo, hi = int(round((a - AHEAD) / STEP)), int(round((b - AHEAD) / STEP))
        if s == SHUT:
            hi = max(hi, lo + 2)  # lips meeting has to be seen
        line[max(0, lo):max(0, hi)] = s
    # Silence: shut, whatever the letters say.
    quiet = loud < 0.08
    ahead = int(round(AHEAD / STEP))
    for i in range(n):
        if quiet[min(n - 1, i + ahead)] and quiet[i]:
            line[i] = SHUT
    # Nothing shorter than two steps: it goes to the neighbour that is nearest to it.
    i = 0
    while i < n:
        j = i
        while j < n and line[j] == line[i]:
            j += 1
        if j - i < 2 and i > 0 and j < n:
            line[i:j] = line[i - 1] if abs(line[i - 1] - line[i]) <= abs(line[j] - line[i]) else line[j]
        i = j
    line[-1] = SHUT
    return "".join(map(str, line)), chars, at


def one(job):
    voice, text, path, folder = job
    try:
        r = cues(path, text, voice, folder)
    except Exception as e:  # one odd recording shouldn't stop the rest
        print(f"  {voice}: {text}: {e}", flush=True)
        return voice, text, None
    return voice, text, r and r[0]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--jobs", type=int, default=3)
    ap.add_argument("--show", help="print the timing of one line instead")
    args = ap.parse_args()
    ticks = json.load(open(mv.INDEX))
    if args.show:
        path = os.path.join(mv.ASSETS, "sounds", VOICES[0], mv.fnv(args.show) + ".ogg")
        line, chars, at = cues(path, args.show, VOICES[0], args.model)
        print(line)
        print(" ".join(f"{c}{t:.2f}" for c, t in zip(chars, at)))
        return
    known = json.load(open(OUT)) if os.path.exists(OUT) else {}
    done, jobs = {v: {} for v in VOICES}, []
    for (voice, text), _ in mv.collect().items():
        h = mv.fnv(text)
        path = os.path.join(mv.ASSETS, "sounds", voice, h + ".ogg")
        if voice not in VOICES or h not in ticks.get(voice, {}) or not os.path.exists(path):
            continue
        old = known.get(voice, {}).get(h)
        if old and not args.all and old.split(":")[0] == str(ticks[voice][h]):
            done[voice][h] = old
        else:
            jobs.append((voice, text, path, args.model))
    print(f"{len(jobs)} lines to listen to, {sum(map(len, done.values()))} known", flush=True)
    missed = 0
    with cf.ProcessPoolExecutor(args.jobs) as pool:
        for n, (voice, text, line) in enumerate(pool.map(one, jobs, chunksize=8)):
            if line:
                h = mv.fnv(text)
                done[voice][h] = f"{ticks[voice][h]}:{line}"
            else:
                missed += 1
            if n % 200 == 199:
                print(f"{n + 1}/{len(jobs)}", flush=True)
    with open(OUT, "w") as f:
        json.dump(done, f, indent=0, sort_keys=True)
        f.write("\n")
    print(f"{sum(map(len, done.values()))} lines, {missed} without")


if __name__ == "__main__":
    main()
