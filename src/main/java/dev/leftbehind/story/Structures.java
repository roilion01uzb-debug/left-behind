package dev.leftbehind.story;

import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Places nobody built, which show up near you as the story goes on, each with something that happens there and something to
 * work out. When each one's turn is, {@link Order} knows; the riddles themselves are in {@link Puzzles} and {@link LampHouse}.
 *
 * <ul>
 *   <li><b>The Pillars</b>: seven stone pillars in a ring, and a book that asks how many. Look away, and there are eight.</li>
 *   <li><b>The Hallway</b>: stairs going down into a long straight hallway with words on the walls, and at the end an iron
 *   door that wants to hear them. Behind it a small room someone lived in. When you reach the room, the lights behind you go
 *   out one by one.</li>
 *   <li><b>The Lamp House</b>: a line of redstone that doesn't reach its lamp. Mend it, and somebody sees the light.</li>
 *   <li><b>The Obsidian Box</b>: a closed cube of obsidian. Something inside knocks. You can knock back.</li>
 * </ul>
 *
 * Positions are saved in the story memory, like the relics.
 */
public final class Structures {
    private Structures() {}

    public enum Kind { PILLARS, HALLWAY, BOX, MACHINE }

    static final int HALL_DEPTH = 9;
    static final int HALL_LENGTH = 34;
    /** On the walls on the way in, one after the other. */
    static final String[] HALL_WORDS = {"you are", "not the", "first one", "he", "followed"};

    /** Torches still to put out in the hallway, nearest the entrance first. Not saved: it happens while you're there. */
    private static final List<BlockPos> TORCHES_OUT = new ArrayList<>();
    private static int knockCooldown;

    public static void resetTransient() {
        TORCHES_OUT.clear();
        knockCooldown = 0;
        Puzzles.resetTransient();
    }

    /** Every second, from the story director: what happens when you're there. */
    static void second(ServerLevel level, SteveMemory memory) {
        if (memory.flag("st_pillars")) pillarsSecond(level, memory);
        if (memory.flag("st_hallway")) hallwaySecond(level, memory);
        if (memory.flag("st_box")) boxSecond(level, memory);
        if (memory.flag("st_machine")) LampHouse.second(level, memory);
    }

    /** Puts out one light in the hallway, the next one every half second while it's happening. Called every tick. */
    public static void serverTick(ServerLevel level) {
        if (TORCHES_OUT.isEmpty() || level.getGameTime() % 10 != 0) return;
        while (!TORCHES_OUT.isEmpty()) {
            BlockPos pos = TORCHES_OUT.removeFirst();
            BlockState light = level.getBlockState(pos);
            boolean lamp = light.is(Blocks.REDSTONE_LAMP);
            if (!light.is(Blocks.REDSTONE_WALL_TORCH) && !(lamp && light.getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT))) continue;
            level.setBlock(pos, lamp ? Blocks.REDSTONE_LAMP.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
            for (ServerPlayer player : level.players()) {
                if (player.blockPosition().distSqr(pos) < 48 * 48) {
                    Fx.soundTo(player, Vec3.atCenterOf(pos), ModSounds.TORCH_OUT, SoundSource.BLOCKS, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.2f);
                }
            }
            return;
        }
    }

    // ---- placing ---------------------------------------------------------------------

    /**
     * Puts one somewhere near a player where there's room for it, and remembers what the ground was like. With {@code nearer},
     * the one nobody found goes first: grass again, as if it had never been there.
     */
    static boolean put(ServerLevel level, SteveMemory memory, Kind kind, boolean nearer) {
        ServerPlayer player = StoryDirector.randomPlayer(level);
        if (player == null || player.getY() < level.getSeaLevel() - 8) return false;
        int least = nearer ? 33 : 40;
        int most = nearer ? 52 : 74;
        BlockPos at = Relics.flatGround(level, player.blockPosition(), least, most, switch (kind) {
            case PILLARS, MACHINE -> 5;
            case HALLWAY, BOX -> 3;
        });
        if (at == null) return false;
        Direction dir = Direction.Plane.HORIZONTAL.getRandomDirection(level.getRandom());
        if (kind == Kind.HALLWAY && !hallwayFits(level, at, dir)) return false;
        String key = key(kind);
        if (nearer) Ground.putBack(level, key);
        Ground.cover(level, key, () -> raise(level, memory, kind, at, dir));
        return true;
    }

    /** Builds one now (the test command). It counts as the one thing that's going on. */
    public static BlockPos build(ServerLevel level, SteveMemory memory, Kind kind, BlockPos at, Direction dir) {
        Ground.forget(level, key(kind));
        raise(level, memory, kind, at, dir);
        Order.built(level, memory, key(kind));
        return at;
    }

    private static void raise(ServerLevel level, SteveMemory memory, Kind kind, BlockPos at, Direction dir) {
        String key = key(kind);
        // A new one: nothing has happened here yet.
        memory.flags.removeIf(flag -> flag.startsWith(key + "_"));
        memory.counters.keySet().removeIf(counter -> counter.startsWith(key + "_"));
        memory.setFlag(key);
        memory.setCounter(key + "_x", at.getX());
        memory.setCounter(key + "_y", at.getY());
        memory.setCounter(key + "_z", at.getZ());
        memory.setCounter(key + "_dir", dir.get2DDataValue());
        switch (kind) {
            case PILLARS -> buildPillars(level, memory, at);
            case HALLWAY -> buildHallway(level, memory, at, dir);
            case BOX -> buildBox(level, memory, at, dir);
            case MACHINE -> LampHouse.build(level, at, dir);
        }
        memory.setDirty();
        dev.leftbehind.LeftBehind.LOGGER.info("Placed {} at {}", kind, at.toShortString());
    }

    static String key(Kind kind) {
        return "st_" + kind.name().toLowerCase(java.util.Locale.ROOT);
    }

    static boolean placed(SteveMemory memory, Kind kind) {
        return memory.flag(key(kind));
    }

    static boolean found(SteveMemory memory, Kind kind) {
        return memory.flag(key(kind) + "_found");
    }

    /** What belongs to it has happened. */
    static boolean done(SteveMemory memory, Kind kind) {
        return memory.flag(key(kind) + "_done");
    }

    static BlockPos pos(SteveMemory memory, Kind kind) {
        String key = key(kind);
        return new BlockPos((int) memory.counter(key + "_x"), (int) memory.counter(key + "_y"), (int) memory.counter(key + "_z"));
    }

    static Direction dir(SteveMemory memory, Kind kind) {
        return Direction.from2DDataValue((int) memory.counter(key(kind) + "_dir"));
    }

    /** Is somebody there right now, close enough that it's about to happen, or in the middle of it? */
    static boolean somebodyAt(ServerLevel level, SteveMemory memory, Kind kind) {
        BlockPos at = pos(memory, kind);
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            if (kind == Kind.HALLWAY ? inHallway(memory, player.blockPosition(), 1) : false) return true;
            if (horizontalDistSqr(player.blockPosition(), at) < 14 * 14 && Math.abs(player.getY() - at.getY()) < 12) return true;
        }
        return false;
    }

    /** Down there: on the stairs, in the hallway or in the room, or no further than {@code beside} blocks outside its walls. */
    static boolean inHallway(SteveMemory memory, BlockPos where, int beside) {
        BlockPos at = pos(memory, Kind.HALLWAY);
        Direction dir = dir(memory, Kind.HALLWAY);
        int dx = where.getX() - at.getX();
        int dz = where.getZ() - at.getZ();
        int along = dx * dir.getStepX() + dz * dir.getStepZ();
        int across = Math.abs(dx * dir.getClockWise().getStepX() + dz * dir.getClockWise().getStepZ());
        int down = at.getY() - where.getY();
        if (along < 0 || along > HALL_DEPTH + HALL_LENGTH + 7 || down < Math.min(along, HALL_DEPTH) - 4 || down > HALL_DEPTH + 1) return false;
        return across <= (along >= HALL_DEPTH + HALL_LENGTH ? 3 : 1) + beside;
    }

    /** Somebody found it and never came back. It ends by itself, and that's worse. */
    static void leave(ServerLevel level, SteveMemory memory, Kind kind) {
        memory.setFlag(key(kind) + "_done");
        ServerPlayer player = StoryDirector.randomPlayer(level);
        BlockPos at = pos(memory, kind);
        level.getChunk(at);
        switch (kind) {
            case PILLARS -> {
                raisePillar(level, memory, (int) memory.counter("st_pillars_gap"));
                StoryLog.beat(level.getServer(), player, "pillars_alone");
            }
            case HALLWAY -> StoryLog.beat(level.getServer(), player, "hallway_alone");
            case MACHINE -> {
                LampHouse.mend(level, memory);
                StoryLog.beat(level.getServer(), player, "lamps_alone");
            }
            case BOX -> {
                Puzzles.breakOpen(level, memory);
                StoryLog.beat(level.getServer(), player, "box_alone");
                Freed.out(level, player, false);
            }
        }
    }

    /** Somewhere for the test command to put one: in front of the player, on the ground. */
    public static @Nullable BlockPos spotFor(ServerLevel level, ServerPlayer player, Kind kind) {
        Direction facing = player.getDirection();
        int ahead = kind == Kind.PILLARS ? 14 : kind == Kind.MACHINE ? 10 : 8;
        BlockPos base = player.blockPosition().relative(facing, ahead);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
        return new BlockPos(base.getX(), y, base.getZ());
    }

    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        Ground.set(level, pos, state);
    }

    static BlockState oldStone(RandomSource random) {
        int r = random.nextInt(10);
        return r < 5 ? Blocks.STONE_BRICKS.defaultBlockState() : r < 8 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
                : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
    }

    static void sign(ServerLevel level, BlockPos pos, Direction facing, String... lines) {
        set(level, pos, Blocks.DARK_OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing));
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            sign.updateText(text -> {
                var m = text.asMutable();
                for (int i = 0; i < lines.length && i < 4; i++) m.setLine(i + (lines.length == 1 ? 1 : 0), Component.literal(lines[i]));
                // You have to be able to read it down there in the dark.
                m.setColor(net.minecraft.world.item.DyeColor.LIGHT_GRAY);
                m.setTextGlowing(true);
                return m.asImmutable();
            }, SignTextSlot.FRONT);
            sign.setWaxed(true);
        }
    }

    // ---- the pillars -------------------------------------------------------------------

    static BlockPos pillarSpot(BlockPos center, int i) {
        double a = Math.PI * 2 * i / 8;
        return center.offset((int) Math.round(Math.cos(a) * 7), 0, (int) Math.round(Math.sin(a) * 7));
    }

    private static void buildPillars(ServerLevel level, SteveMemory memory, BlockPos center) {
        RandomSource random = level.getRandom();
        int gap = random.nextInt(8);
        memory.setCounter("st_pillars_gap", gap);
        for (int i = 0; i < 8; i++) if (i != gap) buildPillar(level, memory, i, pillarSpot(center, i), random);
        // The middle: a round of bare gravel, all one height, and the book.
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx * dx + dz * dz > 5) continue;
                BlockPos top = center.offset(dx, -1, dz);
                for (int down = 1; down < 4 && level.getBlockState(top.below(down)).canBeReplaced(); down++) set(level, top.below(down), Blocks.COBBLESTONE.defaultBlockState());
                set(level, top, Blocks.GRAVEL.defaultBlockState());
                for (int up = 1; up < 4; up++) if (!level.getBlockState(top.above(up)).isAir()) set(level, top.above(up), Blocks.AIR.defaultBlockState());
            }
        }
        Puzzles.buildCount(level, memory, center, gap);
    }

    private static void buildPillar(ServerLevel level, SteveMemory memory, int i, BlockPos spot, RandomSource random) {
        int y = Places.groundY(level, spot.getX(), spot.getZ());
        BlockPos base = new BlockPos(spot.getX(), y, spot.getZ());
        int height = 5 + random.nextInt(4);
        for (int dy = -3; dy < height; dy++) {
            BlockState s = random.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            if (dy < 0 && !level.getBlockState(base.above(dy)).canBeReplaced()) continue;
            set(level, base.above(dy), s);
        }
        set(level, base.above(height), Blocks.REDSTONE_TORCH.defaultBlockState());
        memory.setCounter("st_pillars_top" + i, y + height);
    }

    /** The eighth. */
    static void raisePillar(ServerLevel level, SteveMemory memory, int gap) {
        buildPillar(level, memory, gap, pillarSpot(pos(memory, Kind.PILLARS), gap), level.getRandom());
    }

    private static void pillarsSecond(ServerLevel level, SteveMemory memory) {
        BlockPos center = pos(memory, Kind.PILLARS);
        Puzzles.countSecond(level, memory, center);
        if (memory.flag("st_pillars_done")) return;
        boolean inRing = false;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            double d = horizontalDistSqr(player.blockPosition(), center);
            if (d < 6 * 6 && Math.abs(player.getY() - center.getY()) < 8) inRing = true;
            if (d > 12 * 12 || Math.abs(player.getY() - center.getY()) > 16) continue;
            if (memory.setFlag("st_pillars_found")) {
                Journal.unlock(level.getServer(), "note_pillars");
                StoryLog.beat(level.getServer(), player, "pillars");
                Notice.raise(player, 12f, Notice.Why.COUNTED);
                Progress.grant(player, "relic");
                OriginalSteve steve = nearSteve(level, player);
                if (steve != null) Reactions.story(steve, "pillars", 60, "Don't count them. He likes it when you count them.",
                        "Seven. There's always seven. Until there isn't.");
            }
            if (d > 6 * 6 || Math.abs(player.getY() - center.getY()) > 8) continue;
            // Standing in the ring with his back to the gap: the gap fills in. Or somebody has told the book how many.
            int gap = (int) memory.counter("st_pillars_gap");
            BlockPos gapPos = pillarSpot(center, gap);
            Vec3 toGap = Vec3.atCenterOf(gapPos).subtract(player.position());
            Vec3 view = player.getViewVector(1f);
            boolean lookingAtGap = new Vec3(view.x, 0, view.z).normalize().dot(new Vec3(toGap.x, 0, toGap.z).normalize()) > 0.3;
            boolean told = memory.flag("st_pillars_told");
            if (lookingAtGap && !told) {
                memory.setCounter("st_pillars_away", 0);
                continue;
            }
            // Reading takes a while: he waits until you have had the book open for a bit.
            if (!told && memory.addCounter("st_pillars_away", 1) < 12) continue;
            raisePillar(level, memory, gap);
            memory.setFlag("st_pillars_done");
            Fx.soundTo(player, Vec3.atCenterOf(gapPos), ModSounds.STONE_GRIND, SoundSource.BLOCKS, 1.0f, 0.8f);
            Herobrine.whisper(player, "eight. count again");
            Fx.shake(player, 10);
            return;
        }
        // Step out of the ring and it starts again: it only happens while you stand there with your back to it.
        if (!inRing && memory.counter("st_pillars_away") != 0) memory.setCounter("st_pillars_away", 0);
    }

    // ---- the hallway -------------------------------------------------------------------

    private static boolean hallwayFits(ServerLevel level, BlockPos at, Direction dir) {
        BlockPos end = at.relative(dir, HALL_DEPTH + HALL_LENGTH + 9);
        if (!(level.hasChunkAt(end) && level.hasChunkAt(at.relative(dir.getClockWise(), 6)) && level.hasChunkAt(at.relative(dir.getCounterClockWise(), 6))
                && at.getY() - HALL_DEPTH - 2 > level.getMinY() + 4)) return false;
        return !builtAlong(level, at, dir);
    }

    /** Does the way down and along run through something somebody made (a mine, a cellar, a base)? */
    public static boolean builtAlong(ServerLevel level, BlockPos at, Direction dir) {
        Direction right = dir.getClockWise();
        int length = HALL_DEPTH + HALL_LENGTH + 8;
        for (int i = 0; i < length; i++) {
            int down = Math.min(i + 1, HALL_DEPTH);
            int half = i >= HALL_DEPTH + HALL_LENGTH - 1 ? 4 : 2;
            BlockPos c = at.relative(dir, i).below(down);
            for (int l = -half; l <= half; l++) {
                for (int h = -1; h <= 5; h++) {
                    if (Places.made(level.getBlockState(c.relative(right, l).above(h)))) return true;
                }
            }
        }
        return false;
    }

    /** One slice of the tunnel, across its width: walls, floor, ceiling, and air inside. */
    private static void slice(ServerLevel level, BlockPos center, Direction dir, int halfWidth, int height, @Nullable BlockState floor, RandomSource random) {
        Direction right = dir.getClockWise();
        for (int l = -halfWidth - 1; l <= halfWidth + 1; l++) {
            BlockPos column = center.relative(right, l);
            for (int h = -1; h <= height; h++) {
                BlockPos p = column.above(h);
                boolean shell = Math.abs(l) == halfWidth + 1 || h == -1 || h == height;
                if (h == -1 && Math.abs(l) <= halfWidth && floor != null) set(level, p, floor);
                else set(level, p, shell ? oldStone(random) : Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void buildHallway(ServerLevel level, SteveMemory memory, BlockPos at, Direction dir) {
        RandomSource random = level.getRandom();
        Direction right = dir.getClockWise();
        BlockState stairs = Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, dir.getOpposite());
        // Down: one step per block.
        for (int i = 0; i < HALL_DEPTH; i++) slice(level, at.relative(dir, i).below(i + 1), dir, 1, 4, stairs, random);
        // The entrance looks like it was always there: a stone frame around the top step.
        for (int h = 0; h <= 3; h++) {
            set(level, at.relative(right, 2).above(h), oldStone(random));
            set(level, at.relative(right, -2).above(h), oldStone(random));
        }
        for (int l = -2; l <= 2; l++) set(level, at.relative(right, l).above(3), oldStone(random));
        // Along: long and straight, lit red, with words on the walls.
        BlockPos start = at.relative(dir, HALL_DEPTH).below(HALL_DEPTH);
        for (int i = 0; i < HALL_LENGTH; i++) {
            BlockPos c = start.relative(dir, i);
            slice(level, c, dir, 1, 3, null, random);
            if (i % 6 == 3) {
                set(level, c.relative(right, 1).above(1),
                        Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING, right.getOpposite()));
            }
            int word = (i - 5) / 6;
            if (i >= 5 && (i - 5) % 6 == 0 && word < HALL_WORDS.length) {
                sign(level, c.relative(right, -1).above(1), right, HALL_WORDS[word]);
            }
        }
        // The room at the end: somebody's first night, underground.
        BlockPos room = start.relative(dir, HALL_LENGTH + 3);
        for (int f = -3; f <= 3; f++) slice(level, room.relative(dir, f), dir, 3, 4, null, random);
        for (int l = -4; l <= 4; l++) for (int h = -1; h <= 4; h++) set(level, room.relative(dir, 4).relative(right, l).above(h), oldStone(random));
        // The room is wider and higher than the hallway: the wall you come through goes all the way across.
        for (int l = -4; l <= 4; l++) for (int h = -1; h <= 4; h++) if (Math.abs(l) > 2 || h > 3) set(level, room.relative(dir, -4).relative(right, l).above(h), oldStone(random));
        // A doorway into it from the hallway.
        for (int h = 0; h < 3; h++) set(level, room.relative(dir, -4).above(h), Blocks.AIR.defaultBlockState());
        for (int l = -1; l <= 1; l++) for (int h = 0; h < 3; h++) set(level, room.relative(dir, -4).relative(right, l).above(h), Blocks.AIR.defaultBlockState());
        BlockPos bedFoot = room.relative(dir, 2).relative(right, -2);
        BlockPos bedHead = bedFoot.relative(dir);
        set(level, bedFoot, Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, dir).setValue(BedBlock.PART, BedPart.FOOT));
        set(level, bedHead, Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, dir).setValue(BedBlock.PART, BedPart.HEAD));
        set(level, room.relative(dir, 3).relative(right, 2), Blocks.CRAFTING_TABLE.defaultBlockState());
        set(level, room.relative(dir, 3).relative(right, 1),
                Blocks.FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir.getOpposite()));
        BlockPos chestPos = room.relative(dir, 3);
        set(level, chestPos, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, dir.getOpposite()));
        if (level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
            chest.setItem(13, Journal.tornPage("page_hall"));
            chest.setItem(10, new ItemStack(Items.WOODEN_SWORD));
            chest.setItem(11, new ItemStack(Items.ROTTEN_FLESH, 3));
            chest.setItem(15, new ItemStack(Items.COAL, 5));
            chest.setItem(16, new ItemStack(Items.STRING, 2));
            chest.setItem(4, Journal.tornPage("page_lamps"));
        }
        set(level, room.relative(dir, 3).above(2).relative(right, -1),
                Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING, dir.getOpposite()));
        sign(level, room.relative(dir, 3).above(1).relative(right, -1), dir.getOpposite(), "this was", "my room");
        Puzzles.buildDoor(level, memory, start, dir);
    }

    private static void hallwaySecond(ServerLevel level, SteveMemory memory) {
        BlockPos at = pos(memory, Kind.HALLWAY);
        Direction dir = dir(memory, Kind.HALLWAY);
        BlockPos start = at.relative(dir, HALL_DEPTH).below(HALL_DEPTH);
        BlockPos room = start.relative(dir, HALL_LENGTH + 3);
        for (ServerPlayer player : level.players()) {
            if (!memory.flag("st_hallway_found") && (player.blockPosition().distSqr(at) < 8 * 8 || inHallway(memory, player.blockPosition(), 0))) {
                memory.setFlag("st_hallway_found");
                Journal.unlock(level.getServer(), "note_hallway");
                StoryLog.beat(level.getServer(), player, "hallway");
                OriginalSteve steve = nearSteve(level, player);
                if (steve != null) Reactions.story(steve, "hallway", 60, "I know where that goes. I don't want to. I know.",
                        "Stairs. Down. I dug those. Didn't I?");
            }
            if (memory.flag("st_hallway_done") || player.blockPosition().distSqr(room) > 4 * 4) continue;
            // You made it to the room. The lights go out behind you, from the far end.
            memory.setFlag("st_hallway_done");
            TORCHES_OUT.clear();
            Direction right = dir.getClockWise();
            for (int i = 0; i < HALL_LENGTH; i++) {
                if (i % 6 == 3) TORCHES_OUT.add(start.relative(dir, i).relative(right, 1).above(1));
            }
            for (int i = 0; i < HALL_WORDS.length; i++) TORCHES_OUT.add(Puzzles.doorLamp(start, dir, i));
            memory.setFlag("st_hallway_open");
            Herobrine.whisper(player, "you walked all this way");
            Fx.soundTo(player, Vec3.atCenterOf(start), ModSounds.FAR_STEPS, SoundSource.HOSTILE, 1.0f, 1.0f);
            if (memory.highestTrust() >= 20f) Journal.unlock(level.getServer(), "mem_hallway");
            OriginalSteve steve = nearSteve(level, player);
            if (steve != null) {
                SteveVoice.steve(steve, "This was my first night. I dug down because up there, everything could see me.");
                memory.addSanity(-3f);
            }
            return;
        }
    }

    // ---- the obsidian box ---------------------------------------------------------------

    private static void buildBox(ServerLevel level, SteveMemory memory, BlockPos at, Direction dir) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = -1; dy <= 4; dy++) {
                    boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy == -1 || dy == 3;
                    BlockPos p = at.offset(dx, dy, dz);
                    if (dy == 4) {
                        if (!level.getBlockState(p).isAir()) set(level, p, Blocks.AIR.defaultBlockState());
                        continue;
                    }
                    set(level, p, shell ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
                BlockPos under = at.offset(dx, -2, dz);
                if (level.getBlockState(under).canBeReplaced()) set(level, under, Blocks.OBSIDIAN.defaultBlockState());
            }
        }
        // Inside, in the dark: someone kept count on the walls.
        set(level, at.offset(0, 0, 1), Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        if (level.getBlockEntity(at.offset(0, 0, 1)) instanceof ChestBlockEntity chest) {
            chest.setItem(13, Journal.tornPage("page_box"));
            chest.setItem(4, new ItemStack(Items.FLINT_AND_STEEL));
        }
        sign(level, at.offset(1, 1, 0), Direction.WEST, "it is quiet", "in here");
        sign(level, at.offset(-1, 1, 0), Direction.EAST, "IIII IIII", "IIII IIII", "IIII IIII", "IIII II");
        set(level, at.offset(0, 2, -1), Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING, Direction.SOUTH));
        // He got out before you ever saw it: it stands open, broken from the inside.
        if (memory.flag(HerobrineMind.FREE)) Puzzles.breakOpen(level, memory);
        else Puzzles.buildKnocker(level, at, dir);
    }

    private static void boxSecond(ServerLevel level, SteveMemory memory) {
        BlockPos at = pos(memory, Kind.BOX);
        if (memory.flag("st_box_done")) return;
        boolean opened = false;
        for (int dx = -2; dx <= 2 && !opened; dx++) {
            for (int dz = -2; dz <= 2 && !opened; dz++) {
                for (int dy = -1; dy <= 3 && !opened; dy++) {
                    boolean shell = Math.abs(dx) == 2 || Math.abs(dz) == 2 || dy == -1 || dy == 3;
                    if (shell && level.hasChunkAt(at) && !level.getBlockState(at.offset(dx, dy, dz)).is(Blocks.OBSIDIAN)) opened = true;
                }
            }
        }
        for (ServerPlayer player : level.players()) {
            double d = player.blockPosition().distSqr(at);
            if (d > 16 * 16) continue;
            if (memory.flag(HerobrineMind.FREE) && opened) {
                if (d > 7 * 7) continue;
                memory.setFlag("st_box_found");
                memory.setFlag("st_box_done");
                Journal.unlock(level.getServer(), "note_box");
                StoryLog.beat(level.getServer(), player, "box_empty");
                OriginalSteve steve = nearSteve(level, player);
                if (steve != null) Reactions.story(steve, "box", 60, "It's open. Look at the edges. It broke outwards.");
                return;
            }
            if (memory.setFlag("st_box_found")) {
                Journal.unlock(level.getServer(), "note_box");
                StoryLog.beat(level.getServer(), player, "box");
                OriginalSteve steve = nearSteve(level, player);
                if (steve != null) Reactions.story(steve, "box", 60, "Don't open it. Someone wanted it closed. Maybe it was me.",
                        "Leave it. Please. It's quiet when it's closed.");
            }
            if (opened) {
                memory.setFlag("st_box_done");
                StoryLog.beat(level.getServer(), player, "box_open");
                Notice.raise(player, 25f, Notice.Why.BOX);
                Herobrine.whisper(player, "you let it out");
                Freed.out(level, player, true);
                Fx.staticFlash(player, 12);
                memory.addSanity(-6f);
                OriginalSteve steve = nearSteve(level, player);
                if (steve != null) SteveVoice.steve(steve, "You opened it. ...It's empty. Why is it empty? Where did it go?");
                return;
            }
            // Something inside knocks when you come close. It stops when you stand right next to it.
            if (d < 10 * 10 && d > 3 * 3 && !Puzzles.knocking() && --knockCooldown <= 0) {
                knockCooldown = 3 + level.getRandom().nextInt(4);
                Fx.soundTo(player, Vec3.atCenterOf(at.above()), ModSounds.KNOCK, SoundSource.HOSTILE, 1.0f, 0.75f + level.getRandom().nextFloat() * 0.2f);
            }
        }
    }

    // ---- helpers ----------------------------------------------------------------------

    static @Nullable OriginalSteve nearSteve(ServerLevel level, ServerPlayer player) {
        OriginalSteve steve = StoryDirector.findSteve(level);
        return steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 24 * 24 ? steve : null;
    }

    static double horizontalDistSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
