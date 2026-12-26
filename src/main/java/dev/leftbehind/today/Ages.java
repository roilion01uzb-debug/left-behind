package dev.leftbehind.today;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.SteveGear;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Which update brought what. Steve is from the beta days: what was there by then is his, the rest came after him. The list
 * (ages.json) was made by comparing Mojang's own releases with each other.
 */
public final class Ages {
    private Ages() {}

    public enum Age { OLD, LATER, NEW, UNKNOWN, MOD }

    private static final Pattern NUMBER = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?");
    private static Map<String, String> things;
    private static Map<String, String> creatures;

    private static void load() {
        if (things != null) return;
        things = new HashMap<>();
        creatures = new HashMap<>();
        try (InputStream in = Ages.class.getResourceAsStream("/data/leftbehind/talk/ages.json")) {
            if (in == null) throw new IllegalStateException("ages.json is missing from the jar");
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            read(root.getAsJsonObject("things"), things);
            read(root.getAsJsonObject("creatures"), creatures);
        } catch (Exception e) {
            LeftBehind.LOGGER.error("Could not read which update brought what", e);
        }
    }

    private static void read(JsonObject from, Map<String, String> into) {
        for (Map.Entry<String, JsonElement> e : from.entrySet()) for (String id : e.getValue().getAsString().split(" ")) into.put(id, e.getKey());
    }

    /** The update a block or an item came with ("1.13", "old" for the beta days), or null when he doesn't know. */
    public static @Nullable String thing(Identifier id) {
        load();
        return id.getNamespace().equals("minecraft") ? things.get(id.getPath()) : null;
    }

    public static @Nullable String creature(Identifier id) {
        load();
        return id.getNamespace().equals("minecraft") ? creatures.get(id.getPath()) : null;
    }

    public static Age age(Identifier id, boolean creature) {
        if (SteveGear.foreign(id)) return Age.MOD;
        String since = creature ? creature(id) : thing(id);
        if (since == null) return Age.UNKNOWN;
        if (since.equals("old")) return Age.OLD;
        return recent(since) ? Age.NEW : Age.LATER;
    }

    /** This game's version, "26.3". */
    public static String game() {
        return SharedConstants.getCurrentVersion().name();
    }

    /** The update this game is on: the newest one he knows that isn't ahead of the game. "26.3.1" is still "26.3". */
    public static TodayBook.@Nullable Update current() {
        TodayBook.Update best = null;
        for (TodayBook.Update u : TodayBook.get().updates) {
            if (u.version().equals("old") || compare(u.version(), game()) > 0) continue;
            if (best == null || compare(u.version(), best.version()) > 0) best = u;
        }
        return best;
    }

    /** The update a version belongs to: 1.20.4 is part of 1.20. */
    public static TodayBook.@Nullable Update of(String version) {
        TodayBook.Update best = null;
        int[] want = numbers(version);
        for (TodayBook.Update u : TodayBook.get().updates) {
            if (u.version().equals("old")) continue;
            int[] has = numbers(u.version());
            if (has[0] != want[0] || has[1] != want[1] || compare(u.version(), version) > 0) continue;
            if (best == null || compare(u.version(), best.version()) > 0) best = u;
        }
        return best;
    }

    /** True for the update the game is on now and the one before it. */
    public static boolean recent(String version) {
        if (version.equals("old")) return false;
        TodayBook.Update now = current();
        if (now == null) return false;
        if (compare(version, now.version()) >= 0) return true;
        TodayBook.Update before = null;
        for (TodayBook.Update u : TodayBook.get().updates) {
            if (u.version().equals("old") || compare(u.version(), now.version()) >= 0) continue;
            if (before == null || compare(u.version(), before.version()) > 0) before = u;
        }
        return before != null && compare(version, before.version()) >= 0;
    }

    public static int compare(String a, String b) {
        int[] x = numbers(a);
        int[] y = numbers(b);
        for (int i = 0; i < 3; i++) if (x[i] != y[i]) return Integer.compare(x[i], y[i]);
        return 0;
    }

    private static int[] numbers(String version) {
        Matcher m = NUMBER.matcher(version);
        if (!m.find()) return new int[3];
        return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3) == null ? 0 : Integer.parseInt(m.group(3))};
    }
}
