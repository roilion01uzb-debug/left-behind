package dev.leftbehind.dream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.LeftBehind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * The Last House: the first shelter anyone slept in with Steve, as it was that night. The dimension kept a copy.
 *
 * <p>The copy is taken the first time players sleep beside him for a crossing: the room around the bed, walls,
 * floor and roof, block for block (never what's inside the chests). In the sixth crossing it stands in Hell, where
 * there is no morning. In the seventh, he uses it to make something that looks like home.
 */
public final class LastHouse extends SavedData {
    public static final Codec<LastHouse> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.optionalFieldOf("origin").forGetter(h -> Optional.ofNullable(h.origin)),
            Codec.INT.optionalFieldOf("sx", 0).forGetter(h -> h.sx),
            Codec.INT.optionalFieldOf("sy", 0).forGetter(h -> h.sy),
            Codec.INT.optionalFieldOf("sz", 0).forGetter(h -> h.sz),
            BlockState.CODEC.listOf().optionalFieldOf("palette", List.of()).forGetter(h -> h.palette),
            Codec.INT.listOf().optionalFieldOf("blocks", List.of()).forGetter(h -> h.blocks),
            BlockPos.CODEC.optionalFieldOf("bed").forGetter(h -> Optional.ofNullable(h.bed)),
            BlockPos.CODEC.optionalFieldOf("door").forGetter(h -> Optional.ofNullable(h.door)),
            Codec.INT.optionalFieldOf("door_out", -1).forGetter(h -> h.doorOut),
            BlockPos.CODEC.optionalFieldOf("hell").forGetter(h -> Optional.ofNullable(h.hell)),
            Codec.LONG.optionalFieldOf("taken_day", 0L).forGetter(h -> h.takenDay)
    ).apply(i, LastHouse::new));

    public static final SavedDataType<LastHouse> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "last_house"), LastHouse::new, CODEC, null);

    /** How far from the bed the room may reach. */
    private static final int REACH = 10;
    private static final int MAX_CELLS = 2600;
    /** Where it stands in Hell. */
    private static final int HELL_X = -60;
    private static final int HELL_Z = -146;

    /** The overworld corner (lowest x, y, z) the copy was taken from. */
    public @Nullable BlockPos origin;
    public int sx;
    public int sy;
    public int sz;
    private final List<BlockState> palette;
    private final List<Integer> blocks;
    /** The bed's foot or head, relative to the origin. */
    public @Nullable BlockPos bed;
    /** The lower half of a door in the outer wall, relative to the origin, and which way is out (a Direction's 2D index). */
    public @Nullable BlockPos door;
    public int doorOut;
    /** Where the copy's corner was put in Hell, once it has been. */
    public @Nullable BlockPos hell;
    public long takenDay;

    public LastHouse() {
        this(Optional.empty(), 0, 0, 0, List.of(), List.of(), Optional.empty(), Optional.empty(), -1, Optional.empty(), 0L);
    }

    private LastHouse(Optional<BlockPos> origin, int sx, int sy, int sz, List<BlockState> palette, List<Integer> blocks,
                      Optional<BlockPos> bed, Optional<BlockPos> door, int doorOut, Optional<BlockPos> hell, long takenDay) {
        this.origin = origin.orElse(null);
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.palette = new ArrayList<>(palette);
        this.blocks = new ArrayList<>(blocks);
        this.bed = bed.orElse(null);
        this.door = door.orElse(null);
        this.doorOut = doorOut;
        this.hell = hell.orElse(null);
        this.takenDay = takenDay;
    }

    public static LastHouse get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean taken() {
        return origin != null && blocks.size() == sx * sy * sz && sx > 0;
    }

    public BlockState at(int x, int y, int z) {
        return palette.get(blocks.get((y * sz + z) * sx + x));
    }

    public @Nullable Direction out() {
        return doorOut < 0 ? null : Direction.from2DDataValue(doorOut);
    }

    // ---- taking the copy -----------------------------------------------------------------------------

    /** Copies the room around this bed, if no copy has been taken yet. */
    public static void takeIfNeeded(ServerLevel level, BlockPos bed) {
        LastHouse house = get(level.getServer());
        if (house.taken()) return;
        house.take(level, bed);
    }

    /** Copies the room around a bed (or where someone is standing): everything the air inside it touches. */
    public void take(ServerLevel level, BlockPos bedPos) {
        BlockPos start = bedPos.above();
        if (!passable(level, start)) start = bedPos;
        Set<BlockPos> room = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        open.add(start);
        room.add(start);
        boolean escaped = false;
        while (!open.isEmpty() && !escaped) {
            BlockPos p = open.poll();
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (room.contains(n) || !passable(level, n)) continue;
                if (Math.abs(n.getX() - start.getX()) > REACH || Math.abs(n.getZ() - start.getZ()) > REACH
                        || n.getY() - start.getY() > 8 || start.getY() - n.getY() > 3 || room.size() > MAX_CELLS) {
                    escaped = true;
                    break;
                }
                room.add(n);
                open.add(n);
            }
        }
        int x0;
        int y0;
        int z0;
        int x1;
        int y1;
        int z1;
        if (escaped) {
            // No walls all the way round: keep a square of ground around the bed instead.
            x0 = start.getX() - 5;
            x1 = start.getX() + 5;
            z0 = start.getZ() - 5;
            z1 = start.getZ() + 5;
            y0 = start.getY() - 2;
            y1 = start.getY() + 5;
        } else {
            x0 = Integer.MAX_VALUE;
            y0 = Integer.MAX_VALUE;
            z0 = Integer.MAX_VALUE;
            x1 = Integer.MIN_VALUE;
            y1 = Integer.MIN_VALUE;
            z1 = Integer.MIN_VALUE;
            for (BlockPos p : room) {
                x0 = Math.min(x0, p.getX());
                y0 = Math.min(y0, p.getY());
                z0 = Math.min(z0, p.getZ());
                x1 = Math.max(x1, p.getX());
                y1 = Math.max(y1, p.getY());
                z1 = Math.max(z1, p.getZ());
            }
            // The walls, the floor and the roof.
            x0--;
            y0--;
            z0--;
            x1++;
            y1++;
            z1++;
            // Never smaller than a little hut.
            while (x1 - x0 < 4) { x0--; x1++; }
            while (z1 - z0 < 4) { z0--; z1++; }
            while (y1 - y0 < 3) y1++;
        }
        origin = new BlockPos(x0, Math.min(y0, bedPos.getY() - 1), z0);
        sx = x1 - x0 + 1;
        sy = y1 - origin.getY() + 1;
        sz = z1 - z0 + 1;
        palette.clear();
        blocks.clear();
        Map<BlockState, Integer> index = new HashMap<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = 0; y < sy; y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    BlockState state = copyable(level.getBlockState(m));
                    Integer k = index.get(state);
                    if (k == null) {
                        k = palette.size();
                        palette.add(state);
                        index.put(state, k);
                    }
                    blocks.add(k);
                }
            }
        }
        bed = bedPos.subtract(origin);
        findDoor();
        takenDay = level.getOverworldClockTime() / 24000L;
        setDirty();
        LeftBehind.LOGGER.info("The dimension kept a copy of the first shelter: {}x{}x{} at {}{}", sx, sy, sz, origin,
                door == null ? ", no door" : ", door at " + door.offset(origin));
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES)) return false;
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    /** What goes into the copy: the shape of things, never what's kept in them, and nothing that burns or flows. */
    private static BlockState copyable(BlockState state) {
        if (state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) return Blocks.AIR.defaultBlockState();
        if (state.is(Blocks.SPAWNER) || state.is(Blocks.TNT) || state.is(Blocks.BEDROCK)) return Blocks.STONE.defaultBlockState();
        return state;
    }

    private void findDoor() {
        door = null;
        doorOut = -1;
        for (int y = 0; y < sy - 1 && door == null; y++) {
            for (int z = 0; z < sz && door == null; z++) {
                for (int x = 0; x < sx; x++) {
                    boolean edge = x == 0 || z == 0 || x == sx - 1 || z == sz - 1;
                    if (!edge) continue;
                    BlockState s = at(x, y, z);
                    if (!(s.getBlock() instanceof DoorBlock) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
                    door = new BlockPos(x, y, z);
                    Direction out = x == 0 ? Direction.WEST : x == sx - 1 ? Direction.EAST : z == 0 ? Direction.NORTH : Direction.SOUTH;
                    doorOut = out.get2DDataValue();
                    break;
                }
            }
        }
    }

    // ---- putting it somewhere -----------------------------------------------------------------------

    /** Puts the copy down with its corner here, block for block, air included. */
    public void paste(ServerLevel level, BlockPos corner) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int cx = corner.getX() >> 4; cx <= (corner.getX() + sx) >> 4; cx++) {
            for (int cz = corner.getZ() >> 4; cz <= (corner.getZ() + sz) >> 4; cz++) level.getChunk(cx, cz);
        }
        // Solid things first, then what hangs on them.
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    for (int x = 0; x < sx; x++) {
                        BlockState s = at(x, y, z);
                        boolean attached = !s.isAir() && !s.isCollisionShapeFullBlock(level, m.set(corner.getX() + x, corner.getY() + y, corner.getZ() + z));
                        if ((pass == 0) == attached) continue;
                        level.setBlock(m.set(corner.getX() + x, corner.getY() + y, corner.getZ() + z), s,
                                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
            }
        }
    }

    /** The middle of the copy in Hell, once it's there. */
    public static @Nullable BlockPos hellCenter(MinecraftServer server) {
        LastHouse house = get(server);
        if (house.hell == null) return null;
        return house.hell.offset(house.sx / 2, 1, house.sz / 2);
    }

    /** The sixth crossing: it stands in Hell, on a piece of ground of its own. Built once. */
    public static boolean buildInHell(MinecraftServer server, ServerLevel dream) {
        LastHouse house = get(server);
        if (!house.taken()) {
            LeftBehind.LOGGER.warn("No copy of the first shelter was ever taken; the Last House can't stand in Hell.");
            return false;
        }
        if (house.hell != null) return true;
        int ground = DreamWorld.height(HELL_X, HELL_Z);
        if (ground == Integer.MIN_VALUE) ground = DreamWorld.SEA + 4;
        ground = Math.max(DreamWorld.SEA + 3, Math.min(DreamWorld.SEA + 18, ground));
        int floorY = house.bed == null ? 0 : house.bed.getY() - 1;
        // The bed's floor sits on the ground.
        BlockPos corner = new BlockPos(HELL_X - house.sx / 2, ground - Math.max(0, floorY), HELL_Z - house.sz / 2);
        for (int cx = (corner.getX() - 4) >> 4; cx <= (corner.getX() + house.sx + 4) >> 4; cx++) {
            for (int cz = (corner.getZ() - 4) >> 4; cz <= (corner.getZ() + house.sz + 4) >> 4; cz++) dream.getChunk(cx, cz);
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        // Its own ground: level, two blocks wider than the house all round, and clear above.
        for (int x = -3; x < house.sx + 3; x++) {
            for (int z = -3; z < house.sz + 3; z++) {
                int wx = corner.getX() + x;
                int wz = corner.getZ() + z;
                for (int y = ground - 8; y <= ground; y++) {
                    BlockState under = y == ground ? DreamWorld.surface(wx, wz, ground) : DreamWorld.under(wx, wz, ground);
                    BlockState have = dream.getBlockState(m.set(wx, y, wz));
                    if (have.isAir() || !have.getFluidState().isEmpty() || y == ground) dream.setBlock(m, under, flags);
                }
                for (int y = ground + 1; y <= corner.getY() + house.sy + 6; y++) {
                    if (!dream.getBlockState(m.set(wx, y, wz)).isAir()) dream.setBlock(m, Blocks.AIR.defaultBlockState(), flags);
                }
            }
        }
        house.paste(dream, corner);
        house.hell = corner;
        house.setDirty();
        LeftBehind.LOGGER.info("The Last House stands in Hell at {}", corner);
        return true;
    }

    /** Forgets where it was put (the dream folder was replaced, for instance), so it is built again. */
    public void forgetHell() {
        hell = null;
        setDirty();
    }
}
