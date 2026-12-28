package dev.leftbehind.client.face;

/**
 * One drawing of the face, in whole steps: what {@link FacePainter} paints. Two frames with the same key look the
 * same, so the texture is only painted again when the key changes.
 *
 * @param shut   eyes closed
 * @param look   -1 to your left (looking at him), 0 the skin's own look, 1 to your right
 * @param low    his lids come down a little: he looks at something below his face
 * @param browL  the shade over the eye on your left; browR the other
 * @param line   what the mood does around his mouth
 * @param lips   how his mouth is right now, one of the {@link Lips}
 */
public record FaceFrame(boolean shut, int look, boolean low, Brow browL, Brow browR, Line line, Lips lips) {
    public enum Brow {
        /** The skin as it is. */
        NONE,
        /** Low and flat: tired, deadpan, a frown. */
        LOW,
        /** Low at the middle: angry. */
        ANGRY,
        /** Low at the outside: sad, afraid, worried. */
        SAD
    }

    public enum Line { NONE, SMILE, SMIRK, FROWN, TIGHT }

    /** In the order of the numbers in mouth.json (tools/make_mouth.py). */
    public enum Lips {
        SHUT, SMALL, OPEN, WIDE, ROUND;

        private static final Lips[] VALUES = values();

        public static Lips byId(int id) {
            return id < 0 || id >= VALUES.length ? SHUT : VALUES[id];
        }
    }

    public int key() {
        int k = shut ? 1 : 0;
        k = k * 3 + look + 1;
        k = k * 2 + (low ? 1 : 0);
        k = k * 4 + browL.ordinal();
        k = k * 4 + browR.ordinal();
        k = k * 5 + line.ordinal();
        k = k * 5 + lips.ordinal();
        return k;
    }
}
