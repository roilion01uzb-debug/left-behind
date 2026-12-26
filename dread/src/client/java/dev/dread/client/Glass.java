package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * What you see is a pane, and he can break it. It cracks from one point outward, every piece shows the world from a
 * slightly different place, and after a while the pieces find their way back. (The picture itself is made in screen.fsh.)
 */
public final class Glass {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float strength;
    private static int age = 999;
    private static int length = 1;
    private static float x = 0.5F, y = 0.5F;
    /** Whole numbers only: the pieces have to meet all the way round. */
    private static float seed;

    private Glass() {}

    /** @param how 0 to 1: how hard */
    static void crack(float how) {
        if (how < broken(0.0F)) return;
        strength = Mth.clamp(how, 0.0F, 1.0F);
        age = 0;
        length = Math.round(26 + 44 * strength);
        // Off to one side: whatever you were looking at, you still have to see it.
        x = 0.5F + (RANDOM.nextBoolean() ? 1 : -1) * (0.2F + RANDOM.nextFloat() * 0.16F);
        y = 0.5F + (RANDOM.nextFloat() - 0.5F) * 0.5F;
        seed = RANDOM.nextInt(50);
        DreadSoundPlayer.head(DreadSounds.GLASS, 0.92F + RANDOM.nextFloat() * 0.14F, 0.4F + 0.5F * strength);
        DreadShake.jolt(1.2F * strength);
    }

    static void reset() {
        age = 999;
    }

    static void tick() {
        if (age < 999) age++;
    }

    /** How broken it is right now, 0 to 1. */
    public static float broken(float partial) {
        float t = age + partial;
        if (t >= length) return 0.0F;
        float left = 1.0F - t / length;
        return strength * Math.min(1.0F, left * 2.2F);
    }

    /** How far out from the middle it has cracked, in screen heights. */
    public static float reach(float partial) {
        return 0.12F + (age + partial) * 0.42F;
    }

    public static float x() {
        return x;
    }

    public static float y() {
        return y;
    }

    public static float seed() {
        return seed;
    }
}
