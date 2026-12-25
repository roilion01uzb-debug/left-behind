package dev.leftbehind.story;

import dev.leftbehind.dream.Aftermath;
import dev.leftbehind.dream.Crossing;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveHome;
import dev.leftbehind.entity.SteveMining;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Mood;
import dev.leftbehind.memory.SteveMemory;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Where Steve is and what he's doing, in one plain sentence. You are told when he goes off on his own, when he's hurt
 * and when he's on his way back, and you can ask at any distance: the "Where is Steve?" key, "/steve where", or typing
 * "Steve, where are you?". "Steve, come here" works from anywhere too.
 */
public final class Whereabouts {
    /** key: what kind of thing he's doing (a new kind is worth a notice). text: the sentence. */
    public record Status(String key, String text) {}

    private static final class Told {
        String key = "with";
        long at = -100000;
    }

    private static final Map<UUID, Told> TOLD = new HashMap<>();

    private static final Pattern WHERE = Pattern.compile(" (where are you|where r u|where did you go|where you at|where have you gone|are you there|are you okay|you there|can you hear me) ");
    private static final Pattern COME = Pattern.compile(" (come here|come back|come to me|come over|get over here|get back here|come on|follow me|i need you|help|help me|come) ");

    private Whereabouts() {}

    public static void reset() {
        TOLD.clear();
    }

    // ---- the sentence -------------------------------------------------------------------------

    public static Status of(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        SteveMemory memory = SteveMemory.get(server);
        if (memory.flag("steve_gone")) return new Status("gone", "Steve is gone.");
        if (Crossing.steveAway(server) && !Crossing.dreaming(player.level())) return new Status("asleep", "Steve is asleep. He's still in the other world.");
        ServerLevel level = Crossing.dreaming(player.level()) ? player.level() : server.overworld();
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (memory.steveDead && steve == null) return new Status("dead", "Steve died. He'll be back in the morning.");
        if (memory.steveId == null) return new Status("early", "There's nobody else here. Not yet.");
        if (player.level() != level) return new Status("other", "Steve is waiting in the overworld. He won't go through the portal.");
        if (steve == null) return new Status("lost", "Steve is out of sight. He's looking for you.");
        String at = at(player, steve);
        if (steve.down()) return new Status("down", "Steve is badly hurt, " + at + ". Go to him.");
        Mood mood = memory.mood();
        if (mood == Mood.RAMPAGE) return new Status("rampage", "Steve isn't himself tonight. He's " + at + ".");
        if (mood == Mood.FLEEING || mood == Mood.TRAUMA) return new Status("ran", "Steve ran from something. He's " + at + ". Go slowly.");
        if (Aftermath.withdrawn()) return new Status("alone", "Steve wants to be alone for a while. He's " + at + ".");
        if (memory.anger(player.getUUID()).atLeast(AngerStage.RESENTMENT)) return new Status("angry", "Steve is angry with you. He's " + at + ".");
        if (steve.seeking()) return new Status("coming", "Steve is on his way to you. He's " + at + ".");
        SteveMining trip = steve.work().goals().trip();
        if (trip != null && !trip.finished()) return new Status("trip", "Steve is digging for " + trip.what() + ", " + at + ".");
        if (steve.atHome()) return new Status("home", "Steve went home for the night. He's " + at + ".");
        if (steve.isStaying()) return new Status("stay", "Steve is waiting where you told him to, " + at + ".");
        if (steve.work().chores().build().building()) {
            boolean own = "home".equals(steve.work().chores().build().kind());
            return new Status("build", "Steve is building " + (own ? "his house" : "something for you") + ", " + at + ".");
        }
        if (SteveHome.built(memory) && SteveHome.inside(memory, steve.position())) return new Status("house", "Steve is in his house, " + at + ".");
        return new Status("with", steve.distanceToSqr(player) < 6 * 6 ? "Steve is right here." : "Steve is " + at + ".");
    }

    /** "40 blocks north, far below you". */
    public static String at(ServerPlayer player, OriginalSteve steve) {
        double dx = steve.getX() - player.getX();
        double dz = steve.getZ() - player.getZ();
        double dy = steve.getY() - player.getY();
        int flat = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        String height = dy < -40 ? "far below you" : dy < -8 ? "below you" : dy > 40 ? "far above you" : dy > 8 ? "above you" : "";
        if (flat < 5) return height.isEmpty() ? "right next to you" : "straight " + height.replace(" you", "") + " you";
        return flat + " blocks " + dev.leftbehind.talk.Talk.direction(dx, dz) + (height.isEmpty() ? "" : ", " + height);
    }

    // ---- telling you --------------------------------------------------------------------------

    /** Once a second: he went off, he's hurt, he's coming back. Only when it's news, and you can't just look at him. */
    static void second(ServerLevel level, SteveMemory memory) {
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            Told told = TOLD.computeIfAbsent(player.getUUID(), k -> new Told());
            Status s = of(player);
            OriginalSteve steve = StoryDirector.findSteve(level);
            boolean close = steve != null && steve.distanceToSqr(player) < 16 * 16;
            if (s.key().equals("with") || s.key().equals("early") || s.key().equals("house")) {
                told.key = "with";
                continue;
            }
            if (s.key().equals(told.key) || now - told.at < 160 && !s.key().equals("down")) continue;
            // What you can see for yourself, he doesn't need explaining. Being hurt always is.
            if (close && !s.key().equals("down")) continue;
            if (s.key().equals("lost") && now - told.at < 1200) continue;
            told.key = s.key();
            told.at = now;
            tell(player, s.text());
        }
    }

    static void tell(ServerPlayer player, String text) {
        player.sendOverlayMessage(Component.literal(text).withStyle(ChatFormatting.GRAY));
    }

    // ---- asking -------------------------------------------------------------------------------

    /** You typed something he's too far away to hear in a conversation. True if it was a call he answers anyway. */
    public static boolean called(ServerPlayer player, String text) {
        if (!text.contains(" steve ")) return false;
        if (WHERE.matcher(text).find()) {
            where(player);
            return true;
        }
        if (COME.matcher(text).find()) {
            come(player);
            return true;
        }
        return false;
    }

    /** "Where is Steve?" The answer on screen, and he calls out if he's close enough to hear you. */
    public static Status where(ServerPlayer player) {
        Status s = of(player);
        tell(player, s.text());
        OriginalSteve steve = here(player);
        if (steve != null && answers(player, steve, s) && steve.distanceToSqr(player) > 6 * 6) {
            SteveVoice.shout(steve, steve.getRandom(), "Over here!", "I'm over here!", "Here! This way!");
        }
        return s;
    }

    /** "Steve, come here." From anywhere in the same world: he drops what he's doing and comes. */
    public static boolean come(ServerPlayer player) {
        Status s = of(player);
        OriginalSteve steve = here(player);
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        if (steve == null || !answers(player, steve, s) || Crossing.dreaming(player.level())) {
            // He may only be asleep in an unloaded chunk: then this is the moment he finds you.
            if (s.key().equals("lost")) StoryDirector.hurryBack();
            tell(player, s.text());
            return false;
        }
        StoryDirector.callSteve(player, steve);
        memory.observe("called");
        if (steve.distanceToSqr(player) > 6 * 6) SteveVoice.shout(steve, steve.getRandom(), "Coming!", "I'm coming! Wait there!", "On my way!");
        tell(player, "Steve is on his way to you. He's " + at(player, steve) + ".");
        return true;
    }

    private static @Nullable OriginalSteve here(ServerPlayer player) {
        return player.level().dimension() == Level.OVERWORLD || Crossing.dreaming(player.level()) ? StoryDirector.findSteve(player.level()) : null;
    }

    private static boolean answers(ServerPlayer player, OriginalSteve steve, Status s) {
        return !steve.inEpisode() && !steve.down() && !s.key().equals("alone") && !s.key().equals("angry") && !Scenes.busy();
    }

    /** For the journal: the same sentence, and where his house is. */
    public static java.util.List<String> lines(ServerPlayer player) {
        java.util.List<String> out = new java.util.ArrayList<>();
        out.add(of(player).text());
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        BlockPos home = SteveHome.center(memory);
        if (home != null && SteveHome.built(memory)) out.add("His house is at " + home.getX() + ", " + home.getZ() + ".");
        return out;
    }
}
