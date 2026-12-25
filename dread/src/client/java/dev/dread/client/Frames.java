package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Effect frames, of two kinds. A slip: for a moment you see double, two pictures of the world sliding apart and together
 * again, as if somebody else was looking through your eyes. And impact frames, the ones an animator draws for a blow: one
 * or two frames of nothing but black and white when a command runs.
 */
public final class Frames {
    private static final RandomSource RANDOM = RandomSource.create();
    private static int ticks;
    private static float slip;
    private static float slipO;
    private static float seed;
    private static int impact;
    private static int impactLength;

    private Frames() {}

    /** You see double for about this long. */
    public static void kick(int length, boolean sound) {
        if (length <= 0) return;
        if (ticks <= 0) {
            seed = RANDOM.nextFloat() * 100.0F;
            if (sound) DreadSoundPlayer.head(DreadSounds.FRAMES, 0.9F + RANDOM.nextFloat() * 0.2F, 0.6F);
        }
        ticks = Math.max(ticks, length);
    }

    /** Black and white for this many ticks (never, if flashing is turned down). */
    public static void impact(int length) {
        if (DreadConfig.reduceFlashing) return;
        impact = length;
        impactLength = length;
    }

    public static void reset() {
        ticks = 0;
        slip = 0.0F;
        slipO = 0.0F;
        impact = 0;
    }

    public static void tick() {
        slipO = slip;
        if (ticks > 0) ticks--;
        slip += ((ticks > 0 ? 1.0F : 0.0F) - slip) * (ticks > 0 ? 0.3F : 0.16F);
        if (slip < 0.01F && ticks <= 0) slip = 0.0F;
        if (impact > 0) impact--;
    }

    public static boolean active() {
        return slip > 0.0F || impact > 0;
    }

    /** How far apart the two pictures are, 0 to 1. */
    public static float slip(float partial) {
        return Mth.lerp(partial, slipO, slip);
    }

    public static float seed() {
        return seed;
    }

    /** 0 none, 1 white on black, 2 black on white. */
    public static float impact() {
        if (impact <= 0) return 0.0F;
        return (impactLength - impact) % 2 == 0 ? 1.0F : 2.0F;
    }
}
