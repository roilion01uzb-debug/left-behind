package dev.leftbehind.entity;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A mining trip, the way you'd do it: a staircase down (never straight down), turning every few steps so it stays
 * under one spot; at the right depth, long tunnels with a two-block wall between them, torches as he goes, and every ore
 * that shows in the walls dug out. When he has enough, gets hurt, runs out of room, or has been down long enough, he
 * walks back up his own stairs.
 *
 * <p>Water and lava stop him the way they stop a careful player: he won't open a block with either behind it, and turns.
 */
public final class SteveMining {
    enum Phase { WALK, DOWN, TUNNEL, BACK, DONE }

    private final OriginalSteve steve;
    private final SteveWork work;
    private final String what;
    private final int depth;
    private final Item item;
    private final int want;
    private BlockPos start;
    /** Ways out of the spot he's on that didn't work, and how many times he's moved to a new spot to start digging. */
    private int spotRefusals;
    private int oreTicks;
    private int restarts;
    private final long began;
    private Phase phase = Phase.WALK;
    private Direction dir;
    private int downSteps;
    private int tunnelLen;
    private int legs;
    private int refusals;
    private int sinceMoved;
    private int sinceTorch;
    private int backStuck;
    private final ArrayDeque<BlockPos> path = new ArrayDeque<>();
    private @Nullable BlockPos lastFeet;
    private @Nullable BlockPos ore;
    private final Set<Long> skip = new HashSet<>();
    private final int[] before;
    private String ending = "";
    /** Someone asked him to go (true), or it was his own idea (false: he comes back up when the sun goes down). */
    boolean asked = true;
    private static final Item[] FOUND = {Items.DIAMOND, Items.RAW_IRON, Items.RAW_GOLD, Items.COAL, Items.REDSTONE, Items.LAPIS_LAZULI,
            Items.EMERALD, Items.RAW_COPPER};

    SteveMining(OriginalSteve steve, SteveWork work, String what, int depth, Item item, int want, BlockPos start, long now) {
        this.steve = steve;
        this.work = work;
        this.what = what;
        this.depth = depth;
        this.item = item;
        this.want = want;
        this.start = start;
        this.began = now;
        this.dir = Direction.Plane.HORIZONTAL.getRandomDirection(steve.getRandom());
        this.before = new int[FOUND.length];
        for (int i = 0; i < FOUND.length; i++) before[i] = work.count(FOUND[i]);
    }

    /** You sent him, so he finishes it, however long it takes. */
    public boolean wasAsked() {
        return asked;
    }

    public String what() {
        return what;
    }

    public boolean finished() {
        return phase == Phase.DONE;
    }

    public String phase() {
        return phase.name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Where to start digging: where he stands, unless that's by somebody's home or in water. */
    static @Nullable BlockPos entrance(ServerLevel level, OriginalSteve steve, ServerPlayer anchor) {
        BlockPos feet = steve.blockPosition();
        if (ok(level, feet)) return feet;
        for (int attempt = 0; attempt < 12; attempt++) {
            BlockPos p = StoryDirector.surfaceNear(level, anchor.blockPosition(), 14, 26);
            if (p != null && ok(level, p)) return p;
        }
        return null;
    }

    private static boolean ok(ServerLevel level, BlockPos p) {
        if (!level.getFluidState(p).isEmpty() || !level.getFluidState(p.below()).isEmpty()) return false;
        if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) return false;
        for (ServerPlayer player : level.players()) {
            BlockPos home = StoryDirector.homeOf(player, level);
            if (home != null && home.distSqr(p) < 14 * 14) return false;
        }
        return true;
    }

    SteveWork.Job job() {
        return work.new Task("mine " + what, start, 6000, (l, m, t) -> tick(l, m, t));
    }

    /** One tick. Returns true when this stretch of work is over (the trip itself may go on). */
    private boolean tick(ServerLevel level, SteveMemory memory, SteveWork.Task t) {
        if (phase == Phase.DONE) return true;
        if (phase == Phase.DOWN || phase == Phase.TUNNEL) {
            String why = reasonToStop(level);
            if (why != null) headBack(level, why);
        }
        return switch (phase) {
            case WALK -> walk(level, memory, t);
            case DOWN -> down(level, memory);
            case TUNNEL -> tunnel(level, memory);
            case BACK -> back(level, memory);
            case DONE -> true;
        };
    }

    private @Nullable String reasonToStop(ServerLevel level) {
        if (work.countFor(item) >= want) return "enough";
        if (steve.getHealth() < steve.getMaxHealth() * 0.4f) return "hurt";
        long limit = what.equals("stone") ? 2400 : what.equals("iron") ? 9000 : 14000;
        if (level.getGameTime() - began > limit) return "time";
        if (work.stash.getItem(work.stash.getContainerSize() - 3).isEmpty() == false) {
            tidy(level);
            if (!work.stash.getItem(work.stash.getContainerSize() - 3).isEmpty()) return "full";
        }
        ServerPlayer near = null;
        for (ServerPlayer p : level.players()) {
            double dx = p.getX() - steve.getX();
            double dz = p.getZ() - steve.getZ();
            if (dx * dx + dz * dz < 72 * 72) near = p;
        }
        if (near == null) return "far";
        if (refusals > 16) return "blocked";
        return null;
    }

    /** The sun's going down: a trip that was his own idea ends, and he comes back up to you. */
    void dusk(ServerLevel level) {
        if (phase == Phase.DOWN || phase == Phase.TUNNEL) {
            headBack(level, "dusk");
        } else if (phase == Phase.WALK) {
            phase = Phase.DONE;
            steve.getNavigation().stop();
        }
    }

    private void headBack(ServerLevel level, String why) {
        ending = why;
        phase = Phase.BACK;
        backStuck = 0;
        ore = null;
        steve.moves().reset();
        LeftBehind.LOGGER.info("Steve heads back up from y={} ({}), {} steps to retrace", steve.getBlockY(), why, path.size());
    }

    private boolean walk(ServerLevel level, SteveMemory memory, SteveWork.Task t) {
        boolean there = t.walk(start, 1.6, 1.0);
        // Can't get to the spot he picked (he's in a hole, there's water in the way): he starts digging right here.
        if (!there && t.ticks() > 600) {
            if (ok(level, steve.blockPosition())) {
                LeftBehind.LOGGER.info("Steve's {} trip: can't get to {}, digging from {} instead", what, start.toShortString(),
                        steve.blockPosition().toShortString());
                start = steve.blockPosition();
                there = true;
            } else if (t.ticks() == 601 && restarts < 4) {
                // Not here either (somebody's home, water): another spot close to where he is, for the next try.
                for (int attempt = 0; attempt < 12; attempt++) {
                    BlockPos p = StoryDirector.surfaceNear(level, steve.blockPosition(), 4, 20);
                    if (p != null && ok(level, p)) {
                        LeftBehind.LOGGER.info("Steve's {} trip: can't get to {}, trying {} instead", what, start.toShortString(), p.toShortString());
                        start = p;
                        restarts++;
                        return true;
                    }
                }
            }
        }
        if (there) {
            phase = steve.getBlockY() <= depth ? Phase.TUNNEL : Phase.DOWN;
            lastFeet = steve.blockPosition();
            path.addLast(lastFeet);
            return false;
        }
        return t.ticks() > 1200;
    }

    /** Remembers each new block he stands on, so he can walk the same way home. */
    private boolean track() {
        BlockPos feet = steve.blockPosition();
        if (feet.equals(lastFeet)) {
            sinceMoved++;
            return false;
        }
        boolean lower = lastFeet != null && feet.getY() < lastFeet.getY();
        lastFeet = feet.immutable();
        spotRefusals = 0;
        path.addLast(lastFeet);
        if (path.size() > 900) path.removeFirst();
        sinceMoved = 0;
        sinceTorch++;
        if (lower) downSteps++;
        return true;
    }

    private boolean down(ServerLevel level, SteveMemory memory) {
        boolean moved = track();
        if (moved && downSteps > 0 && downSteps % 4 == 0) {
            dir = dir.getClockWise();
            downSteps++;
        }
        if (steve.getBlockY() <= depth) {
            phase = Phase.TUNNEL;
            tunnelLen = 0;
            if (!what.equals("stone")) {
                dev.leftbehind.story.Reactions.work(steve, "trip_depth", "Here. This deep is right. Now I look at the walls.",
                        "Deep enough. Now the tunnels.");
            }
            return false;
        }
        if (ores(level, memory)) return false;
        torch(level);
        BlockPos goal = steve.blockPosition().relative(dir, 2).below(4);
        if (!steve.moves().toward(level, memory, goal)) refused();
        else if (sinceMoved > 400) refused();
        return false;
    }

    private boolean tunnel(ServerLevel level, SteveMemory memory) {
        if (track()) {
            tunnelLen++;
            boolean shortLeg = legs % 2 == 1;
            if (tunnelLen >= (shortLeg ? 3 : 18)) {
                tunnelLen = 0;
                dir = (legs / 2) % 2 == 0 ? dir.getClockWise() : dir.getCounterClockWise();
                legs++;
            }
        }
        if (ores(level, memory)) return false;
        torch(level);
        // Keep the floor at the same height: a step down into a cave is fine, wandering upward is not.
        BlockPos goal = steve.blockPosition().relative(dir, 3);
        if (steve.getBlockY() > depth + 3) goal = goal.below(2);
        if (!steve.moves().toward(level, memory, goal)) refused();
        else if (sinceMoved > 400) refused();
        return false;
    }

    private void refused() {
        refusals++;
        spotRefusals++;
        LeftBehind.LOGGER.info("Steve's {} trip: can't go {} from {} ({})", what, dir.getName(), steve.blockPosition().toShortString(),
                sinceMoved > 400 ? "not moving" : steve.moves().lastRefusal);
        steve.moves().lastRefusal = "";
        sinceMoved = 0;
        steve.moves().reset();
        // Try every way out of here, one after the other.
        dir = dir.getClockWise();
        tunnelLen = 0;
        if (spotRefusals < 4) return;
        spotRefusals = 0;
        // Boxed in near the top (a tree root, a house, water): start somewhere else instead of giving up.
        if (phase == Phase.DOWN && path.size() < 16 && restarts < 3 && steve.level() instanceof ServerLevel level) {
            BlockPos other = null;
            for (int attempt = 0; attempt < 12 && other == null; attempt++) {
                BlockPos p = StoryDirector.surfaceNear(level, start, 6, 18);
                if (p != null && ok(level, p)) other = p;
            }
            if (other != null) {
                restarts++;
                LeftBehind.LOGGER.info("Steve's {} trip: starting again from {}", what, other.toShortString());
                start = other;
                phase = Phase.WALK;
                path.clear();
                lastFeet = null;
                downSteps = 0;
                refusals = Math.max(0, refusals - 4);
            }
        }
    }

    /** Ore in the walls: he digs it out if he can reach it. Returns true while he's busy with one. */
    private boolean ores(ServerLevel level, SteveMemory memory) {
        if (ore != null) {
            BlockState st = level.getBlockState(ore);
            if (!isOre(st)) {
                ore = null;
                return false;
            }
            // Can't get at it after a while (it's across a gap, up a wall): leave it.
            if (++oreTicks > 300) {
                LeftBehind.LOGGER.info("Steve's {} trip: gave up on the ore at {}", what, ore.toShortString());
                skip.add(ore.asLong());
                ore = null;
                steve.moves().reset();
                return false;
            }
            // As soon as he has it in front of him he takes it out. Until then he digs his way closer.
            boolean ok = !steve.moves().digging() && Reach.touches(level, steve, ore, Reach.ARM) ? steve.moves().mineAt(level, memory, ore)
                    : steve.moves().toward(level, memory, ore);
            if (!ok) {
                skip.add(ore.asLong());
                ore = null;
            }
            return true;
        }
        // A look at the walls twice a second, even in the middle of breaking a block.
        if (steve.tickCount % 10 != 0) return false;
        if (steve.tickCount % 400 == 0) tidy(level);
        Vec3 eye = steve.getEyePosition();
        List<BlockPos> seen = new ArrayList<>();
        BlockPos c = BlockPos.containing(eye);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-6, -5, -6), c.offset(6, 5, 6))) {
            if (skip.contains(p.asLong())) continue;
            BlockState st = level.getBlockState(p);
            // Only what shows in the walls. What's behind them he can't know about.
            if (isOre(st) && work.canMine(st) && SteveWork.exposed(level, p) && worth(st)) seen.add(p.immutable());
        }
        seen.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(eye)));
        BlockPos best = null;
        for (BlockPos p : seen) {
            // Not the one he's standing on, with a cave under it. From the side, once he has moved on.
            if (steve.moves().holdsHim(level, p) || !Reach.sees(level, steve, p, 6.5)) continue;
            best = p;
            break;
        }
        if (best == null) return false;
        if (Reach.touches(level, steve, best, Reach.ARM) && !steve.moves().mineAt(level, memory, best)) {
            skip.add(best.asLong());
            return false;
        }
        ore = best;
        oreTicks = 0;
        BlockState st = level.getBlockState(best);
        LeftBehind.LOGGER.info("Steve's {} trip: mining {} at {}", what, BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath(), best.toShortString());
        if (st.is(SteveWork.DIAMOND) && memory.setFlag("steve_diamond_trip")) {
            dev.leftbehind.story.Reactions.tell(steve, "blue_ones", 5, "Oh. Oh, these are the blue ones. People used to fight over these.");
        }
        return true;
    }

    /** Copper is everywhere: a little is useful, a stack is a waste of the trip. */
    private boolean worth(BlockState st) {
        if (st.is(SteveWork.COPPER)) return work.count(Items.RAW_COPPER) < 12 && !what.equals("diamonds");
        if (st.is(SteveWork.COAL)) return work.count(Items.COAL) < 32;
        return true;
    }

    public static boolean isOre(BlockState st) {
        return st.is(SteveWork.COAL) || st.is(SteveWork.IRON) || st.is(SteveWork.COPPER) || st.is(SteveWork.GOLD) || st.is(SteveWork.DIAMOND)
                || st.is(SteveWork.EMERALD) || st.is(SteveWork.LAPIS) || st.is(SteveWork.REDSTONE) || SteveGear.foreignOre(st);
    }

    /** A torch on the floor behind him when it gets dark, every few blocks. */
    private void torch(ServerLevel level) {
        if (sinceTorch < 8 || work.count(Items.TORCH) == 0 || path.size() < 3) return;
        Iterator<BlockPos> back = path.descendingIterator();
        back.next();
        back.next();
        BlockPos at = back.next();
        if (level.getBrightness(LightLayer.BLOCK, at) >= 8 || !level.getBlockState(at).isAir()
                || !Blocks.TORCH.defaultBlockState().canSurvive(level, at) || !Reach.touches(level, steve, at, Reach.ARM)) {
            return;
        }
        level.setBlock(at, Blocks.TORCH.defaultBlockState(), 3);
        level.playSound(null, at, Blocks.TORCH.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 1f);
        work.take(s -> s.is(Items.TORCH), 1);
        sinceTorch = 0;
    }

    /** Walks his own stairs back up, a few steps at a time. If something has fallen in the way, he digs through. */
    private boolean back(ServerLevel level, SteveMemory memory) {
        BlockPos feet = steve.blockPosition();
        while (!path.isEmpty() && path.peekLast().distSqr(feet) <= 2) path.removeLast();
        if (path.isEmpty() || feet.distSqr(start) <= 4) {
            arrive(level, memory);
            return true;
        }
        // A shortcut: as far back along the way as he can simply walk to (out of the tunnels, up the stairs).
        if (steve.tickCount % 40 == 0 && path.size() > 10 && backStuck == 0) {
            BlockPos far = null;
            int n = 0;
            for (Iterator<BlockPos> it = path.descendingIterator(); it.hasNext() && n < 28; n++) far = it.next();
            net.minecraft.world.level.pathfinder.Path p = far == null ? null : steve.getNavigation().createPath(far, 0);
            if (p != null && p.canReach()) {
                while (path.size() > 1 && !path.peekLast().equals(far)) path.removeLast();
                steve.getNavigation().moveTo(p, 1.0);
            }
        }
        // Aim a few steps ahead along the way he came.
        BlockPos aim = path.peekLast();
        int k = 0;
        for (Iterator<BlockPos> it = path.descendingIterator(); it.hasNext() && k < 4; k++) aim = it.next();
        if (backStuck > 60) {
            if (!steve.moves().toward(level, memory, path.peekLast())) {
                // Nothing for it: past this block, the way is gone. Skip ahead.
                path.removeLast();
                backStuck = 0;
            }
            if (steve.blockPosition().distSqr(path.isEmpty() ? start : path.peekLast()) <= 2) backStuck = 0;
            return false;
        }
        if (steve.getNavigation().isDone() || steve.tickCount % 20 == 0) {
            net.minecraft.world.level.pathfinder.Path p = steve.getNavigation().createPath(aim, 0);
            if (p == null || !p.canReach()) backStuck += 20;
            else steve.getNavigation().moveTo(p, 1.0);
        }
        if (sinceMoved++ > 200) backStuck = 61;
        if (track()) {
            path.removeLast();
            backStuck = 0;
        }
        return false;
    }

    private void arrive(ServerLevel level, SteveMemory memory) {
        phase = Phase.DONE;
        steve.getNavigation().stop();
        steve.moves().reset();
        int[] found = new int[FOUND.length];
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < FOUND.length; i++) {
            found[i] = Math.max(0, work.count(FOUND[i]) - before[i]);
            if (found[i] > 0) log.append(' ').append(found[i]).append(' ').append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(FOUND[i]).getPath());
        }
        LeftBehind.LOGGER.info("Steve is back from his {} trip ({}):{}", what, ending, log.isEmpty() ? " nothing" : log.toString());
        memory.addCounter("trips_done", 1);
        memory.addCounter("trip_diamonds", found[0]);
        memory.addCounter("trip_iron", found[1]);
        if (what.equals("stone")) return;
        String line;
        if (found[0] > 0) line = "I'm back. I found diamonds. Real ones. Look at them.";
        else if (found[1] >= 4) line = "I'm back. Iron. Enough for something good.";
        else if (found[2] > 0 || found[6] > 0) line = "I'm back. Gold, and something green. It was worth it.";
        else if (ending.equals("hurt")) line = "I came back up. Something down there didn't want me there.";
        else if (ending.equals("dusk")) line = "I came back up. It's getting dark. I said I'd be back before dark.";
        else if (ending.equals("blocked")) line = "Water, lava, rock that won't break. I'll try somewhere else.";
        else if (found[1] > 0 || found[3] > 0) line = "I'm back. A little iron, some coal. Better than nothing.";
        else line = "I'm back. Nothing down there. Just stone, and the dark.";
        SteveVoice.steve(steve, line);
    }

    /** Throws out what isn't worth carrying, the way you do when your pockets fill up with gravel. */
    private void tidy(ServerLevel level) {
        int cobble = 0;
        for (int i = 0; i < work.stash.getContainerSize(); i++) {
            ItemStack s = work.stash.getItem(i);
            if (s.isEmpty()) continue;
            boolean junk = s.is(Items.ANDESITE) || s.is(Items.DIORITE) || s.is(Items.GRANITE) || s.is(Items.TUFF) || s.is(Items.GRAVEL)
                    || s.is(Items.FLINT) || s.is(Items.CALCITE) || s.is(Items.DRIPSTONE_BLOCK) || s.is(Items.POINTED_DRIPSTONE)
                    || s.is(Items.DIRT) && s.getCount() > 16 || s.is(Items.MUD) || s.is(Items.SAND) && s.getCount() > 16 || s.is(Items.DEEPSLATE) || s.is(Items.SMOOTH_BASALT)
                    || s.is(Items.AMETHYST_BLOCK) || s.is(Items.MOSS_BLOCK) || s.is(Items.CLAY_BALL) || s.is(Items.ROTTEN_FLESH)
                    || s.is(Items.BONE) || s.is(Items.ARROW) || s.is(Items.STRING) && s.getCount() > 16;
            if (s.is(ItemTags.STONE_TOOL_MATERIALS) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.COBBLESTONE)) {
                cobble += s.getCount();
                // A stack and a half to build with is plenty.
                if (cobble > 96) junk = true;
            }
            if (!junk) continue;
            work.stash.setItem(i, ItemStack.EMPTY);
        }
        work.stash.setChanged();
    }

    /** "What are you doing?" Recorded lines. */
    String doingLine() {
        return switch (phase) {
            case WALK -> "Finding a good spot to dig. Not near your house.";
            case DOWN -> "Digging down. Stairs, not straight down.";
            case TUNNEL -> what.equals("iron") ? "Tunnelling for iron. Looking at the walls for orange spots."
                    : what.equals("stone") ? "Digging out some stone. Just a little."
                    : what.equals("coal") ? "Digging for coal. Black spots in the stone."
                    : "Tunnelling, deep down. Looking for the blue ones.";
            case BACK, DONE -> "Coming back up. Same stairs I went down.";
        };
    }

    /** For the status command. */
    public String describe() {
        return what + " trip, " + phase() + " at y=" + steve.getBlockY() + " (target " + depth + "), " + path.size() + " steps"
                + (ending.isEmpty() ? "" : ", " + ending);
    }

    static boolean hasLiquidNear(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) {
            if (level.getFluidState(p.relative(d)).is(FluidTags.LAVA)) return true;
        }
        return level.getBlockState(p).is(BlockTags.FIRE);
    }
}
