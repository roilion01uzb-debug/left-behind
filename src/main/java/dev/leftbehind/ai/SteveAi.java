package dev.leftbehind.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveWork;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.talk.Talk;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Steve's optional AI brain. With a key in {@code config/leftbehind-ai.json}, what you type to him goes to a real AI,
 * together with where things stand (his health and sanity, what he's doing and wearing, what you've told him, the
 * time, what's around), and it answers as Steve: words, and actions his game code then carries out (follow, get,
 * make, build, mine, remember). Without a key, or when the AI doesn't answer, his built-in talk answers instead.
 *
 * <p>The story itself (episodes, Herobrine, the scares) stays written: the AI only speaks for Steve when you talk to him.
 */
public final class SteveAi {
    private static @Nullable AiConfig config;
    private static @Nullable String system;
    private static final Map<UUID, ArrayDeque<AiProvider.Turn>> HISTORY = new HashMap<>();
    private static volatile boolean waiting;
    private static long minuteStart;
    private static int thisMinute;
    private static String lastError = "";
    private static long lastErrorTold;
    private static int answered;
    private static int failed;

    public static AiConfig config() {
        if (config == null) config = AiConfig.load();
        return config;
    }

    public static void reload() {
        config = AiConfig.load();
        HISTORY.clear();
        lastError = "";
    }

    public static boolean enabled() {
        AiConfig c = config();
        return c.on() && AiProviders.get(c.provider) != null;
    }

    public static int answered() {
        return answered;
    }

    public static int failed() {
        return failed;
    }

    /** For /steveai. Never shows the key. */
    public static String status() {
        AiConfig c = config();
        StringBuilder sb = new StringBuilder();
        sb.append("AI brain: ").append(c.provider.equals("off") ? "off" : c.provider).append('\n');
        if (!c.provider.equals("off")) {
            sb.append("Model: ").append(c.model()).append(c.baseUrl().isEmpty() ? "" : " at " + c.baseUrl()).append('\n');
            sb.append("Key: ").append(c.api_key.isEmpty() ? "none" : "set (" + c.api_key.length() + " characters)").append('\n');
            if (AiProviders.get(c.provider) == null) {
                sb.append(c.provider.equals("claude") ? "The Claude provider needs the left-behind-claude add-on jar in your mods folder.\n"
                        : "Unknown provider. Use gemini, claude, openai, openrouter, ollama or custom.\n");
            }
            sb.append("Answered: ").append(answered).append(", failed: ").append(failed).append('\n');
            if (!lastError.isEmpty()) sb.append("Last problem: ").append(lastError).append('\n');
        }
        sb.append("Settings file: ").append(AiConfig.path());
        return sb.toString();
    }

    private static String system() {
        if (system == null) {
            try (InputStream in = SteveAi.class.getResourceAsStream("/data/leftbehind/ai/steve_system.txt")) {
                system = in == null ? "You are Original Steve. Answer as JSON {\"say\": \"...\", \"actions\": []}."
                        : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                system = "You are Original Steve. Answer as JSON {\"say\": \"...\", \"actions\": []}.";
            }
        }
        return system;
    }

    // ---- asking ---------------------------------------------------------------------------------

    /** For /steveai test: one short question, and what came back (or what went wrong). */
    public static void test(MinecraftServer server, java.util.function.Consumer<String> reply) {
        AiConfig cfg = config();
        AiProvider provider = AiProviders.get(cfg.provider);
        if (provider == null) {
            reply.accept("No provider called \"" + cfg.provider + "\".");
            return;
        }
        long start = System.currentTimeMillis();
        List<AiProvider.Turn> turns = List.of(new AiProvider.Turn(true,
                "[Where things stand]\nDay 1, morning. This is a test from the game's settings.\n\n[The player says to you]\nSteve, can you hear me?"));
        provider.reply(system(), turns, cfg).orTimeout(45, TimeUnit.SECONDS).whenComplete((text, error) -> server.execute(() -> {
            long ms = System.currentTimeMillis() - start;
            if (error != null || text == null) {
                Throwable cause = error != null && error.getCause() != null ? error.getCause() : error;
                lastError = shorten(cause == null ? "no answer" : cause.getClass().getSimpleName() + ": " + cause.getMessage());
                reply.accept("It didn't work (" + lastError + ").");
                return;
            }
            JsonObject json = parse(text);
            String say = json != null && json.has("say") && json.get("say").isJsonPrimitive() ? json.get("say").getAsString() : shorten(text);
            reply.accept("It works (" + cfg.provider + ", " + cfg.model() + ", " + ms + " ms). Steve says: " + say);
        }));
    }

    /**
     * Hands what a player said to the AI. False when it can't take it right now (off, still thinking about the last
     * thing, too many this minute), so the built-in talk answers.
     */
    public static boolean ask(Talk.Ctx c, String raw) {
        if (!enabled() || waiting) return false;
        AiConfig cfg = config();
        long nowMs = System.currentTimeMillis();
        if (nowMs - minuteStart > 60_000) {
            minuteStart = nowMs;
            thisMinute = 0;
        }
        if (thisMinute >= Math.max(1, cfg.max_requests_per_minute)) return false;
        AiProvider provider = AiProviders.get(cfg.provider);
        if (provider == null) return false;
        thisMinute++;
        String name = c.rel.note("name");
        String said = "[Where things stand]\n" + state(c) + "\n\n[" + (name != null ? name : "The player") + " says to you]\n" + raw;
        ArrayDeque<AiProvider.Turn> history = HISTORY.computeIfAbsent(c.player.getUUID(), id -> new ArrayDeque<>());
        List<AiProvider.Turn> turns = new ArrayList<>(history);
        turns.add(new AiProvider.Turn(true, said));
        waiting = true;
        MinecraftServer server = c.level.getServer();
        UUID player = c.player.getUUID();
        String speaker = name != null ? name : c.player.getName().getString();
        provider.reply(system(), turns, cfg).orTimeout(45, TimeUnit.SECONDS).whenComplete((text, error) -> server.execute(() -> {
            waiting = false;
            try {
                done(server, player, speaker, raw, text, error);
            } catch (RuntimeException e) {
                LeftBehind.LOGGER.warn("Steve's AI answer couldn't be used", e);
                fallBack(server, player, raw, e.toString());
            }
        }));
        return true;
    }

    private static void done(MinecraftServer server, UUID playerId, String speaker, String raw, @Nullable String text, @Nullable Throwable error) {
        if (error != null || text == null) {
            Throwable cause = error != null && error.getCause() != null ? error.getCause() : error;
            fallBack(server, playerId, raw, cause == null ? "no answer" : cause.getClass().getSimpleName() + ": " + cause.getMessage());
            return;
        }
        JsonObject json = parse(text);
        if (json == null) {
            // Not JSON: if it reads like a sentence, it's what he says.
            String plain = text.strip();
            if (plain.isEmpty() || plain.length() > 400 || plain.startsWith("{")) {
                fallBack(server, playerId, raw, "the answer wasn't readable: " + shorten(text));
                return;
            }
            json = new JsonObject();
            json.addProperty("say", plain);
        }
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) return;
        ServerLevel level = player.level();
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve == null || !steve.isAlive()) return;
        answered++;
        String say = json.has("say") && json.get("say").isJsonPrimitive() ? json.get("say").getAsString().strip() : "";
        say = say.replace('*', ' ').replaceAll("\\s+", " ").strip();
        if (say.length() > 320) say = say.substring(0, 320).replaceAll("\\s\\S*$", "") + "...";
        if (!say.isEmpty()) SteveVoice.steve(steve, say, null);
        List<String> did = new ArrayList<>();
        if (json.has("actions") && json.get("actions").isJsonArray()) {
            JsonArray actions = json.getAsJsonArray("actions");
            for (int i = 0; i < actions.size() && i < 4; i++) {
                if (!actions.get(i).isJsonObject()) continue;
                String result = act(level, steve, player, actions.get(i).getAsJsonObject());
                if (result != null) did.add(result);
            }
        }
        LeftBehind.LOGGER.info("Steve (AI) to {}: \"{}\"{}", speaker, say, did.isEmpty() ? "" : " and " + did);
        ArrayDeque<AiProvider.Turn> history = HISTORY.computeIfAbsent(playerId, id -> new ArrayDeque<>());
        history.addLast(new AiProvider.Turn(true, speaker + ": " + raw));
        JsonObject kept = new JsonObject();
        kept.addProperty("say", say);
        if (json.has("actions")) kept.add("actions", json.get("actions"));
        history.addLast(new AiProvider.Turn(false, kept.toString()));
        while (history.size() > 16) {
            history.removeFirst();
            history.removeFirst();
        }
    }

    /** The AI didn't answer: the built-in talk does, and you get told why (once in a while, not every time). */
    private static void fallBack(MinecraftServer server, UUID playerId, String raw, String why) {
        failed++;
        lastError = shorten(why);
        LeftBehind.LOGGER.warn("Steve's AI brain didn't answer ({}). His built-in talk answers instead.", lastError);
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastErrorTold > 5 * 60_000) {
            lastErrorTold = now;
            player.sendSystemMessage(Component.literal("[Left Behind] Steve's AI brain didn't answer (" + lastError
                    + "). He used his built-in talk. Type /steveai for details.").withStyle(ChatFormatting.GRAY));
        }
        Talk.scripted(player, raw);
    }

    static @Nullable JsonObject parse(String text) {
        String t = text.strip();
        if (t.startsWith("```")) t = t.replaceAll("^```[a-zA-Z]*\\s*", "").replaceAll("```\\s*$", "");
        int start = t.indexOf('{');
        int end = t.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        try {
            JsonElement e = JsonParser.parseString(t.substring(start, end + 1));
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String shorten(String s) {
        s = s.replaceAll("\\s+", " ");
        // Never repeat a key back, even if a server echoed it.
        AiConfig c = config;
        if (c != null && !c.api_key.isEmpty()) s = s.replace(c.api_key, "***");
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }

    // ---- doing what he said he'd do --------------------------------------------------------------

    /** Carries out one action. Returns a short note for the log, or null if it was ignored. */
    private static @Nullable String act(ServerLevel level, OriginalSteve steve, ServerPlayer player, JsonObject a) {
        String type = str(a, "type").toLowerCase(Locale.ROOT);
        SteveMemory memory = SteveMemory.get(level.getServer());
        SteveWork work = steve.work();
        switch (type) {
            case "follow" -> {
                steve.orderFollow(player);
                return "follow";
            }
            case "stay" -> {
                steve.orderStay();
                return "stay";
            }
            case "free" -> {
                steve.orderNothing();
                return "free";
            }
            case "stop" -> {
                work.goals().abort();
                work.cancel();
                return "stop";
            }
            case "get", "give", "bring", "make", "craft" -> {
                Item item = item(str(a, "item"));
                if (item == null || item == Items.AIR) return null;
                boolean craft = type.equals("make") || type.equals("craft");
                if (craft && !SteveWork.craftable(level, item)) craft = false;
                int count = Math.max(1, Math.min(craft ? 16 : 64, num(a, "count", craft ? 1 : 8)));
                work.ask(new SteveWork.Request(player.getUUID(), item, count, craft));
                return type + " " + count + " " + BuiltInRegistries.ITEM.getKey(item).getPath();
            }
            case "build" -> {
                String what = str(a, "what").toLowerCase(Locale.ROOT);
                String kind = what.contains("shelter") || what.contains("hut") ? "shelter" : "base";
                if (work.chores().build().building()) return null;
                work.chores().build().start(level, memory, player, kind);
                return "build " + kind;
            }
            case "play" -> {
                return work.chores().together().play(level, memory, player) ? "play" : null;
            }
            case "show" -> {
                return work.chores().together().showNow(level, memory, player) ? "show" : null;
            }
            case "sit" -> {
                work.chores().together().sitNow(level, memory, player);
                return "sit";
            }
            case "home" -> {
                return steve.goHome(20 * 60 * 3) ? "home" : null;
            }
            case "no_trip" -> {
                return work.goals().declineTrip(level, player.getUUID()) ? "no_trip" : null;
            }
            case "light" -> {
                work.ask(new SteveWork.Request(player.getUUID(), Items.TORCH, 0, false));
                return "light";
            }
            case "mine" -> {
                String what = str(a, "what").toLowerCase(Locale.ROOT);
                String trip = what.contains("diamond") ? "diamonds" : what.contains("coal") ? "coal" : "iron";
                return work.goals().goMine(level, memory, player, trip) ? "mine " + trip : null;
            }
            case "remember" -> {
                String key = str(a, "key").toLowerCase(Locale.ROOT).replaceAll("[^a-z_]", "_");
                String value = str(a, "value").strip();
                if (key.isEmpty() || key.length() > 24 || value.isEmpty()) return null;
                if (value.length() > 60) value = value.substring(0, 60);
                Relationship r = memory.relationship(player.getUUID());
                if (key.equals("likes_item") || key.equals("hates_item")) {
                    Item item = item(value);
                    if (item == null) return null;
                    value = BuiltInRegistries.ITEM.getKey(item).toString();
                }
                if (r.notes.size() >= 40 && !r.notes.containsKey(key)) return null;
                r.notes.put(key, value);
                memory.setDirty();
                if (key.equals("name")) Talk.clearQuestion(player, "q_name");
                return "remember " + key;
            }
            default -> {
                return null;
            }
        }
    }

    private static @Nullable Item item(String name) {
        if (name.isBlank()) return null;
        String n = name.strip().toLowerCase(Locale.ROOT);
        Identifier id = Identifier.tryParse(n.contains(":") ? n : "minecraft:" + n.replace(' ', '_'));
        if (id != null) {
            Item item = BuiltInRegistries.ITEM.getValue(id);
            if (item != Items.AIR) return item;
        }
        return Talk.itemNamed(n);
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static int num(JsonObject o, String key, int fallback) {
        JsonElement e = o.get(key);
        try {
            return e != null && e.isJsonPrimitive() ? (int) Math.round(e.getAsDouble()) : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    // ---- where things stand ----------------------------------------------------------------------

    /** The state of the world as Steve knows it, in plain lines. */
    static String state(Talk.Ctx c) {
        ServerLevel level = c.level;
        SteveMemory m = c.memory;
        OriginalSteve steve = c.steve;
        ServerPlayer player = c.player;
        List<String> out = new ArrayList<>();
        long time = level.getOverworldClockTime();
        long tod = time % 24000L;
        String part = tod < 1000 ? "early morning" : tod < 6000 ? "morning" : tod < 9000 ? "afternoon" : tod < 12000 ? "late afternoon"
                : tod < 13500 ? "dusk, getting dark" : tod < 22500 ? "night" : "just before dawn";
        out.add("Day " + (time / 24000L + 1) + ", " + part + (level.isThundering() ? ", a thunderstorm" : level.isRaining() ? ", raining" : "") + ".");
        String biome = level.getBiome(player.blockPosition()).unwrapKey().map(k -> k.identifier().getPath().replace('_', ' ')).orElse("somewhere");
        boolean under = !level.canSeeSky(player.blockPosition().above()) && player.getY() < level.getSeaLevel() - 4;
        out.add("Place: " + biome + (under ? ", underground (y " + player.getBlockY() + ")" : "") + ". You are " + Math.round(steve.distanceTo(player))
                + " blocks from them.");
        out.add("The game itself: " + dev.leftbehind.talk.Today.facts(c) + ".");
        int act = m.act();
        out.add("Story: " + Progress.actName(act) + ". " + StoryLog.actMeaning(act));
        List<String> recent = StoryLog.recent(level.getServer(), 4);
        if (!recent.isEmpty()) out.add("Lately: " + String.join(" ", recent));
        out.add("Story facts: breaches " + m.breaches + ", lost nights " + m.counter("lost_nights") + ", memories back " + m.count("mem_")
                + (m.flag("ghost_seen") ? ", Rana's ghost has been seen (you may talk about Rana)" : ", Rana not yet (only a strange feeling about roses)") + ".");
        Herobrine h = StoryDirector.activeHerobrine();
        if (h != null && h.distanceToSqr(steve) < 64 * 64) out.add("HE is close right now. You can feel him.");
        out.add("You: health " + Math.round(steve.getHealth()) + "/" + Math.round(steve.getMaxHealth()) + ", sanity " + Math.round(m.sanity)
                + "/100 (" + m.sanityStage().title + "), mood " + m.mood().name().toLowerCase(Locale.ROOT) + ".");
        String orders = player.getUUID().equals(steve.followingId()) ? "following them" : steve.isStaying() ? "staying where they told you"
                : "on your own";
        String doing = steve.work().goals().doingLine();
        String job = steve.work().jobName();
        out.add("Right now: " + orders + (job != null ? ", busy with: " + job : ", not busy") + (doing != null ? " (" + doing + ")" : "") + ".");
        var goal = steve.work().goals().goal();
        if (goal != null) out.add("Your own goal: " + goal.what + ".");
        out.add("Wearing and tools: " + steve.work().goals().gear() + ". Pockets: " + (steve.work().isEmpty() ? "empty" : steve.work().describe()) + ".");
        Relationship r = c.rel;
        out.add("This player: trust " + Math.round(r.trust) + "/100, anger " + Math.round(r.anger) + " (" + r.stage().name().toLowerCase(Locale.ROOT)
                + ")" + (r.notes.isEmpty() ? "" : ", what you know about them: " + r.notes) + ".");
        int hostile = 0;
        int animals = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, steve.getBoundingBox().inflate(16))) {
            if (mob instanceof Enemy) hostile++;
            else if (mob instanceof Animal) animals++;
        }
        if (hostile > 0 || animals > 0) out.add("Around you: " + hostile + " monsters, " + animals + " animals.");
        var home = StoryDirector.homeOf(player, level);
        if (home != null) out.add("Their home (bed) is " + Math.round(Math.sqrt(home.distSqr(player.blockPosition()))) + " blocks away.");
        if (m.flag("steve_home")) {
            out.add("You built your own house near theirs, because you wanted somewhere to come back to after losing everything. You sleep there when they're home at night.");
            var center = dev.leftbehind.entity.SteveHome.center(m);
            if (center != null) out.add("Your house is " + Math.round(Math.sqrt(center.distSqr(player.blockPosition()))) + " blocks " + dev.leftbehind.entity.SteveHome.direction(player.blockPosition(), center) + " of them.");
        } else if (m.flag("home_site")) {
            out.add("You started building your own house near theirs and haven't finished it yet.");
        }
        if (steve.work().goals().tripProposed()) out.add("You just told them you're about to go on a mining trip and asked if they want to come or would rather you didn't.");
        String after = dev.leftbehind.dream.Aftermath.aiContext(level.getServer());
        if (after != null) out.add(after);
        String asked = Talk.pendingQuestion(c);
        if (asked != null) out.add("You just asked them: \"" + asked + "\"");
        return String.join("\n", out);
    }

    private SteveAi() {}
}
