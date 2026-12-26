package dev.leftbehind.face;

/**
 * What Steve's face can show. The client draws each one from his own skin, so at rest (NEUTRAL) he is exactly the
 * Steve everybody knows; everything else is a small change to his eyes, brows and mouth.
 */
public enum Emotion {
    NEUTRAL,
    /** Warm. Corners of the mouth up, eyes a little softer. */
    HAPPY,
    /** Laughing, or trying not to. */
    AMUSED,
    /** Sarcastic: one brow up, half a smile. */
    SMUG,
    /** Dark humor: flat eyes, the smallest smile. Says something awful as if it were the weather. */
    DEADPAN,
    /** Brows up, eyes open, a question on his face. */
    CURIOUS,
    /** Eyes wide, mouth open. Over in a second or two. */
    SURPRISED,
    /** Wide eyes that won't stay still, brows pulled up in the middle, teeth. */
    AFRAID,
    /** Brows up in the middle, eyes down, corners of the mouth down. */
    SAD,
    /** Something is wrong and he knows it. A quieter AFRAID. */
    WORRIED,
    /** Brows down, eyes narrow, mouth a hard line. */
    ANGRY,
    /** Heavy eyelids, slow blinks. */
    TIRED,
    /** Eyes off to one side and up, mouth pulled sideways. */
    THINKING,
    /** Eyes squeezed, teeth. */
    PAIN,
    /** Someone has gone out behind the eyes. No blinking. */
    BLANK,
    /** The lost night: pupils gone to points, no blinking, a smile that isn't his. */
    POSSESSED,
    /** Mouth pulled down at one side, a squint. */
    DISGUSTED;

    private static final Emotion[] VALUES = values();

    public static Emotion byId(int id) {
        return id < 0 || id >= VALUES.length ? NEUTRAL : VALUES[id];
    }
}
