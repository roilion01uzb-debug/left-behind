package dev.leftbehind.client.beatbox;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;

/**
 * Picks the tune out of a disc, by ear: the line of held notes that stands out from everything around it. It listens to the
 * disc in the player's own game, so it works for any disc from any mod, and no music comes with the mod itself. For the
 * game's own discs beatbox/discs.json says where the part starts that everybody knows, and how high it goes.
 */
final class TuneFinder {
    private static final int RATE = 11025;
    private static final int WINDOW = 2048;
    private static final int FFT = 4096;
    private static final int HOP = 256;
    private static final double FRAMES = RATE / (double) HOP;
    private static final Identifier GUIDE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "beatbox/discs.json");
    /** Seconds of a disc nobody has written a guide for that he listens to, and how much of it he keeps. */
    private static final double LONGEST = 200, PHRASE = 16;

    private static final Map<Identifier, CompletableFuture<Tune>> KNOWN = new ConcurrentHashMap<>();

    /** Where to listen in a disc: seconds, lowest and highest note, and how sure he has to be to change to another note. */
    private record Guide(double from, double to, int low, int high, double change, double rest) {
        static final Guide NONE = new Guide(0, LONGEST, 57, 81, 1.6, 0.3);
    }

    private TuneFinder() {}

    static void forget() {
        KNOWN.clear();
    }

    /** The tune of this disc, found once and then remembered. Empty if it has none. */
    static CompletableFuture<Tune> find(Identifier disc) {
        return KNOWN.computeIfAbsent(disc, id -> CompletableFuture.supplyAsync(() -> {
            try {
                Minecraft client = Minecraft.getInstance();
                WeighedSoundEvents event = client.getSoundManager().getSoundEvent(id);
                Sound sound = event == null ? null : event.getSound(RandomSource.create(0));
                if (sound == null) return Tune.NONE;
                ResourceManager resources = client.getResourceManager();
                Guide guide = guide(resources, id);
                // Drums need the top of the sound, the tune doesn't.
                float[] full = listen(resources, sound.getPath(), guide == null ? Guide.NONE : guide), music = resample(full, BeatFinder.RATE, RATE);
                List<Note> notes = guide == null ? best(music) : line(music, guide);
                if (notes.isEmpty()) return Tune.NONE;
                double from = guide == null ? Math.max(0, notes.getFirst().start() - 0.3) : 0, to = guide == null ? from + PHRASE + 1 : guide.to - guide.from;
                Tune.Beat beat = BeatFinder.find(Arrays.copyOfRange(full, (int) (from * BeatFinder.RATE), Math.min(full.length, (int) (to * BeatFinder.RATE))));
                LeftBehind.LOGGER.debug("The tune of {}: {} notes, {} beats a minute", id, notes.size(), beat.tempo());
                return new Tune(notes.stream().map(n -> new Note(n.pitch(), n.start() - from, n.end() - from)).toList(), beat);
            } catch (IOException | RuntimeException e) {
                LeftBehind.LOGGER.warn("Steve can't make out the tune of {}: {}", id, e.toString());
                return Tune.NONE;
            }
        }, Util.backgroundExecutor()));
    }

    private static Guide guide(ResourceManager resources, Identifier disc) throws IOException {
        var file = resources.getResource(GUIDE);
        if (file.isEmpty()) return null;
        try (BufferedReader in = file.get().openAsReader()) {
            JsonObject all = JsonParser.parseReader(in).getAsJsonObject();
            if (!all.has(disc.toString())) return null;
            JsonObject g = all.getAsJsonObject(disc.toString());
            return new Guide(g.get("from").getAsDouble(), g.get("to").getAsDouble(), g.get("low").getAsInt(), g.get("high").getAsInt(),
                    g.has("change") ? g.get("change").getAsDouble() : 1.6, g.has("rest") ? g.get("rest").getAsDouble() : 0.3);
        }
    }

    // ---- hearing it --------------------------------------------------------------------------------------------

    /** The part of the disc the guide points at, in one channel. */
    private static float[] listen(ResourceManager resources, Identifier path, Guide guide) throws IOException {
        try (InputStream in = resources.open(path); JOrbisAudioStream disc = new JOrbisAudioStream(in)) {
            int channels = disc.getFormat().getChannels();
            float rate = disc.getFormat().getSampleRate();
            long first = (long) (guide.from * rate) * channels, last = (long) (guide.to * rate) * channels;
            FloatArrayList heard = new FloatArrayList();
            long[] at = {0};
            boolean more = true;
            while (more && at[0] < last) {
                more = disc.readChunk(v -> {
                    if (at[0] >= first && at[0] < last) heard.add(v);
                    at[0]++;
                });
            }
            float[] mono = new float[heard.size() / channels];
            for (int i = 0; i < mono.length; i++) {
                for (int c = 0; c < channels; c++) mono[i] += heard.getFloat(i * channels + c) / channels;
            }
            return resample(mono, rate, BeatFinder.RATE);
        }
    }

    private static float[] resample(float[] x, float rate, int wanted) {
        double step = rate / wanted;
        int half = (int) Math.ceil(step * 12);
        float[] out = new float[(int) (x.length / step)];
        for (int i = 0; i < out.length; i++) {
            double c = i * step, sum = 0, weight = 0;
            int from = Math.max(0, (int) c - half), to = Math.min(x.length - 1, (int) c + half);
            for (int k = from; k <= to; k++) {
                double d = (k - c) / step, w = 0.5 + 0.5 * Math.cos(Math.PI * d / 12.01);
                double s = Math.abs(d) < 1e-6 ? 1 : Math.sin(Math.PI * d * 0.92) / (Math.PI * d * 0.92);
                sum += x[k] * s * w;
                weight += s * w;
            }
            out[i] = (float) (sum / weight);
        }
        return out;
    }

    // ---- finding the line --------------------------------------------------------------------------------------

    /** How strongly each note from low to high sounds in every frame. */
    static double[][] strength(float[] x, int low, int high) {
        int frames = x.length < WINDOW ? 0 : 1 + (x.length - WINDOW) / HOP, bins = FFT / 2 + 1, near = 30;
        double[][] out = new double[frames][high - low + 1];
        double[] re = new double[FFT], im = new double[FFT], size = new double[bins], sums = new double[bins + 2 * near + 2];
        double[] overtones = {1.0, 0.5, 0.33, 0.2};
        for (int t = 0; t < frames; t++) {
            Arrays.fill(re, 0);
            Arrays.fill(im, 0);
            for (int i = 0; i < WINDOW; i++) re[i] = x[t * HOP + i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / (WINDOW - 1)));
            fft(re, im);
            for (int b = 0; b < bins; b++) size[b] = Math.pow(Math.hypot(re[b], im[b]), 0.6);
            // Every frequency against the ones around it: a note is a peak, a drum isn't.
            for (int b = 0; b < sums.length - 1; b++) sums[b + 1] = sums[b] + size[Math.clamp(b - near, 0, bins - 1)];
            for (int n = low; n <= high; n++) {
                double s = 0;
                for (int h = 1; h <= overtones.length; h++) {
                    double f = 440 * Math.pow(2, (n - 69) / 12.0) * h / RATE * FFT;
                    int a = (int) Math.floor(f * Math.pow(2, -0.35 / 12)), z = (int) Math.ceil(f * Math.pow(2, 0.35 / 12));
                    if (z >= bins) break;
                    double most = 0;
                    for (int b = a; b <= z; b++) most = Math.max(most, size[b] - 1.3 * (sums[b + 2 * near + 1] - sums[b]) / (2 * near + 1));
                    s += overtones[h - 1] * most;
                }
                out[t][n - low] = s;
            }
        }
        return out;
    }

    /** The one line through all those notes that is loud, held, and doesn't jump about without a reason. */
    private static List<Note> line(float[] music, Guide guide) {
        double[][] n = strength(music, guide.low, guide.high);
        int frames = n.length, notes = guide.high - guide.low + 1;
        if (frames < 20) return List.of();
        double[] most = new double[frames];
        for (int t = 0; t < frames; t++) most[t] = Arrays.stream(n[t]).max().orElse(0);
        Arrays.sort(most);
        double full = most[(int) (frames * 0.75)] + 1e-9;
        for (double[] frame : n) for (int i = 0; i < notes; i++) frame[i] = Math.min(1.2, frame[i] / full);
        // A note that's held for a fifth of a second counts for more than one that's plucked in the background.
        int hold = 8;
        double[][] held = new double[frames][notes];
        for (int i = 0; i < notes; i++) {
            for (int from = 0; from + hold <= frames; from++) {
                double least = Double.MAX_VALUE;
                for (int t = from; t < from + hold; t++) least = Math.min(least, n[t][i]);
                for (int t = from; t < from + hold; t++) held[t][i] = Math.max(held[t][i], least);
            }
        }
        int[][] came = new int[frames][notes + 1];
        double[] score = new double[notes + 1];
        for (int t = 0; t < frames; t++) {
            int best = 0;
            for (int i = 1; i <= notes; i++) if (score[i] > score[best]) best = i;
            double jump = score[best] - guide.change;
            for (int i = 0; i <= notes; i++) {
                came[t][i] = score[i] >= jump || t == 0 ? i : best;
                score[i] = Math.max(score[i], t == 0 ? score[i] : jump) + (i < notes ? 0.5 * n[t][i] + 0.8 * held[t][i] : guide.rest);
            }
        }
        int at = 0;
        for (int i = 1; i <= notes; i++) if (score[i] > score[at]) at = i;
        int[] path = new int[frames];
        for (int t = frames - 1; t >= 0; t--) {
            path[t] = at;
            at = came[t][at];
        }
        List<Note> out = new ArrayList<>();
        for (int t = 0; t < frames; ) {
            int u = t;
            while (u < frames && path[u] == path[t]) u++;
            double start = t / FRAMES, end = u / FRAMES;
            int pitch = path[t] < notes ? path[t] + guide.low : 0;
            // Too short to be anything: it belongs to the note before.
            if (!out.isEmpty() && (end - start < 0.09 || pitch == 0 && end - start < 0.16)) out.set(out.size() - 1, new Note(out.getLast().pitch(), out.getLast().start(), end));
            else out.add(new Note(pitch, start, end));
            t = u;
        }
        return out;
    }

    /** No guide for this one: the stretch that is most of a tune, with enough notes to know it by, none of them hurried. */
    private static List<Note> best(float[] music) {
        List<Note> all = line(music, Guide.NONE);
        List<Note> best = List.of();
        double most = 0.9;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).pitch() == 0) continue;
            double start = all.get(i).start(), sung = 0;
            List<Note> part = new ArrayList<>();
            for (int k = i; k < all.size() && all.get(k).start() < start + PHRASE; k++) part.add(all.get(k));
            List<Double> lengths = new ArrayList<>();
            java.util.Set<Integer> pitches = new java.util.HashSet<>();
            double leaps = 0;
            int before = 0;
            for (Note note : part) {
                if (note.pitch() == 0) continue;
                sung += note.length();
                lengths.add(note.length());
                pitches.add(note.pitch());
                if (before != 0) leaps += Math.max(0, Math.abs(note.pitch() - before) - 7);
                before = note.pitch();
            }
            if (lengths.size() < 8) continue;
            lengths.sort(null);
            double middle = lengths.get(lengths.size() / 2);
            double worth = sung / PHRASE + 0.1 * Math.min(7, pitches.size()) - 0.5 * Math.abs(Math.log(middle / 0.4) / Math.log(2)) - 0.1 * leaps / lengths.size();
            if (worth > most) {
                most = worth;
                best = part;
            }
        }
        return best;
    }

    static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double r = re[i];
                re[i] = re[j];
                re[j] = r;
                r = im[i];
                im[i] = im[j];
                im[j] = r;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double angle = -2 * Math.PI / len, wr = Math.cos(angle), wi = Math.sin(angle);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = a + len / 2;
                    double r = re[b] * cr - im[b] * ci, m = re[b] * ci + im[b] * cr;
                    re[b] = re[a] - r;
                    im[b] = im[a] - m;
                    re[a] += r;
                    im[a] += m;
                    double next = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = next;
                }
            }
        }
    }
}
