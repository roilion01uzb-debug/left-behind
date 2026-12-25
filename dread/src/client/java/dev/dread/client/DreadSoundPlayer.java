package dev.dread.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Plays Dread's sounds, scaled by the volume setting. */
public final class DreadSoundPlayer {
    private DreadSoundPlayer() {}

    /** Inside your head: no direction, no distance. */
    public static void head(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.location(), SoundSource.HOSTILE,
                volume * DreadConfig.volume, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** From a place in the world. */
    public static void at(SoundEvent sound, Vec3 pos, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.HOSTILE,
                volume * DreadConfig.volume, pitch, SoundInstance.createUnseededRandom(), pos.x, pos.y, pos.z));
    }

    /** A sound that keeps going and follows a level and a place you can change every tick. */
    public static final class Loop extends AbstractTickableSoundInstance {
        private float level;
        private float shown;
        private boolean ending;

        public Loop(SoundEvent sound, Vec3 pos) {
            super(sound, SoundSource.HOSTILE, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.001F;
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
            this.attenuation = Attenuation.LINEAR;
        }

        public void set(float level, Vec3 pos) {
            this.level = level;
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
        }

        public void end() {
            this.ending = true;
            this.level = 0.0F;
        }

        @Override
        public void tick() {
            shown += (level - shown) * 0.08F;
            this.volume = Math.max(0.001F, shown * DreadConfig.volume);
            if (ending && shown < 0.01F) this.stop();
        }
    }
}
