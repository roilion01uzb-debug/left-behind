package dev.leftbehind.client.beatbox;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Steve's mouth when he beatboxes. The tune is his own voice saying "doo", "dum", "da", "bah" and "boom", each moved to its
 * note beat of the vocal cords by beat, so it stays his voice; the drums are recordings of real mouths
 * (sounds/steve/beatbox.ogg, prepared by tools/make_beatbox.py).
 */
final class Mouth {
    static final int RATE = 24000;
    /** The lowest note of his that is comfortable, and the highest. */
    private static final double LOWEST = 43, HIGHEST = 62;
    private static final Identifier TAPE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "sounds/steve/beatbox.ogg");
    private static final Identifier PLACES = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "beatbox/mouth.json");

    private static Mouth his;

    /** One syllable on the tape. Marks are the beats of his vocal cords, loud how loud he is at each. */
    private record Syllable(int at, int length, int[] marks, double[] loud) {
        /** Seconds it is sung for. */
        double lasts() {
            return (marks[marks.length - 1] - marks[0]) / (double) RATE;
        }
    }

    private final float[] tape;
    private final Map<String, List<Syllable>> syllables = new HashMap<>();
    private final Map<Arrangement.Drum, List<int[]>> drums = new EnumMap<>(Arrangement.Drum.class);

    private Mouth(float[] tape, JsonObject places) {
        this.tape = tape;
        for (Map.Entry<String, JsonElement> kind : places.getAsJsonObject("syllables").entrySet()) {
            List<Syllable> takes = new ArrayList<>();
            for (JsonElement e : kind.getValue().getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                JsonArray marks = o.getAsJsonArray("marks"), loud = o.getAsJsonArray("loud");
                int[] m = new int[marks.size()];
                double[] l = new double[m.length];
                for (int i = 0; i < m.length; i++) {
                    m[i] = marks.get(i).getAsInt();
                    l[i] = loud.get(i).getAsDouble();
                }
                takes.add(new Syllable(o.get("at").getAsInt(), o.get("length").getAsInt(), m, l));
            }
            syllables.put(kind.getKey(), takes);
        }
        for (Arrangement.Drum drum : Arrangement.Drum.values()) {
            List<int[]> takes = new ArrayList<>();
            for (JsonElement e : places.getAsJsonObject("drums").getAsJsonArray(drum.name().toLowerCase(java.util.Locale.ROOT))) {
                takes.add(new int[] {e.getAsJsonObject().get("at").getAsInt(), e.getAsJsonObject().get("length").getAsInt()});
            }
            drums.put(drum, takes);
        }
    }

    static synchronized Mouth load(ResourceManager resources) throws IOException {
        if (his != null) return his;
        FloatArrayList sound = new FloatArrayList();
        try (InputStream in = resources.open(TAPE); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
            while (ogg.readChunk(sound::add)) {
                // all of it: eleven seconds
            }
        }
        try (BufferedReader in = resources.openAsReader(PLACES)) {
            return his = new Mouth(sound.toFloatArray(), JsonParser.parseReader(in).getAsJsonObject());
        }
    }

    static synchronized void forget() {
        his = null;
    }

    /** The whole thing, one sound after another. */
    float[] perform(List<Arrangement.Hit> hits, Random random) {
        double low = hits.stream().filter(Arrangement.Hit::sung).mapToDouble(Arrangement.Hit::pitch).min().orElse(60);
        double high = hits.stream().filter(Arrangement.Hit::sung).mapToDouble(Arrangement.Hit::pitch).max().orElse(60);
        double key = high - low > HIGHEST - LOWEST ? HIGHEST - high : LOWEST - low;
        float[] out = new float[(int) ((hits.getLast().at() + 1) * RATE)];
        Map<String, Integer> used = new HashMap<>();
        double before = 0;
        int sung = 0;
        for (int i = 0; i < hits.size(); i++) {
            Arrangement.Hit hit = hits.get(i);
            Arrangement.Drum drum = hit.drum();
            double at = hit.at() + random.nextGaussian() * 0.005, room = (i + 1 < hits.size() ? hits.get(i + 1).at() : at + 0.6) - at;
            if (!hit.sung()) {
                double loud = switch (drum) {
                    case KICK -> 0.50;
                    case SNARE -> 0.42;
                    case HAT -> hit.sixteenth() % 4 == 0 ? 0.24 : 0.20;
                };
                drum(out, drum, i, at, loud * (1 + random.nextGaussian() * 0.08), room - 0.01);
                continue;
            }
            double height = (hit.pitch() - low) / Math.max(1, high - low);
            boolean again = hit.pitch() == before;
            String kind = drum == Arrangement.Drum.KICK ? height < 0.5 ? "boom" : "bah"
                    : drum == Arrangement.Drum.SNARE ? sung % 2 == 1 ? "da" : "doo"
                    : height < 0.3 ? "dum" : again || sung % 3 == 2 ? "da" : "doo";
            List<Syllable> takes = syllables.get(kind);
            Syllable take = takes.get(used.merge(kind, 1, Integer::sum) % takes.size());
            double length = Math.max(0.09, Math.min(Math.min(hit.length(), room - 0.045), 0.52));
            double loud = 0.78 * (drum == null ? 0.88 : 1) * (1.05 - 0.15 * height) * (1 + random.nextGaussian() * 0.05);
            double pitch = hit.pitch() + key;
            // A tune wider than his voice: what's too low he sings an octave up.
            if (pitch < LOWEST - 3) pitch += 12;
            sing(out, take, at, pitch + random.nextGaussian() * 0.05, length, loud, again ? -0.4 : -0.6 - random.nextDouble(), drum == Arrangement.Drum.SNARE);
            if (drum == Arrangement.Drum.KICK) drum(out, drum, i, at - 0.012, 0.30, 0.3);
            if (drum == Arrangement.Drum.SNARE) drum(out, drum, i, at - 0.040, 0.42, 0.3);
            before = hit.pitch();
            sung++;
        }
        return room(out);
    }

    private void drum(float[] out, Arrangement.Drum drum, int turn, double at, double loud, double longest) {
        List<int[]> takes = drums.get(drum);
        int[] take = takes.get(turn % takes.size());
        int length = Math.min(take[1], (int) (Math.max(0.05, longest) * RATE)), end = Math.min(240, length / 4), start = (int) (at * RATE);
        for (int i = 0; i < length; i++) {
            if (start + i < 0 || start + i >= out.length) continue;
            out[start + i] += (float) (tape[take[0] + i] * loud / 0.8 * Math.min(1, (length - i) / (double) end));
        }
    }

    /** One syllable at a pitch: his own start, his own vowel, and then he lets go. bare leaves the start to the drum. */
    private void sing(float[] out, Syllable s, double at, double pitch, double length, double loud, double slide, boolean bare) {
        int lead = 1200, first = s.marks[0], before = Math.min(first, 1080);
        float[] sound = new float[(int) ((length + 0.12) * RATE) + lead + 2400];
        if (!bare && before > 300) {
            int in = (int) (before * 0.55);
            for (int i = 0; i < before; i++) {
                double rise = i < in ? 0.5 - 0.5 * Math.cos(Math.PI * i / in) : 1;
                sound[lead - before + i] = (float) (tape[s.at + first - before + i] * rise * rise * 0.9);
            }
        }
        double lasts = s.lasts(), slow = Math.min(1, (lasts * 0.9 - 0.05) / Math.max(length - 0.05, 0.01));
        int m = 1;
        for (double t = 0; t < length + 0.05; ) {
            // The start at its own speed, or it isn't a "d" any more. The vowel as slowly as it has to be.
            double from = Math.min(t < 0.05 ? t : 0.05 + (t - 0.05) * slow, lasts * 0.93) * RATE + first;
            while (m < s.marks.length - 2 && Math.abs(s.marks[m + 1] - from) <= Math.abs(s.marks[m] - from)) m++;
            int mark = s.marks[m], own = (s.marks[m + 1] - s.marks[m - 1]) / 2;
            double note = pitch + slide * Math.exp(-t / 0.035) - 0.35 * Math.clamp((t - length + 0.08) / 0.1, 0, 1)
                    + 0.05 * Math.sin(2 * Math.PI * 5.1 * t + 1) * Math.clamp(t / 0.3, 0, 1);
            double period = RATE / (440 * Math.pow(2, (note - 69) / 12));
            int wide = (int) Math.min(own, Math.max(period, own * 0.7));
            if (mark - wide >= 0 && mark + wide + 1 < s.length) {
                double gain = Math.sqrt(period / own) * Math.pow(Math.clamp(s.loud[m], 0.4, 1.8), -0.5), exact = lead + t * RATE, part = exact - (int) exact;
                int to = (int) exact - wide;
                for (int i = 0; i <= 2 * wide; i++) {
                    if (to + i < 0 || to + i >= sound.length) continue;
                    // Between two samples, or his pitch would be rough.
                    double v = tape[s.at + mark - wide + i] * (1 - part) + tape[s.at + mark - wide + Math.max(0, i - 1)] * part;
                    sound[to + i] += (float) (v * (0.5 - 0.5 * Math.cos(Math.PI * i / wide)) * gain);
                }
            }
            t += period / RATE;
        }
        float most = 1e-6F;
        for (int i = 0; i < sound.length; i++) {
            double t = (i - lead) / (double) RATE;
            sound[i] *= (float) ((t < 0 ? 1 : Math.exp(-t / Math.max(0.22, length * 1.1))) * Math.clamp((length + 0.05 - t) / 0.06, 0, 1));
            most = Math.max(most, Math.abs(sound[i]));
        }
        int start = (int) (at * RATE) - lead;
        for (int i = 0; i < sound.length; i++) if (start + i >= 0 && start + i < out.length) out[start + i] += (float) (sound[i] / most * loud);
    }

    /** The same soft echo all his lines have, and never too loud. */
    private static float[] room(float[] x) {
        Random walls = new Random(3);
        int[] late = new int[160];
        double[] back = new double[late.length];
        double all = 0;
        for (int i = 0; i < late.length; i++) {
            late[i] = 96 + walls.nextInt((int) (RATE * 0.17));
            back[i] = walls.nextGaussian() * Math.exp(-late[i] / (RATE * 0.035));
            all += back[i] * back[i];
        }
        float[] out = new float[x.length];
        float most = 1e-6F;
        for (int i = 0; i < x.length; i++) {
            double v = x[i];
            for (int k = 0; k < late.length && i > 96; k++) if (i >= late[k]) v += x[i - late[k]] * back[k] * 0.10 / Math.sqrt(all);
            out[i] = (float) Math.tanh(v * 1.15);
            most = Math.max(most, Math.abs(out[i]));
        }
        for (int i = 0; i < out.length; i++) out[i] *= 0.8F / most;
        return out;
    }
}
