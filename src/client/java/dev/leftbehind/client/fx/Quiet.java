package dev.leftbehind.client.fx;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * The world holds its breath: weather, animals, blocks, ambience and music drop to almost nothing, stay there, and come
 * back slowly. Voices, your own sounds and his are left alone. It only turns the game's own mixer down for a while: your
 * volume settings are never touched.
 */
public final class Quiet {
    private static final List<SoundSource> HUSHED = List.of(SoundSource.MUSIC, SoundSource.RECORDS, SoundSource.WEATHER, SoundSource.BLOCKS,
            SoundSource.NEUTRAL, SoundSource.AMBIENT);
    private static final float LOW = 0.06F;

    private static int ticks;
    private static float gain = 1.0F;

    private Quiet() {}

    static void start(int howLong) {
        ticks = Math.max(ticks, howLong);
    }

    /** How much of the world is left, 1 when nothing is hushed. */
    public static float gain() {
        return gain;
    }

    static void tick(Minecraft client) {
        if (ticks <= 0 && gain >= 1.0F) return;
        if (ticks > 0) ticks--;
        float before = gain;
        // Gone in a second and a half, back in about four.
        gain = Mth.clamp(gain + (ticks > 0 ? -0.035F : 0.012F), LOW, 1.0F);
        if (gain != before) apply(client);
    }

    static void stop() {
        ticks = 0;
        if (gain >= 1.0F) return;
        gain = 1.0F;
        apply(Minecraft.getInstance());
    }

    private static void apply(Minecraft client) {
        for (SoundSource source : HUSHED) {
            client.getSoundManager().updateCategoryVolume(source, gain);
        }
    }
}
