package dev.leftbehind.client.fx;

import dev.leftbehind.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * The sound of something near that you can't find: a low drone, under everything, that rises and falls with the
 * presence the server sends. It never starts or stops suddenly.
 */
public final class PresenceSound extends AbstractTickableSoundInstance {
    private static @Nullable PresenceSound playing;
    private static float level;

    private PresenceSound() {
        super(ModSounds.PRESENCE_DRONE.value(), SoundSource.AMBIENT, RandomSource.create());
        this.looping = true;
        this.delay = 0;
        this.volume = 0.001F;
        this.relative = true;
        this.attenuation = SoundInstance.Attenuation.NONE;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        float want = Math.min(1.0F, level * 0.9F);
        this.volume += (want - this.volume) * 0.05F;
        this.pitch = 0.92F + level * 0.08F;
        if (level <= 0.0F && this.volume < 0.01F) {
            stop();
            if (playing == this) playing = null;
        }
    }

    static void tick(Minecraft client, float presence) {
        level = presence;
        if (client.level == null || client.player == null) {
            halt();
            return;
        }
        if (presence > 0.05F && (playing == null || playing.isStopped())) {
            playing = new PresenceSound();
            client.getSoundManager().play(playing);
        }
    }

    static void halt() {
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
            playing = null;
        }
        level = 0.0F;
    }
}
