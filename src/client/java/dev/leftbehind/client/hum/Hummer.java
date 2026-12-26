package dev.leftbehind.client.hum;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Hums a tune with a recorded breath of humming (sounds/steve/hum.ogg, prepared by tools/make_hum.py). The breath runs on
 * under a whole phrase the way it does in a person, beat of the vocal cords by beat, and only its pitch and its strength
 * follow the tune: he slides into a note, goes a little past it, sinks at the end of his breath and takes another.
 */
final class Hummer {
    static final int RATE = 24000;
    /** Points a second at which pitch and strength are drawn. */
    private static final int LINE = 200;
    /** The lowest note of his that is comfortable, and how far up he goes from there. */
    private static final double LOWEST = 44, HIGHEST = 62;
    private static final Identifier BREATH = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "sounds/steve/hum.ogg");
    private static final Identifier BEATS = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "hum/breath.json");

    private static Hummer voice;

    private final float[] breath;
    private final int[] marks;
    /** How his pitch sways by itself, in semitones, and how loud he is, at each mark. */
    private final double[] sway, loud;

    /** A note he hums: its pitch, when, whether it starts a breath and whether it ends one. */
    private record Sung(double pitch, double start, double end, boolean first, boolean last) {}

    private Hummer(float[] breath, int[] marks, double[] sway, double[] loud) {
        this.breath = breath;
        this.marks = marks;
        this.sway = sway;
        this.loud = loud;
    }

    static synchronized Hummer load(ResourceManager resources) throws IOException {
        if (voice != null) return voice;
        FloatArrayList sound = new FloatArrayList();
        try (InputStream in = resources.open(BREATH); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
            while (ogg.readChunk(sound::add)) {
                // all of it: seven seconds
            }
        }
        try (BufferedReader in = resources.openAsReader(BEATS)) {
            JsonObject beats = JsonParser.parseReader(in).getAsJsonObject();
            JsonArray at = beats.getAsJsonArray("marks");
            int[] marks = new int[at.size()];
            double[] sway = new double[marks.length], loud = new double[marks.length];
            for (int i = 0; i < marks.length; i++) {
                marks[i] = at.get(i).getAsInt();
                sway[i] = beats.getAsJsonArray("sway").get(i).getAsDouble();
                loud[i] = beats.getAsJsonArray("loud").get(i).getAsDouble();
            }
            return voice = new Hummer(sound.toFloatArray(), marks, sway, loud);
        }
    }

    static synchronized void forget() {
        voice = null;
    }

    /**
     * The tune in his voice. With skill below 1 he takes his time, and once he's under way a note may slip: never at the start,
     * or nobody would know it.
     */
    float[] hum(List<Note> tune, long seed, double skill, double seconds) {
        Random random = new Random(seed);
        List<Sung> sung = phrase(tune, random, skill, seconds);
        if (sung.isEmpty()) return new float[0];
        double length = sung.getLast().end + 0.5;
        int points = (int) (length * LINE) + 2;
        double[] pitch = new double[points], strength = new double[points];
        draw(sung, pitch, strength, random);

        float[] out = new float[(int) (length * RATE) + 1];
        double span = marks[marks.length - 1] / (double) RATE, from = random.nextDouble() * span * 0.3;
        double start = 0;
        double before = -1;
        for (Sung note : sung) {
            if (note.first) start = note.start;
            if (!note.last) continue;
            double breathes = note.end - start + 0.05;
            if (from + breathes > span - 0.05) from = random.nextDouble() * Math.max(span - breathes - 0.1, 0) * 0.5;
            run(out, start, breathes, from, span, pitch, strength);
            from += breathes + 0.1;
            if (before >= 0 && start - before > 0.12) inhale(out, before, start, random);
            before = note.end;
        }
        float most = 0;
        for (float v : out) most = Math.max(most, Math.abs(v));
        if (most > 0) for (int i = 0; i < out.length; i++) out[i] *= 0.7F / most;
        return out;
    }

    /** What he makes of the tune: his own key, his own mistakes, and a place to breathe every few seconds. */
    private static List<Sung> phrase(List<Note> tune, Random random, double skill, double seconds) {
        int low = 200, high = 0;
        double zero = -1;
        for (Note n : tune) {
            if (n.pitch() == 0) continue;
            if (zero < 0) zero = n.start();
            low = Math.min(low, n.pitch());
            high = Math.max(high, n.pitch());
        }
        List<Sung> out = new ArrayList<>();
        if (high == 0) return out;
        double key = high - low > HIGHEST - LOWEST ? HIGHEST - high : LOWEST + Math.min(2, (HIGHEST - LOWEST - (high - low)) / 3) - low;
        double pace = 1 + (1 - skill) * 0.15, air = 0;
        boolean first = true;
        for (int i = 0; i < tune.size(); i++) {
            Note n = tune.get(i);
            if (n.pitch() == 0 || n.pitch() + key < LOWEST - 4) {
                air = 0;
                if (!out.isEmpty() && !out.getLast().last) out.set(out.size() - 1, ending(out.getLast()));
                first = true;
                continue;
            }
            double start = (n.start() - zero) * pace + 0.06 + random.nextGaussian() * 0.012, end = (n.end() - zero) * pace + 0.06;
            if (start > seconds) break;
            boolean slip = out.size() > 7 && end - start < 0.5 && random.nextDouble() < 0.2 * (1 - skill);
            double wrong = !slip ? 0 : random.nextBoolean() ? 1 : -1;
            air += end - start;
            boolean rest = i + 1 >= tune.size() || tune.get(i + 1).pitch() == 0 || (tune.get(i + 1).start() - zero) * pace + 0.06 > seconds;
            boolean last = rest || air > 3.4 && end - start > 0.62;
            Sung note = new Sung(n.pitch() + key + wrong + random.nextGaussian() * 0.07, start, end, first, false);
            out.add(last ? ending(note) : note);
            first = last;
            if (last) air = 0;
        }
        if (!out.isEmpty() && !out.getLast().last) out.set(out.size() - 1, ending(out.getLast()));
        return out;
    }

    private static Sung ending(Sung n) {
        double length = n.end - n.start;
        return new Sung(n.pitch, n.start, n.end - (length > 0.55 ? 0.22 : Math.min(0.10, length * 0.3)), n.first, true);
    }

    private static void draw(List<Sung> sung, double[] pitch, double[] strength, Random random) {
        double top = sung.stream().mapToDouble(Sung::pitch).max().orElse(60), before = 0;
        java.util.Arrays.fill(pitch, Double.NaN);
        for (Sung n : sung) {
            int a = (int) (n.start * LINE), b = Math.min(pitch.length, (int) (n.end * LINE));
            double from = n.first ? n.pitch - 1 - 0.6 * random.nextDouble() : before;
            double level = 0.74 + 0.26 * Math.clamp(1 - (top - n.pitch) / 12, 0, 1) + random.nextGaussian() * 0.03;
            boolean again = !n.first && Math.abs(n.pitch - before) < 0.4;
            for (int i = Math.max(0, a); i < b; i++) {
                double k = (i - a) / (double) LINE, left = (b - 1 - i) / (double) LINE;
                double p = n.pitch + (from - n.pitch) * Math.exp(-Math.pow(k / 0.06, 1.4));
                // Between two notes he goes a little too far, and then he's there.
                if (!n.first && Math.abs(n.pitch - before) > 1) p += Math.signum(n.pitch - before) * 0.15 * bump(k, 0.15, 0.05);
                if (n.last) p -= 0.6 * Math.pow(Math.clamp(1 - left / 0.13, 0, 1), 2);
                double e = level;
                if (n.first) e *= 1 - Math.exp(-(k + 0.003) / 0.045);
                else e *= 1 - (again ? 0.70 : 0.38) * bump(k, 0.010, 0.035);
                e *= 1 + 0.10 * bump(k, 0.09, 0.06) - 0.20 * Math.clamp(k / 1.1, 0, 1);
                if (n.last) e *= Math.pow(Math.clamp(left / 0.16, 0, 1), 0.9);
                pitch[i] = p;
                strength[i] = e;
            }
            before = n.pitch;
        }
        // Where he's silent the pitch goes on where it was, so nothing jumps.
        double last = sung.getFirst().pitch;
        for (int i = 0; i < pitch.length; i++) {
            if (Double.isNaN(pitch[i])) pitch[i] = last;
            else last = pitch[i];
        }
        double[] drift = new double[pitch.length];
        for (int i = 0; i < drift.length; i++) drift[i] = random.nextGaussian();
        drift = smooth(drift, LINE * 0.3);
        double size = 0;
        for (double d : drift) size += d * d;
        size = Math.sqrt(size / drift.length) + 1e-9;
        for (int i = 0; i < pitch.length; i++) pitch[i] += drift[i] / size * 0.06;
        double[] soft = smooth(strength, 1.8);
        System.arraycopy(soft, 0, strength, 0, soft.length);
    }

    private static double bump(double x, double middle, double width) {
        double d = (x - middle) / width;
        return Math.exp(-d * d);
    }

    private static double[] smooth(double[] x, double width) {
        int half = (int) Math.ceil(width * 3);
        double[] weight = new double[half + 1], out = new double[x.length];
        for (int i = 0; i <= half; i++) weight[i] = Math.exp(-0.5 * i * i / (width * width));
        for (int i = 0; i < x.length; i++) {
            double sum = 0, all = 0;
            for (int k = -half; k <= half; k++) {
                double w = weight[Math.abs(k)];
                sum += w * x[Math.clamp(i + k, 0, x.length - 1)];
                all += w;
            }
            out[i] = sum / all;
        }
        return out;
    }

    /** One breath: the recording runs on from where it is, each beat laid down at the pitch he wants. */
    private void run(float[] out, double start, double length, double from, double span, double[] pitch, double[] strength) {
        int m = 1;
        for (double t = 0; t < length; ) {
            double line = (start + t) * LINE;
            if (line >= pitch.length - 1) break;
            double at = (marks[0] / (double) RATE + from + Math.min(t, Math.max(0, span - from - 0.05))) * RATE;
            while (m < marks.length - 2 && Math.abs(marks[m + 1] - at) <= Math.abs(marks[m] - at)) m++;
            int mark = marks[m], own = (marks[m + 1] - marks[m - 1]) / 2;
            double period = RATE / (440 * Math.pow(2, (between(pitch, line) + sway[m] - 69) / 12));
            int wide = (int) Math.min(own, Math.max(period, own * 0.75));
            if (mark - wide >= 0 && mark + wide < breath.length) {
                double gain = between(strength, line) * Math.pow(Math.clamp(loud[m], 0.5, 1.6), -0.4) * Math.sqrt(period / own);
                double exact = (start + t) * RATE;
                int to = (int) exact - wide;
                double part = exact - (int) exact;
                for (int i = 0; i <= 2 * wide; i++) {
                    int o = to + i;
                    if (o < 0 || o >= out.length) continue;
                    // Between two samples, or his pitch would be rough.
                    double v = i == 0 ? breath[mark - wide] : breath[mark - wide + i] * (1 - part) + breath[mark - wide + i - 1] * part;
                    out[o] += (float) (v * (0.5 - 0.5 * Math.cos(Math.PI * i / wide)) * gain);
                }
            }
            t += period / RATE;
        }
    }

    private static double between(double[] x, double at) {
        int i = (int) at;
        double part = at - i;
        return x[i] * (1 - part) + x[Math.min(i + 1, x.length - 1)] * part;
    }

    /** He breathes in through his nose before the next line. You hardly hear it. */
    private static void inhale(float[] out, double before, double next, Random random) {
        int length = (int) (Math.min((next - before) * 0.85, 0.4) * RATE), start = (int) ((next - 0.02) * RATE) - length;
        double low = 0, high = 0, a = 1 - Math.exp(-2 * Math.PI * 2600 / RATE), b = 1 - Math.exp(-2 * Math.PI * 600 / RATE);
        for (int i = 0; i < length; i++) {
            low += a * (random.nextGaussian() - low);
            high += b * (low - high);
            int o = start + i;
            if (o >= 0 && o < out.length) out[o] += (float) ((low - high) * 0.012 * Math.pow(Math.sin(Math.PI * i / length), 1.5));
        }
    }
}
