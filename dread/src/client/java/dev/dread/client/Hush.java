package dev.dread.client;

import dev.dread.DreadMod;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

/** Turns the rest of the world down: a little, before he says something, or all the way, when he has told it to stop. */
public final class Hush {
    private static int duck;
    private static int silence;
    private static float gain = 1.0F;
    private static float applied = 1.0F;

    private Hush() {}

    /** Sounds from here don't step back when something else does: the voices themselves. Only his silence takes them too. */
    public static final java.util.Set<String> VOICES = new java.util.HashSet<>();

    public static void duck(int ticks) {
        duck = Math.max(duck, ticks);
    }

    /** /stopsound @a */
    public static void silence(int ticks) {
        silence = Math.max(silence, ticks);
    }

    public static boolean silent() {
        return silence > 0;
    }

    /** What a sound from this mod is multiplied with (see SoundEngineMixin). */
    public static float gain(String namespace) {
        return DreadMod.MOD_ID.equals(namespace) || silence <= 0 && VOICES.contains(namespace) ? 1.0F : gain;
    }

    public static void reset() {
        duck = 0;
        silence = 0;
        gain = 1.0F;
        apply();
    }

    public static void tick() {
        if (duck > 0) duck--;
        if (silence > 0) silence--;
        float want = silence > 0 ? 0.0F : duck > 0 ? 0.35F : 1.0F;
        // Cut off at once when he orders it; otherwise it leans back and comes forward again.
        gain = silence > 0 ? Math.max(0.0F, gain - 0.5F) : gain + (want - gain) * (want < gain ? 0.22F : 0.07F);
        if (Math.abs(gain - want) < 0.01F) gain = want;
        apply();
    }

    private static void apply() {
        if (Math.abs(gain - applied) < 0.004F && gain != 1.0F && gain != 0.0F || gain == applied) return;
        applied = gain;
        for (SoundSource source : SoundSource.values()) Minecraft.getInstance().getSoundManager().refreshCategoryVolume(source);
    }
}
