package dev.leftbehind.today;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveMining;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Reactions;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import org.jspecify.annotations.Nullable;

/**
 * The light. Steve grew up in a world where it came from every side at once, so he sees it when a player turns shaders on or
 * off, and he knows Hollowlight by name. While they're on he looks at things he never saw before: puddles, shadows, how far a
 * torch really reaches.
 */
public final class Shaders {
    private Shaders() {}

    private static final class State {
        boolean iris;
        boolean on;
        String pack = "";
        /** What he still wants to say about the last change. */
        @Nullable String pending;
        long pendingUntil;
    }

    private static final Map<UUID, State> PLAYERS = new HashMap<>();

    public static void reset() {
        PLAYERS.clear();
    }

    public static void receive(ServerPlayer player, ShaderPayload payload) {
        State before = PLAYERS.get(player.getUUID());
        State s = new State();
        s.iris = payload.iris();
        s.on = payload.on();
        s.pack = payload.pack();
        PLAYERS.put(player.getUUID(), s);
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        long now = player.level().getGameTime();
        String say = null;
        if (before == null) {
            // You just came in. The first time ever, he says something about it; after that he's used to it.
            if (s.on && !memory.flag(hollow(s.pack) ? "light_hollow" : "light_on")) say = hollow(s.pack) ? "hollow_first" : "on_first";
            s.pendingUntil = now + 20 * 300;
        } else {
            if (s.on && !before.on) {
                if (hollow(s.pack)) say = memory.flag("light_hollow") ? "hollow_on" : "hollow_first";
                else say = memory.flag("light_on") ? "on" : "on_first";
            } else if (!s.on && before.on) {
                say = hollow(before.pack) && memory.flag("light_off") ? "hollow_off" : memory.flag("light_off") ? "off" : "off_first";
            } else if (s.on && !s.pack.equals(before.pack)) {
                say = hollow(s.pack) ? memory.flag("light_hollow") ? "hollow_on" : "hollow_first" : "changed";
            } else if (before.pending != null) {
                say = before.pending;
            }
            s.pendingUntil = now + 20 * 40;
        }
        s.pending = say;
    }

    /** True for Hollowlight, the pack made to go with this mod, whatever version it is. */
    static boolean hollow(String pack) {
        return pack.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "").contains("hollowlight");
    }

    public static boolean on(ServerPlayer player) {
        State s = PLAYERS.get(player.getUUID());
        return s != null && s.on;
    }

    public static boolean hollowOn(ServerPlayer player) {
        State s = PLAYERS.get(player.getUUID());
        return s != null && s.on && hollow(s.pack);
    }

    /** Iris is there, so there are shaders to turn on. */
    public static boolean possible(ServerPlayer player) {
        State s = PLAYERS.get(player.getUUID());
        return s != null && s.iris;
    }

    /** The pack that's on, without its version and file ending: "Hollowlight". Empty when none is. */
    public static String pack(ServerPlayer player) {
        State s = PLAYERS.get(player.getUUID());
        if (s == null || !s.on) return "";
        return s.pack.replaceAll("(?i)\\.zip$", "").replaceAll("(?i)[ _+-]+[a-z]?\\d+(\\.\\d+)*.*$", "").replace('_', ' ').strip();
    }

    /** What he'd say when you ask him about the light. */
    public static String answer(ServerPlayer player, SteveMemory memory, boolean aboutHollowlight) {
        if (hollowOn(player) || aboutHollowlight && memory.flag("light_hollow")) return "shaders.ask_hollow";
        if (on(player)) return "shaders.ask_on";
        return possible(player) ? "shaders.ask_off" : "shaders.ask_none";
    }

    /** Once a second. */
    public static void second(ServerLevel level, OriginalSteve steve, SteveMemory memory) {
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            State s = PLAYERS.get(player.getUUID());
            if (s == null || player.isSpectator() || player.distanceToSqr(steve) > 16 * 16) continue;
            if (s.pending != null) {
                if (now > s.pendingUntil) s.pending = null;
                else if (say(steve, s.pending, 45)) {
                    if (s.on) memory.setFlag("light_on");
                    if (s.on && hollow(s.pack)) memory.setFlag("light_hollow");
                    if (!s.on) memory.setFlag("light_off");
                    s.pending = null;
                    memory.setCounter("cd_light_look", now + 20 * 120);
                    return;
                }
                continue;
            }
            if (s.on && now >= memory.counter("cd_light_look") && level.getRandom().nextInt(12) == 0) {
                String look = look(level, player, s);
                if (look != null && Reactions.remark(steve, "light_" + look, 1500, TodayBook.get().pool("shaders." + look).toArray(new String[0]))) memory.setCounter("cd_light_look", now + 20 * 1500);
            }
        }
    }

    /** You just changed the light of the whole world: that's worth a word soon, or none at all. */
    private static boolean say(OriginalSteve steve, String key, int cooldownSeconds) {
        List<String> lines = TodayBook.get().pool("shaders." + key);
        return !lines.isEmpty() && Reactions.story(steve, "light_" + key, cooldownSeconds, lines.toArray(new String[0]));
    }

    /** What there is to see in this light, right here, right now. */
    private static @Nullable String look(ServerLevel level, ServerPlayer player, State s) {
        BlockPos at = player.blockPosition();
        long time = level.getOverworldClockTime() % 24000L;
        boolean sky = level.canSeeSky(at.above());
        boolean wet = level.isRainingAt(at.above());
        if (!sky && at.getY() < level.getSeaLevel() - 8 && level.getMaxLocalRawBrightness(at) < 9) {
            if (hollow(s.pack) && nearOre(level, at)) return "ores";
            return "cave";
        }
        if (wet) return "rain";
        if (!sky && !level.getBiome(at).is(BiomeTags.IS_FOREST)) return null;
        if (level.isRaining()) return null;
        if (time > 11600 && time < 12900) return "sunset";
        if (time > 14000 && time < 22000) return hollow(s.pack) && sky && level.getRandom().nextBoolean() ? "moon" : "night";
        if (time > 11600) return null;
        if (player.isInWater() || nearWater(level, at)) return "water";
        return level.getBiome(at).is(BiomeTags.IS_FOREST) ? "forest" : null;
    }

    private static boolean nearOre(ServerLevel level, BlockPos at) {
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-5, -3, -5), at.offset(5, 4, 5))) if (SteveMining.isOre(level.getBlockState(p))) return true;
        return false;
    }

    private static boolean nearWater(ServerLevel level, BlockPos at) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(4, 0, 4))) if (level.getFluidState(p).is(FluidTags.WATER) && ++n > 12) return true;
        return false;
    }
}
