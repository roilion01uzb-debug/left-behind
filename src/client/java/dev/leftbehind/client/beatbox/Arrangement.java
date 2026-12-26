package dev.leftbehind.client.beatbox;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * What one mouth can do of a whole song: one sound at a time. The tune comes first; the drums go where the tune leaves room,
 * and where both fall together the drum becomes the start of the syllable ("boom" for a kick, "kah" for a snare).
 */
final class Arrangement {
    enum Drum { KICK, SNARE, HAT }

    /**
     * @param sixteenth its place in the beat, counted from the first beat of the disc
     * @param pitch 0 for a drum alone
     * @param length seconds the tune holds this note
     */
    record Hit(int sixteenth, double at, double pitch, double length, @Nullable Drum drum) {
        boolean sung() {
            return pitch > 0;
        }
    }

    private Arrangement() {}

    /** The hits in order, from 0.1 s on. With skill below 1 he takes his time, and once he's under way a note may slip. */
    static List<Hit> of(Tune tune, Random random, double skill, double seconds) {
        Tune.Beat beat = tune.beat();
        double step = beat.step();
        TreeMap<Integer, Hit> hits = new TreeMap<>();
        int sung = 0;
        for (Note n : tune.notes()) {
            if (n.pitch() == 0) continue;
            double exact = (n.start() - beat.first()) / step;
            int i = (int) Math.round(exact);
            double at = Math.abs(exact - i) < 0.3 ? beat.first() + i * step : n.start();
            if (hits.containsKey(i)) {
                i++;
                at = Math.max(at, n.start());
            }
            boolean slip = ++sung > 8 && n.length() < 0.5 && random.nextDouble() < 0.2 * (1 - skill);
            // On the beat, but not like a machine.
            hits.put(i, new Hit(i, 0.3 * n.start() + 0.7 * at, n.pitch() + (slip ? random.nextBoolean() ? 1 : -1 : 0), n.length(), null));
        }
        if (hits.isEmpty()) return List.of();
        int first = hits.firstKey(), last = Math.max((hits.lastKey() / 4 + 1) * 4 + ((hits.lastKey() / 4 + 1) % 2 == 0 ? 0 : 4), hits.lastKey() + 4);
        int one = strongest(beat.low());
        for (int i = Math.max(0, first - 4); i <= last && i < beat.low().length; i++) {
            Drum drum = drum(beat, i, one, hits);
            Hit there = hits.get(i);
            if (drum == null) continue;
            if (there != null) hits.put(i, new Hit(i, there.at, there.pitch, there.length, drum));
            else if (i % 2 == 0 || drum != Drum.HAT || !hits.containsKey(i - 1) && !hits.containsKey(i + 1)) hits.put(i, new Hit(i, beat.first() + i * step, 0, 0, drum));
        }
        List<Hit> out = new ArrayList<>();
        double zero = hits.firstEntry().getValue().at, pace = 1 + (1 - skill) * 0.12;
        for (Map.Entry<Integer, Hit> e : hits.entrySet()) {
            Hit h = e.getValue();
            double at = (h.at - zero) * pace + 0.1;
            if (at > seconds) break;
            out.add(new Hit(h.sixteenth, at, h.pitch, h.length * pace, h.drum));
        }
        return out;
    }

    /** Kick on one, snare on three, whatever else the disc does down there, and hats where the disc has something up high. */
    private static @Nullable Drum drum(Tune.Beat beat, int i, int one, Map<Integer, Hit> sung) {
        int place = Math.floorMod(i - one, 8);
        if (place == 0) return Drum.KICK;
        if (place == 4) return Drum.SNARE;
        if (beat.low()[i] > 1 && beat.mid()[i] < 0.8) return Drum.KICK;
        if (i % 2 == 0) return beat.high()[i] > 0.35 ? Drum.HAT : null;
        return beat.high()[i] > 1 && !sung.containsKey(i - 1) && !sung.containsKey(i + 1) ? Drum.HAT : null;
    }

    /** Whether the bar starts on the first beat found, or on the one after it. */
    private static int strongest(double[] low) {
        double[] sum = new double[2], count = new double[2];
        for (int i = 0; i < low.length; i += 4) {
            sum[i / 4 % 2] += low[i];
            count[i / 4 % 2]++;
        }
        return sum[0] / Math.max(1, count[0]) >= sum[1] / Math.max(1, count[1]) ? 0 : 4;
    }
}
