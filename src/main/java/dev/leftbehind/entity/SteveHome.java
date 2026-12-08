package dev.leftbehind.entity;

import dev.leftbehind.memory.SteveMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve's own house, as he remembers it: where he put it, which way the door faces, and when. He picks the spot once.
 * If the build is cut short (he dies, you drag him off) he comes back to the same spot and carries on, and if the house
 * gets broken he mends it there. He never starts a second one somewhere else.
 *
 * <p>Kept in {@link SteveMemory}: flag {@code home_site} once a spot is chosen, flag {@code steve_home} once it's
 * finished, counters {@code home_x/y/z} (the corner), {@code home_front} (the door's side, plus one) and
 * {@code home_day} (the day he finished it).
 */
public final class SteveHome {
    /** The house is 7 wide and 3 high (see {@link SteveBuild}). */
    public static final int SIZE = 7;
    public static final int HEIGHT = 3;

    private SteveHome() {}

    /** The corner of his house (or the spot he started it on), or null if he never chose one. */
    public static @Nullable BlockPos origin(SteveMemory memory) {
        if (!memory.flag("steve_home") && !memory.flag("home_site")) return null;
        return new BlockPos((int) memory.counter("home_x"), (int) memory.counter("home_y"), (int) memory.counter("home_z"));
    }

    public static boolean built(SteveMemory memory) {
        return memory.flag("steve_home");
    }

    public static @Nullable BlockPos center(SteveMemory memory) {
        BlockPos o = origin(memory);
        return o == null ? null : o.offset(SIZE / 2, 0, SIZE / 2);
    }

    /** He chose this spot. From now on it's the only place his house goes. */
    public static void remember(SteveMemory memory, BlockPos origin, Direction front) {
        memory.setFlag("home_site");
        memory.setCounter("home_x", origin.getX());
        memory.setCounter("home_y", origin.getY());
        memory.setCounter("home_z", origin.getZ());
        memory.setCounter("home_front", front.get3DDataValue() + 1);
    }

    /** Which side the door is on. Houses from before 0.9.1 didn't keep it: then he looks for the door. */
    public static Direction front(ServerLevel level, SteveMemory memory) {
        long saved = memory.counter("home_front");
        if (saved > 0) {
            Direction d = Direction.from3DDataValue((int) saved - 1);
            if (d.getAxis().isHorizontal()) return d;
        }
        BlockPos o = origin(memory);
        if (o != null && level.hasChunkAt(o)) {
            int m = SIZE / 2;
            if (level.getBlockState(o.offset(m, 0, 0)).getBlock() instanceof DoorBlock) return Direction.NORTH;
            if (level.getBlockState(o.offset(m, 0, SIZE - 1)).getBlock() instanceof DoorBlock) return Direction.SOUTH;
            if (level.getBlockState(o.offset(0, 0, m)).getBlock() instanceof DoorBlock) return Direction.WEST;
            if (level.getBlockState(o.offset(SIZE - 1, 0, m)).getBlock() instanceof DoorBlock) return Direction.EAST;
        }
        return Direction.SOUTH;
    }

    /** The doorway, on the ground. */
    public static @Nullable BlockPos door(ServerLevel level, SteveMemory memory) {
        BlockPos o = origin(memory);
        if (o == null) return null;
        int m = SIZE / 2;
        return switch (front(level, memory)) {
            case NORTH -> o.offset(m, 0, 0);
            case WEST -> o.offset(0, 0, m);
            case EAST -> o.offset(SIZE - 1, 0, m);
            default -> o.offset(m, 0, SIZE - 1);
        };
    }

    /** Just outside the door, where he stands when he comes out in the morning. */
    public static @Nullable BlockPos doorstep(ServerLevel level, SteveMemory memory) {
        BlockPos door = door(level, memory);
        return door == null ? null : door.relative(front(level, memory), 2);
    }

    public static boolean inside(SteveMemory memory, Vec3 pos) {
        BlockPos o = origin(memory);
        if (o == null) return false;
        return pos.x >= o.getX() + 1 && pos.x < o.getX() + SIZE - 1 && pos.z >= o.getZ() + 1 && pos.z < o.getZ() + SIZE - 1
                && pos.y >= o.getY() - 0.5 && pos.y < o.getY() + HEIGHT;
    }

    /** His bed, if it's still in there: the head end. */
    public static @Nullable BlockPos bed(ServerLevel level, SteveMemory memory) {
        BlockPos o = origin(memory);
        if (o == null || !level.hasChunkAt(o)) return null;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(1, 0, 1), o.offset(SIZE - 2, 0, SIZE - 2))) {
            BlockState st = level.getBlockState(p);
            if (st.getBlock() instanceof BedBlock && st.getValue(BedBlock.PART) == BedPart.HEAD) return p.immutable();
        }
        return null;
    }

    /** "That way", from where you stand: north, south, east or west, or "right here". */
    public static String direction(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (dx * dx + dz * dz < 6 * 6) return "right here";
        if (Math.abs(dx) > Math.abs(dz)) return dx > 0 ? "east" : "west";
        return dz > 0 ? "south" : "north";
    }
}
