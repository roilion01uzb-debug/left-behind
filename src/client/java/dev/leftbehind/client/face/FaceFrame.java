package dev.leftbehind.client.face;

/**
 * One drawing of the face, in whole steps: what {@link FacePainter} paints. Two frames with the same key look the
 * same, so the texture is only painted again when the key changes.
 *
 * @param eyes   0 shut, 1 a slit, 2 half open, 3 open (as on the skin), 4 wide
 * @param lookX  -2 (to your left, looking at him) to 2; 0 is the skin's own look
 * @param lookY  -1 down, 0, 1 up
 * @param pupil  1 a point, 2 normal
 * @param browL  brow over the eye on your left, a {@link Brow}; browR the other
 * @param mouth  a {@link Mouth}
 * @param open   0 closed to 3 wide open (talking)
 * @param squint lower lids up (smiling eyes, pain)
 */
public record FaceFrame(int eyes, int lookX, int lookY, int pupil, Brow browL, Brow browR, Mouth mouth, int open, boolean squint) {
    public static final FaceFrame CLASSIC = new FaceFrame(3, 0, 0, 2, Brow.NONE, Brow.NONE, Mouth.NEUTRAL, 0, false);

    public enum Brow {
        /** None: the skin as it is. */
        NONE,
        /** Raised: curious, surprised. */
        UP,
        /** Low and flat: tired, deadpan, a frown. */
        LOW,
        /** Low at the middle: angry. */
        ANGRY,
        /** High at the middle: sad, afraid, worried. */
        SAD
    }

    public enum Mouth {
        NEUTRAL, SMILE, GRIN, FROWN, SMIRK, FLAT, O, GRIMACE, TIGHT, SIDEWAYS, SNEER, WRONG_SMILE
    }

    public long key() {
        long k = eyes;
        k = k * 5 + (lookX + 2);
        k = k * 3 + (lookY + 1);
        k = k * 3 + pupil;
        k = k * 8 + browL.ordinal();
        k = k * 8 + browR.ordinal();
        k = k * 16 + mouth.ordinal();
        k = k * 4 + open;
        k = k * 2 + (squint ? 1 : 0);
        return k;
    }
}
