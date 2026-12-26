package dev.leftbehind.client.face;

import dev.leftbehind.LeftBehind;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;

/**
 * How open someone's mouth is while they talk. With a recording, it follows how loud the recording is, tick by tick
 * (read from the .ogg itself, so a voice recorded again lines up by itself). Without one, it follows the letters as
 * they are typed out above his head.
 */
public final class LipSync {
    /** Loudness per tick, 0 to 1, by sound name ("steve.1a2b3c4d"). */
    private static final Map<String, float[]> LOUDNESS = new ConcurrentHashMap<>();
    private static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Left Behind lip sync");
        t.setDaemon(true);
        return t;
    });

    private record Speaking(@Nullable String voice, String text, float typing, int start) {}

    private static final Map<Integer, Speaking> SPEAKING = new ConcurrentHashMap<>();
    private static int age;

    private LipSync() {}

    /** From SpeechClient, when a line starts. voice may be "" for none; typing is letters per tick. */
    public static void start(int entityId, String voice, String text, float typing) {
        if (entityId < 0) return;
        String v = voice == null || voice.isEmpty() ? null : voice;
        SPEAKING.put(entityId, new Speaking(v, text, typing, age));
        if (v != null && !LOUDNESS.containsKey(v)) {
            LOUDNESS.put(v, new float[0]);
            READER.execute(() -> read(v));
        }
    }

    /** For something that has no recording because it's made while you play: his beatboxing. */
    public static void start(int entityId, float[] sound, int rate) {
        int perTick = rate / 20;
        float[] loud = new float[sound.length / perTick];
        for (int t = 0; t < loud.length; t++) {
            double sum = 0;
            for (int i = 0; i < perTick; i++) sum += sound[t * perTick + i] * sound[t * perTick + i];
            loud[t] = (float) Math.sqrt(sum / perTick);
        }
        LOUDNESS.put("beatbox", measured(loud));
        SPEAKING.put(entityId, new Speaking("beatbox", " ", 1, age));
    }

    public static void stop(int entityId) {
        SPEAKING.remove(entityId);
    }

    public static void tick() {
        age++;
    }

    /** 0 (closed) to 1 (as loud as it gets), at partialTick into this tick. */
    public static float level(int entityId, float partialTick) {
        Speaking s = SPEAKING.get(entityId);
        if (s == null) return 0.0F;
        float t = age - s.start + partialTick;
        if (s.voice != null) {
            float[] loud = LOUDNESS.get(s.voice);
            if (loud != null && loud.length > 0) {
                if (t >= loud.length + 2) {
                    SPEAKING.remove(entityId);
                    return 0.0F;
                }
                int i = (int) t;
                float a = i < loud.length ? loud[i] : 0.0F, b = i + 1 < loud.length ? loud[i + 1] : 0.0F;
                return a + (b - a) * (t - i);
            }
        }
        return fromLetters(entityId, s, t);
    }

    public static boolean speaking(int entityId) {
        return SPEAKING.containsKey(entityId);
    }

    /** No recording: open on vowels, closed on spaces and stops, as the letters come out. */
    private static float fromLetters(int entityId, Speaking s, float t) {
        float at = t * s.typing;
        if (at >= s.text.length() + 1) {
            SPEAKING.remove(entityId);
            return 0.0F;
        }
        int i = Math.min((int) at, s.text.length() - 1);
        if (i < 0) return 0.0F;
        char c = Character.toLowerCase(s.text.charAt(i));
        if (c == ' ' || c == '.' || c == ',' || c == '!' || c == '?' || c == '-') return 0.0F;
        if ("aoe".indexOf(c) >= 0) return 0.8F;
        if ("iuy".indexOf(c) >= 0) return 0.5F;
        if ("mbp".indexOf(c) >= 0) return 0.0F;
        return 0.25F;
    }

    private static void read(String voice) {
        int dot = voice.indexOf('.');
        if (dot < 0) return;
        Identifier file = Identifier.fromNamespaceAndPath("leftbehind_voice", "sounds/" + voice.substring(0, dot) + "/" + voice.substring(dot + 1) + ".ogg");
        try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(file).orElse(null);
            if (resource == null) return;
            try (InputStream in = resource.open(); JOrbisAudioStream ogg = new JOrbisAudioStream(in)) {
                int rate = (int) ogg.getFormat().getSampleRate();
                int channels = Math.max(1, ogg.getFormat().getChannels());
                int perTick = rate / 20 * channels;
                FloatArrayList rms = new FloatArrayList();
                double[] sum = {0};
                int[] n = {0};
                while (ogg.readChunk(sample -> {
                    sum[0] += sample * sample;
                    if (++n[0] >= perTick) {
                        rms.add((float) Math.sqrt(sum[0] / n[0]));
                        sum[0] = 0;
                        n[0] = 0;
                    }
                })) { }
                if (n[0] > 0) rms.add((float) Math.sqrt(sum[0] / n[0]));
                float[] loud = rms.toFloatArray();
                LOUDNESS.put(voice, measured(loud));
            }
        } catch (Exception e) {
            LeftBehind.LOGGER.debug("Couldn't read {} for lip sync", voice, e);
        }
    }

    /** From loudness to how open a mouth is, against the loud parts of the same recording. */
    private static float[] measured(float[] loud) {
        float[] sorted = loud.clone();
        Arrays.sort(sorted);
        float top = sorted.length == 0 ? 1.0F : Math.max(1.0E-4F, sorted[Math.min(sorted.length - 1, (int) (sorted.length * 0.95F))]);
        for (int i = 0; i < loud.length; i++) loud[i] = Math.min(1.0F, Math.max(0.0F, (loud[i] / top - 0.08F) / 0.92F));
        return loud;
    }

    public static void reset() {
        SPEAKING.clear();
    }
}
