package dev.leftbehind.entity.dream;

/**
 * One of the animals of the World That Left Behind. What the renderer needs to know: what it is doing (a mode,
 * different for every creature) and for how long it has been doing it.
 */
public interface DreamCreature {
    int mode();

    /** Ticks since the mode last changed, counted on the client. */
    int modeTicks();

    /** Counts mode changes on the client, for animations that play once when a mode starts. */
    final class Clock {
        private int last = -1;
        private int ticks;

        public void tick(int mode) {
            if (mode != last) {
                last = mode;
                ticks = 0;
            } else {
                ticks++;
            }
        }

        public int ticks() {
            return ticks;
        }
    }
}
