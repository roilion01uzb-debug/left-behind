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
 * What he says. He doesn't whisper and he isn't at your ear: it is a low voice in a large place, slow, and it comes from
 * roughly where he is. The world drops back a little first, the way it does when you hold your breath to
 * listen, and then it's said once and not repeated. He never says the same thing twice until he has said everything else.
 */
public final class Whispers {
    public static final int PRESENCE = 24;
    public static final int GHOST = 10;
    public static final int MIND = 5;
    public static final int BACK = 2;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final List<Waiting> WAITING = new ArrayList<>();
    private static final List<String> SAID = new ArrayList<>();

    private static final class Waiting {
        final String name;
        final float volume;
        int in;

        Waiting(String name, float volume, int in) {
            this.name = name;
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
        WAITING.add(new Waiting(name, volume, 9));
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
            float[] from = Presence.direction(net.minecraft.client.Minecraft.getInstance());
            // A little to the side he is on, and never closer than across a room.
            DreadSoundPlayer.play(new SimpleSoundInstance(id, SoundSource.HOSTILE, w.volume * DreadConfig.volume,
                    0.97F + RANDOM.nextFloat() * 0.05F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, from[0] * 1.6, 0.6, from[1] > 0.5F ? 3.0 : -3.0, true));
        }
    }

    public static void reset() {
        WAITING.clear();
    }
}
