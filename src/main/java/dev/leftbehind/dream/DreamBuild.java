package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.registry.ModBlocks;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * The places that were built by hand: the House of Four, where you wake up, and the Foundation Pyramid.
 * Each is drawn once into a map of blocks, and every chunk places its own share while the world is generated.
 */
public final class DreamBuild {
    public static final ResourceKey<LootTable> HOUSE_CHEST = ResourceKey.create(Registries.LOOT_TABLE, DreamWorld.id("chests/house_of_four"));
    public static final ResourceKey<LootTable> PYRAMID_CHEST = ResourceKey.create(Registries.LOOT_TABLE, DreamWorld.id("chests/foundation_pyramid"));

    /** The floor of the house (the block you stand on is FLOOR). */
    public static final int FLOOR = DreamWorld.HOUSE_Y + 1;
    /** Where each sleeper stands when they arrive, beside a bed: Steve first. */
    public static final BlockPos[] ARRIVALS = {
            new BlockPos(36, FLOOR + 1, 50), new BlockPos(38, FLOOR + 1, 50), new BlockPos(42, FLOOR + 1, 50), new BlockPos(44, FLOOR + 1, 50),
            new BlockPos(40, FLOOR + 1, 48), new BlockPos(37, FLOOR + 1, 47), new BlockPos(43, FLOOR + 1, 47), new BlockPos(40, FLOOR + 1, 46)};
    /** Just outside the red door. */
    public static final BlockPos DOORSTEP = new BlockPos(40, FLOOR, 41);
    public static final BlockPos PYRAMID_DOOR = new BlockPos(DreamWorld.PYRAMID_X - DreamWorld.PYRAMID_HALF - 1, DreamWorld.PYRAMID_Y + 1, DreamWorld.PYRAMID_Z);

    private static Map<Long, BlockState> blocks;
    private static final Map<Long, ResourceKey<LootTable>> CHESTS = new HashMap<>();

    private DreamBuild() {}

    /** Places this chunk's share of the buildings. */
    public static void place(WorldGenLevel level, ChunkAccess chunk) {
        Map<Long, BlockState> all = blueprint();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        // Quick reject: nothing built near this chunk.
        if (!near(minX, minZ, DreamWorld.HOUSE_X, DreamWorld.HOUSE_Z, 24) && !near(minX, minZ, DreamWorld.PYRAMID_X, DreamWorld.PYRAMID_Z, 30)) return;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Map.Entry<Long, BlockState> e : all.entrySet()) {
            pos.set(e.getKey());
            if (pos.getX() < minX || pos.getX() >= minX + 16 || pos.getZ() < minZ || pos.getZ() >= minZ + 16) continue;
            level.setBlock(pos, e.getValue(), 2);
            ResourceKey<LootTable> loot = CHESTS.get(e.getKey());
            if (loot != null) RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos.immutable(), loot);
        }
    }

    private static boolean near(int minX, int minZ, int x, int z, int r) {
        return x + r >= minX && x - r < minX + 16 && z + r >= minZ && z - r < minZ + 16;
    }

    private static synchronized Map<Long, BlockState> blueprint() {
        if (blocks == null) {
            Map<Long, BlockState> map = new LinkedHashMap<>();
            house(map);
            pyramid(map);
            blocks = map;
            LeftBehind.LOGGER.info("The World That Left Behind: house at y {}, pyramid at y {}", DreamWorld.HOUSE_Y, DreamWorld.PYRAMID_Y);
        }
        return blocks;
    }

    private static void set(Map<Long, BlockState> map, int x, int y, int z, BlockState state) {
        map.put(BlockPos.asLong(x, y, z), state);
    }

    // ---- the House of Four -------------------------------------------------------------------------

    /**
     * A plain wooden house of the oldest kind: plank walls on a cobblestone footing, log corners, a steep roof,
     * four beds in a row and a red door. Thirteen by eleven, the door in the middle of the north wall.
     */
    private static void house(Map<Long, BlockState> m) {
        int f = FLOOR;
        int x0 = 34;
        int x1 = 46;
        int z0 = 43;
        int z1 = 53;
        // Clear the ground: no tree grows through the roof.
        for (int x = x0 - 2; x <= x1 + 2; x++)
            for (int z = z0 - 2; z <= z1 + 2; z++)
                for (int y = f; y <= f + 13; y++) set(m, x, y, z, Blocks.AIR.defaultBlockState());
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState log = Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState glass = Blocks.GLASS_PANE.defaultBlockState();
        // Footing and floor.
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
                set(m, x, f - 1, z, cobble);
                set(m, x, f, z, edge ? (DreamGenerator.hash(x, z) % 3 == 0 ? mossy : cobble) : Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        // Walls.
        for (int y = f + 1; y <= f + 4; y++) {
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    boolean edgeX = x == x0 || x == x1;
                    boolean edgeZ = z == z0 || z == z1;
                    if (!edgeX && !edgeZ) continue;
                    set(m, x, y, z, edgeX && edgeZ ? log : planks);
                }
            }
        }
        // Windows: two to the north (looking at the walls), one to the south, two each side.
        for (int y = f + 2; y <= f + 3; y++) {
            for (int x : new int[]{37, 43}) set(m, x, y, z0, glass);
            set(m, 40, y, z1, glass);
            for (int z : new int[]{46, 50}) {
                set(m, x0, y, z, glass);
                set(m, x1, y, z, glass);
            }
        }
        // The red door.
        BlockState door = Blocks.MANGROVE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
        set(m, 40, f + 1, z0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(m, 40, f + 2, z0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(m, 40, f, z0 - 1, Blocks.COBBLESTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        // Ceiling beams.
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                boolean beam = x == x0 || x == x1 || (x - x0) % 4 == 0;
                set(m, x, f + 5, z, beam ? Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z) : planks);
            }
        }
        // The roof: steep, ridge running east to west, gables of plank.
        BlockState north = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
        BlockState south = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        int mid = (z0 + z1) / 2;
        for (int step = 0; step <= mid - z0 + 1; step++) {
            int y = f + 5 + step;
            int zn = z0 - 1 + step;
            int zs = z1 + 1 - step;
            for (int x = x0 - 1; x <= x1 + 1; x++) {
                if (zn < zs) {
                    set(m, x, y, zn, north);
                    set(m, x, y, zs, south);
                    if (x >= x0 && x <= x1 && (x == x0 || x == x1)) {
                        for (int z = zn + 1; z < zs; z++) set(m, x, y, z, planks);
                    }
                } else {
                    set(m, x, y, zn, Blocks.SPRUCE_SLAB.defaultBlockState());
                }
            }
        }
        // Four beds against the south wall. Steve, Rana, then Black Steve and Beast Boy on the other side of the chest.
        bed(m, 36, f + 1, DyeColor.CYAN);
        bed(m, 38, f + 1, DyeColor.RED);
        bed(m, 42, f + 1, DyeColor.BLACK);
        bed(m, 44, f + 1, DyeColor.BROWN);
        set(m, 40, f + 1, 52, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        CHESTS.put(BlockPos.asLong(40, f + 1, 52), HOUSE_CHEST);
        // The things on the north side: a workbench, a furnace, a little table with a rose on it.
        set(m, 35, f + 1, 44, Blocks.CRAFTING_TABLE.defaultBlockState());
        set(m, 36, f + 1, 44, Blocks.FURNACE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        set(m, 45, f + 1, 44, Blocks.BOOKSHELF.defaultBlockState());
        set(m, 44, f + 1, 44, Blocks.OAK_FENCE.defaultBlockState());
        set(m, 44, f + 2, 44, Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
        set(m, 45, f + 2, 44, ModBlocks.POTTED_OLD_ROSE.defaultBlockState());
        // Light.
        BlockState torch = Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH);
        set(m, 38, f + 3, z0 + 1, torch);
        set(m, 42, f + 3, z0 + 1, torch);
        set(m, 40, f + 3, z1 - 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        // A worn rug down the middle.
        for (int z = 45; z <= 50; z++) set(m, 40, f + 1, z, Blocks.CARPET.brown().defaultBlockState());
    }

    private static void bed(Map<Long, BlockState> m, int x, int y, DyeColor color) {
        BlockState bed = Blocks.BED.pick(color).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        set(m, x, y, 52, bed.setValue(BedBlock.PART, BedPart.HEAD));
        set(m, x, y, 51, bed.setValue(BedBlock.PART, BedPart.FOOT));
    }

    // ---- the Foundation Pyramid --------------------------------------------------------------------

    /** Brick, stepped, solid but for one passage from the west and a small room in the middle. */
    private static void pyramid(Map<Long, BlockState> m) {
        int cx = DreamWorld.PYRAMID_X;
        int cz = DreamWorld.PYRAMID_Z;
        int base = DreamWorld.PYRAMID_Y;
        int half = DreamWorld.PYRAMID_HALF;
        BlockState brick = Blocks.BRICKS.defaultBlockState();
        for (int x = cx - half - 3; x <= cx + half + 3; x++)
            for (int z = cz - half - 3; z <= cz + half + 3; z++)
                for (int y = base + 1; y <= base + half + 3; y++) set(m, x, y, z, Blocks.AIR.defaultBlockState());
        for (int k = 0; k <= half; k++) {
            int r = half - k;
            int y = base + 1 + k;
            for (int x = cx - r; x <= cx + r; x++)
                for (int z = cz - r; z <= cz + r; z++) set(m, x, y, z, brick);
        }
        for (int x = cx - half; x <= cx + half; x++)
            for (int z = cz - half; z <= cz + half; z++) set(m, x, base, z, brick);
        // The room.
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int z = cz - 3; z <= cz + 3; z++)
                for (int y = base + 1; y <= base + 4; y++) set(m, x, y, z, Blocks.AIR.defaultBlockState());
        // The passage from the west.
        for (int x = cx - half - 1; x < cx - 3; x++)
            for (int y = base + 1; y <= base + 2; y++) set(m, x, y, cz, Blocks.AIR.defaultBlockState());
        set(m, cx + 2, base + 1, cz, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.WEST));
        CHESTS.put(BlockPos.asLong(cx + 2, base + 1, cz), PYRAMID_CHEST);
        set(m, cx, base + 1, cz, ModBlocks.OLD_ROSE.defaultBlockState());
        set(m, cx, base, cz, Blocks.GRASS_BLOCK.defaultBlockState());
    }
}
