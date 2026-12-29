package dev.leftbehind.story;

import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import org.jspecify.annotations.Nullable;

/**
 * How much Herobrine has noticed you, from 0 to 100. It is saved, it moves slowly, and everything he does hangs off it:
 * while it's low the world leaves you alone, as it climbs the haunting starts and comes closer, and when it is full he
 * comes himself. It climbs because of things you do (out alone at night, underground in the dark, looking at him) and
 * falls because of things you do (staying with Steve, keeping a light, facing what follows you). The journal's first
 * page shows it, with the reason and what helps. ({@link Sense} is the quick one: how aware he is of you right now,
 * while he's standing there.)
 */
public final class Notice {
    // not spoken: read in the journal

    public enum Level {
        NONE(0, "He hasn't noticed you.", "Stay near Steve at night and keep a light on."),
        LISTENING(20, "He can hear you.", "Stay near Steve or in the light. He'll lose interest."),
        FOLLOWING(45, "He's following you.", "Face what follows you. Don't follow voices."),
        CLOSE(70, "He's close.", "Get to Steve, or shut yourself in with a light."),
        COMING(100, "He's coming for you.", "Hide and keep still, or get to Steve.");

        public final int from;
        public final String says;
        public final String helps;

        Level(int from, String says, String helps) {
            this.from = from;
            this.says = says;
            this.helps = helps;
        }
    }

    /** What drew his attention: the biggest recent one is the reason the journal gives. */
    public enum Why {
        ALONE("You were out at night without Steve."),
        OUTSIDE("You were outside after dark."),
        DARK("You were underground without a light."),
        LOOKED("You looked at him for too long."),
        HIT("You hit him."),
        NAMED("You said his name."),
        BOX("You opened his box."),
        COUNTED("You stood inside his pillars."),
        READ("You read one of the torn pages."),
        IGNORED("Something followed you, and you let it."),
        FOLLOWED("You followed something that wasn't Steve."),
        HOUSE("Something opened your door, and you left it open.");

        public final String says;

        Why(String says) {
            this.says = says;
        }
    }

    // spoken again

    /** Hundredths of a point still to be written down, so slow changes aren't lost. */
    private static final Map<UUID, Float> PART = new HashMap<>();
    /** Players he is on his way to: the world goes quiet first. */
    private static final Map<UUID, Long> COMING_AT = new HashMap<>();
    /** The step each player was on last, so Steve can tell them when it changes. */
    private static final Map<UUID, Level> LAST = new HashMap<>();
    /** Things that only count once a day. */
    private static final Set<String> TODAY = new HashSet<>();
    private static long today = -1;

    private Notice() {}

    static void resetTransient() {
        PART.clear();
        COMING_AT.clear();
        LAST.clear();
        TODAY.clear();
        today = -1;
    }

    // ---- reading it -----------------------------------------------------------------------------

    public static float get(ServerPlayer player) {
        return relationship(player).mark("notice") / 100f;
    }

    public static Level level(ServerPlayer player) {
        float now = get(player);
        Level out = Level.NONE;
        for (Level l : Level.values()) if (now >= l.from) out = l;
        return out;
    }

    /** Why it's as high as it is, or null when it's low. */
    public static @Nullable Why why(ServerPlayer player) {
        Relationship r = relationship(player);
        int n = (int) r.mark("notice_why");
        // After a day and a half it isn't about that any more.
        if (player.level().getGameTime() - r.mark("notice_why_at") > 36000L) return null;
        return n <= 0 || n > Why.values().length || level(player) == Level.NONE ? null : Why.values()[n - 1];
    }

    private static Relationship relationship(ServerPlayer player) {
        return SteveMemory.get(player.level().getServer()).relationship(player.getUUID());
    }

    // ---- changing it ----------------------------------------------------------------------------

    /** You did something he noticed. */
    public static void raise(ServerPlayer player, float amount, @Nullable Why why) {
        if (why == null) {
            change(player, amount);
            return;
        }
        Relationship r = relationship(player);
        long now = player.level().getGameTime();
        // The reason is the biggest thing lately, not just the last: small ones don't replace a big one for ten minutes.
        long size = Math.round(amount * 100);
        if (size >= r.mark("notice_why_size") || now - r.mark("notice_why_at") > 20 * 60 * 10) {
            r.setMark("notice_why", why.ordinal() + 1);
            r.setMark("notice_why_size", size);
            r.setMark("notice_why_at", now);
        }
        change(player, amount);
    }

    /** The same, but only the first time each day: reading, saying his name. */
    public static void raiseDaily(ServerPlayer player, float amount, Why why) {
        if (TODAY.add(player.getUUID() + why.name())) raise(player, amount, why);
    }

    public static void lower(ServerPlayer player, float amount) {
        change(player, -amount);
    }

    public static void set(ServerPlayer player, float value) {
        PART.remove(player.getUUID());
        relationship(player).setMark("notice", Math.round(Mth.clamp(value, floor(player), 100f) * 100));
        SteveMemory.get(player.level().getServer()).setDirty();
    }

    private static void change(ServerPlayer player, float amount) {
        float exact = get(player) * 100 + PART.getOrDefault(player.getUUID(), 0f) + amount * 100;
        // Never under what the story has already told him, but don't jump up to it either.
        float floor = Math.min(floor(player), cap(player)) * 100;
        if (amount < 0) exact = Math.max(exact, Math.min(floor, get(player) * 100));
        exact = Mth.clamp(exact, 0f, cap(player) * 100);
        long whole = (long) exact;
        PART.put(player.getUUID(), exact - whole);
        relationship(player).setMark("notice", whole);
        SteveMemory.get(player.level().getServer()).setDirty();
    }

    /** From Act II he always listens a little: Steve has started to remember, and you're the one he remembers it with. */
    private static float floor(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        if (memory.flag("herobrine_gone")) return 0f;
        return switch (memory.act()) {
            case 0, 1 -> 0f;
            case 2 -> 22f;
            case 3 -> 30f;
            default -> 40f;
        };
    }

    /** Early in the story he can only get so interested. Nothing at all happens on the first day. */
    private static float cap(ServerPlayer player) {
        var server = player.level().getServer();
        SteveMemory memory = SteveMemory.get(server);
        if (memory.flag("herobrine_gone")) return 0f;
        if (server.overworld().getOverworldClockTime() < 24000L) return Level.LISTENING.from - 1;
        return memory.act() <= 1 ? Level.CLOSE.from - 1 : 100f;
    }

    // ---- once a second --------------------------------------------------------------------------

    static void second(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve) {
        long day = level.getOverworldClockTime() / 24000L;
        if (day != today) {
            today = day;
            TODAY.clear();
        }
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive() || StoryDirector.isHunted(player)) continue;
            float least = Math.min(floor(player), cap(player));
            if (get(player) < least) raise(player, 0.05f, null);
            drift(level, memory, player, steve);
            told(player, steve);
            consider(level, memory, player);
        }
    }

    /**
     * What you're doing right now, a little at a time. A whole night outside on your own is about 45, the same night
     * with Steve beside you about 20, and a night with him in a lit room takes about 20 away. A day in the sun takes
     * about 10.
     */
    private static void drift(ServerLevel level, SteveMemory memory, ServerPlayer player, @Nullable OriginalSteve steve) {
        if (player.isSleeping()) return;
        boolean withSteve = steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 20 * 20;
        boolean open = level.canSeeSky(player.blockPosition().above());
        boolean night = level.isDarkOutside();
        boolean under = !open && player.getY() < 55;
        boolean lit = level.getBrightness(LightLayer.BLOCK, player.blockPosition()) >= (under ? 5 : 9);
        float pace = switch (memory.act()) {
            case 0, 1 -> 0.8f;
            case 2 -> 1f;
            case 3 -> 1.1f;
            default -> 1.25f;
        };
        if (under) raise(player, (lit ? 0.015f : withSteve ? 0.045f : 0.09f) * pace, lit ? null : Why.DARK);
        else if (night && !lit) raise(player, (withSteve ? 0.05f : 0.11f) * pace, withSteve ? Why.OUTSIDE : Why.ALONE);
        else if (night && withSteve) lower(player, 0.05f);
        else if (!night && open) lower(player, withSteve ? 0.02f : 0.015f);
    }

    /** Steve notices before you do. When it goes up a step and he's with you, he says so. */
    private static void told(ServerPlayer player, @Nullable OriginalSteve steve) {
        Level now = level(player);
        Level before = LAST.put(player.getUUID(), now);
        if (before == null || now.ordinal() <= before.ordinal()) return;
        if (steve == null || steve.inEpisode() || steve.distanceToSqr(player) > 20 * 20) {
            // Nobody there to tell you. Then you feel it yourself.
            if (now == Level.FOLLOWING || now == Level.CLOSE) words(player, now.says + " " + now.helps);
            return;
        }
        switch (now) {
            case LISTENING -> Reactions.tell(steve, "notice_listening", 1200, "He can hear you now. Don't ask me how I know. Stay close tonight.",
                    "Talk quieter. He's listening. Not to me this time.", "Something turned its head just now. A long way off. Put a torch down.");
            case FOLLOWING -> Reactions.tell(steve, "notice_following", 1200, "He's following you. You, not me. If you hear steps, turn around.",
                    "You've got somebody behind you. Not right now. But lately.", "Don't go out alone for a while, okay? He's keeping up with you.");
            case CLOSE -> Reactions.tell(steve, "notice_close", 1200, "He's close. I can feel it in my teeth. Get inside, somewhere bright.",
                    "He's nearly here. Shut the door. Stay where I can see you.", "This is how it was right before he came for me. Stay with me tonight.");
            default -> { }
        }
    }

    /** Above the things in your hands, small. */
    private static void words(ServerPlayer player, String text) {
        player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(text).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    /** A night's sleep with Steve nearby puts a lot of ground between you and him. Alone, less. */
    static void slept(ServerPlayer player) {
        OriginalSteve steve = StoryDirector.findSteve(player.level().getServer().overworld());
        lower(player, steve != null && steve.distanceToSqr(player) < 32 * 32 ? 18f : 6f);
    }

    // ---- when it's full -------------------------------------------------------------------------

    /** Full: everything goes quiet, and five seconds later he is there. */
    private static void consider(ServerLevel level, SteveMemory memory, ServerPlayer player) {
        long time = level.getGameTime();
        Long at = COMING_AT.get(player.getUUID());
        if (at == null) {
            if (get(player) < 100f || busy(level, memory, player)) return;
            COMING_AT.put(player.getUUID(), time + 100);
            Haunt.hush(player, 110);
            OriginalSteve steve = StoryDirector.findSteve(level);
            if (steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 24 * 24) {
                Reactions.warn(steve, "hush_full", 300, "It's quiet. He's coming. He's coming right now.", "No birds. Get behind me. Now.");
            } else {
                words(player, Level.COMING.says + " " + Level.COMING.helps);
            }
            return;
        }
        if (time < at) return;
        COMING_AT.remove(player.getUUID());
        if (busy(level, memory, player)) return;
        come(level, memory, player);
    }

    private static boolean busy(ServerLevel level, SteveMemory memory, ServerPlayer player) {
        Herobrine there = StoryDirector.activeHerobrine();
        return memory.mood().inEpisode() || Order.live(level) || Scenes.busy() || Haunt.running() || Tunnels.active(player) || there != null && !there.gone()
                || player.isSleeping() || dev.leftbehind.dream.Crossing.preparing();
    }

    /** He comes himself. Late enough in the story that's a hunt; before that, he only shows you what he is. */
    public static boolean come(ServerLevel level, SteveMemory memory, ServerPlayer player) {
        Herobrine herobrine = StoryDirector.herobrineNear(level, player, 14, 30);
        if (herobrine == null) return false;
        if (memory.act() >= 3 && StoryDirector.huntAllowed(level)) {
            set(player, 60f);
            herobrine.startHunt(level, player);
        } else {
            set(player, 40f);
            herobrine.warn(level, player);
        }
        dev.leftbehind.LeftBehind.LOGGER.info("Notice: full for {}, he comes ({})", player.getName().getString(),
                herobrine.isHunting() ? "hunt" : "warning");
        return true;
    }

    /** A hunt is over. You got away, or you didn't: either way he's had what he wanted for now. */
    public static void huntOver(ServerPlayer player, boolean escaped) {
        set(player, escaped ? 30f : 10f);
        if (escaped) SteveMemory.get(player.level().getServer()).setCounter("escaped_" + player.getUUID(), player.level().getGameTime());
    }

    /** For the command and the tests. */
    public static String describe(ServerPlayer player) {
        Why why = why(player);
        return Math.round(get(player)) + " " + level(player) + (why == null ? "" : " because " + why);
    }
}
