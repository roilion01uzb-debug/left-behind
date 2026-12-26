package dev.leftbehind.client.beatbox;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.face.LipSync;
import dev.leftbehind.story.BeatPayload;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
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

/** Steve's beatboxing on this side: the server says which disc and how well he knows it, the tune is found and beatboxed here. */
public final class Beats {
    private static final Identifier SOUND = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "steve.beatbox");
    /** Discs whose name you've been shown: after that you know what he's beatboxing. */
    private static final Set<Identifier> NAMED = new HashSet<>();

    private static @Nullable Performance playing;
    private static int asked;
    /** What he last beatboxed and how many notes it had, for the tests. */
    public static @Nullable Identifier last;
    public static int lastNotes;
    public static float[] lastSound = {};

    private Beats() {}

    public static void receive(BeatPayload payload) {
        if (payload.seconds() == BeatPayload.LISTEN) {
            TuneFinder.find(payload.disc());
            return;
        }
        int mine = ++asked;
        stop();
        if (payload.seconds() <= 0) return;
        Minecraft client = Minecraft.getInstance();
        TuneFinder.find(payload.disc()).thenApplyAsync(tune -> {
            try {
                Random random = new Random(payload.seed());
                List<Arrangement.Hit> hits = Arrangement.of(tune, random, payload.skill(), payload.seconds());
                lastNotes = (int) hits.stream().filter(Arrangement.Hit::sung).count();
                if (hits.isEmpty()) return null;
                return new Piece(Mouth.load(client.getResourceManager()).perform(hits, random), hits);
            } catch (java.io.IOException | RuntimeException e) {
                LeftBehind.LOGGER.warn("Steve can't beatbox {}: {}", payload.disc(), e.toString());
                return null;
            }
        }, Util.backgroundExecutor()).thenAcceptAsync(piece -> {
            // By now he may have been interrupted, or you may have left.
            if (mine != asked || piece == null || client.level == null) return;
            Entity steve = client.level.getEntity(payload.entity());
            if (steve == null) return;
            last = payload.disc();
            lastSound = piece.sound;
            playing = new Performance(steve, piece);
            client.getSoundManager().play(playing);
            LipSync.start(steve.getId(), piece.sound, Mouth.RATE);
            if (client.player != null && steve.distanceTo(client.player) < 14 && NAMED.add(payload.disc())) name(client, payload.disc());
        }, client);
    }

    /** What he does, and when its beats fall (every fourth sixteenth), in seconds. */
    private record Piece(float[] sound, float[] beats) {
        Piece(float[] sound, List<Arrangement.Hit> hits) {
            this(sound, beats(hits));
        }

        private static float[] beats(List<Arrangement.Hit> hits) {
            List<Float> out = new ArrayList<>();
            Arrangement.Hit a = hits.getFirst(), z = hits.getLast();
            if (z.sixteenth() == a.sixteenth()) return new float[0];
            double step = (z.at() - a.at()) / (z.sixteenth() - a.sixteenth());
            for (int i = Math.ceilDiv(a.sixteenth(), 4) * 4; i <= z.sixteenth(); i += 4) out.add((float) (a.at() + (i - a.sixteenth()) * step));
            float[] beats = new float[out.size()];
            for (int i = 0; i < beats.length; i++) beats[i] = out.get(i);
            return beats;
        }
    }

    /** How far he is from one beat (0) to the next (1), or -1 if he isn't beatboxing. For his head. */
    public static float beat(int entity, float partial) {
        Performance now = playing;
        if (now == null || now.isStopped() || now.steve.getId() != entity) return -1;
        float t = (now.age + partial) / 20;
        float[] beats = now.piece.beats;
        for (int i = beats.length - 1; i >= 0; i--) if (t >= beats[i]) return i + 1 < beats.length ? (t - beats[i]) / (beats[i + 1] - beats[i]) : Math.min(1, (t - beats[i]) * 2);
        return 1;
    }

    /** The first time he beatboxes a disc, its name, the way a jukebox shows it. */
    private static void name(Minecraft client, Identifier disc) {
        var songs = client.level.registryAccess().lookup(Registries.JUKEBOX_SONG);
        if (songs.isEmpty() || client.player == null) return;
        for (var song : songs.get().listElements().toList()) {
            if (song.value().soundEvent().value().location().equals(disc)) {
                client.player.sendOverlayMessage(Component.translatable("leftbehind.beatbox.name", song.value().description()));
                return;
            }
        }
    }

    /** True while you can hear him. */
    public static boolean heard() {
        return playing != null && !playing.isStopped();
    }

    public static void stop() {
        if (playing != null && !playing.fade) {
            playing.fade = true;
            LipSync.stop(playing.steve.getId());
        }
        playing = null;
    }

    /** New resources or another world: everything he knew by ear is looked up again. */
    public static void forget() {
        asked++;
        stop();
        NAMED.clear();
        TuneFinder.forget();
        Mouth.forget();
    }

    private static final class Performance extends AbstractTickableSoundInstance implements FabricSoundInstance {
        private final Entity steve;
        private final Piece piece;
        private int left, age;
        boolean fade;

        Performance(Entity steve, Piece piece) {
            super(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(SOUND), SoundSource.NEUTRAL, RandomSource.create());
            this.steve = steve;
            this.piece = piece;
            this.left = piece.sound.length * 20 / Mouth.RATE + 10;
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
            age++;
            // Cut off in the middle of it: a voice doesn't click, it's just gone.
            if (fade) volume = Math.max(0, volume - 0.16F);
            if (steve.isRemoved() || --left < 0 || fade && volume <= 0) stop();
        }

        @Override
        public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean repeat) {
            return CompletableFuture.completedFuture(new Voice(piece.sound));
        }
    }

    /** What he beatboxes, as the game wants to hear it: 16 bits, one channel. */
    private static final class Voice implements AudioStream {
        private static final AudioFormat FORMAT = new AudioFormat(Mouth.RATE, 16, 1, true, false);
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
