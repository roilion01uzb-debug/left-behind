package dev.leftbehind.today;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.util.RandomSource;

/**
 * What Steve can say about Minecraft as it is now: its updates, its newer things, other mods and shaders. Written by hand in
 * data/leftbehind/talk/today.json, so he needs no AI for it.
 */
public final class TodayBook {
    /** One update: its number ("1.13"), its name, the words people use for it, and what he says about it. */
    public record Update(String version, String name, List<String> words, List<String> say) {}

    /** One thing worth its own words: what he says when he first sees it, and what he says when you ask. */
    public record Thing(List<String> ids, List<String> words, List<String> see, List<String> say) {}

    /** A kind of mod, recognised by its name or description. */
    public record Kind(String id, Pattern match, List<String> say) {}

    private static TodayBook instance;

    public final List<Update> updates = new ArrayList<>();
    public final List<Thing> things = new ArrayList<>();
    public final List<Kind> kinds = new ArrayList<>();
    /** Keys are what a thing is and its id: "minecraft:creaking", "biome:pale_garden", "structure:trial_chambers". */
    private final Map<String, Thing> byId = new HashMap<>();
    private final Map<String, List<String>> mods = new LinkedHashMap<>();
    private final Map<String, List<String>> pools = new HashMap<>();

    public static TodayBook get() {
        if (instance == null) instance = load();
        return instance;
    }

    private static TodayBook load() {
        TodayBook book = new TodayBook();
        try (InputStream in = TodayBook.class.getResourceAsStream("/data/leftbehind/talk/today.json")) {
            if (in == null) throw new IllegalStateException("today.json is missing from the jar");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("updates")) {
                JsonObject u = e.getAsJsonObject();
                book.updates.add(new Update(u.get("v").getAsString(), text(u, "name"), lines(u.get("words")), lines(u.get("say"))));
            }
            for (JsonElement e : root.getAsJsonArray("things")) {
                JsonObject t = e.getAsJsonObject();
                List<String> ids = new ArrayList<>();
                for (String id : text(t, "ids").split(" ")) if (!id.isBlank()) ids.add(id.indexOf(':') < 0 ? "minecraft:" + id : id);
                Thing thing = new Thing(ids, lines(t.get("words")), lines(t.get("see")), lines(t.get("say")));
                book.things.add(thing);
                for (String id : ids) book.byId.putIfAbsent(id, thing);
            }
            for (JsonElement e : root.getAsJsonArray("mods")) {
                JsonObject m = e.getAsJsonObject();
                List<String> say = lines(m.get("say"));
                for (JsonElement id : m.getAsJsonArray("ids")) book.mods.put(id.getAsString(), say);
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("kinds").entrySet()) {
                JsonObject k = e.getValue().getAsJsonObject();
                book.kinds.add(new Kind(e.getKey(), Pattern.compile(k.get("match").getAsString(), Pattern.CASE_INSENSITIVE), lines(k.get("say"))));
            }
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("pools").entrySet()) book.pools.put(e.getKey(), lines(e.getValue()));
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("shaders").entrySet()) {
                book.pools.put("shaders." + e.getKey(), lines(e.getValue()));
            }
        } catch (Exception e) {
            LeftBehind.LOGGER.error("Could not read what Steve knows about today's Minecraft", e);
        }
        return book;
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static List<String> lines(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e == null || e.isJsonNull()) return out;
        if (e instanceof JsonArray list) for (JsonElement line : list) out.add(line.getAsString());
        else out.add(e.getAsString());
        return out;
    }

    public List<String> pool(String key) {
        return pools.getOrDefault(key, List.of());
    }

    /** A line of a pool; an empty text when there is none. */
    public String any(String key, RandomSource random) {
        List<String> lines = pool(key);
        return lines.isEmpty() ? "" : lines.get(random.nextInt(lines.size()));
    }

    /** What he has to say about this one thing, or null. */
    public Thing thing(String id) {
        return byId.get(id);
    }

    /** Structures come in a version per biome (abandoned_camp_taiga), so their names only have to begin the same. */
    public Thing structure(String path) {
        Thing exact = byId.get("structure:" + path);
        if (exact != null) return exact;
        for (Map.Entry<String, Thing> e : byId.entrySet()) {
            if (e.getKey().startsWith("structure:") && path.startsWith(e.getKey().substring("structure:".length()))) return e.getValue();
        }
        return null;
    }

    /** What he says about a mod he knows by its id, or an empty list. */
    public List<String> mod(String id) {
        return mods.getOrDefault(id, List.of());
    }

    public Update update(String version) {
        for (Update u : updates) if (u.version.equals(version)) return u;
        return null;
    }
}
