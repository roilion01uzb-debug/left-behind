#!/usr/bin/env python3
"""The natural voices (0.9.9): Steve, Rana, the other witnesses and Alex, recorded with Chatterbox Turbo (MIT licence).

Every speaker has one reference recording in tools/voices/<speaker>.wav. Those were designed from a written description
of the person with Qwen3-TTS VoiceDesign (Apache-2.0), so none of them is anybody's real voice. Chatterbox speaks each
line in that voice, and the line is then listened to by a speech recogniser: if the words don't match, it is recorded
again with another seed, up to four times, and the best one is kept.

Herobrine too, since 1.2: a deep, rough man, close by and without any echo (picked 2026-12-26). What Chatterbox
records for him goes through the same tape machine as his lines in Dread: lower, with a bigger chest and a recorded throat
singer exactly under his words (his_voice in dread/tools/make_sounds.py, which also downloads the singer the first time).

It is slow (two to three times the length of the speech on a few CPU cores), so it saves as it goes: stop it whenever
you like and run it again, and it carries on where it was. What each line was recorded with is kept in
tools/voices/done.json; a line is only recorded again if its text, its mood or its speaker's reference changed.

  python3 tools/make_voice_natural.py --model <chatterbox-turbo folder> [--speaker steve] [--minutes 60] [--lines 3]

With --keep <folder>, what Herobrine's recordings were before the tape machine stays in that folder, and is used again
the next time: change HIS below when his_voice changes, and all his lines are done in a minute or two.
"""
import argparse
import difflib
import fcntl
import hashlib
import json
import os
import re
import sys
import tempfile
import time

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
import make_voice as mv  # noqa: E402

VOICES = os.path.join(os.path.dirname(__file__), "voices")
DONE = os.path.join(VOICES, "done.json")
SPEAKERS = ("steve", "rana", "black_steve", "beast_boy", "cartographer", "alex", "herobrine")
POSSESSED = "_p"  # the same person with him behind the voice: the same reference, and a second, lower voice under it

# How each mood is spoken: how freely the voice moves (temperature), how loud it ends up, and what it does before the
# words. Turbo reads [sigh], [gasp] and [chuckle] as sounds, not words. Used sparingly: one line in a few.
MOODS = {
    #           temperature  gain  before (chance)
    "calm":     (0.75, -20, None, 0.0),
    "curious":  (0.85, -20, None, 0.0),
    "warm":     (0.85, -19, "[chuckle]", 0.12),
    "sad":      (0.70, -23, "[sigh]", 0.30),
    "hushed":   (0.65, -25, None, 0.0),
    "scared":   (0.90, -21, "[gasp]", 0.20),
    "panic":    (1.00, -17, "[gasp]", 0.25),
    "angry":    (0.95, -17, None, 0.0),
    "cold":     (0.60, -21, None, 0.0),
    "herobrine": (0.65, -19, None, 0.0),
}

# Steve and Rana talk like people, not like actors ("why is she forcing or pretending to talk?"): how little and how much
# their voices may move whatever the mood, no sighs or gasps before the words, and a trace of the room they're in.
# These are the numbers of the samples that were picked. Steve since 1.2: a warm, tired, dry man in his late forties.
PLAIN = {"steve": (0.75, 0.88), "rana": (0.70, 0.80)}


# Which version of his_voice Herobrine's lines went through.
HIS = "rasp1"

# Said the way people say it, whatever the subtitle spells out.
SHORT = [
    (r"\b(I) am\b(?=\s\w)", r"\1'm"), (r"\b(you|we|they) are\b(?=\s\w)", r"\1're"),
    (r"\b(do|does|did|is|are|was|were|have|has|had|would|could|should) not\b", r"\1n't"),
    (r"\bcan ?not\b", "can't"), (r"\bwill not\b", "won't"), (r"\b(I|you|he|she|it|we|they) will\b(?=\s\w)", r"\1'll"),
]
NAMES = {"I", "Steve", "Herobrine", "Rana", "Alex", "Black", "Beast"}


def flowing(s, join=True):
    """Written lines are full of full stops, and stopping at every one of them is what sounds read out. People run a
    short sentence into the one next to it: "Hey. You're back." is said "Hey, you're back." One at a time, though."""
    for a, b in SHORT:
        s = re.sub(a, b, s)
    if not join:
        return s
    parts = re.split(r"(?<=[.])\s+", s)
    out, joined = parts[0], False
    for part in parts[1:]:
        last = re.split(r"[.!?]\s+", out)[-1]
        short = len(part.split()) <= 4 or len(last.split()) <= 2
        if short and not joined and out.endswith(".") and not out.endswith("..") and part[0] != "." and len(last.split()) < 14:
            first = re.split(r"[ ,.!?']", part)[0]
            out = out[:-1] + ", " + (part if first in NAMES else part[0].lower() + part[1:])
            joined = True
        else:
            out += " " + part
            joined = False
    return out


def spoken(text, speaker=""):
    """What the model reads: no stage marks, shouting in normal case, and pauses it understands."""
    if speaker == "herobrine":
        # He never hurries on to the next sentence, and he writes small; a sentence still has to look like one to be read.
        s = re.sub(r"\s+", " ", mv.spoken_text(text).replace("...", ".")).strip(" ,.")
        s = re.sub(r"\bi\b", "I", s)
        s = re.sub(r"(^|[.!?] )([a-z])", lambda m: m[1] + m[2].upper(), s)
        return s if re.search(r"[.!?]$", s) else s + "."
    s = re.sub(r"([.!?])\s*\.\.\.\s*(\w)", lambda m: m[1] + " " + m[2].upper(), mv.spoken_text(text))
    s = flowing(s, join=speaker != "steve")  # he takes his time, and his voice runs them together by itself
    s = re.sub(r"^\.\.\.\s*", "", s)
    s = s.replace("...", ", ").replace(" ,", ",").replace(",,", ",")
    s = re.sub(r"\s+", " ", s).strip(" ,")
    return s if re.search(r"[.!?]$", s) else s + "."


def words(text):
    return re.sub(r"[^a-z0-9' ]", " ", text.lower()).split()


def match(want, got):
    """How much of the line was understood, 0 to 1. Short words the recogniser spells differently barely count."""
    return difflib.SequenceMatcher(None, " ".join(words(want)), " ".join(words(got))).ratio()


class Booth:
    def __init__(self, folder, threads, half=False):
        import librosa
        import torch
        from chatterbox.tts_turbo import ChatterboxTurboTTS
        from faster_whisper import WhisperModel
        torch.set_num_threads(threads)
        self.torch = torch
        self.model = ChatterboxTurboTTS.from_local(folder, "cpu")
        # On a CPU these two hand back doubles, which the rest of the model won't take.
        loud, resample = self.model.norm_loudness, librosa.resample
        self.model.norm_loudness = lambda *a, **k: loud(*a, **k).astype("float32")
        librosa.resample = lambda *a, **k: resample(*a, **k).astype("float32")
        self.librosa = librosa
        self.ears = WhisperModel("base.en", device="cpu", compute_type="int8", cpu_threads=2)
        self.speaker = None
        if half:
            # Half precision for the part that decides what to say and how: a third faster on a CPU made for it, and the
            # chances it picks from move by less than a hundredth.
            brain = self.model.t3.tfmr.to(torch.bfloat16)
            think = brain.forward

            def in_half(*a, inputs_embeds=None, **k):
                out = think(*a, inputs_embeds=inputs_embeds.to(torch.bfloat16), **k)
                out.last_hidden_state = out.last_hidden_state.float()
                return out
            brain.forward = in_half
        # What the first half of the model wrote ahead for the next take (see ahead()), or nothing.
        self.ready = None
        alone = self.model.t3.inference_turbo

        def words_to_sound(*a, **k):
            tokens, self.ready = self.ready, None
            return tokens if tokens is not None else alone(*a, **k)
        self.model.t3.inference_turbo = words_to_sound
        # A small room: a fifth of a second of soft echo, always the same one.
        sr = self.model.sr
        n = int(sr * 0.18)
        room = np.random.default_rng(3).standard_normal(n) * np.exp(-np.arange(n) / (sr * 0.035))
        room[:int(sr * 0.004)] = 0
        room = np.convolve(room, np.ones(6) / 6, "same")
        self.room = (room / np.sqrt((room ** 2).sum())).astype(np.float32)

    def sit(self, speaker):
        """The voice only has to be learned once per speaker."""
        if speaker != self.speaker:
            self.model.prepare_conditionals(os.path.join(VOICES, speaker + ".wav"))
            self.speaker = speaker

    def plan(self, speaker, text, mood):
        """What is really said, how freely, and the dice for it."""
        taken = speaker.endswith(POSSESSED)
        temperature, _, before, chance = MOODS["cold" if taken else mood]
        if speaker in PLAIN:
            low, high = PLAIN[speaker]
            temperature, before = min(max(temperature, low), high), None
        want = spoken(text, speaker)
        seed = int(mv.fnv(speaker + text), 16) % (2 ** 31)
        rng = np.random.default_rng(seed)
        line = f"{before} {want}" if before and rng.random() < chance else want
        return want, line, temperature, seed, rng

    def tokens(self, line):
        from chatterbox.tts_turbo import punc_norm
        return self.model.tokenizer(punc_norm(line), return_tensors="pt").input_ids

    def ahead(self, speaker, lines, temperature, seed):
        """
        The first half of the model for several lines of the same length at once. On a CPU almost all of its time goes into
        fetching its weights from memory, and eight lines need them only once. The numbers are the same as one by one.
        """
        from transformers.generation.logits_process import (LogitsProcessorList, RepetitionPenaltyLogitsProcessor, TemperatureLogitsWarper,
                                                            TopKLogitsWarper, TopPLogitsWarper)
        torch, t3 = self.torch, self.model.t3
        self.sit(speaker.removesuffix(POSSESSED))
        with torch.inference_mode():
            torch.manual_seed(seed)
            text = torch.cat([self.tokens(line) for line in lines])
            rules = LogitsProcessorList([TemperatureLogitsWarper(temperature), TopKLogitsWarper(1000), TopPLogitsWarper(0.95),
                                         RepetitionPenaltyLogitsProcessor(1.2)])
            start = t3.hp.start_speech_token * torch.ones_like(text[:, :1])
            embeds, _ = t3.prepare_input_embeds(t3_cond=self.model.conds.t3, text_tokens=text, speech_tokens=start, cfg_weight=0.0)
            said, past, over = [], None, torch.zeros(len(lines), dtype=torch.bool)
            for _ in range(90 + 16 * max(len(words(line)) for line in lines)):
                out = t3.tfmr(inputs_embeds=embeds, past_key_values=past, use_cache=True)
                past = out.past_key_values
                logits = rules(torch.cat(said, dim=1) if said else start, t3.speech_head(out[0][:, -1:])[:, -1, :])
                new = torch.multinomial(torch.softmax(logits, dim=-1), num_samples=1)
                said.append(new)
                over |= new[:, 0] == t3.hp.stop_speech_token
                if over.all():
                    break
                embeds = t3.speech_emb(new)
            said = torch.cat(said, dim=1)
            ends = [(row == t3.hp.stop_speech_token).nonzero() for row in said]
            return [row[:int(end[0])].unsqueeze(0) if len(end) else row.unsqueeze(0) for row, end in zip(said, ends)]

    def hear(self, x):
        y = self.librosa.resample(x, orig_sr=self.model.sr, target_sr=16000)
        segments, _ = self.ears.transcribe(y, language="en", beam_size=1)
        return " ".join(s.text.strip() for s in segments)

    def record(self, speaker, text, mood, ready=None):
        taken = speaker.endswith(POSSESSED)
        self.sit(speaker.removesuffix(POSSESSED))
        gain = MOODS["cold" if taken else mood][1]
        want, line, temperature, seed, rng = self.plan(speaker, text, mood)
        tape = self.tape(speaker, text)
        if tape and os.path.exists(tape):
            x = np.load(tape)
            return self.finish(self.his(x), gain, text, rng), match(want, self.hear(x))
        best = None
        for attempt in range(4):
            self.torch.manual_seed(seed + attempt)
            self.ready = ready if attempt == 0 else None
            wav = self.model.generate(line if attempt < 2 else want, temperature=max(0.5, temperature - 0.1 * attempt))
            x = wav.squeeze().numpy().astype(np.float32)
            score = match(want, self.hear(x))
            # A take that goes on long after the words are over has something in it that isn't a word.
            if len(x) / self.model.sr > 2.5 + len(words(want)) / 1.6:
                score *= 0.7
            if best is None or score > best[0]:
                best = (score, x)
            if score > (0.86 if len(words(want)) > 3 else 0.7):
                break
        score, x = best
        x, _ = self.librosa.effects.trim(x, top_db=42)
        if taken:
            x = self.taken(x)
        if speaker == "herobrine":
            if tape:
                np.save(tape, x)
            x = self.his(x)
        if speaker in PLAIN:
            x = x + 0.10 * np.convolve(x, self.room)[:len(x)]
        return self.finish(x, gain, text, rng), score

    def tape(self, speaker, text):
        """Where Herobrine's own recording of this line is kept, if they are kept."""
        return os.path.join(self.keep, mv.fnv(text) + ".npy") if self.keep and speaker == "herobrine" else None

    def his(self, x):
        """The same voice as in Dread."""
        sys.path.insert(0, os.path.join(mv.ROOT, "dread", "tools"))
        import make_sounds as tape
        x = self.librosa.resample(x, orig_sr=self.model.sr, target_sr=tape.SR)
        x = tape.hp(x / (np.abs(x).max() + 1e-9), 60)
        x = tape.his_voice(tape.fade(x, 0.01, 0.06))
        return self.librosa.resample(tape.norm(x, 0.88, 0.2).astype(np.float32), orig_sr=tape.SR, target_sr=self.model.sr)

    def taken(self, x):
        """Slower, and a second voice underneath that is lower and comes a moment late."""
        sr = self.model.sr
        x = self.librosa.effects.time_stretch(x, rate=0.9)
        under = self.librosa.effects.pitch_shift(x, sr=sr, n_steps=-7)
        late = int(sr * 0.035)
        out = np.zeros(len(x) + late, dtype=np.float32)
        out[:len(x)] += x * 0.75
        out[late:] += under[:len(x)] * 0.8
        return out

    def finish(self, x, gain, text, rng):
        """The same loudness for every line of a mood, a beat of silence where the line starts with one, soft ends."""
        x = self.librosa.resample(x, orig_sr=self.model.sr, target_sr=mv.SR) if self.model.sr != mv.SR else x
        rms = np.sqrt(np.mean(x[np.abs(x) > 0.004] ** 2)) + 1e-9
        x = x / rms * 10 ** (gain / 20)
        peak = np.max(np.abs(x))
        if peak > 0.95:
            x = np.tanh(x / peak * 1.2) / np.tanh(1.2) * 0.95
        fade = int(mv.SR * 0.012)
        x[:fade] *= np.linspace(0, 1, fade)
        x[-fade:] *= np.linspace(1, 0, fade)
        lead = 0.3 if text.startswith("...") else 0.02
        return np.concatenate((np.zeros(int(mv.SR * lead)), x, np.zeros(int(mv.SR * 0.12)))).astype(np.float32)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True, help="the chatterbox-turbo folder")
    ap.add_argument("--speaker", choices=SPEAKERS, help="only this one")
    ap.add_argument("--minutes", type=float, default=1e9, help="stop after this long (it carries on next time)")
    ap.add_argument("--lines", type=int, help="only this many lines of each speaker, to listen to")
    ap.add_argument("--part", default="1/1", help="which share of the work, such as 1/2 and 2/2 to record with two at once")
    ap.add_argument("--threads", type=int, default=3)
    ap.add_argument("--half", action="store_true", help="half precision where it doesn't matter, for a CPU with bfloat16")
    ap.add_argument("--keep", help="a folder for Herobrine's recordings as they were before the tape machine")
    ap.add_argument("--batch", type=int, default=16, help="how many lines of the same length to start at once")
    args = ap.parse_args()

    done = json.load(open(DONE)) if os.path.exists(DONE) else {}
    refs = {}
    for sp in SPEAKERS:
        path = os.path.join(VOICES, sp + ".wav")
        if os.path.exists(path):
            refs[sp] = hashlib.sha1(open(path, "rb").read()).hexdigest()[:8]
    todo, kept = [], 0
    for (speaker, text), mood in mv.collect().items():
        person = speaker.removesuffix(POSSESSED)
        if person not in refs or args.speaker and person != args.speaker:
            continue
        mood = mood if mood in MOODS else "calm"
        key, made = f"{speaker}/{mv.fnv(text)}", f"{refs[person]} {mood}" + (f" {HIS}" if speaker == "herobrine" else "")
        path = os.path.join(mv.ASSETS, "sounds", speaker, mv.fnv(text) + ".ogg")
        if done.get(key, {}).get("made") == made and os.path.exists(path):
            kept += 1
        else:
            todo.append((speaker, text, mood, key, made, path))
    # One speaker after another, so each voice is only learned once.
    todo.sort(key=lambda i: SPEAKERS.index(i[0].removesuffix(POSSESSED)))
    if args.lines:
        count = {}
        for i in todo:
            count.setdefault(i[0], []).append(i)
        todo = [i for some in count.values() for i in some[:args.lines]]
    print(f"{len(todo)} lines to record in all, {kept} done", flush=True)
    if not todo:
        return
    booth = Booth(args.model, args.threads, args.half)
    booth.keep = args.keep
    if args.keep:
        os.makedirs(args.keep, exist_ok=True)
    started = time.time()
    seconds = 0.0

    index, sounds, news = {}, {}, {}

    def save():
        """Adds what this one recorded to what's on disk, so two can work side by side."""
        with open(os.path.join(tempfile.gettempdir(), "leftbehind-voices.lock"), "w") as lock:
            fcntl.flock(lock, fcntl.LOCK_EX)
            for path, mine, indent in ((mv.INDEX, index, 1), (os.path.join(mv.ASSETS, "sounds.json"), sounds, 1), (DONE, news, 0)):
                whole = json.load(open(path)) if os.path.exists(path) else {}
                for k, v in mine.items():
                    if mine is index:
                        whole.setdefault(k, {}).update(v)
                    else:
                        whole[k] = v
                with open(path + ".new", "w") as f:
                    json.dump(whole, f, indent=indent, sort_keys=True)
                os.replace(path + ".new", path)

    # Lines of the same length, said as freely as each other, go together.
    alike = {}
    for item in todo:
        _, line, temperature, _, _ = booth.plan(*item[:3])
        alike.setdefault((SPEAKERS.index(item[0].removesuffix(POSSESSED)), temperature, booth.tokens(line).shape[1]), []).append(item)
    groups = [some[i:i + args.batch] for _, some in sorted(alike.items(), key=lambda g: g[0]) for i in range(0, len(some), args.batch)]
    part, parts = (int(i) for i in args.part.split("/"))
    groups = groups[part - 1::parts]
    todo = [item for some in groups for item in some]
    print(f"{len(todo)} of them here, in {len(groups)} groups", flush=True)

    def takes():
        for some in groups:
            ready = [None] * len(some)
            tapes = [booth.tape(speaker, text) for speaker, text, *_ in some]
            if len(some) > 1 and not all(t and os.path.exists(t) for t in tapes):
                plans = [booth.plan(*item[:3]) for item in some]
                ready = booth.ahead(some[0][0], [p[1] for p in plans], plans[0][2], plans[0][3])
            yield from zip(some, ready)

    for n, ((speaker, text, mood, key, made, path), ready) in enumerate(takes()):
        x, score = booth.record(speaker, text, mood, ready)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        mv.encode(x, path)
        h = mv.fnv(text)
        index.setdefault(speaker, {})[h] = int(np.ceil(len(x) / mv.SR * 20))
        sounds[f"{speaker}.{h}"] = {"sounds": [{"name": f"leftbehind_voice:{speaker}/{h}", "attenuation_distance": 40}]}
        news[key] = {"made": made, "heard": round(score, 2)}
        seconds += len(x) / mv.SR
        if score < 0.75:
            print(f"  check by ear ({score:.2f}) {speaker}: {text}", flush=True)
        if n % 10 == 9:
            save()
            print(f"{n + 1}/{len(todo)}, {seconds / 60:.1f} min of speech in {(time.time() - started) / 60:.1f} min", flush=True)
        if time.time() - started > args.minutes * 60:
            break
    save()
    print(f"stopped at {n + 1}/{len(todo)}", flush=True)


if __name__ == "__main__":
    main()
