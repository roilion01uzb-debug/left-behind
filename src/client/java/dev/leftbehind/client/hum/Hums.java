package dev.leftbehind.client.hum;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.story.HumPayload;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** Steve's humming on this side: the server says which disc and how well he knows it, the tune is found and hummed here. */
public final class Hums {
    private static final Identifier SOUND = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "steve.hum");
    /** Discs whose name you've been shown: after that you know what he's humming. */
    private static final Set<Identifier> NAMED = new HashSet<>();

    private static @Nullable Humming playing;
    private static int asked;
    /** What he last hummed and how many notes it had, for the tests. */
    public static @Nullable Identifier last;
    public static int lastNotes;
    public static float[] lastSound = {};

    private Hums() {}

    public static void receive(HumPayload payload) {
        if (payload.seconds() == HumPayload.LISTEN) {
            TuneFinder.find(payload.disc());
            return;
        }
        int mine = ++asked;
        stop();
        if (payload.seconds() <= 0) return;
        Minecraft client = Minecraft.getInstance();
        TuneFinder.find(payload.disc()).thenApplyAsync(tune -> {
            try {
                lastNotes = (int) tune.stream().filter(n -> n.pitch() > 0).count();
                return Hummer.load(client.getResourceManager()).hum(tune, payload.seed(), payload.skill(), payload.seconds());
            } catch (java.io.IOException | RuntimeException e) {
                LeftBehind.LOGGER.warn("Steve can't hum {}: {}", payload.disc(), e.toString());
                return new float[0];
            }
        }, Util.backgroundExecutor()).thenAcceptAsync(sound -> {
            // By now he may have been interrupted, or you may have left.
            if (mine != asked || sound.length == 0 || client.level == null) return;
            Entity steve = client.level.getEntity(payload.entity());
            if (steve == null) return;
            last = payload.disc();
            lastSound = sound;
            playing = new Humming(steve, sound);
            client.getSoundManager().play(playing);
            if (client.player != null && steve.distanceTo(client.player) < 14 && NAMED.add(payload.disc())) name(client, payload.disc());
        }, client);
    }

    /** The first time he hums a disc, its name, the way a jukebox shows it. */
    private static void name(Minecraft client, Identifier disc) {
        var songs = client.level.registryAccess().lookup(Registries.JUKEBOX_SONG);
        if (songs.isEmpty() || client.player == null) return;
        for (var song : songs.get().listElements().toList()) {
            if (song.value().soundEvent().value().location().equals(disc)) {
                client.player.sendOverlayMessage(Component.translatable("leftbehind.hum.name", song.value().description()));
                return;
            }
        }
    }

    /** True while you can hear him. */
    public static boolean heard() {
        return playing != null && !playing.isStopped();
    }

    public static void stop() {
        if (playing != null) playing.fade = true;
        playing = null;
    }

    /** New resources or another world: everything he knew by ear is looked up again. */
    public static void forget() {
        asked++;
        stop();
        NAMED.clear();
        TuneFinder.forget();
        Hummer.forget();
    }

    private static final class Humming extends AbstractTickableSoundInstance implements FabricSoundInstance {
        private final Entity steve;
        private final float[] sound;
        private int left;
        boolean fade;

        Humming(Entity steve, float[] sound) {
            super(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SOUND), SoundSource.NEUTRAL, RandomSource.create());
            this.steve = steve;
            this.sound = sound;
            this.left = sound.length * 20 / Hummer.RATE + 10;
            this.volume = 0.55F;
            this.attenuation = SoundInstance.Attenuation.LINEAR;
            follow();
        }

        private void follow() {
            this.x = steve.getX();
            this.y = steve.getEyeY();
            this.z = steve.getZ();
        }

        @Override
        public void tick() {
            follow();
            // Cut off in the middle of a note: a voice doesn't click, it's just gone.
            if (fade) volume = Math.max(0, volume - 0.16F);
            if (steve.isRemoved() || --left < 0 || fade && volume <= 0) stop();
        }

        @Override
        public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean repeat) {
            return CompletableFuture.completedFuture(new Voice(sound));
        }
    }

    /** What he hums, as the game wants to hear it: 16 bits, one channel. */
    private static final class Voice implements AudioStream {
        private static final AudioFormat FORMAT = new AudioFormat(Hummer.RATE, 16, 1, true, false);
        private final float[] sound;
        private int at;

        Voice(float[] sound) {
            this.sound = sound;
        }

        @Override
        public AudioFormat getFormat() {
            return FORMAT;
        }

        @Override
        public ByteBuffer read(int bytes) {
            int n = Math.min(bytes / 2, sound.length - at);
            ByteBuffer out = ByteBuffer.allocateDirect(Math.max(0, n) * 2).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < n; i++) out.putShort((short) Math.clamp((int) (sound[at++] * 32767), -32768, 32767));
            out.flip();
            return out;
        }

        @Override
        public void close() {}
    }
}
