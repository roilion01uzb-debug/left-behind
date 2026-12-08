package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Score;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.StoryLog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The false awakening, once, at the end of the seventh crossing. You come back through the walls together and wake
 * up at home: the bed you fell asleep in, the room around it, Steve sitting outside.
 *
 * <p>It isn't home. It's the copy the dimension kept, put down in a world made from the same seed as yours, before
 * anyone lived in it: the trees you cut are back, the things you built out there aren't. The sun doesn't move. Your
 * compass can't find anything. And the door you've walked through a hundred times opens onto a hallway that was
 * never there. Steve notices, if you show him enough. The hallway is the way out, and only together.
 */
public final class FalseHome {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, DreamWorld.id("false_home"));
    public static final ResourceKey<WorldClock> CLOCK = ResourceKey.create(Registries.WORLD_CLOCK, DreamWorld.id("false_home"));
    /** Mid-morning, and it stays mid-morning. */
    private static final long MORNING = 2200;
    private static final int HALL = 34;
    /** After this long, he stops waiting for you to notice. */
    private static final int HE_COMES = 20 * 60 * 6;
    private static final int LET_GO = 20 * 60 * 10;

    // The clues Steve notices, once each.
    private static final int SUN = 1;
    private static final int LAND = 2;
    private static final int COMPASS = 4;
    private static final int DOOR = 8;

    private static int clues;
    private static boolean realised;
    private static boolean sitting;
    private static long realisedAt;
    private static @Nullable BlockPos door;
    private static @Nullable Direction out;
    private static @Nullable BlockPos houseCenter;
    private static long watcherAt;
    private static boolean hunted;
    private static long steveMissingSince;
    private static long waitSaidAt;
    private static int nextLight;

    private FalseHome() {}

    public static void reset() {
        clues = 0;
        realised = false;
        sitting = false;
        realisedAt = 0;
        door = null;
        out = null;
        houseCenter = null;
        watcherAt = 0;
        hunted = false;
        steveMissingSince = 0;
        waitSaidAt = 0;
        nextLight = HALL - 2;
    }

    public static boolean is(Level level) {
        return level.dimension().equals(LEVEL);
    }

    public static @Nullable ServerLevel level(MinecraftServer server) {
        return server.getLevel(LEVEL);
    }

    /** Steve stays on the ground outside until he works it out. */
    public static boolean steveSitting() {
        return sitting;
    }

    /** True when coming back through the walls should wake everyone somewhere else first. */
    static boolean comesNext(MinecraftServer server) {
        SteveMemory memory = SteveMemory.get(server);
        return Chapters.current(server) == Chapters.Chapter.FALSE_HOME && !memory.flag("false_home_done")
                && LastHouse.get(server).taken() && level(server) != null;
    }

    // ---- waking up somewhere else -------------------------------------------------------------------

    /** Everyone who came through with him wakes up "at home". Returns false if it couldn't be made. */
    static boolean begin(MinecraftServer server, Expedition ex, OriginalSteve steve, List<ServerPlayer> together) {
        ServerLevel fh = level(server);
        LastHouse house = LastHouse.get(server);
        if (fh == null || !house.taken() || house.origin == null) return false;
        reset();
        BlockPos corner = onTheGround(fh, house);
        SteveMemory.get(server).setCounter("false_home_dy", corner.getY() - house.origin.getY());
        house.paste(fh, corner);
        houseCenter = corner.offset(house.sx / 2, 1, house.sz / 2);
        makeHallway(fh, house, corner);
        setClock(server, MORNING, true);
        BlockPos bed = house.bed == null ? houseCenter : corner.offset(house.bed);
        Vec3 wakeAt = Crossing.standUp(fh, bed);
        float yaw = out == null ? 0f : out.toYRot();
        for (ServerPlayer p : together) {
            Fx.blackout(p, 70);
            p.teleport(new TeleportTransition(fh, wakeAt, Vec3.ZERO, yaw, 0f, TeleportTransition.DO_NOTHING));
            Fx.soundTo(p, ModSounds.WAKE, SoundSource.PLAYERS, 0.8f, 1.0f);
            Score.stop(p);
        }
        // He's outside, sitting on the ground, the way he does in the mornings.
        BlockPos sit = door != null && out != null ? door.relative(out, 2).relative(out.getClockWise(), 3) : houseCenter.relative(Direction.SOUTH, house.sz / 2 + 2);
        BlockPos ground = StoryDirector.surfaceNear(fh, sit, 0, 4);
        if (ground == null) ground = sit;
        steve.getNavigation().stop();
        steve.orderNothing();
        Entity moved = steve.teleport(new TeleportTransition(fh, Vec3.atBottomCenterOf(ground), Vec3.ZERO, 0f, 0f, TeleportTransition.DO_NOTHING));
        if (moved instanceof OriginalSteve s) {
            s.setState(OriginalSteve.STATE_SIT);
            s.gaze(Vec3.atCenterOf(ground.relative(out == null ? Direction.SOUTH : out, 20)).add(0, 4, 0));
        }
        sitting = true;
        ex.setPhase(Expedition.FALSE_HOME, server.overworld().getGameTime());
        SteveMemory memory = SteveMemory.get(server);
        memory.setFlag("false_home_started");
        memory.setDirty();
        StoryLog.beat(server, null, "false_home_woke");
        LeftBehind.LOGGER.info("Crossing #{}: {} player(s) woke up 'at home' at {} (the false home)", ex.crossings, together.size(), corner);
        return true;
    }

    /**
     * Where the copy goes. On the same land as home it stands exactly where home stands; where the land there is different
     * (a flat world, or the copy was taken underground) it's set down on the ground instead of buried in it.
     */
    private static BlockPos onTheGround(ServerLevel fh, LastHouse house) {
        BlockPos corner = house.origin;
        int standY = corner.getY() + (house.bed == null ? 1 : house.bed.getY());
        int[] heights = new int[5];
        int[][] at = {{house.sx / 2, house.sz / 2}, {0, 0}, {house.sx - 1, 0}, {0, house.sz - 1}, {house.sx - 1, house.sz - 1}};
        for (int i = 0; i < at.length; i++) {
            int x = corner.getX() + at[i][0];
            int z = corner.getZ() + at[i][1];
            fh.getChunk(x >> 4, z >> 4);
            heights[i] = fh.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        }
        java.util.Arrays.sort(heights);
        int ground = heights[2];
        if (Math.abs(ground - standY) <= 4) return corner;
        int dy = ground - standY;
        int top = corner.getY() + dy + house.sy;
        if (top > fh.getMaxY() - 2) dy -= top - (fh.getMaxY() - 2);
        return corner.above(dy);
    }

    /** The door that goes somewhere new: a long straight hallway out of the front of the house. */
    private static void makeHallway(ServerLevel fh, LastHouse house, BlockPos corner) {
        Direction o = house.out();
        BlockPos d = house.door == null ? null : corner.offset(house.door);
        if (d == null || o == null) {
            // A house with no door gets one: in the middle of the south wall, on the bed's floor.
            o = Direction.SOUTH;
            int floor = house.bed == null ? 1 : house.bed.getY();
            d = corner.offset(house.sx / 2, floor, house.sz - 1);
            BlockState lower = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, o.getOpposite())
                    .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
            fh.setBlock(d, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            fh.setBlock(d.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            BlockPos in = d.relative(o.getOpposite());
            if (!fh.getBlockState(in).getCollisionShape(fh, in).isEmpty()) fh.setBlock(in, Blocks.AIR.defaultBlockState(), 3);
            if (!fh.getBlockState(in.above()).getCollisionShape(fh, in.above()).isEmpty()) fh.setBlock(in.above(), Blocks.AIR.defaultBlockState(), 3);
        }
        door = d;
        out = o;
        Direction side = o.getClockWise();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (int i = 1; i <= HALL + 1; i++) {
            BlockPos c = d.relative(o, i);
            for (int j = -2; j <= 2; j++) {
                for (int y = -1; y <= 3; y++) {
                    BlockPos at = c.relative(side, j).above(y);
                    boolean shell = Math.abs(j) == 2 || y == -1 || y == 3 || i == HALL + 1;
                    BlockState s;
                    if (!shell) s = Blocks.AIR.defaultBlockState();
                    else if (y == -1) s = (i % 2 == 0) ? Blocks.POLISHED_ANDESITE.defaultBlockState() : Blocks.SMOOTH_STONE.defaultBlockState();
                    else if (y == 3) s = Blocks.SMOOTH_STONE.defaultBlockState();
                    else s = (i * 7 + j * 3 + y) % 11 == 0 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
                    fh.setBlock(at, s, flags);
                }
            }
            // Lanterns along the ceiling: they go out behind you.
            if (i % 5 == 3 && i < HALL - 1) {
                fh.setBlock(c.above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), flags);
            }
        }
        // The end of it: a gap in a black wall, and light coming through it.
        BlockPos end = d.relative(o, HALL + 1);
        for (int j = -2; j <= 2; j++) for (int y = -1; y <= 3; y++) fh.setBlock(end.relative(side, j).above(y), Blocks.OBSIDIAN.defaultBlockState(), flags);
        for (int y = 0; y <= 1; y++) fh.setBlock(end.above(y), Blocks.AIR.defaultBlockState(), flags);
        fh.setBlock(end, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13), flags);
        fh.setBlock(end.relative(o), Blocks.OBSIDIAN.defaultBlockState(), flags);
        fh.setBlock(end.relative(o).above(), Blocks.OBSIDIAN.defaultBlockState(), flags);
    }

    private static BlockPos hallEnd() {
        return door == null || out == null ? BlockPos.ZERO : door.relative(out, HALL);
    }

    // ---- every tick -----------------------------------------------------------------------------------

    static void tick(MinecraftServer server, Expedition ex, long now) {
        ServerLevel fh = level(server);
        if (fh == null) {
            Crossing.forceEnd(server);
            return;
        }
        if (door == null) restore(server, fh);
        List<ServerPlayer> inside = inside(server, ex);
        OriginalSteve steve = ex.steveOut ? null : StoryDirector.findSteve(fh);
        if (inside.isEmpty()) {
            // Everyone has gone (died in here, or left the game): he wakes up on his own.
            ServerPlayer anyone = null;
            for (Expedition.Member m : ex.members) if (m.state == Expedition.IN && server.getPlayerList().getPlayer(m.id) != null) anyone = server.getPlayerList().getPlayer(m.id);
            if (anyone == null || now - ex.phaseStart > 200) {
                end(server, ex, steve, inside, false);
            }
            return;
        }
        if (!ex.steveOut && steve == null) {
            if (steveMissingSince == 0) steveMissingSince = now;
            if (now - steveMissingSince > 100) {
                steve = StoryDirector.spawnSteveAt(fh, SteveMemory.get(server), inside.getFirst().blockPosition(), 3, 8);
                steveMissingSince = 0;
            }
        } else {
            steveMissingSince = 0;
        }
        long t = now - ex.phaseStart;
        if (steve != null && !realised) {
            steve.setState(OriginalSteve.STATE_SIT);
            steve.getNavigation().stop();
        }
        // The way out, the moment you're both in it.
        BlockPos end = hallEnd();
        if (now % 10 == 0 && door != null) {
            fh.sendParticles(ParticleTypes.END_ROD, end.getX() + 0.5, end.getY() + 1.0, end.getZ() + 0.5, 3, 0.4, 0.8, 0.4, 0.01);
            fh.sendParticles(ParticleTypes.REVERSE_PORTAL, end.getX() + 0.5, end.getY() + 0.8, end.getZ() + 0.5, 6, 0.5, 0.8, 0.5, 0.02);
        }
        for (ServerPlayer p : inside) {
            if (p.blockPosition().distSqr(end) > 2.5 * 2.5) continue;
            if (steve != null && steve.distanceTo(p) < 8) {
                end(server, ex, steve, inside, true);
                return;
            }
            if (now - waitSaidAt > 300) {
                waitSaidAt = now;
                Fx.title(p, Component.empty(), Component.literal("It won't let you through without him.").withStyle(ChatFormatting.GRAY), 5, 50, 15);
            }
        }
        if (now % 20 == 0) second(server, fh, ex, steve, inside, now, t);
        if (t > LET_GO) end(server, ex, steve, inside, false);
    }

    private static void second(MinecraftServer server, ServerLevel fh, Expedition ex, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now, long t) {
        if (t == 20 * 4 || (t >= 80 && t < 100)) {
            if (t < 100 && steve != null && SteveMemory.get(server).setFlag("false_home_morning")) {
                SteveVoice.steve(steve, "Morning. ...it's morning. We're home.");
            }
        }
        // The clues: he only notices with you there to notice them with.
        if (steve != null && !realised) {
            for (ServerPlayer p : inside) {
                double d = p.distanceTo(steve);
                if ((clues & SUN) == 0 && t > 20 * 50 && d < 20 && fh.canSeeSky(p.blockPosition().above())) {
                    clue(steve, SUN, "Has the sun moved at all? I've been watching it since we woke up. It hasn't moved.");
                } else if ((clues & LAND) == 0 && houseCenter != null && p.blockPosition().distSqr(houseCenter) > 16 * 16 && d < 40) {
                    clue(steve, LAND, "Everything out there looks new. Like nobody ever lived here. Like we never did.");
                } else if ((clues & COMPASS) == 0 && d < 16 && holdsCompass(p)) {
                    p.sendSystemMessage(Component.literal("The needle won't settle. It can't find anything.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
                    clue(steve, COMPASS, "Your compass is spinning. It doesn't know where home is either.");
                } else if ((clues & DOOR) == 0 && inHall(p)) {
                    clue(steve, DOOR, "That door never went anywhere. It opened onto the grass. Where does it go now?");
                }
            }
            if (Integer.bitCount(clues) >= 2 || t > 20 * 60 * 4) realise(server, steve, now);
        }
        // Once he knows: he goes for the hallway, and waits for you in it.
        if (steve != null && realised && now - realisedAt > 160 && door != null && out != null) {
            ServerPlayer nearest = null;
            for (ServerPlayer p : inside) if (nearest == null || p.distanceToSqr(steve) < nearest.distanceToSqr(steve)) nearest = p;
            BlockPos end = hallEnd();
            if (nearest != null && nearest.distanceTo(steve) > 12) {
                steve.getNavigation().moveTo(nearest, 0.7);
                if (now - waitSaidAt > 400) {
                    waitSaidAt = now;
                    SteveVoice.steve(steve, steve.getRandom(), "Come on. Stay close.", "This way. Please. Before he notices.");
                }
            } else {
                BlockPos goal = steve.blockPosition().distSqr(end) < 4 * 4 ? end : end.relative(out.getOpposite(), 1);
                steve.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 0.6);
            }
            putOutLightsBehind(fh, inside);
        }
        // He was watching the whole time, from the hill. Later, he stops watching.
        if (watcherAt == 0 && t > 20 * 40 && houseCenter != null) {
            watcherAt = now;
            ServerPlayer p = inside.get(fh.getRandom().nextInt(inside.size()));
            Direction dir = out == null ? Direction.SOUTH : out;
            StoryDirector.spawnHerobrineWatchingAt(fh, p, houseCenter.relative(dir, 38).relative(dir.getClockWise(), 10));
        }
        if (!hunted && t > HE_COMES) {
            hunted = true;
            ServerPlayer p = inside.get(fh.getRandom().nextInt(inside.size()));
            Herobrine h = StoryDirector.spawnHunt(fh, p);
            if (h != null) {
                for (ServerPlayer q : inside) Fx.staticFlash(q, 14);
                if (steve != null) SteveVoice.steve(steve, "He's done waiting. RUN. The hallway. Now!");
                if (!realised && steve != null) realise(server, steve, now);
            }
        }
    }

    private static void clue(OriginalSteve steve, int which, String line) {
        clues |= which;
        SteveVoice.steve(steve, line);
        LeftBehind.LOGGER.info("False home: Steve noticed clue {} ({} of 2)", which, Integer.bitCount(clues));
    }

    private static void realise(MinecraftServer server, OriginalSteve steve, long now) {
        realised = true;
        realisedAt = now;
        sitting = false;
        steve.setState(OriginalSteve.STATE_NORMAL);
        steve.gaze(null);
        SteveVoice.steve(steve, "This isn't home. He made it. He made it out of what we remember.");
        SteveVoice.steve(steve, "The door. The one that goes somewhere new. That's the way out. It has to be.");
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (is(p.level())) Score.play(p, Score.STAY);
        StoryLog.beat(server, null, "false_home_seen");
    }

    private static boolean holdsCompass(ServerPlayer p) {
        for (ItemStack s : new ItemStack[]{p.getMainHandItem(), p.getOffhandItem()}) {
            if (s.is(Items.COMPASS) || s.is(Items.RECOVERY_COMPASS) || s.is(ModItems.FADED_COMPASS)) return true;
        }
        return false;
    }

    private static boolean inHall(ServerPlayer p) {
        if (door == null || out == null) return false;
        BlockPos rel = p.blockPosition().subtract(door);
        int along = rel.getX() * out.getStepX() + rel.getZ() * out.getStepZ();
        int across = Math.abs(rel.getX() * out.getStepZ() + rel.getZ() * out.getStepX());
        return along >= 2 && along <= HALL && across <= 1 && Math.abs(rel.getY()) <= 3;
    }

    /** The lanterns go out one at a time behind whoever is furthest back. */
    private static void putOutLightsBehind(ServerLevel fh, List<ServerPlayer> inside) {
        if (door == null || out == null) return;
        int last = Integer.MAX_VALUE;
        for (ServerPlayer p : inside) {
            BlockPos rel = p.blockPosition().subtract(door);
            last = Math.min(last, rel.getX() * out.getStepX() + rel.getZ() * out.getStepZ());
        }
        for (int i = 3; i < HALL - 1; i += 5) {
            if (i > last - 6) break;
            BlockPos lamp = door.relative(out, i).above(2);
            if (fh.getBlockState(lamp).is(Blocks.LANTERN)) {
                fh.setBlock(lamp, Blocks.AIR.defaultBlockState(), 3);
                Fx.sound(fh, Vec3.atCenterOf(lamp), Holder.direct(SoundEvents.CANDLE_EXTINGUISH), SoundSource.BLOCKS, 1.0f, 0.7f);
            }
        }
    }

    // ---- waking up for real -------------------------------------------------------------------------

    /** Out through the hallway together (escaped), or he lets go of you (not). Either way, it only happens once. */
    static void end(MinecraftServer server, Expedition ex, @Nullable OriginalSteve steve, List<ServerPlayer> inside, boolean escaped) {
        SteveMemory memory = SteveMemory.get(server);
        memory.setFlag("false_home_done");
        memory.setCounter("false_home_end", server.overworld().getGameTime());
        Journal.unlock(server, "note_false_home");
        Progress.grantAll(server, "false_home");
        sitting = false;
        Herobrine h = StoryDirector.activeHerobrine();
        if (h != null && is(h.level())) {
            h.discard();
            StoryDirector.clearActiveHerobrine();
        }
        if (!escaped) {
            for (ServerPlayer p : inside) {
                Fx.title(p, Component.literal("HE LET YOU GO").withStyle(ChatFormatting.DARK_RED),
                        Component.literal("He wanted you to see it.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), 10, 70, 30);
                Fx.staticFlash(p, 20);
            }
            memory.addSanity(-12f);
            memory.setFlag("false_home_let_go");
            StoryLog.beat(server, null, "false_home_let_go");
        } else {
            memory.setFlag("false_home_escaped");
            StoryLog.beat(server, null, "false_home_escaped");
        }
        LeftBehind.LOGGER.info("The false home ends: {}", escaped ? "escaped through the hallway" : "he let them go");
        if (steve != null && !ex.steveOut) {
            Crossing.cameBack(server, ex, steve, inside, memory, server.overworld().getGameTime());
        } else {
            for (ServerPlayer p : inside) Crossing.wake(server, ex, p, "back");
            Crossing.finish(server, ex);
        }
        setClock(server, MORNING, true);
        reset();
    }

    /** After a restart in the middle of it: find the hallway again from the saved copy. */
    private static void restore(MinecraftServer server, ServerLevel fh) {
        LastHouse house = LastHouse.get(server);
        if (!house.taken() || house.origin == null) return;
        BlockPos corner = house.origin.above((int) SteveMemory.get(server).counter("false_home_dy"));
        houseCenter = corner.offset(house.sx / 2, 1, house.sz / 2);
        out = house.out();
        door = house.door == null ? null : corner.offset(house.door);
        if (door == null || out == null) {
            out = Direction.SOUTH;
            door = corner.offset(house.sx / 2, house.bed == null ? 1 : house.bed.getY(), house.sz - 1);
        }
        realised = true;
    }

    static List<ServerPlayer> inside(MinecraftServer server, Expedition ex) {
        List<ServerPlayer> list = new ArrayList<>();
        for (Expedition.Member m : ex.members) {
            if (m.state != Expedition.IN) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(m.id);
            if (p != null && p.isAlive() && is(p.level())) list.add(p);
        }
        return list;
    }

    private static void setClock(MinecraftServer server, long time, boolean paused) {
        var lookup = server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK);
        Optional<? extends Holder<WorldClock>> clock = lookup.get(CLOCK);
        if (clock.isEmpty()) return;
        var manager = server.clockManager();
        manager.setTotalTicks(clock.get(), time);
        manager.setRate(clock.get(), 1f);
        manager.setPaused(clock.get(), paused);
    }

    // ---- for the test command -----------------------------------------------------------------------

    public static String status() {
        Set<String> seen = new HashSet<>();
        if ((clues & SUN) != 0) seen.add("sun");
        if ((clues & LAND) != 0) seen.add("land");
        if ((clues & COMPASS) != 0) seen.add("compass");
        if ((clues & DOOR) != 0) seen.add("door");
        return "clues " + seen + ", realised " + realised + ", sitting " + sitting + ", door " + door + ", out " + out + ", end " + (door == null ? null : hallEnd());
    }

    public static @Nullable BlockPos hallStart() {
        return door == null || out == null ? null : door.relative(out, 2);
    }

    public static @Nullable BlockPos exit() {
        return door == null ? null : hallEnd();
    }

    /** Players who are in the false home without being part of it (a stale login) wake up. */
    public static boolean stray(MinecraftServer server, UUID id) {
        Expedition ex = Expedition.get(server);
        return !(ex.active && ex.phase == Expedition.FALSE_HOME && ex.isIn(id));
    }
}
