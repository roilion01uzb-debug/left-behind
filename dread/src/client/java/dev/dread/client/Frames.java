package dev.dread.client;

import dev.dread.DreadSounds;
import net.minecraft.util.RandomSource;

/**
 * Effect frames: the picture skips like a damaged tape. While it runs the image jumps between "frames" about ten
 * times a second; each frame picks how far the picture tears sideways, how far the colours split, and sometimes
 * drops to black for one frame.
 */
public final class Frames {
    private static final RandomSource RANDOM = RandomSource.create();
    private static int ticks;
    private static int step;
    private static float tear;
    private static float split;
    private static float seed;
    private static boolean dropped;

    private Frames() {}

    public static void kick(int length, boolean sound) {
        if (length <= 0) return;
        if (ticks <= 0 && sound) DreadSoundPlayer.head(DreadSounds.FRAMES_GLITCH, 0.9F + RANDOM.nextFloat() * 0.2F, 0.7F);
        ticks = Math.max(ticks, length);
    }

    public static void reset() {
        ticks = 0;
        tear = 0.0F;
        split = 0.0F;
        dropped = false;
    }

    public static void tick() {
        if (ticks <= 0) {
            tear *= 0.5F;
            split *= 0.5F;
            dropped = false;
            return;
        }
        ticks--;
        if (++step % 2 == 0) {
            tear = RANDOM.nextFloat() < 0.65F ? 0.2F + RANDOM.nextFloat() * 0.8F : 0.0F;
            split = 0.3F + RANDOM.nextFloat() * 0.7F;
            seed = RANDOM.nextFloat() * 100.0F;
            dropped = !DreadConfig.reduceFlashing && RANDOM.nextFloat() < 0.18F;
        }
    }

    public static boolean active() {
        return ticks > 0;
    }

    public static float tear() {
        return DreadConfig.reduceFlashing ? tear * 0.35F : tear;
    }

    public static float split() {
        return split;
    }

    public static float seed() {
        return seed;
    }

    public static boolean dropped() {
        return dropped;
    }
}
