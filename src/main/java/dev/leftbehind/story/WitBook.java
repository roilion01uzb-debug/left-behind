package dev.leftbehind.story;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Steve's dry side: what he says about your chests, the things in your hands and the way you just died. Written by hand in
 * data/leftbehind/talk/wit.json, a pool of lines per occasion, each with the tone it is meant in.
 */
public final class WitBook {
    private record Pool(Manners.Tone tone, List<String> lines) {}

    private static Map<String, Pool> pools;
    private static final Map<String, Manners.Tone> TONES = new HashMap<>();

    private WitBook() {}

    private static Map<String, Pool> pools() {
        if (pools != null) return pools;
        Map<String, Pool> read = new HashMap<>();
        try (InputStream in = WitBook.class.getResourceAsStream("/data/leftbehind/talk/wit.json")) {
            if (in == null) throw new IllegalStateException("wit.json is missing from the jar");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> tone : root.entrySet()) {
                Manners.Tone how = Manners.Tone.valueOf(tone.getKey().toUpperCase(Locale.ROOT));
                for (Map.Entry<String, JsonElement> pool : tone.getValue().getAsJsonObject().entrySet()) {
                    List<String> lines = new ArrayList<>();
                    for (JsonElement line : pool.getValue().getAsJsonArray()) {
                        lines.add(line.getAsString());
                        TONES.put(line.getAsString(), how);
                    }
                    // The same occasion can have dry lines and dark ones.
                    read.merge(pool.getKey(), new Pool(how, lines), (a, b) -> {
                        List<String> both = new ArrayList<>(a.lines);
                        both.addAll(b.lines);
                        return new Pool(a.tone, both);
                    });
                }
            }
        } catch (Exception e) {
            LeftBehind.LOGGER.error("Could not read Steve's dry side", e);
        }
        return pools = read;
    }

    public static List<String> lines(String key) {
        Pool pool = pools().get(key);
        return pool == null ? List.of() : pool.lines;
    }

    public static boolean has(String key) {
        return pools().containsKey(key);
    }

    /** Says something from a pool, if it's a moment for it and he has one left that he hasn't said. */
    public static boolean say(OriginalSteve steve, String key, Manners.Why why, int cooldownSeconds) {
        return Manners.speak(steve, why, "wit_" + key, cooldownSeconds, "", "", lines(key));
    }

    /** How a line is meant. */
    public static Manners.Tone tone(String line) {
        pools();
        Manners.Tone known = TONES.get(line);
        if (known != null) return known;
        return line.endsWith("!") ? Manners.Tone.URGENT : line.startsWith("...") ? Manners.Tone.AFRAID : Manners.Tone.PLAIN;
    }
}
