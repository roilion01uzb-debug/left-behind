package dev.leftbehind.client.face;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.face.FaceFrame.Lips;
import dev.leftbehind.talk.VoiceIndex;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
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
 * The shape of someone's mouth while they talk. For most recordings it is known letter by letter (mouth.json, made by
 * tools/make_mouth.py): lips together on m, b and p, round on o and w, shut between the words. A recording that isn't in
 * there goes by how loud it is, read from the .ogg itself. Without a recording it follows the letters as they are typed
 * out above his head.
 */
public final class LipSync {
    /** Shapes to a tick in mouth.json (one every 25 milliseconds). */
    private static final int PER_TICK = 2;
    /** From asking for a sound to hearing it, about 40 milliseconds. */
    private static final float SOUND_DELAY = 0.8F;

    private static final Identifier MOUTHS = Identifier.fromNamespaceAndPath("leftbehind_voice", "mouth.json");
    /** The shapes of each recording, as digits, by sound name ("steve.1a2b3c4d"). Null until read. */
    private static volatile @Nullable Map<String, String> shapes;
    private static boolean asked;
    /** Loudness per tick, 0 to 1, by sound name. */
    private static final Map<String, float[]> LOUDNESS = new ConcurrentHashMap<>();
    private static final ExecutorService READER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Left Behind lip sync");
        t.setDaemon(true);
        return t;
    });

    private record Speaking(@Nullable String voice, String text, float typing, float start, float ticks) {}

    private static final Map<Integer, Speaking> SPEAKING = new ConcurrentHashMap<>();
    private static int age;

    private LipSync() {}

    /** From SpeechClient, when a line starts. voice may be "" for none; typing is letters per tick. */
    public static void start(int entityId, String voice, String text, float typing) {
        if (entityId < 0) return;
        float now = now();
        if (voice == null || voice.isEmpty()) {
            SPEAKING.put(entityId, new Speaking(null, text, typing, now, (text.length() + 1) / typing));
            return;
        }
        SPEAKING.put(entityId, new Speaking(voice, text, typing, now + SOUND_DELAY, VoiceIndex.ticks(voice)));
        if (LOUDNESS.putIfAbsent(voice, new float[0]) == null) READER.execute(() -> read(voice));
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
        SPEAKING.put(entityId, new Speaking("beatbox", " ", 1.0F, now() + SOUND_DELAY, loud.length));
    }

    public static void stop(int entityId) {
        SPEAKING.remove(entityId);
    }

    private static float now() {
        return age + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    public static void tick() {
        age++;
        // Before he says his first word, so that one is right too.
        if (!asked) {
            asked = true;
            READER.execute(LipSync::readShapes);
        }
        SPEAKING.values().removeIf(s -> age > s.start + s.ticks + 2);
    }

    /** How far into what he is saying he is, in ticks, or -1 when he isn't talking. */
    public static float time(int entityId, float partialTick) {
        Speaking s = SPEAKING.get(entityId);
        float t = s == null ? -1.0F : age + partialTick - s.start;
        return s == null || t < 0 || t > s.ticks ? -1.0F : t;
    }

    /** His mouth, partialTick into this tick. */
    public static Lips lips(int entityId, float partialTick) {
        float t = time(entityId, partialTick);
        if (t < 0) return Lips.SHUT;
        Speaking s = SPEAKING.get(entityId);
        if (s.voice == null) return fromLetters(s, t);
        String known = shapesOf(s.voice);
        if (known != null) {
            int i = (int) (t * PER_TICK);
            return i < known.length() ? Lips.byId(known.charAt(i) - '0') : Lips.SHUT;
        }
        float loud = loudness(s.voice, t);
        return loud > 0.7F ? Lips.WIDE : loud > 0.4F ? Lips.OPEN : loud > 0.12F ? Lips.SMALL : Lips.SHUT;
    }

    /** 0 (silent) to 1 (as loud as this line gets), partialTick into this tick. */
    public static float level(int entityId, float partialTick) {
        float t = time(entityId, partialTick);
        if (t < 0) return 0.0F;
        Speaking s = SPEAKING.get(entityId);
        if (s.voice != null) return loudness(s.voice, t);
        return fromLetters(s, t) == Lips.SHUT ? 0.0F : 0.6F;
    }

    private static float loudness(String voice, float t) {
        float[] loud = LOUDNESS.get(voice);
        if (loud == null || loud.length == 0) return 0.0F;
        // Each number is for a whole tick, so it is truest in the middle of it.
        float at = Math.max(0.0F, t - 0.5F);
        int i = (int) at;
        float a = i < loud.length ? loud[i] : 0.0F, b = i + 1 < loud.length ? loud[i + 1] : 0.0F;
        return a + (b - a) * (at - i);
    }

    /** What mouth.json says about a recording, or null. */
    public static @Nullable String shapesOf(String voice) {
        Map<String, String> all = shapes;
        return all == null ? null : all.get(voice);
    }

    /** No recording: open on vowels, shut on spaces and on m, b and p, as the letters come out. */
    private static Lips fromLetters(Speaking s, float t) {
        int i = (int) (t * s.typing);
        if (i >= s.text.length()) return Lips.SHUT;
        char c = Character.toLowerCase(s.text.charAt(i));
        if (!Character.isLetterOrDigit(c) || "mbp".indexOf(c) >= 0) return Lips.SHUT;
        if (c == 'a') return Lips.WIDE;
        if ("ouw".indexOf(c) >= 0) return Lips.ROUND;
        return c == 'e' || c == 'i' ? Lips.OPEN : Lips.SMALL;
    }

    private static void readShapes() {
        Map<String, String> all = new HashMap<>();
        int old = 0;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MOUTHS)) {
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> speaker : root.entrySet()) {
                for (Map.Entry<String, JsonElement> line : speaker.getValue().getAsJsonObject().entrySet()) {
                    String voice = speaker.getKey() + "." + line.getKey();
                    String[] parts = line.getValue().getAsString().split(":", 2);
                    // Recorded again since: these are the shapes of the old recording.
                    if (parts.length == 2 && Integer.parseInt(parts[0]) == VoiceIndex.ticks(voice)) all.put(voice, parts[1]);
                    else old++;
                }
            }
            LeftBehind.LOGGER.info("Mouth shapes for {} recordings ({} out of date)", all.size(), old);
        } catch (Exception e) {
            LeftBehind.LOGGER.warn("Couldn't read the mouth shapes; mouths go by loudness", e);
        }
        shapes = all;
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
                LOUDNESS.put(voice, measured(rms.toFloatArray()));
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
