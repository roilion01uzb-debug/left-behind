package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * The eight crossings. Each one goes a little deeper, and each has one thing to find. They don't run on a timer:
 * a crossing that didn't get there is simply tried again next time, and a crossing whose goal is already reached is
 * an open one, to explore. Act II holds the first two, Act III the next five (with the Last House and the false
 * awakening), and Act IV the last.
 */
public final class Chapters {
    public enum Chapter {
        HOME("I", "Home", "Find the House of Four.", "Steve's friends existed."),
        PROMISE("II", "The Promise", "Find Rana, in her garden.", "Steve didn't leave them on purpose."),
        ROAD("III", "The Unfinished Road", "Find Black Steve, at his bridge.", "Splitting up was part of a way out."),
        WATCHER("IV", "The Watcher", "Find Beast Boy, at the lookout.", "Herobrine was watching Steve before any of it."),
        MAP("V", "The Map", "Meet the Cartographer, in the Hall of Maps.", "The World That Left Behind is a real place."),
        NO_MORNING("VI", "No Morning", "Go into Hell, past where the morning stops, and find what is waiting there.",
                "The two worlds are coming apart, and ours is being copied in."),
        FALSE_HOME("VII", "The False Home", "Come back out through the walls. Make sure you really came back.",
                "He can make our home. He's been watching it."),
        LAST("VIII", "The Last Crossing", "Go to the middle, where the walls meet.", "The end of it, one way or another."),
        /** Every crossing has been made. */
        DONE("", "", "", "");

        public final String numeral;
        public final String title;
        public final String goal;
        public final String discovery;

        Chapter(String numeral, String title, String goal, String discovery) {
            this.numeral = numeral;
            this.title = title;
            this.goal = goal;
            this.discovery = discovery;
        }
    }

    private Chapters() {}

    /** The crossing the story is waiting for: the first one whose goal hasn't been reached. */
    public static Chapter current(MinecraftServer server) {
        for (Chapter c : Chapter.values()) if (c != Chapter.DONE && !done(server, c)) return c;
        return Chapter.DONE;
    }

    public static boolean done(MinecraftServer server, Chapter c) {
        SteveMemory memory = SteveMemory.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        Expedition ex = Expedition.get(server);
        return switch (c) {
            case HOME -> memory.flag("first_crossing_done") || ex.found.contains("house");
            case PROMISE -> ledger.settled(Witnesses.Who.RANA);
            case ROAD -> ledger.settled(Witnesses.Who.BLACK_STEVE);
            case WATCHER -> ledger.settled(Witnesses.Who.BEAST_BOY);
            case MAP -> ledger.settled(Witnesses.Who.CARTOGRAPHER);
            case NO_MORNING -> memory.flag("last_house_found");
            case FALSE_HOME -> memory.flag("false_home_done");
            case LAST -> memory.flag("middle_done");
            case DONE -> current(server) == Chapter.DONE;
        };
    }

    // ---- arriving -----------------------------------------------------------------------------------

    /** A crossing has started (after the first): which one it is, shown as the players wake up in the house. */
    static void arrive(MinecraftServer server, Expedition ex, @Nullable OriginalSteve steve, List<ServerPlayer> inside) {
        Chapter c = current(server);
        SteveMemory memory = SteveMemory.get(server);
        boolean again = memory.counter("chapter_seen") == c.ordinal() + 1;
        memory.setCounter("chapter_seen", c.ordinal() + 1);
        if (c == Chapter.DONE || c == Chapter.HOME) return;
        for (ServerPlayer p : inside) {
            Fx.title(p, Component.literal("CROSSING " + c.numeral).withStyle(ChatFormatting.GRAY),
                    Component.literal(c.title).withStyle(ChatFormatting.WHITE, ChatFormatting.ITALIC), 20, 70, 25);
            p.sendSystemMessage(Component.literal("Crossing " + c.numeral + ": " + c.title).withStyle(ChatFormatting.GOLD)
                    .append(Component.literal("  " + c.goal).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
        }
        LeftBehind.LOGGER.info("Crossing #{} is chapter {} ({}){}", ex.crossings, c.numeral, c.title, again ? ", again" : "");
        if (c == Chapter.NO_MORNING) {
            ServerLevel dream = DreamWorld.level(server);
            if (dream != null) LastHouse.buildInHell(server, dream);
        }
        if (steve == null || again) return;
        switch (c) {
            case PROMISE -> SteveVoice.steve(steve, "Can you smell that? Roses. ...she's here. I know she's here.");
            case ROAD -> SteveVoice.steve(steve, "Listen. Hammering, far away. Someone in here is still building.");
            case WATCHER -> SteveVoice.steve(steve, "Someone's watching us from up high. Not him. Someone small.");
            case MAP -> SteveVoice.steve(steve, "There's a light on in the hall. Nobody ever left a light on in the hall.");
            case NO_MORNING -> SteveVoice.steve(steve, "Something's wrong over in Hell. It feels like home over there. That can't be right.");
            case FALSE_HOME -> SteveVoice.steve(steve, "It's quiet. He's not watching us. He's busy with something else.");
            case LAST -> SteveVoice.steve(steve, "This is the last time. I can feel it. Everything in here is leaning towards the middle.");
            default -> { }
        }
    }

    /** Where the Faded Compass points when nothing more urgent is going on: the goal of this crossing. */
    static @Nullable BlockPos target(MinecraftServer server) {
        return switch (current(server)) {
            case PROMISE -> DreamPlaces.GARDEN.center();
            case ROAD -> DreamPlaces.BRIDGE.center();
            case WATCHER -> DreamPlaces.LOOKOUT.center();
            case MAP -> DreamPlaces.HALL.center();
            case NO_MORNING -> LastHouse.hellCenter(server);
            case LAST -> Finale.MIDDLE;
            default -> null;
        };
    }

    // ---- once a second in the dream ------------------------------------------------------------------

    static void second(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        SteveMemory memory = SteveMemory.get(server);
        BlockPos house = LastHouse.hellCenter(server);
        if (house != null && !memory.flag("last_house_found")) {
            for (ServerPlayer p : inside) {
                if (p.blockPosition().distSqr(house) > 9 * 9) continue;
                foundLastHouse(server, steve, inside, p);
                break;
            }
        }
    }

    private static void foundLastHouse(MinecraftServer server, @Nullable OriginalSteve steve, List<ServerPlayer> inside, ServerPlayer finder) {
        SteveMemory memory = SteveMemory.get(server);
        memory.setFlag("last_house_found");
        Expedition.get(server).find("last_house");
        for (ServerPlayer p : inside) {
            Fx.title(p, Component.literal("THE LAST HOUSE").withStyle(ChatFormatting.DARK_RED),
                    Component.literal("Nobody remembers building it.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 20, 80, 30);
            Fx.staticFlash(p, 10);
        }
        Journal.unlock(server, "note_last_house");
        Progress.grantAll(server, "last_house");
        StoryLog.beat(server, finder, "last_house");
        if (steve != null) {
            SteveVoice.steve(steve, "That's yours. That's where you sleep. ...why is it here? Why is it in HERE?");
            SteveVoice.steve(steve, "He isn't only keeping what I lost. He's keeping what we have now. He's getting it ready.");
        }
        LeftBehind.LOGGER.info("{} found the Last House", finder.getName().getString());
    }

    // ---- the acts ---------------------------------------------------------------------------------

    /** The story moves on from the crossings: Rana's crossing ends Act II, the false awakening ends Act III. */
    public static void checkActs(MinecraftServer server, SteveMemory memory) {
        int act = memory.act();
        if (act == 2 && done(server, Chapter.PROMISE) && Expedition.get(server).crossings >= 2 && !Expedition.get(server).active) {
            Progress.setAct(server, memory, 3, true);
        } else if (act == 3 && done(server, Chapter.FALSE_HOME) && !Expedition.get(server).active
                && server.overworld().getGameTime() - memory.counter("false_home_end") > 600) {
            Progress.setAct(server, memory, 4, true);
        }
    }

    // ---- the journal --------------------------------------------------------------------------------

    /** The crossings so far, for "Where things stand". */
    public static List<Component> lines(MinecraftServer server) {
        List<Component> out = new ArrayList<>();
        SteveMemory memory = SteveMemory.get(server);
        if (memory.act() < 2 && !memory.flag("crossed")) return out;
        Chapter now = current(server);
        out.add(Component.literal("The crossings").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        for (Chapter c : Chapter.values()) {
            if (c == Chapter.DONE) continue;
            if (c.ordinal() > now.ordinal()) {
                out.add(Component.literal("[ ] " + c.numeral + ". ...").withStyle(ChatFormatting.DARK_GRAY));
                continue;
            }
            boolean done = c != now;
            out.add(Component.literal((done ? "[x] " : "[>] ") + c.numeral + ". " + c.title + (done ? ": " + c.discovery : ": " + c.goal))
                    .withStyle(done ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        }
        return out;
    }

    /** For the command: marks every crossing before this one as done, so it's the next. */
    public static void skipTo(MinecraftServer server, Chapter target) {
        SteveMemory memory = SteveMemory.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        Expedition ex = Expedition.get(server);
        int k = 1;
        for (Chapter c : Chapter.values()) {
            if (c.ordinal() >= target.ordinal() || c == Chapter.DONE) break;
            switch (c) {
                case HOME -> {
                    memory.setFlag("first_crossing_done");
                    ex.find("house");
                }
                case PROMISE -> ledger.set(Witnesses.Who.RANA, LoreLedger.FREED, ++k);
                case ROAD -> ledger.set(Witnesses.Who.BLACK_STEVE, LoreLedger.FREED, ++k);
                case WATCHER -> ledger.set(Witnesses.Who.BEAST_BOY, LoreLedger.FREED, ++k);
                case MAP -> {
                    ledger.set(Witnesses.Who.CARTOGRAPHER, LoreLedger.FREED, ++k);
                    ledger.placeSteveStrip();
                }
                case NO_MORNING -> memory.setFlag("last_house_found");
                case FALSE_HOME -> memory.setFlag("false_home_done");
                default -> { }
            }
        }
        ex.crossings = Math.max(ex.crossings, target.ordinal());
        ex.setDirty();
        memory.setFlag("crossed");
        memory.setDirty();
    }
}
