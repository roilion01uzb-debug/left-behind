package dev.leftbehind.entity;

import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * When his feet can't take him somewhere, he does what a player does: jumps and puts a block under himself to get up,
 * digs a staircase down (never straight down), bridges a gap with blocks while crouching at the edge, and tunnels
 * through stone two blocks high. One small action at a time, so you can watch him do it.
 *
 * <p>He only digs through natural blocks away from anyone's home, never opens a block with water or lava behind it,
 * and builds with the dirt and stone he carries.
 */
public final class SteveMoves {
    private final OriginalSteve steve;
    private @Nullable BlockPos mining;
    private int progress;
    private int needed;
    private @Nullable BlockPos pillarFrom;
    private int pillarTicks;
    private int centring;
    private @Nullable BlockPos stepTo;
    private int stepTicks;
    private boolean wantsUp;
    private int lastUsed = -100;
    /** Blocks he put under himself, so he can take them back on the way down. */
    private final Deque<BlockPos> pillar = new ArrayDeque<>();

    SteveMoves(OriginalSteve steve) {
        this.steve = steve;
    }

    /** Is he in the middle of getting somewhere the hard way? */
    public boolean active() {
        return steve.tickCount - lastUsed < 10;
    }

    /** He's breaking a block that's in his way. */
    boolean digging() {
        return mining != null;
    }

    /** Digging, or on his way through what he has just dug. */
    boolean underWay() {
        return mining != null || stepTo != null;
    }

    boolean wantsUp() {
        return wantsUp && active();
    }

    /** Blocks he put down himself (steps, pillars, bridges), oldest first. */
    private final java.util.LinkedHashSet<Long> placed = new java.util.LinkedHashSet<>();

    /** Why he last said no (for the log). */
    String lastRefusal = "";

    /** What he's doing right now, for the log. */
    public String describe() {
        if (!active()) return "idle" + (lastRefusal.isEmpty() ? "" : " (last no: " + lastRefusal + ")");
        String doing = mining != null ? "digging " + mining.toShortString() + " " + progress + "/" + needed
                : pillarFrom != null ? "pillaring at " + pillarFrom.toShortString()
                : stepTo != null ? "stepping to " + stepTo.toShortString() : "deciding";
        return doing + (lastRefusal.isEmpty() ? "" : " (last no: " + lastRefusal + ")");
    }

    public void reset() {
        if (mining != null && steve.level() instanceof ServerLevel level) level.destroyBlockProgress(steve.getId() + 7, mining, -1);
        mining = null;
        pillarFrom = null;
        stepTo = null;
        lean = null;
        climb = null;
        if (steve.getPose() == Pose.CROUCHING) steve.setPose(Pose.STANDING);
    }

    /**
     * One tick toward a place his feet can't take him. Returns false if there is nothing he can do about it
     * (he says why).
     */
    public boolean toward(ServerLevel level, SteveMemory memory, BlockPos goal) {
        if (steve.tickCount - lastUsed > 40) climb = null; // that was for something else
        if (steve.tickCount - lastUsed > 10) lean = null;
        lastUsed = steve.tickCount;
        steve.getNavigation().stop();
        if (mining != null) return mineTick(level, memory);
        if (pillarFrom != null) return pillarTick(level, memory);
        if (stepTo != null) {
            stepTick();
            return true;
        }
        if (lean != null) return leanTick(level);
        if (steve.getPose() == Pose.CROUCHING) steve.setPose(Pose.STANDING);
        return decide(level, memory, goal);
    }

    /** One tick of putting a block under himself, right where he stands. False if he can't. */
    boolean raise(ServerLevel level, SteveMemory memory) {
        lastUsed = steve.tickCount;
        steve.getNavigation().stop();
        if (mining != null) return mineTick(level, memory);
        if (pillarFrom != null) return pillarTick(level, memory);
        return !steve.onGround() || startPillar(level, memory, steve.blockPosition());
    }

    /** Starts digging out one particular block (an ore in the wall). False if he won't (lava behind it, somebody's wall). */
    public boolean mineAt(ServerLevel level, SteveMemory memory, BlockPos p) {
        lastUsed = steve.tickCount;
        steve.getNavigation().stop();
        if (mining != null) return true;
        return dig(level, memory, p);
    }

    /** The staircase he's digging without a block to build with: which way, and up to where. */
    private @Nullable Direction climb;
    private int climbTo;
    private int goalY;

    /** Out of air: a lump of earth over his head is just in the way then, wherever it is. */
    private boolean drowning;

    /** Under water with something over his head: he digs up through it. False if there's nothing there, or it won't break. */
    boolean digUp(ServerLevel level, SteveMemory memory) {
        BlockPos over = steve.blockPosition().above(2);
        if (mining == null && SteveNavigation.passable(level, over)) return false;
        lastUsed = steve.tickCount;
        if (mining != null) return mineTick(level, memory);
        drowning = true;
        try {
            return dig(level, memory, over);
        } finally {
            drowning = false;
        }
    }

    private boolean decide(ServerLevel level, SteveMemory memory, BlockPos goal) {
        if (!steve.onGround() && !steve.isInWater() && !steve.onClimbable()) return true; // mid-jump, mid-fall
        BlockPos feet = steve.blockPosition();
        double dx = goal.getX() + 0.5 - steve.getX();
        double dz = goal.getZ() + 0.5 - steve.getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        int dy = goal.getY() - feet.getY();
        wantsUp = dy >= 2;
        if (steve.onClimbable() && dy != 0) return true; // the ladder does the rest
        Direction dir = h < 0.9 ? steve.getDirection() : Direction.getApproximateNearest(dx, 0, dz);
        if (!dir.getAxis().isHorizontal()) dir = steve.getDirection();
        BlockPos front = feet.relative(dir);
        goalY = goal.getY();
        // Once he's digging a staircase out, he stays on it until he's high enough. Otherwise he'd be back down in the
        // hole as soon as you're only a block above him.
        if (climb != null) {
            if (dy >= 1 && feet.getY() < climbTo && steve.work().buildingBlock() == null && climbOn(level, memory, feet)) return true;
            climb = null;
        }
        if (dy >= 2 && h < 1.6) return startPillar(level, memory, feet);
        if (dy <= -2) return stairsDown(level, memory, feet, front);
        if (dy >= 2) return stairsUp(level, memory, feet, front);
        return straight(level, memory, feet, front, dy);
    }

    // ---- up ------------------------------------------------------------------------------

    private boolean startPillar(ServerLevel level, SteveMemory memory, BlockPos feet) {
        if (!SteveNavigation.passable(level, feet.above(2))) return dig(level, memory, feet.above(2));
        if (steve.work().buildingBlock() == null) return emptyHanded(level, memory, feet, feet.relative(steve.getDirection()), 2);
        steve.getMoveControl().setWantedPosition(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, 0.6);
        // In the middle of the block first. At its edge he'd jump into whatever is over the next one.
        double dx = feet.getX() + 0.5 - steve.getX(), dz = feet.getZ() + 0.5 - steve.getZ();
        if (dx * dx + dz * dz > 0.18 * 0.18 && ++centring < 25) return true;
        centring = 0;
        steve.getJumpControl().jump();
        pillarFrom = feet.immutable();
        pillarTicks = 0;
        return true;
    }

    /** The steps and pillars he put down in this box that are still there, highest first. */
    java.util.List<BlockPos> placedIn(ServerLevel level, BlockPos from, BlockPos to) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        for (long l : placed) {
            BlockPos p = BlockPos.of(l);
            if (p.getX() < from.getX() || p.getY() < from.getY() || p.getZ() < from.getZ()
                    || p.getX() > to.getX() || p.getY() > to.getY() || p.getZ() > to.getZ()) continue;
            BlockState st = level.getBlockState(p);
            boolean his = SteveWork.diggable(st) || st.is(net.minecraft.world.level.block.Blocks.COBBLESTONE) || st.is(net.minecraft.world.level.block.Blocks.COBBLED_DEEPSLATE);
            if (his && !st.isAir() && !st.canBeReplaced()) out.add(p);
        }
        out.sort(java.util.Comparator.comparingInt((BlockPos p) -> -p.getY()));
        return out;
    }

    private boolean pillarTick(ServerLevel level, SteveMemory memory) {
        BlockPos at = pillarFrom;
        if (at == null) return true;
        steve.getLookControl().setLookAt(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 30f, 90f);
        if (++pillarTicks > 24) {
            pillarFrom = null;
            return true;
        }
        if (steve.getY() < at.getY() + 1.0 || !SteveNavigation.passable(level, at)) return true;
        if (!place(level, at)) return false;
        pillar.push(at);
        while (pillar.size() > 24) pillar.removeLast();
        pillarFrom = null;
        memory.observe("did_pillar");
        if (memory.setFlag("steve_pillared")) {
            Reactions.work(steve, "pillar", memory.habit("saw_pillar") > 0 ? "Jump, and put a block under you. I saw you do it."
                    : "Jump, and put a block under you. Jump, block. Jump, block.");
        }
        return true;
    }

    private boolean stairsUp(ServerLevel level, SteveMemory memory, BlockPos feet, BlockPos front) {
        if (!SteveNavigation.passable(level, feet.above(2))) return dig(level, memory, feet.above(2));
        if (SteveNavigation.passable(level, front)) {
            // Nothing to step on: he builds the step.
            if (steve.work().buildingBlock() == null) return emptyHanded(level, memory, feet, front, 2);
            // At a ledge the step needs something to stand on itself: a block against the side of this one first.
            if (SteveNavigation.passable(level, front.below())
                    && (Reach.alone(level, front) || !Reach.fills(level, steve, steve.getEyePosition(), front, Reach.ARM))) {
                return leanOver(level, front.below(), feet, feet, front);
            }
            return place(level, front);
        }
        if (!SteveNavigation.passable(level, front.above())) return dig(level, memory, front.above());
        if (!SteveNavigation.passable(level, front.above(2))) return dig(level, memory, front.above(2));
        stepTo = front.above().immutable();
        stepTicks = 0;
        return true;
    }

    // ---- down ----------------------------------------------------------------------------

    private boolean stairsDown(ServerLevel level, SteveMemory memory, BlockPos feet, BlockPos front) {
        // Standing on his own pillar: take it back, block by block.
        if (!pillar.isEmpty() && pillar.peek().equals(feet.below())) {
            BlockPos top = pillar.pop();
            return startMine(level, top);
        }
        // Never straight down. A staircase, one step at a time.
        for (BlockPos p : List.of(front.above(), front, front.below())) {
            if (!SteveNavigation.passable(level, p)) return dig(level, memory, p);
        }
        BlockPos floor = front.below(2);
        if (SteveNavigation.passable(level, floor) && SteveNavigation.passable(level, floor.below())) {
            // Open air under the next step: a long drop, or water, or worse. He builds the step first.
            if (level.getFluidState(floor).is(FluidTags.LAVA) || level.getFluidState(floor.below()).is(FluidTags.LAVA)) {
                return refuse("lava", "Lava down there. Not that way.");
            }
            if (steve.work().buildingBlock() == null) return emptyHanded(level, memory, feet, front, -2);
            return leanOver(level, floor, front.below(), feet, front);
        }
        if (memory.setFlag("steve_stairs_down")) Reactions.work(steve, "stairs_down", "Never dig straight down. Somebody taught me that. I don't remember who.");
        stepTo = front.below().immutable();
        stepTicks = 0;
        return true;
    }

    // ---- across --------------------------------------------------------------------------

    private boolean straight(ServerLevel level, SteveMemory memory, BlockPos feet, BlockPos front, int dy) {
        if (!SteveNavigation.passable(level, front.above())) return dig(level, memory, front.above());
        if (!SteveNavigation.passable(level, front)) {
            // A step he can just jump onto.
            if (dy >= 1 && SteveNavigation.passable(level, front.above(2)) && SteveNavigation.passable(level, feet.above(2))) {
                stepTo = front.above().immutable();
                stepTicks = 0;
                return true;
            }
            return dig(level, memory, front);
        }
        if (SteveNavigation.passable(level, front.below()) && !level.getFluidState(front.below()).is(FluidTags.WATER)) {
            if (SteveNavigation.passable(level, front.below(2)) || level.getFluidState(front.below(2)).is(FluidTags.LAVA)) {
                if (steve.work().buildingBlock() == null) return emptyHanded(level, memory, feet, front, dy);
                // A gap. He crouches at the edge and bridges it, the way you do.
                if (!leanOver(level, front.below(), front, feet, front)) return false;
                memory.observe("did_bridge");
                if (memory.setFlag("steve_bridged")) {
                    Reactions.work(steve, "bridge", memory.habit("saw_bridge") > 0 ? "Crouch at the edge, put the block down. Like you."
                            : "Crouch at the edge so you don't fall. Then the block. Then breathe.");
                }
                return true;
            }
        }
        stepTo = front.immutable();
        stepTicks = 0;
        return true;
    }

    /** A block that goes against the side of what he's standing on, and where he goes from there. */
    private record Lean(BlockPos put, BlockPos then, Vec3 edge) {}

    private @Nullable Lean lean;
    private int leanTicks;

    /** From the middle of a block nobody sees its side: he crouches out over the edge first, the way you do. */
    private boolean leanOver(ServerLevel level, BlockPos put, BlockPos then, BlockPos feet, BlockPos front) {
        Vec3 edge = Vec3.atBottomCenterOf(feet).add((front.getX() - feet.getX()) * 0.66, 0, (front.getZ() - feet.getZ()) * 0.66);
        lean = new Lean(put.immutable(), then.immutable(), edge);
        leanTicks = 0;
        return leanTick(level);
    }

    private boolean leanTick(ServerLevel level) {
        Lean l = lean;
        if (l == null) return true;
        steve.setPose(Pose.CROUCHING);
        steve.getLookControl().setLookAt(l.put().getX() + 0.5, l.put().getY(), l.put().getZ() + 0.5, 30f, 90f);
        if (!SteveNavigation.passable(level, l.put())) {
            lean = null; // somebody else put one there
        } else if (Reach.fills(level, steve, steve.getEyePosition(), l.put(), Reach.ARM) || ++leanTicks > 30) {
            lean = null;
            if (!place(level, l.put())) return false;
            stepTo = l.then();
            stepTicks = 0;
        } else {
            steve.getMoveControl().setWantedPosition(l.edge().x, l.edge().y, l.edge().z, 0.45);
        }
        return true;
    }

    private void stepTick() {
        BlockPos to = stepTo;
        if (to == null) return;
        steve.getMoveControl().setWantedPosition(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.9);
        double dx = to.getX() + 0.5 - steve.getX();
        double dz = to.getZ() + 0.5 - steve.getZ();
        // In water he'd float past the opening. First to its height, then through.
        if (steve.isInWater() && steve.getAirSupply() >= 60) {
            double up = to.getY() + 0.1 - steve.getY();
            boolean level = up < 0.1 && up > -1.0;
            steve.setDeltaMovement(level ? Mth.clamp(dx * 0.25, -0.13, 0.13) : 0, Mth.clamp(up * 0.3, -0.16, 0.24), level ? Mth.clamp(dz * 0.25, -0.13, 0.13) : 0);
        }
        if ((dx * dx + dz * dz < 0.3 * 0.3 && Math.abs(steve.getY() - to.getY()) < 0.6) || ++stepTicks > 40) stepTo = null;
    }

    // ---- with empty hands ------------------------------------------------------------------

    /**
     * No block to put down, so no step and no bridge. He does what you'd do: jumps if it isn't far, climbs down
     * through the tree he's on, or digs a block out of the ground and uses that.
     */
    private boolean emptyHanded(ServerLevel level, SteveMemory memory, BlockPos feet, BlockPos front, int dy) {
        boolean tree = grown(level, feet.below());
        boolean open = SteveNavigation.passable(level, front) && SteveNavigation.passable(level, front.above());
        BlockPos off = open && (tree || dy < 0) ? landing(level, front) : null;
        if (off != null && off.getY() >= feet.getY()) off = null; // that's a step along, not a way down
        BlockPos under = tree ? landing(level, feet.below()) : null;
        if (hurt(level, feet, off) <= 0) return stepOff(off);
        if (hurt(level, feet, under) <= 0) return startMine(level, feet.below());
        BlockPos loose = loose(level, feet);
        if (loose != null) return dig(level, memory, loose);
        if (tree && towardTrunk(level, memory, feet)) return true;
        // It's going to hurt. Better than standing up here for the rest of the day.
        float bearable = steve.getHealth() * 0.3f;
        if (hurt(level, feet, off) <= bearable) return stepOff(off);
        if (hurt(level, feet, under) <= bearable) return startMine(level, feet.below());
        // In a hole with walls he can't use: a staircase out of it.
        if (dy >= 2) {
            climb = steve.getDirection();
            climbTo = goalY;
            if (climbOn(level, memory, feet)) return true;
            climb = null;
        }
        // On a spire: he takes it down under himself, as long as there's more of it below.
        if (dy < 0 && level.getBlockState(feet.below(2)).isFaceSturdy(level, feet.below(2), Direction.UP)) return dig(level, memory, feet.below());
        // At the edge of a cliff: a staircase in the rock on another side of him.
        if (dy < 0 && stairsBeside(level, memory, feet)) return true;
        // A gap, and you're on the other side of it: down into it, then, and up again over there.
        BlockPos over = open ? landing(level, front) : null;
        if (dy >= 0 && hurt(level, feet, over) <= bearable) return stepOff(over);
        lastRefusal = "no blocks: goal " + dy + " up, " + (open ? "open" : "shut") + " in front, " + (over == null ? "no floor" : feet.getY() - over.getY() + " down");
        noBlocks();
        return false;
    }

    /** One step down on whichever side there is ground to stand on under it. */
    private boolean stairsBeside(ServerLevel level, SteveMemory memory, BlockPos feet) {
        sides:
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos f = feet.relative(d);
            if (SteveNavigation.passable(level, f.below(2))) continue;
            for (BlockPos p : List.of(f.above(), f, f.below())) {
                if (SteveNavigation.passable(level, p)) continue;
                if (dig(level, memory, p)) return true;
                continue sides;
            }
            return stepOff(f.below());
        }
        return false;
    }

    /** Part of a tree that grew there. */
    public static boolean grown(ServerLevel level, BlockPos p) {
        BlockState st = level.getBlockState(p);
        if (st.hasProperty(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)) return !st.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT);
        return SteveWork.naturalLog(level, p, st) && !nearHome(level, p);
    }

    /** Where he'd come down if he went over at this block (or if it was gone from under him). Null: too deep to tell, or into something bad. */
    private static @Nullable BlockPos landing(ServerLevel level, BlockPos from) {
        for (int down = 0; down <= 24; down++) {
            BlockPos p = from.below(down);
            // Water to land in, not water that is on its way down itself: that only counts where it has reached the ground.
            if (level.getFluidState(p).is(FluidTags.WATER) && level.getFluidState(p).isSource()) return p;
            BlockPos floor = p.below();
            if (SteveNavigation.passable(level, floor)) continue;
            BlockState st = level.getBlockState(floor);
            boolean bad = level.getFluidState(floor).is(FluidTags.LAVA) || level.getBlockState(p).is(net.minecraft.tags.BlockTags.FIRE)
                    || st.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || st.is(net.minecraft.world.level.block.Blocks.CACTUS)
                    || st.is(net.minecraft.world.level.block.Blocks.POINTED_DRIPSTONE);
            return bad ? null : p;
        }
        return null;
    }

    /** He's standing on it, and without it he'd fall far enough to hurt himself. */
    boolean holdsHim(ServerLevel level, BlockPos p) {
        if (steve.isInWater() || SteveNavigation.passable(level, p)) return false;
        var box = steve.getBoundingBox();
        if (p.getY() != Mth.floor(box.minY - 0.05) || p.getX() + 1 <= box.minX || p.getX() >= box.maxX
                || p.getZ() + 1 <= box.minZ || p.getZ() >= box.maxZ) return false;
        return hurt(level, p.above(), landing(level, p)) > 0;
    }

    private static float hurt(ServerLevel level, BlockPos feet, @Nullable BlockPos landing) {
        if (landing == null) return Float.MAX_VALUE;
        return level.getFluidState(landing).is(FluidTags.WATER) ? 0 : feet.getY() - landing.getY() - 3;
    }

    /** The next step of a staircase he digs with his bare hands: on the way he was going, else round the corner. */
    private boolean climbOn(ServerLevel level, SteveMemory memory, BlockPos feet) {
        Direction first = climb == null ? steve.getDirection() : climb;
        for (Direction d : List.of(first, first.getClockWise(), first.getCounterClockWise(), first.getOpposite())) {
            if (SteveNavigation.passable(level, feet.relative(d)) || !stairsUp(level, memory, feet, feet.relative(d))) continue;
            climb = d;
            return true;
        }
        // Out in the open of a cave: over to the nearest wall first.
        Direction wall = towardWall(level, feet);
        if (wall == null) return false;
        climb = wall;
        return stepOff(feet.relative(wall));
    }

    /** Which way the nearest wall is that he can walk straight up to. */
    private static @Nullable Direction towardWall(ServerLevel level, BlockPos feet) {
        for (int k = 2; k <= 10; k++) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (SteveNavigation.passable(level, feet.relative(d, k))) continue;
                boolean open = true;
                for (int i = 1; i < k && open; i++) {
                    BlockPos p = feet.relative(d, i);
                    open = SteveNavigation.passable(level, p) && SteveNavigation.passable(level, p.above()) && !SteveNavigation.passable(level, p.below());
                }
                if (open) return d;
            }
        }
        return null;
    }

    private boolean stepOff(BlockPos landing) {
        stepTo = landing.immutable();
        stepTicks = 0;
        return true;
    }

    /** A block of ground next to him that he can dig up and build with. */
    private @Nullable BlockPos loose(ServerLevel level, BlockPos feet) {
        if (!StoryDirector.griefingAllowed(level)) return null;
        for (int dy = 0; dy >= -1; dy--) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos p = feet.relative(d).above(dy);
                BlockState st = level.getBlockState(p);
                if (!Reach.touches(level, steve, p, Reach.ARM)) continue;
                if (st.isAir() || st.canBeReplaced() || !placed.contains(p.asLong()) && (!SteveWork.diggable(st) || nearHome(level, p))) continue;
                ItemStack tool = steve.work().bestTool(st);
                if (st.requiresCorrectToolForDrops() && (tool.isEmpty() || !tool.isCorrectToolForDrops(st))) continue;
                for (ItemStack drop : Block.getDrops(st, level, p, null, steve, tool)) if (SteveWork.buildsWith(drop)) return p;
            }
        }
        return null;
    }

    /** One step over the leaves to the trunk, where he can take it down log by log. */
    private boolean towardTrunk(ServerLevel level, SteveMemory memory, BlockPos feet) {
        BlockPos trunk = null;
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-5, -6, -5), feet.offset(5, -1, 5))) {
            if (!level.getBlockState(p).is(net.minecraft.tags.BlockTags.LOGS) || !grown(level, p)) continue;
            if (trunk == null || flat(p, feet) < flat(trunk, feet)) trunk = p.immutable();
        }
        if (trunk == null || flat(trunk, feet) == 0) return false;
        BlockPos front = feet.relative(Direction.getApproximateNearest(trunk.getX() - feet.getX(), 0, trunk.getZ() - feet.getZ()));
        if (SteveNavigation.passable(level, front) && SteveNavigation.passable(level, front.below())) return false;
        return straight(level, memory, feet, front, 0);
    }

    private static int flat(BlockPos a, BlockPos b) {
        return (a.getX() - b.getX()) * (a.getX() - b.getX()) + (a.getZ() - b.getZ()) * (a.getZ() - b.getZ());
    }

    // ---- breaking and placing --------------------------------------------------------------

    /** How high he was when he started on the block, and for how many ticks he hasn't got at it. */
    private double mineFrom;
    private int lost;

    private BlockPos dryAt = BlockPos.ZERO;
    private int drySince, dryLast;

    /** He wants to come to you, and for eight seconds water on every side has kept him in the same hole. Then he gets wet. */
    private boolean throughWater() {
        if (steve.work().busy()) return false;
        if (!steve.blockPosition().equals(dryAt) || steve.tickCount - dryLast > 60) {
            dryAt = steve.blockPosition();
            drySince = steve.tickCount;
        }
        dryLast = steve.tickCount;
        return steve.tickCount - drySince > 160;
    }

    private boolean dig(ServerLevel level, SteveMemory memory, BlockPos p) {
        BlockState state = level.getBlockState(p);
        if (state.getDestroySpeed(level, p) < 0) return refuse("bedrock", "This doesn't break. Nothing breaks this.");
        if (holdsHim(level, p)) {
            lastRefusal = "standing on it over a drop";
            return false;
        }
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (n.equals(steve.blockPosition()) || n.equals(steve.blockPosition().above())) continue;
            if (level.getFluidState(n).is(FluidTags.LAVA)) return refuse("lava", "Lava behind this one. Not that way.");
            if (level.getFluidState(n).is(FluidTags.WATER) && !level.getFluidState(p).is(FluidTags.WATER) && !steve.isInWater() && !throughWater()) {
                return refuse("water", "Water behind that. If I open it, it all comes in.");
            }
        }
        // His own steps and pillars he can always take back.
        boolean his = placed.contains(p.asLong())
                // A tree that grew there is nobody's wall. Its trunk only where nobody has built anything: it could be a log cabin.
                || grown(level, p) && (state.is(net.minecraft.tags.BlockTags.LEAVES) || !dev.leftbehind.story.Places.builtNear(level, p, 5));
        if (!StoryDirector.griefingAllowed(level) || !his && (!SteveWork.diggable(state) || nearHome(level, p) && !drowning)) {
            lastRefusal = "wall: " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()
                    + (nearHome(level, p) ? " near a home" : "");
            Reactions.remark(steve, "moves_wall", 600, "That's somebody's wall. I won't break it.", "Not through there. Somebody built that.");
            reset();
            return false;
        }
        if (state.getDestroySpeed(level, p) > 20f) return refuse("hard", "Too hard. I'd be here all night.");
        return startMine(level, p);
    }

    /** Digging in water he stays at the height he started from, as long as he has air. Bobbing up and down he'd never get through. */
    private void tread() {
        if (steve.getAirSupply() < 80) return;
        Vec3 v = steve.getDeltaMovement();
        steve.setDeltaMovement(v.x * 0.6, Mth.clamp((mineFrom - steve.getY()) * 0.3, -0.12, 0.2), v.z * 0.6);
    }

    private boolean startMine(ServerLevel level, BlockPos p) {
        mining = p.immutable();
        progress = 0;
        lost = 0;
        mineFrom = steve.getY();
        BlockState state = level.getBlockState(p);
        ItemStack tool = steve.work().bestTool(state);
        needed = SteveWork.breakTicks(level, p, state, tool);
        steve.setItemSlot(EquipmentSlot.MAINHAND, tool.isEmpty() ? ItemStack.EMPTY : tool.copyWithCount(1));
        return true;
    }

    private boolean mineTick(ServerLevel level, SteveMemory memory) {
        BlockPos p = mining;
        if (p == null) return true;
        boolean wet = steve.isInWater() || level.getFluidState(steve.blockPosition().below()).is(FluidTags.WATER);
        if (wet) tread();
        if ((wet || progress % 10 == 0 || lost > 0) && !Reach.touches(level, steve, p, Reach.ARM + 0.5)) {
            // Something carried him off, or it's behind another block now. In water that happens all the time: he waits a moment.
            if (++lost > (wet ? 40 : 0)) reset();
            return true;
        }
        lost = 0;
        BlockState state = level.getBlockState(p);
        if (state.isAir() || !state.getFluidState().isEmpty() && state.getCollisionShape(level, p).isEmpty()) {
            mining = null;
            return true;
        }
        steve.getLookControl().setLookAt(Vec3.atCenterOf(p));
        progress++;
        if (progress % 5 == 0) {
            steve.swingArm();
            level.playSound(null, p, state.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.5f, 0.8f);
        }
        level.destroyBlockProgress(steve.getId() + 7, p, Math.min(9, progress * 10 / Math.max(1, needed)));
        if (progress < needed) return true;
        level.destroyBlockProgress(steve.getId() + 7, p, -1);
        ItemStack tool = steve.work().bestTool(state);
        boolean harvest = !state.requiresCorrectToolForDrops() || (!tool.isEmpty() && tool.isCorrectToolForDrops(state));
        List<ItemStack> drops = harvest ? Block.getDrops(state, level, p, level.getBlockEntity(p), steve, tool) : List.of();
        level.destroyBlock(p, false, steve);
        for (ItemStack drop : drops) steve.work().give(drop);
        memory.observe("did_dig");
        mining = null;
        return true;
    }

    private boolean place(ServerLevel level, BlockPos p) {
        Item item = steve.work().buildingBlock();
        if (item == null) return noBlocks();
        // Not in his own doorway: he'd wall himself in.
        if (steve.memory() != null && steve.work().chores().build().doorway(steve.memory(), p)) {
            lastRefusal = "his doorway";
            return false;
        }
        BlockState state = ((BlockItem) item).getBlock().defaultBlockState();
        steve.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        steve.getLookControl().setLookAt(Vec3.atCenterOf(p));
        level.setBlock(p, state, 3);
        placed.add(p.asLong());
        if (placed.size() > 1024) placed.remove(placed.iterator().next());
        level.playSound(null, p, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 0.9f);
        steve.swingArm();
        steve.work().take(s -> s.is(item), 1);
        return true;
    }

    private boolean noBlocks() {
        if (!lastRefusal.startsWith("no blocks")) lastRefusal = "no blocks";
        Reactions.remark(steve, "moves_noblocks", 900, "I need blocks to get there. Dirt, stone, anything. Throw me some?",
                "I've got nothing to build with. Give me some dirt?");
        return false;
    }

    private boolean refuse(String why, String... lines) {
        lastRefusal = why;
        Reactions.remark(steve, "moves_" + why, 600, lines);
        reset();
        return false;
    }

    static boolean nearHome(ServerLevel level, BlockPos p) {
        for (ServerPlayer player : level.players()) {
            BlockPos home = StoryDirector.homeOf(player, level);
            if (home != null && home.distSqr(p) < 10 * 10) return true;
        }
        return false;
    }
}
