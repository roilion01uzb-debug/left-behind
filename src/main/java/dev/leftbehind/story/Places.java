package dev.leftbehind.story;

import dev.leftbehind.entity.SteveHome;
import dev.leftbehind.memory.SteveMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

/**
 * Where the story is allowed to put things. The places nobody built never land on something somebody did: your base,
 * Steve's house, or another one of them.
 */
public final class Places {
    private Places() {}

    private static final String[] RELICS = {"tree", "house", "pyramid", "zero", "pillar"};
    private static final String[] STRUCTURES = {"st_pillars", "st_hallway", "st_machine", "st_box"};

    /** Something a person put there: the blocks you build with, light with, sleep and keep things in. */
    public static boolean made(BlockState s) {
        return s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN) || s.is(BlockTags.BEDS) || s.is(BlockTags.PLANKS)
                || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.STAIRS) || s.is(BlockTags.SLABS)
                || s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS)
                || s.is(Blocks.COBBLESTONE) || s.is(Blocks.GLASS) || s.is(Blocks.GLASS_PANE) || s.is(Blocks.STONE_BRICKS)
                || s.is(Blocks.BRICKS) || s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE) || s.is(Blocks.CHEST)
                || s.is(Blocks.BARREL) || s.is(Blocks.LADDER) || s.is(Blocks.CAMPFIRE) || s.is(BlockTags.RAILS)
                || s.is(BlockTags.SIGNS) || s.is(Blocks.SMOOTH_STONE) || s.is(Blocks.POLISHED_ANDESITE);
    }

    /** Built things on the ground anywhere in a square around a spot (every column, the top few blocks: a wall is one block wide). */
    public static boolean builtNear(ServerLevel level, BlockPos center, int radius) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int x = center.getX() + dx;
                int z = center.getZ() + dz;
                if (!level.hasChunkAt(p.set(x, 0, z))) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = top - 1; y >= top - 5; y--) {
                    if (made(level.getBlockState(p.set(x, y, z)))) return true;
                }
            }
        }
        return false;
    }

    /** Too close to his house, to one of the old things, or to one of the places? */
    public static boolean nearOther(SteveMemory memory, BlockPos pos, int dist) {
        BlockPos home = SteveHome.center(memory);
        if (home != null && horizontal(home, pos) < 48 * 48) return true;
        for (String id : RELICS) {
            String key = "relic_" + id;
            if (memory.flag(key) && horizontal(at(memory, key), pos) < (double) dist * dist) return true;
        }
        for (String key : STRUCTURES) {
            if (memory.flag(key) && horizontal(at(memory, key), pos) < (double) dist * dist) return true;
        }
        return false;
    }

    /** The real ground under a spot: through trunks and leaves, not on top of a tree. */
    public static int groundY(ServerLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y - 1, z);
        while (p.getY() > level.getMinY() + 1) {
            BlockState s = level.getBlockState(p);
            if (!(s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.canBeReplaced())) break;
            p.move(0, -1, 0);
        }
        return p.getY() + 1;
    }

    private static BlockPos at(SteveMemory memory, String key) {
        return new BlockPos((int) memory.counter(key + "_x"), (int) memory.counter(key + "_y"), (int) memory.counter(key + "_z"));
    }

    private static double horizontal(BlockPos a, @Nullable BlockPos b) {
        if (b == null) return Double.MAX_VALUE;
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
