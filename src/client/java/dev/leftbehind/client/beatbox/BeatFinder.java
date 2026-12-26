package dev.leftbehind.client.beatbox;

import java.util.Arrays;

/**
 * Taps along with a disc: how fast it goes, where the beat falls, and what the drums do at every sixteenth. It looks at where
 * something new begins, at the bottom, in the middle and at the top of what you can hear.
 */
final class BeatFinder {
    static final int RATE = 22050;
    private static final int WINDOW = 1024, HOP = 256;
    private static final double FRAMES = RATE / (double) HOP;
    private static final double SLOWEST = 70, FASTEST = 180, USUAL = 112;

    private BeatFinder() {}

    static Tune.Beat find(float[] x) {
        int frames = 1 + x.length / HOP;
        if (frames < 200) return Tune.Beat.NONE;
        double[][] begins = begins(x, frames);
        double[] low = begins[0], all = begins[3], pulse = new double[frames];
        for (int t = 0; t < frames; t++) pulse[t] = all[t] + 0.7 * low[t];
        double[] around = new double[frames];
        for (int t = 0; t < frames; t++) {
            for (int k = Math.max(0, t - 21); k <= Math.min(frames - 1, t + 21); k++) around[t] += pulse[k] / 43;
        }
        for (int t = 0; t < frames; t++) pulse[t] = Math.max(0, pulse[t] - around[t]);

        double tempo = tempo(pulse), best = -1, first = 0, found = tempo;
        double[] near = widest(pulse, 1);
        // Tempo and place together: the beats count most, then the eighths, then what's in between.
        for (double b = tempo - 1.2; b <= tempo + 1.2; b += 0.05) {
            double step = 15 / b * FRAMES;
            for (double from = 0; from < step * 4; from++) {
                double sum = 0, weight = 0;
                int i = 0;
                for (double t = from; t < frames - 1; t += step, i++) {
                    double w = i % 4 == 0 ? 1 : i % 2 == 0 ? 0.6 : 0.35;
                    sum += w * between(near, t);
                    weight += w;
                }
                if (sum / weight > best) {
                    best = sum / weight;
                    found = b;
                    first = from / FRAMES;
                }
            }
        }
        int steps = (int) ((x.length / (double) RATE - first) / (15 / found));
        return new Tune.Beat(found, first, hits(low, first, found, steps), hits(begins[1], first, found, steps), hits(begins[2], first, found, steps));
    }

    /** What begins in every frame: at the bottom, in the middle, at the top, and in all. */
    private static double[][] begins(float[] x, int frames) {
        int bins = WINDOW / 2 + 1;
        double[][] size = new double[frames][bins];
        double most = 1e-9;
        double[] re = new double[WINDOW], im = new double[WINDOW];
        for (int t = 0; t < frames; t++) {
            for (int i = 0; i < WINDOW; i++) {
                int at = t * HOP + i - WINDOW / 2;
                re[i] = at < 0 || at >= x.length ? 0 : x[at] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / WINDOW));
                im[i] = 0;
            }
            TuneFinder.fft(re, im);
            for (int b = 0; b < bins; b++) most = Math.max(most, size[t][b] = Math.hypot(re[b], im[b]));
        }
        for (double[] frame : size) for (int b = 0; b < bins; b++) frame[b] = Math.log1p(200 * frame[b] / most);
        double[][] out = new double[4][frames];
        double[][] bands = {{30, 130}, {1500, 5000}, {6000, 11000}, {0, RATE}};
        int[] count = new int[4];
        for (int b = 0; b < bins; b++) {
            double f = b * RATE / (double) WINDOW;
            for (int k = 0; k < 4; k++) {
                if (f < bands[k][0] || f >= bands[k][1]) continue;
                count[k]++;
                for (int t = 1; t < frames; t++) {
                    double[] before = size[t - 1];
                    double was = Math.max(before[b], Math.max(before[Math.max(0, b - 1)], before[Math.min(bins - 1, b + 1)]));
                    out[k][t] += Math.max(0, size[t][b] - was);
                }
            }
        }
        for (int k = 0; k < 4; k++) for (int t = 0; t < frames; t++) out[k][t] /= Math.max(1, count[k]);
        return out;
    }

    private static double tempo(double[] pulse) {
        int longest = (int) (4 * 60 / SLOWEST * FRAMES) + 2;
        double[] again = new double[longest + 1];
        for (int lag = 0; lag <= longest; lag++) for (int t = lag; t < pulse.length; t++) again[lag] += pulse[t] * pulse[t - lag];
        double best = -1, tempo = USUAL;
        for (double b = SLOWEST; b < FASTEST; b += 0.25) {
            double beat = 60 / b * FRAMES, sum = 0;
            for (double k : new double[] {1, 2, 4}) sum += between(again, beat * k);
            for (double k : new double[] {0.25, 0.5, 3}) sum += between(again, beat * k) / 1.5;
            double off = Math.log(b / USUAL) / Math.log(2) / 0.7;
            sum *= Math.exp(-0.5 * off * off);
            if (sum > best) {
                best = sum;
                tempo = b;
            }
        }
        return tempo;
    }

    private static double[] hits(double[] begins, double first, double tempo, int steps) {
        double[] sorted = begins.clone(), near = widest(begins, 2), out = new double[Math.max(0, steps)];
        Arrays.sort(sorted);
        double clear = sorted[(int) (sorted.length * 0.97)] + 1e-9;
        for (int i = 0; i < out.length; i++) out[i] = near[Math.min(near.length - 1, (int) Math.round((first + i * 15 / tempo) * FRAMES))] / clear;
        return out;
    }

    private static double[] widest(double[] x, int reach) {
        double[] out = new double[x.length];
        for (int t = 0; t < x.length; t++) for (int k = Math.max(0, t - reach); k <= Math.min(x.length - 1, t + reach); k++) out[t] = Math.max(out[t], x[k]);
        return out;
    }

    private static double between(double[] x, double at) {
        int i = (int) at;
        if (i >= x.length - 1) return x[x.length - 1];
        return x[i] + (x[i + 1] - x[i]) * (at - i);
    }
}
