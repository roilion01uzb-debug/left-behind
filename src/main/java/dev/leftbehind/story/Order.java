package dev.leftbehind.story;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.Mood;
import dev.leftbehind.memory.SteveMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * One thing at a time. Every place that turns up in the overworld and every big event of the story stands in one line, and
 * the next one only comes when the last one has happened:
 *
 * <ol>
 *   <li><b>Quiet.</b> Some minutes in which nothing big happens. The small things go on: the haunts, the presence, the
 *   steps in the tunnels, Herobrine far off.</li>
 *   <li><b>Coming.</b> Slight signs of what's next ({@link Omens}): a sound, something small on the ground, a word from
 *   Steve.</li>
 *   <li><b>There.</b> It's in the world. A place waits until somebody finds it and what belongs to it has happened; if
 *   nobody does, the signs get plainer, and after a while it's gone from there and stands nearer to you.</li>
 * </ol>
 *
 * While somebody is at the place, the small things keep away too: it has the moment to itself ({@link #live}).
 */
public final class Order {
    private Order() {}

    private enum Type { PLACE, SCENE, NIGHT }

    /** In the order they come. The act and the day (0 is the first) a step waits for. */
    public enum Step {
        PILLARS(1, 1, Structures.Kind.PILLARS),
        HILL(1, 1, Type.SCENE),
        HALLWAY(1, 2, Structures.Kind.HALLWAY),
        LAMPS(1, 3, Structures.Kind.MACHINE),
        TREE(2, 0, Type.PLACE),
        BOX(2, 0, Structures.Kind.BOX),
        NIGHT_1(2, 0, Type.NIGHT),
        SLEEPWALK(2, 0, Type.SCENE),
        HOUSE(2, 0, Type.PLACE),
        NIGHT_2(3, 0, Type.NIGHT),
        PYRAMID(3, 0, Type.PLACE),
        NIGHT_3(3, 0, Type.NIGHT),
        ZERO(3, 0, Type.PLACE),
        PILLAR(4, 0, Type.PLACE);

        final int act;
        final int day;
        final Type type;
        final Structures.@Nullable Kind kind;
        public final String id = name().toLowerCase(java.util.Locale.ROOT);

        Step(int act, int day, Type type) {
            this(act, day, type, null);
        }

        Step(int act, int day, Structures.Kind kind) {
            this(act, day, Type.PLACE, kind);
        }

        Step(int act, int day, Type type, Structures.@Nullable Kind kind) {
            this.act = act;
            this.day = day;
            this.type = type;
            this.kind = kind;
        }

        int night() {
            return ordinal() == NIGHT_1.ordinal() ? 1 : ordinal() == NIGHT_2.ordinal() ? 2 : 3;
        }
    }

    public enum Phase { QUIET, COMING, THERE }

    private static final String NOW = "order_now_";
    private static final String PHASE = "order_phase";
    /** Seconds in this phase. It stands still while something else has the world's attention (a lost night, a hunt). */
    private static final String SECONDS = "order_sec";
    private static final String REST = "order_rest";
    private static final String FOUND = "order_found";
    private static final String MOVES = "order_moves";
    private static final String BREACHES = "order_breaches";

    /** The quiet between two things, in seconds. */
    private static final int LEAST_REST = 360;
    private static final int MOST_REST = 540;
    /** A scene with Steve doesn't need as much room before it as a place does. */
    private static final int SCENE_REST = 150;
    /** How long the signs have before the thing itself comes. */
    static final int SIGNS = 200;
    /** Nobody has found it: it goes and stands nearer. */
    private static final int MOVE_AFTER = 60 * 14;
    /** Somebody found it and left it alone: it finishes without you. */
    private static final int LEAVE_AFTER = 60 * 18;
    private static final int LEAVE_ANYWAY = 60 * 35;

    /** Game time until which the thing going on has the moment to itself. Not saved. */
    private static long stageUntil;

    public static void resetTransient() {
        stageUntil = 0;
    }

    // ---- reading it ------------------------------------------------------------------------------

    /** What it's about right now, or null in the quiet between two things. */
    public static @Nullable Step now(SteveMemory memory) {
        for (Step step : Step.values()) if (memory.flag(NOW + step.id)) return step;
        return null;
    }

    public static Phase phase(SteveMemory memory) {
        return now(memory) == null ? Phase.QUIET : Phase.values()[(int) Mth.clamp(memory.counter(PHASE), 0, 2)];
    }

    /** Somebody is in the middle of it. Nothing else starts now, not even a small thing. */
    public static boolean live(ServerLevel level) {
        return level.getGameTime() < stageUntil;
    }

    /** Nothing big is going on and nothing big is on its way. */
    public static boolean free(ServerLevel level, SteveMemory memory) {
        return now(memory) == null && !live(level);
    }

    /** This is still going on: keep the moment clear a little longer. */
    static void hold(ServerLevel level, int ticks) {
        stageUntil = Math.max(stageUntil, level.getGameTime() + ticks);
    }

    /** Has it happened? Read from what each thing leaves behind, so worlds from before 1.3 count too. */
    public static boolean happened(SteveMemory memory, Step step) {
        if (memory.flag("passed_" + step.id)) return true;
        return switch (step.type) {
            case PLACE -> step.kind != null ? Structures.done(memory, step.kind) : Relics.done(memory, step.id);
            case SCENE -> memory.counter(step == Step.HILL ? "hill_day" : "walk_day") > 0 && !memory.flag(NOW + step.id);
            case NIGHT -> memory.breaches >= step.night() && !memory.flag(NOW + step.id);
        };
    }

    private static boolean placed(SteveMemory memory, Step step) {
        return step.kind != null ? Structures.placed(memory, step.kind) : memory.flag("relic_" + step.id);
    }

    private static boolean found(SteveMemory memory, Step step) {
        return step.kind != null ? Structures.found(memory, step.kind) : memory.flag("found_" + step.id);
    }

    /** Where the place is. For a hallway, the top of the stairs. */
    static BlockPos at(SteveMemory memory, Step step) {
        return step.kind != null ? Structures.pos(memory, step.kind) : Relics.position(memory, step.id);
    }

    // ---- what's next -----------------------------------------------------------------------------

    /** The first in line that could come now. Null if the story isn't there yet: then it stays quiet. */
    private static @Nullable Step next(ServerLevel level, SteveMemory memory, long rested) {
        long clock = level.getOverworldClockTime();
        int act = memory.act();
        for (Step step : Step.values()) {
            if (happened(memory, step)) continue;
            // The signs may come the evening before.
            if (act < step.act || clock < step.day * 24000L - 4000) return null;
            if (memory.counter("order_later_" + step.id) > clock) continue;
            if (step.type == Type.PLACE && (rested < memory.counter(REST) || !StoryDirector.griefingAllowed(level))) continue;
            if (step.type != Type.PLACE && rested < SCENE_REST) continue;
            if (!hour(step, clock, true) || step == Step.ZERO && !nearZero(level)) continue;
            return step;
        }
        return null;
    }

    /** Scenes and lost nights have an hour of their own. With {@code signs}, also the hours before it, when the signs come. */
    private static boolean hour(Step step, long clock, boolean signs) {
        long hour = clock % 24000L;
        return switch (step.type) {
            case PLACE -> true;
            case SCENE -> step == Step.HILL ? hour > (signs ? 6000 : 11600) && hour < (signs ? 11000 : 12600)
                    : hour > (signs ? 12500 : 17500) && hour < (signs ? 18000 : 21500);
            case NIGHT -> hour > (signs ? 8500 : 13200) && hour < (signs ? 18000 : 22000);
        };
    }

    private static boolean nearZero(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (Math.abs(player.getX()) < 72 && Math.abs(player.getZ()) < 72) return true;
        }
        return false;
    }

    // ---- once a second ---------------------------------------------------------------------------

    static void second(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve) {
        if (memory.setFlag("order_on")) older(memory);
        Step now = now(memory);
        Omens.tidy(level, memory, now != null && phase(memory) == Phase.COMING);
        if (busyElsewhere(level, memory, now)) return;
        long seconds = memory.addCounter(SECONDS, 1);
        if (now == null) {
            Step next = next(level, memory, seconds);
            if (next != null) begin(level, memory, next);
            return;
        }
        if (phase(memory) == Phase.COMING) coming(level, memory, steve, now, seconds);
        else there(level, memory, steve, now, seconds);
    }

    /** A world from before there was an order: what was found there is over. */
    private static void older(SteveMemory memory) {
        for (Step step : Step.values()) {
            if (step.type == Type.PLACE && step.kind == null && memory.flag("found_" + step.id)) memory.setFlag("done_" + step.id);
        }
    }

    /** Something has the world's attention that isn't this, or nobody is there to see it: its clock stands still. */
    private static boolean busyElsewhere(ServerLevel level, SteveMemory memory, @Nullable Step now) {
        if (level.players().isEmpty() || memory.mood().inEpisode() || dev.leftbehind.dream.Aftermath.withdrawn() || dev.leftbehind.dream.Crossing.preparing()) return true;
        if (Scenes.busy() && (now == null || now.type != Type.SCENE)) return true;
        for (ServerPlayer player : level.players()) if (StoryDirector.isHunted(player)) return true;
        return false;
    }

    private static void begin(ServerLevel level, SteveMemory memory, Step step) {
        memory.setFlag(NOW + step.id);
        memory.setCounter(MOVES, 0);
        // Already standing somewhere (a world from before 1.3, or a command): then it's this one's turn now.
        boolean there = step.type == Type.PLACE && placed(memory, step);
        phase(memory, there ? Phase.THERE : Phase.COMING);
        Omens.begin(memory);
        LeftBehind.LOGGER.info("Order: {} is next ({})", step, there ? "it's already there" : "signs first");
    }

    private static void phase(SteveMemory memory, Phase phase) {
        memory.setCounter(PHASE, phase.ordinal());
        memory.setCounter(SECONDS, 0);
        memory.setCounter(FOUND, 0);
    }

    private static void coming(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve, Step step, long seconds) {
        Omens.second(level, memory, steve, step, seconds);
        long clock = level.getOverworldClockTime();
        if (step.type == Type.PLACE) {
            if (seconds < (step == Step.ZERO ? 40 : SIGNS)) return;
            // Down in a mine you'd never know. It waits until somebody is up here.
            boolean above = false;
            for (ServerPlayer player : level.players()) if (player.getY() >= level.getSeaLevel() - 8) above = true;
            if (!above || clock < step.day * 24000L) memory.setCounter(SECONDS, SIGNS);
            if (!above || clock < step.day * 24000L || level.getGameTime() % 60 >= 20) return;
            boolean put = step.kind != null ? Structures.put(level, memory, step.kind, false) : Relics.put(level, memory, step.id, false);
            if (put) {
                phase(memory, Phase.THERE);
                Omens.arrived(level, at(memory, step));
                LeftBehind.LOGGER.info("Order: {} is there", step);
            } else if (seconds > 60 * 10) {
                later(level, memory, step, "there's nowhere for it");
            }
            return;
        }
        if (!hour(step, clock, true) && !hour(step, clock, false) && !between(step, clock)) {
            later(level, memory, step, "its hour has passed");
            return;
        }
        if (seconds < 60 || seconds % 3 != 0 || !hour(step, clock, false) || steve == null || !started(level, memory, steve, step)) return;
        phase(memory, Phase.THERE);
        LeftBehind.LOGGER.info("Order: {} begins", step);
    }

    /** After the hour of the signs, before its own. */
    private static boolean between(Step step, long clock) {
        long hour = clock % 24000L;
        return step == Step.HILL && hour >= 11000 && hour <= 11600;
    }

    private static boolean started(ServerLevel level, SteveMemory memory, OriginalSteve steve, Step step) {
        if (memory.mood() != Mood.NORMAL || StoryDirector.activeHerobrine() != null || steve.work().chores().together().busy() || live(level)) return false;
        if (step.type == Type.SCENE) return Scenes.start(level, steve, step == Step.HILL ? Scenes.Kind.HILL : Scenes.Kind.SLEEPWALK);
        // A night he loses is one you should be there for.
        ServerPlayer near = level.getNearestPlayer(steve, 40) instanceof ServerPlayer p ? p : null;
        if (near == null || near.isSleeping()) return false;
        memory.setCounter(BREACHES, memory.breaches);
        return StoryDirector.spawnHerobrine(level, steve) != null;
    }

    private static void there(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve, Step step, long seconds) {
        switch (step.type) {
            case SCENE -> {
                if (Scenes.busy()) hold(level, 60);
                else done(level, memory, step);
            }
            case NIGHT -> {
                if (memory.breaches > memory.counter(BREACHES)) done(level, memory, step);
                else if (StoryDirector.activeHerobrine() != null) hold(level, 60);
                // Somebody got between them, or Steve never looked. He'll try again another night.
                else if (seconds > 5) later(level, memory, step, "Steve didn't look");
            }
            case PLACE -> place(level, memory, steve, step, seconds);
        }
    }

    private static void place(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve, Step step, long seconds) {
        if (step.kind != null ? Structures.done(memory, step.kind) : Relics.done(memory, step.id)) {
            done(level, memory, step);
            return;
        }
        BlockPos at = at(memory, step);
        double nearest = Double.MAX_VALUE;
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) nearest = Math.min(nearest, across(player, at));
        }
        if (found(memory, step)) {
            long since = memory.addCounter(FOUND, 1);
            boolean here = step.kind != null ? Structures.somebodyAt(level, memory, step.kind) : nearest < 16;
            if (here && since < LEAVE_AFTER) hold(level, 60);
            if (since > LEAVE_AFTER && nearest > 40 || since > LEAVE_ANYWAY && !here || since > LEAVE_ANYWAY * 2) {
                if (step.kind != null) Structures.leave(level, memory, step.kind);
                else Relics.leave(memory, step.id);
                LeftBehind.LOGGER.info("Order: {} finished without anybody there", step);
            }
            return;
        }
        Omens.lead(level, memory, steve, step, at, seconds);
        if (seconds < MOVE_AFTER || nearest < 28 || seconds % 3 != 0) return;
        // Nobody came. It's gone from there, and stands nearer.
        String key = step.kind != null ? Structures.key(step.kind) : "relic_" + step.id;
        if (memory.counter(MOVES) >= 2 || seconds > MOVE_AFTER * 2 || !Ground.has(level, key) || step == Step.ZERO || step == Step.TREE) {
            memory.setFlag("passed_" + step.id);
            LeftBehind.LOGGER.info("Order: nobody ever found {}", step);
            done(level, memory, step);
            return;
        }
        boolean moved = step.kind != null ? Structures.put(level, memory, step.kind, true) : Relics.put(level, memory, step.id, true);
        if (!moved) return;
        memory.addCounter(MOVES, 1);
        phase(memory, Phase.THERE);
        Omens.arrived(level, at(memory, step));
        LeftBehind.LOGGER.info("Order: nobody found {}, it stands somewhere nearer now", step);
    }

    /** It has happened. A breath, and then a good while of nothing big. */
    private static void done(ServerLevel level, SteveMemory memory, Step step) {
        memory.clearFlag(NOW + step.id);
        phase(memory, Phase.QUIET);
        memory.setCounter(REST, LEAST_REST + level.getRandom().nextInt(MOST_REST - LEAST_REST));
        if (step.type == Type.PLACE) Ground.forget(level, step.kind != null ? Structures.key(step.kind) : "relic_" + step.id);
        hold(level, 20 * 25);
        LeftBehind.LOGGER.info("Order: {} has happened, {} s of quiet", step, memory.counter(REST));
    }

    /** Not now. The one after it may go first; this one gets its turn again tomorrow. */
    private static void later(ServerLevel level, SteveMemory memory, Step step, String why) {
        memory.clearFlag(NOW + step.id);
        phase(memory, Phase.QUIET);
        memory.setCounter(REST, SCENE_REST);
        long clock = level.getOverworldClockTime();
        memory.setCounter("order_later_" + step.id, (clock / 24000L + 1) * 24000L);
        LeftBehind.LOGGER.info("Order: {} later ({})", step, why);
    }

    static double across(ServerPlayer player, BlockPos at) {
        return Math.sqrt(Mth.square(player.getX() - at.getX() - 0.5) + Mth.square(player.getZ() - at.getZ() - 0.5));
    }

    // ---- built by a command, by a test -----------------------------------------------------------

    /** Somebody put a place there by hand: then that's the one thing going on. */
    static void built(ServerLevel level, SteveMemory memory, String id) {
        for (Step step : Step.values()) {
            if (step.type != Type.PLACE || !(step.kind != null ? Structures.key(step.kind) : step.id).equals(id)) continue;
            Step before = now(memory);
            if (before != null) memory.clearFlag(NOW + before.id);
            memory.clearFlag("passed_" + step.id);
            memory.setFlag(NOW + step.id);
            memory.setCounter(MOVES, 0);
            phase(memory, Phase.THERE);
            return;
        }
    }

    /** For the command and the tests: no more waiting in this phase. The quiet is over, the signs have been, it moves. */
    public static String hurry(ServerLevel level, SteveMemory memory) {
        Step now = now(memory);
        if (now == null) {
            memory.setCounter(SECONDS, MOST_REST + 1L);
            for (Step step : Step.values()) memory.setCounter("order_later_" + step.id, 0);
        } else if (phase(memory) == Phase.COMING) {
            memory.setCounter(SECONDS, Math.max(memory.counter(SECONDS), SIGNS));
        } else if (now.type == Type.PLACE && !found(memory, now)) {
            memory.setCounter(SECONDS, MOVE_AFTER);
        }
        return describe(level, memory);
    }

    /** For the command and the tests: it has been found and left alone for long enough. */
    public static void neglect(SteveMemory memory) {
        memory.setCounter(FOUND, LEAVE_AFTER);
    }

    public static String describe(ServerLevel level, SteveMemory memory) {
        StringBuilder out = new StringBuilder();
        Step now = now(memory);
        if (now == null) {
            Step next = null;
            for (Step step : Step.values()) {
                if (!happened(memory, step)) {
                    next = step;
                    break;
                }
            }
            out.append("Quiet, ").append(memory.counter(SECONDS)).append(" of ").append(memory.counter(REST)).append(" s. Next in line: ")
                    .append(next == null ? "nothing, all of it has happened" : next + (memory.act() < next.act ? " (in act " + next.act + ")" : ""));
        } else {
            out.append(now).append(phase(memory) == Phase.COMING ? ": only signs of it so far, " : ": it's there, ").append(memory.counter(SECONDS)).append(" s");
            if (now.type == Type.PLACE && phase(memory) == Phase.THERE) {
                out.append(", at ").append(at(memory, now).toShortString()).append(found(memory, now) ? ", found" : ", not found yet");
            }
        }
        if (live(level)) out.append(" (somebody is there, everything else waits)");
        out.append(". Happened:");
        for (Step step : Step.values()) if (happened(memory, step)) out.append(' ').append(step.id);
        return out.toString();
    }

    // ---- for the journal -------------------------------------------------------------------------

    // not spoken
    /** Once it has stood there for a while and nobody came: which way, in plain words. Null if there's nothing to say yet. */
    static @Nullable String lead(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        Step step = now(memory);
        if (step == null || step.type != Type.PLACE || phase(memory) != Phase.THERE || player.level() != player.level().getServer().overworld()) return null;
        boolean found = found(memory, step);
        if (!found && memory.counter(SECONDS) < 240) return null;
        BlockPos at = at(memory, step);
        int blocks = (int) Math.round(across(player, at) / 10.0) * 10;
        if (blocks < 20) return null;
        String where = blocks + " blocks " + towards(player, at) + ".";
        return found ? Omens.waiting(step) + " " + where : "Something stands where there was nothing. About " + where;
    }

    static String towards(ServerPlayer player, BlockPos at) {
        double angle = Math.toDegrees(Math.atan2(at.getX() + 0.5 - player.getX(), -(at.getZ() + 0.5 - player.getZ())));
        String[] winds = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        return winds[Math.floorMod((int) Math.round(angle / 45.0), 8)];
    }
}
