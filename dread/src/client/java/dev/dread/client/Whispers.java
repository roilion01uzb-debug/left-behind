package dev.dread.client;

import dev.dread.DreadMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * What he says, close to one ear. The world drops back a little first, the way it does when you hold your breath to
 * listen, and then it's said once and not repeated. He never says the same thing twice until he has said everything else.
 */
public final class Whispers {
    public static final int PRESENCE = 18;
    public static final int GHOST = 6;
    public static final int MIND = 5;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final List<Waiting> WAITING = new ArrayList<>();
    private static final List<String> SAID = new ArrayList<>();

    private static final class Waiting {
        final String name;
        final float side;
        final float volume;
        int in;

        Waiting(String name, float side, float volume, int in) {
            this.name = name;
            this.side = side;
            this.volume = volume;
            this.in = in;
        }
    }

    private Whispers() {}

    /** One phrase, by its name in sounds.json without "whisper.". */
    public static void say(String name) {
        say(name, 1.0F);
    }

    public static void say(String name, float volume) {
        Hush.duck(60);
        WAITING.add(new Waiting(name, RANDOM.nextBoolean() ? 1.0F : -1.0F, volume, 9));
    }

    /** Something from a group ("presence", "ghost", "mind") that he hasn't said lately. */
    public static void any(String group, int count, float volume) {
        for (int tries = 0; tries < 12; tries++) {
            String name = group + "_" + (1 + RANDOM.nextInt(count));
            if (SAID.contains(name) && tries < 11) continue;
            SAID.add(name);
            if (SAID.size() > 14) SAID.removeFirst();
            say(name, volume);
            return;
        }
    }

    public static void tick() {
        for (Waiting w : List.copyOf(WAITING)) {
            if (--w.in > 0) continue;
            WAITING.remove(w);
            Identifier id = Identifier.fromNamespaceAndPath(DreadMod.MOD_ID, "whisper." + w.name);
            // Held to the head, so turning round doesn't move it: there is never anybody there.
            Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(id, SoundSource.HOSTILE, w.volume * DreadConfig.volume,
                    0.97F + RANDOM.nextFloat() * 0.05F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, w.side * 0.9, 0.05, 0.45, true));
        }
    }

    public static void reset() {
        WAITING.clear();
    }
}
