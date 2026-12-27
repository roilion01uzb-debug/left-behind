#!/usr/bin/env python3
"""Herobrine's recordings, since his recast of 2026-12-27: a deep Danish man, played like a calm film villain.

He is nobody. VoxCPM2 (Apache-2.0) made him up from a written description and had him say a few lines in Danish; then the
same model went on in English in the same voice, which is where his accent comes from: asked for an accent in words, these
models answer in plain American. tools/voices/herobrine.wav is him, in English, and tools/voices/herobrine.txt what he
says in it. Every line is a continuation of that recording, so he is always the same man in the same mood.

A speech recogniser listens to each line, on its own and the way the player hears it with a lot of noise around him, because a
game is never quiet. If the words don't match, or it isn't his pitch, the line is recorded again with another seed, up to
five times, and the best one is kept.

  python3 tools/make_his_voice.py --model <VoxCPM2 folder> --ears <faster-whisper folder> --keep <folder> [--only story]

That makes the recordings as they come from him: his story lines into <folder>, his 60 phrases for Dread into
dread/tools/lines. What the player hears has gone through his_voice in dread/tools/make_sounds.py, which takes a minute:

  python3 tools/make_his_voice.py --keep <folder> --finish     his story lines into the mod
  python3 dread/tools/make_sounds.py lines                     his phrases into Dread

It takes about three times as long as he speaks on four CPU cores, and 7 GB of memory. It saves every line at once, so stop
it whenever you like and run it again.
"""
import argparse
import fcntl
import functools
import importlib.util
import json
import os
import re
import sys
import time
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from scipy.signal import resample_poly

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
sys.path.insert(0, HERE)
import make_voice as mv  # noqa: E402

LINES = os.path.join(ROOT, "dread", "tools", "lines")
REF = os.path.join(HERE, "voices", "herobrine.wav")
SR = 24000
NOISE = -9  # dB, against him
LOUD = -17.3  # dB; he has a lot of bass, which counts here and not to the ear


def spoken(text):
    """He writes small and without full stops, but a sentence has to look like one to be read like one."""
    s = re.sub(r"\s+", " ", mv.spoken_text(text).replace("...", ".")).strip(" ,.")
    s = re.sub(r"\bi\b", "I", s)
    s = re.sub(r"(^|[.!?] )([a-z])", lambda m: m[1] + m[2].upper(), s)
    return s if re.search(r"[.!?]$", s) else s + "."


def everything():
    """All he says, as {name: text}: story/<hash> for the story lines, dread/<phrase> for Dread's."""
    said = {"story/" + mv.fnv(text): spoken(text) for (speaker, text) in mv.collect() if speaker == "herobrine"}
    lang = json.load(open(os.path.join(ROOT, "dread/src/client/resources/assets/dread/lang/en_us.json")))
    for key, subtitle in lang.items():
        if key.startswith("subtitles.dread.whisper."):
            said["dread/" + key.rsplit(".", 1)[1]] = spoken(re.search("“(.*)”", subtitle)[1])
    for name, _, text in mv.EFFECTS:
        if name.startswith("herobrine/whisper_"):
            said["dread/mod_" + name.rsplit("_", 1)[1]] = spoken(text)
    return said


class Ears:
    def __init__(self, folder, threads):
        from faster_whisper import WhisperModel
        self.model = WhisperModel(folder, device="cpu", compute_type="int8", cpu_threads=threads)

    def hear(self, y):
        said = " ".join(s.text.strip() for s in self.model.transcribe(y.astype(np.float32), language="en", beam_size=5)[0])
        return re.sub(r"\b\d\b", lambda m: "zero one two three four five six seven eight nine".split()[int(m[0])], said)

    def check(self, x, sr, text):
        """How well the words came through (0 to 1) on their own and in noise, what was heard, and how high he spoke."""
        import librosa
        from make_voice_natural import match, words
        y = librosa.resample(x, orig_sr=sr, target_sr=16000)
        heard = self.hear(y)
        pitch, voiced, _ = librosa.pyin(y, fmin=45, fmax=300, sr=16000, frame_length=2048)
        pitch = float(np.median(pitch[voiced])) if voiced.any() else 0.0
        alone = match(text, heard)
        if not 58 < pitch < 115 or len(x) / sr > 2.5 + 1.3 * len(words(text)):
            alone *= 0.8
        y = librosa.resample(played(x, sr), orig_sr=mv.SR, target_sr=16000)
        y = np.pad(y / np.sqrt(np.mean(y[np.abs(y) > 0.02 * np.abs(y).max()] ** 2)) * 0.1, 8000)
        rain = np.fft.rfft(np.random.default_rng(1).standard_normal(len(y)))
        rain = np.fft.irfft(rain / np.sqrt(np.maximum(np.arange(len(rain)) * 16000 / len(y), 20)), len(y))
        noisy = match(text, self.hear(y + rain / rain.std() * 0.1 * 10 ** (NOISE / 20)))
        return alone, noisy, heard, pitch


class Him:
    def __init__(self, model):
        import torch
        if not hasattr(torch.jit, "script"):
            torch.jit.script = lambda f=None, *a, **k: f  # newer versions of torch no longer have it
        from voxcpm import VoxCPM
        torch.set_num_threads(1)  # until every copy of him is awake: a copy can't use threads that were started before it
        self.torch = torch
        self.model = VoxCPM.from_pretrained(model, load_denoiser=False, optimize=False)
        self.sr = self.model.tts_model.sample_rate

    def wake(self, ears, threads):
        self.torch.set_num_threads(threads)
        self.ears = Ears(ears, threads)
        # He only has to be listened to once.
        self.himself = self.model.tts_model.build_prompt_cache(prompt_text=open(REF[:-4] + ".txt").read().strip(), prompt_wav_path=REF,
                                                              reference_wav_path=REF)

    def say(self, text, seed):
        self.torch.manual_seed(seed)
        np.random.seed(seed)
        n = len(text.split())
        wav, *_ = self.model.tts_model.generate_with_prompt_cache(target_text=" " + text, prompt_cache=self.himself, min_len=2, max_len=24 + 9 * n,
                                                                  inference_timesteps=10, cfg_value=2.0, retry_badcase=False)
        return wav.squeeze().float().cpu().numpy()

    def record(self, text, first=1, tries=5):
        import librosa
        best = None
        for seed in range(first, first + tries):
            x = self.say(text, seed * 7)
            if len(x) < self.sr * 0.15:
                continue
            x, _ = librosa.effects.trim(x, top_db=45)
            alone, noisy, heard, pitch = self.ears.check(x, self.sr, text)
            if best is None or alone * 2 + noisy > best[0] * 2 + best[1]:
                best = (alone, noisy, heard, pitch, seed, x)
            if best[0] > 0.93 and best[1] > 0.8:
                break
        return best


@functools.lru_cache
def dread_sounds():
    """dread/tools/make_sounds.py; there is one with the same name in here."""
    spec = importlib.util.spec_from_file_location("dread_sounds", os.path.join(ROOT, "dread", "tools", "make_sounds.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def played(x, sr):
    """What the player hears of a recording."""
    tape = dread_sounds()
    x = resample_poly(x, tape.SR // 300, sr // 300)
    x = tape.his_voice(tape.fade(tape.hp(x / (np.abs(x).max() + 1e-9), 60), 0.01, 0.06))
    return resample_poly(x, mv.SR // 300, tape.SR // 300)


def finish(job):
    """One story line the way it sounds in the game, as loud as all his others. Hands back how long it lasts, in ticks."""
    text, take, path = job
    x = played(np.load(take), SR)
    x = x / (np.sqrt(np.mean(x[np.abs(x) > 0.02 * np.abs(x).max()] ** 2)) + 1e-9) * 10 ** (LOUD / 20)
    if np.abs(x).max() > 0.95:
        x = np.tanh(x / np.abs(x).max() * 1.2) / np.tanh(1.2) * 0.95
    x = np.concatenate((np.zeros(int(mv.SR * (0.3 if text.startswith("...") else 0.02))), x)).astype(np.float32)
    mv.encode(x, path)
    return int(np.ceil(len(x) / mv.SR * 20))


def finish_all(keep):
    folder = os.path.join(mv.ASSETS, "sounds", "herobrine")
    jobs = {mv.fnv(text): (text, os.path.join(keep, mv.fnv(text) + ".npy"), os.path.join(folder, mv.fnv(text) + ".ogg"))
            for (speaker, text) in mv.collect() if speaker == "herobrine"}
    missing = [text for text, take, _ in jobs.values() if not os.path.exists(take)]
    if missing:
        sys.exit(f"{len(missing)} lines aren't recorded yet, such as: {missing[0]}")
    with ProcessPoolExecutor(4) as pool:
        ticks = dict(zip(jobs, pool.map(finish, jobs.values())))
    for path, indent, put in ((mv.INDEX, 1, lambda all_: all_.__setitem__("herobrine", ticks)),
                              (os.path.join(mv.ASSETS, "sounds.json"), 1, lambda all_: all_.update(
                                  {f"herobrine.{h}": {"sounds": [{"name": f"leftbehind_voice:herobrine/{h}", "attenuation_distance": 40}]} for h in ticks}))):
        whole = json.load(open(path))
        put(whole)
        with open(path + ".new", "w") as f:
            json.dump(whole, f, indent=indent, sort_keys=True)
        os.replace(path + ".new", path)
    print(f"{len(ticks)} story lines, {sum(ticks.values()) / 20:.0f} seconds")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", help="the VoxCPM2 folder")
    ap.add_argument("--ears", help="a faster-whisper folder, small.en or better")
    ap.add_argument("--keep", required=True, help="where the story lines go, and the notes on all of them (heard.json)")
    ap.add_argument("--only", help="only names that start with this, such as story or dread/ghost")
    ap.add_argument("--again", type=float, default=0, help="record lines again that were understood worse than this")
    ap.add_argument("--seed", type=int, default=1, help="the first take to try; with --again, start where the last time ended")
    ap.add_argument("--lines", type=int, help="only this many")
    ap.add_argument("--threads", type=int, default=4)
    ap.add_argument("--copies", type=int, default=2, help="how many record side by side")
    ap.add_argument("--finish", action="store_true", help="put the story lines into the mod instead of recording")
    ap.add_argument("--listen", action="store_true", help="only listen to what is recorded again, after a change to his_voice")
    args = ap.parse_args()
    if args.finish:
        return finish_all(args.keep)
    import librosa
    import soundfile as sf

    os.makedirs(args.keep, exist_ok=True)
    notes = os.path.join(args.keep, "heard.json")
    heard = json.load(open(notes)) if os.path.exists(notes) else {}
    said = everything()
    if args.listen:
        said = {}
    todo = [(k, v) for k, v in said.items() if k.startswith(args.only or "")
            and (k not in heard or heard[k]["text"] != v or min(heard[k]["alone"], heard[k]["noisy"]) < args.again)][:args.lines]
    print(f"{len(todo)} lines to record, {len(said) - len(todo)} left alone", flush=True)
    if not todo and not args.listen:
        return
    if args.listen:
        ears = Ears(args.ears, args.threads)
        for name, note in heard.items():
            x = np.load(os.path.join(args.keep, name[6:] + ".npy")) if name.startswith("story/") else sf.read(os.path.join(LINES, name[6:] + ".wav"))[0]
            alone, noisy, words, pitch = ears.check(x.astype(np.float32), SR, note["text"])
            heard[name] = {"text": note["text"], "heard": words, "alone": round(alone, 2), "noisy": round(noisy, 2), "pitch": round(pitch), "take": note["take"], "seconds": note["seconds"]}
            print(f"{alone:.2f} {noisy:.2f} {pitch:.0f} Hz | {note['text']} | {words}", flush=True)
        with open(notes, "w") as f:
            json.dump(heard, f, indent=1, sort_keys=True)
        return
    him = Him(args.model)
    # Copies of this program share the memory he takes up, and two of them with half the threads each get more done than one.
    mine, copies = 0, []
    for i in range(1, args.copies):
        pid = os.fork()
        if pid == 0:
            mine, copies = i, []
            break
        copies.append(pid)
    him.wake(args.ears, max(1, args.threads // args.copies))
    todo, started, seconds = todo[mine::args.copies], time.time(), 0.0
    for n, (name, text) in enumerate(todo, 1):
        alone, noisy, words, pitch, seed, x = him.record(text, args.seed)
        old = heard.get(name, {})
        if old.get("text") == text and "noisy" in old and old["alone"] * 2 + old["noisy"] >= alone * 2 + noisy:
            continue
        seconds += len(x) / him.sr
        x = librosa.resample(x, orig_sr=him.sr, target_sr=SR).astype(np.float32)
        x = x / (np.abs(x).max() + 1e-9) * 0.9
        if name.startswith("story/"):
            np.save(os.path.join(args.keep, name[6:] + ".npy"), x)
        else:
            sf.write(os.path.join(LINES, name[6:] + ".wav"), x, SR)
        with open(notes + ".lock", "w") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX)
            heard = json.load(open(notes)) if os.path.exists(notes) else {}
            heard[name] = {"text": text, "heard": words, "alone": round(alone, 2), "noisy": round(noisy, 2), "pitch": round(pitch), "take": seed, "seconds": round(len(x) / SR, 1)}
            with open(notes + ".new", "w") as f:
                json.dump(heard, f, indent=1, sort_keys=True)
            os.replace(notes + ".new", notes)
        print(f"{n}/{len(todo)} {(time.time() - started) / 60:.1f} min, {seconds:.0f} s of speech | {alone:.2f} {noisy:.2f} {pitch:.0f} Hz, take {seed} | {text} | {words}", flush=True)
    if mine:
        os._exit(0)
    for pid in copies:
        os.waitpid(pid, 0)


if __name__ == "__main__":
    main()
