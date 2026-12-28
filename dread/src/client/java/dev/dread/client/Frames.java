package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * Effect frames, of two kinds. A slip: for a moment you see double, two pictures of the world sliding apart and together
 * again, as if somebody else was looking through your eyes. And impact frames: when a command runs there is, for a tick or
 * two, more light than you can see in, and then your eyes have to get used to the dark again.
 */
public final class Frames {
    private static final RandomSource RANDOM = RandomSource.create();
    private static int ticks;
    private static float slip;
    private static float slipO;
    private static float seed;
    private static int impact;
    private static int impactLength = 1;
    /** Your eyes recovering: 1 right after it, then less and less. */
    private static float after;
    private static float afterO;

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

    /** Blinded for this many ticks (never, if flashing is turned down). */
    public static void impact(int length) {
        if (DreadConfig.reduceFlashing) return;
        impact = length;
        impactLength = Math.max(1, length);
        after = 1.0F;
        afterO = 1.0F;
    }

    public static void reset() {
        ticks = 0;
        slip = 0.0F;
        slipO = 0.0F;
        impact = 0;
        after = 0.0F;
        afterO = 0.0F;
    }

    public static void tick() {
        slipO = slip;
        if (ticks > 0) ticks--;
        slip += ((ticks > 0 ? 1.0F : 0.0F) - slip) * (ticks > 0 ? 0.3F : 0.16F);
        if (slip < 0.01F && ticks <= 0) slip = 0.0F;
        afterO = after;
        if (impact > 0) impact--;
        else after = after < 0.02F ? 0.0F : after * 0.8F;
    }

    public static boolean active() {
        return slip > 0.0F || impact > 0 || afterO > 0.0F;
    }

    /** How far apart the two pictures are, 0 to 1. */
    public static float slip(float partial) {
        return Mth.lerp(partial, slipO, slip);
    }

    public static float seed() {
        return seed;
    }

    /** Is this moment an impact frame? */
    public static boolean impact() {
        return impact > 0;
    }

    /** What the screen shows of it: 1 to 2 while it lasts, and from 1 down to 0 while your eyes recover. */
    public static float blind(float partial) {
        if (impact > 0) return 1.001F + 0.998F * Mth.clamp((impactLength - impact + partial) / impactLength, 0.0F, 1.0F);
        return Mth.lerp(partial, afterO, after);
    }
}
