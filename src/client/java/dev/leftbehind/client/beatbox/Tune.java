package dev.leftbehind.client.beatbox;

import java.util.List;

/** What there is to imitate in a disc: the notes of its tune, and the beat under them. Times count from the same moment. */
record Tune(List<Note> notes, Beat beat) {
    static final Tune NONE = new Tune(List.of(), Beat.NONE);

    /**
     * @param tempo beats a minute
     * @param first when the first beat falls, in seconds
     * @param low how much happens at the bottom (a kick) at every sixteenth from the first beat on; 1 is a clear hit
     * @param mid the same for a snare
     * @param high the same for a hat
     */
    record Beat(double tempo, double first, double[] low, double[] mid, double[] high) {
        static final Beat NONE = new Beat(100, 0, new double[0], new double[0], new double[0]);

        /** Seconds from one sixteenth to the next. */
        double step() {
            return 15 / tempo;
        }
    }
}
