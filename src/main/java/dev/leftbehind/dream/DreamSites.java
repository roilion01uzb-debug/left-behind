package dev.leftbehind.dream;

import dev.leftbehind.block.OldMapBlock;
import dev.leftbehind.registry.ModBlocks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * The small places of the World That Left Behind, and the big ones that stand empty until their witnesses come back
 * (0.8.3). Each is drawn once into a {@link Site}; every chunk places its own share while the world is generated.
 */
public final class DreamSites {
    /** Bump when the buildings change: an older dream is put aside and grown again (see {@link DreamReset}). */
    public static final int VERSION = 2;

    /** One built place: blocks, plus what goes in its containers and on its signs. */
    static final class Site {
        final String id;
        final Map<Long, BlockState> blocks = new LinkedHashMap<>();
        /** Placed only where the world is open (air or liquid): tunnel walls that keep water and lava out. */
        final Map<Long, BlockState> shell = new HashMap<>();
        final Map<Long, ResourceKey<LootTable>> loot = new HashMap<>();
        final Map<Long, String[]> signs = new HashMap<>();
        int minX = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        Site(String id) {
            this.id = id;
        }

        private void grow(int x, int z) {
            minX = Math.min(minX, x);
            minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x);
            maxZ = Math.max(maxZ, z);
        }

        void set(int x, int y, int z, BlockState s) {
            long k = BlockPos.asLong(x, y, z);
            blocks.put(k, s);
            shell.remove(k);
            grow(x, z);
        }

        void set(int x, int y, int z, Block b) {
            set(x, y, z, b.defaultBlockState());
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, s);
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
            fill(x0, y0, z0, x1, y1, z1, b.defaultBlockState());
        }

        void air(int x0, int y0, int z0, int x1, int y1, int z1) {
            fill(x0, y0, z0, x1, y1, z1, Blocks.AIR);
        }

        /** Clears a round space above the ground (trees, mostly). */
        void clearRound(int cx, int cz, int r, int y0, int y1) {
            for (int x = cx - r; x <= cx + r; x++)
                for (int z = cz - r; z <= cz + r; z++)
                    if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= r * r)
                        for (int y = y0; y <= y1; y++) set(x, y, z, Blocks.AIR.defaultBlockState());
        }

        void shell(int x, int y, int z, Block b) {
            long k = BlockPos.asLong(x, y, z);
            if (!blocks.containsKey(k)) shell.put(k, b.defaultBlockState());
            grow(x, z);
        }

        /** An open passage with walls and ceiling that hold back whatever is around it. */
        void passage(int x0, int y0, int z0, int x1, int y1, int z1, Block wall) {
            for (int x = Math.min(x0, x1) - 1; x <= Math.max(x0, x1) + 1; x++)
                for (int y = Math.min(y0, y1) - 1; y <= Math.max(y0, y1) + 1; y++)
                    for (int z = Math.min(z0, z1) - 1; z <= Math.max(z0, z1) + 1; z++) shell(x, y, z, wall);
            air(x0, y0, z0, x1, y1, z1);
        }

        void chest(int x, int y, int z, Direction facing, String table) {
            set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing));
            loot.put(BlockPos.asLong(x, y, z), table(table));
        }

        void barrel(int x, int y, int z, Direction facing, String table) {
            set(x, y, z, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, facing));
            loot.put(BlockPos.asLong(x, y, z), table(table));
        }

        /** A sign on a wall; facing is the way you read it from. */
        void sign(int x, int y, int z, Direction facing, String... lines) {
            set(x, y, z, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing));
            signs.put(BlockPos.asLong(x, y, z), lines);
        }

        void standingSign(int x, int y, int z, int rotation, String... lines) {
            set(x, y, z, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation));
            signs.put(BlockPos.asLong(x, y, z), lines);
        }

        void ladder(int x, int y0, int y1, int z, Direction facing) {
            for (int y = y0; y <= y1; y++) set(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing));
        }

        void lantern(int x, int y, int z, boolean hanging) {
            set(x, y, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging));
        }
    }

    private static List<Site> sites;

    private DreamSites() {}

    static ResourceKey<LootTable> table(String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, DreamWorld.id(path));
    }

    static synchronized List<Site> all() {
        if (sites == null) {
            List<Site> list = new ArrayList<>();
            list.add(garden());
            list.add(well());
            list.add(farm());
            list.add(lake());
            list.add(circle(DreamPlaces.CIRCLE_PARADISE));
            list.add(circle(DreamPlaces.CIRCLE_WOODS));
            list.add(circle(DreamPlaces.CIRCLE_HELL));
            list.add(tower(DreamPlaces.TOWER_PARADISE));
            list.add(tower(DreamPlaces.TOWER_WOODS));
            list.add(tower(DreamPlaces.TOWER_HELL));
            list.add(tower(DreamPlaces.TOWER_REMAINS));
            list.add(lookout());
            list.add(shelter());
            list.add(camp());
            list.add(hollows());
            list.add(den(DreamPlaces.DEN_1));
            list.add(den(DreamPlaces.DEN_2));
            list.add(den(DreamPlaces.DEN_3));
            list.add(mine());
            list.add(foundation());
            list.add(bridge());
            list.add(workshop());
            list.add(hall());
            sites = list;
        }
        return sites;
    }

    /** Places this chunk's share of every site. */
    static void place(WorldGenLevel level, ChunkAccess chunk) {
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        int maxX = minX + 15;
        int maxZ = minZ + 15;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Site site : all()) {
            if (site.maxX < minX || site.minX > maxX || site.maxZ < minZ || site.minZ > maxZ) continue;
            List<BlockPos> connect = new ArrayList<>();
            for (Map.Entry<Long, BlockState> e : site.shell.entrySet()) {
                pos.set(e.getKey());
                if (!inside(pos, minX, minZ)) continue;
                BlockState now = level.getBlockState(pos);
                if (now.isAir() || !now.getFluidState().isEmpty()) level.setBlock(pos, e.getValue(), 2);
            }
            for (Map.Entry<Long, BlockState> e : site.blocks.entrySet()) {
                pos.set(e.getKey());
                if (!inside(pos, minX, minZ)) continue;
                BlockState state = e.getValue();
                level.setBlock(pos, state, 2);
                if (state.getBlock() instanceof CrossCollisionBlock || state.getBlock() instanceof WallBlock) connect.add(pos.immutable());
                ResourceKey<LootTable> loot = site.loot.get(e.getKey());
                if (loot != null) RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos.immutable(), loot);
                String[] lines = site.signs.get(e.getKey());
                if (lines != null && level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                    SignText.Mutable text = SignText.EMPTY.asMutable();
                    for (int i = 0; i < Math.min(4, lines.length); i++) text.setLine(i, Component.literal(lines[i]));
                    // Not setText: that tells the level, and a chunk being generated has no level yet.
                    TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
                    out.store("front_text", SignText.CODEC, text.asImmutable());
                    sign.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
                }
            }
            // Fences, panes and walls join up with what is next to them.
            for (BlockPos p : connect) {
                BlockState s = level.getBlockState(p);
                BlockState joined = Block.updateFromNeighbourShapes(s, level, p);
                if (joined != s) level.setBlock(p, joined, 2);
            }
        }
    }

    private static boolean inside(BlockPos pos, int minX, int minZ) {
        return pos.getX() >= minX && pos.getX() < minX + 16 && pos.getZ() >= minZ && pos.getZ() < minZ + 16;
    }

    private static int hash(int x, int z) {
        return DreamGenerator.hash(x, z);
    }

    private static BlockState stairs(Block b, Direction facing) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static BlockState slab(Block b, SlabType type) {
        return b.defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    private static BlockState log(Block b, Direction.Axis axis) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    // ---- Paradise ----------------------------------------------------------------------------------

    /** The tunnel under the well and the garden runs at this height. */
    private static int cellarY() {
        return Math.min(DreamPlaces.GARDEN.y(), DreamPlaces.WELL.y()) - 11;
    }

    /** A ring of old roses around a bench, a low wall with two ways in, and her room underneath, reached only from the well. */
    private static Site garden() {
        DreamPlaces.Place p = DreamPlaces.GARDEN;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        s.clearRound(x, z, 13, g + 1, g + 12);
        for (int dx = -11; dx <= 11; dx++) {
            for (int dz = -11; dz <= 11; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                int h = hash(x + dx, z + dz);
                if (d >= 9.5 && d < 10.5) {
                    boolean gap = (Math.abs(dx) <= 1 && dz < 0) || (Math.abs(dz) <= 1 && dx > 0);
                    if (!gap && h % 9 != 0) s.set(x + dx, g + 1, z + dz, h % 3 == 0 ? Blocks.COBBLESTONE_WALL : Blocks.MOSSY_COBBLESTONE_WALL);
                } else if (d >= 5.5 && d < 8.6) {
                    s.set(x + dx, g, z + dz, Blocks.GRASS_BLOCK);
                    boolean path = Math.abs(dx) <= 0 || Math.abs(dz) <= 0;
                    if (path) s.set(x + dx, g, z + dz, Blocks.DIRT_PATH);
                    else if (h % 4 != 0) s.set(x + dx, g + 1, z + dz, h % 11 == 0 ? Blocks.OXEYE_DAISY.defaultBlockState()
                            : h % 13 == 0 ? Blocks.LILY_OF_THE_VALLEY.defaultBlockState() : ModBlocks.OLD_ROSE.defaultBlockState());
                } else if (d < 5.5) {
                    s.set(x + dx, g, z + dz, d >= 3.5 || dx == 0 || dz == 0 ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK);
                } else if (d < 9.5 && (Math.abs(dx) == 0 || Math.abs(dz) == 0)) {
                    s.set(x + dx, g, z + dz, Blocks.DIRT_PATH);
                }
            }
        }
        // The arch at the way in.
        for (int y = g + 1; y <= g + 3; y++) {
            s.set(x - 2, y, z - 10, Blocks.OAK_FENCE);
            s.set(x + 2, y, z - 10, Blocks.OAK_FENCE);
        }
        for (int dx = -2; dx <= 2; dx++) s.set(x + dx, g + 4, z - 10, slab(Blocks.OAK_SLAB, SlabType.BOTTOM));
        // Her bench, the stump with a rose on it, a lamp.
        for (int dx = -1; dx <= 1; dx++) s.set(x + dx, g + 1, z + 2, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
        s.set(x, g + 1, z, log(Blocks.STRIPPED_OAK_LOG, Direction.Axis.Y));
        s.set(x, g + 2, z, ModBlocks.POTTED_OLD_ROSE.defaultBlockState());
        for (int y = g + 1; y <= g + 3; y++) s.set(x - 3, y, z + 3, Blocks.OAK_FENCE);
        s.lantern(x - 3, g + 4, z + 3, false);
        s.chest(x + 3, g + 1, z + 3, Direction.WEST, "chests/ranas_garden");
        // Her room, under the roses.
        int t = cellarY();
        s.passage(x - 4, t, z - 3, x + 4, t + 3, z + 3, Blocks.MOSSY_STONE_BRICKS);
        s.fill(x - 4, t - 1, z - 3, x + 4, t - 1, z + 3, Blocks.SPRUCE_PLANKS);
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -3; dz <= 3; dz++)
                if (hash(x + dx, z + dz) % 5 == 0) s.set(x + dx, t + 3, z + dz, Blocks.HANGING_ROOTS);
        s.lantern(x, t + 3, z, true);
        s.chest(x - 4, t, z + 2, Direction.EAST, "chests/garden_cellar");
        s.set(x - 4, t, z - 2, Blocks.CRAFTING_TABLE);
        s.set(x - 3, t, z - 3, Blocks.BOOKSHELF);
        s.set(x - 2, t, z - 3, Blocks.BOOKSHELF);
        s.set(x + 4, t, z + 3, Blocks.COMPOSTER);
        s.set(x + 2, t, z + 3, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
        for (int dx = -2; dx <= 2; dx++) s.set(x + dx, t, z, Blocks.CARPET.pick(DyeColor.RED).defaultBlockState());
        s.sign(x + 1, t + 1, z - 3, Direction.SOUTH, "Everything here", "is something", "somebody", "forgot. R.");
        // The way from the well comes in at the north-east corner.
        s.passage(x + 1, t, z - 7, x + 2, t + 2, z - 4, Blocks.STONE_BRICKS);
        return s;
    }

    /** Dry, with rungs going down, and a passage at the bottom that leads under the garden. */
    private static Site well() {
        DreamPlaces.Place p = DreamPlaces.WELL;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        int t = cellarY();
        s.clearRound(x, z, 5, g + 1, g + 8);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                if (rim) {
                    for (int y = t - 1; y <= g; y++) s.set(x + dx, y, z + dz, Blocks.COBBLESTONE);
                    s.set(x + dx, g + 1, z + dz, hash(x + dx, z + dz) % 3 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
                } else {
                    s.air(x + dx, t, z + dz, x + dx, g + 1, z + dz);
                    s.set(x + dx, t - 1, z + dz, Blocks.GRAVEL);
                }
            }
        }
        s.ladder(x, t, g + 1, z - 1, Direction.SOUTH);
        for (int y = g + 2; y <= g + 3; y++) {
            s.set(x - 2, y, z, Blocks.OAK_FENCE);
            s.set(x + 2, y, z, Blocks.OAK_FENCE);
        }
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -1; dz <= 1; dz++) s.set(x + dx, g + 4, z + dz, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
        s.set(x, g + 3, z, Blocks.IRON_CHAIN);
        // West under the field, then south to her room.
        int gx = DreamPlaces.GARDEN.x(), gz = DreamPlaces.GARDEN.z();
        s.passage(gx + 1, t, z, x - 2, t + 2, z + 1, Blocks.STONE_BRICKS);
        s.passage(gx + 1, t, z, gx + 2, t + 2, gz - 7, Blocks.STONE_BRICKS);
        s.air(x - 1, t, z, x - 1, t + 2, z + 1);
        for (int lx = gx + 4; lx < x - 2; lx += 9) s.lantern(lx, t + 2, z, true);
        for (int lz = z + 8; lz < gz - 7; lz += 9) s.lantern(gx + 1, t + 2, lz, true);
        return s;
    }

    /** His rows of wheat, still growing. A fence, a shed, and a scarecrow in a cyan shirt. */
    private static Site farm() {
        DreamPlaces.Place p = DreamPlaces.FARM;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        s.clearRound(x, z, 16, g + 1, g + 12);
        BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7);
        CropBlock wheat = (CropBlock) Blocks.WHEAT;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                boolean edge = Math.abs(dx) == 10 || Math.abs(dz) == 8;
                if (edge) {
                    s.set(x + dx, g, z + dz, Blocks.GRASS_BLOCK);
                    if (!(dx == 0 && dz == -8)) s.set(x + dx, g + 1, z + dz, Blocks.OAK_FENCE);
                    continue;
                }
                if (dx == 0 || Math.abs(dz) == 7) {
                    s.set(x + dx, g, z + dz, Blocks.DIRT_PATH);
                } else if (Math.abs(dx) == 5) {
                    s.set(x + dx, g, z + dz, Blocks.WATER);
                } else {
                    s.set(x + dx, g, z + dz, wet);
                    int h = hash(x + dx, z + dz);
                    if (h % 9 != 0) s.set(x + dx, g + 1, z + dz, wheat.getStateForAge(h % 3 == 0 ? 7 : 3 + h % 5));
                }
            }
        }
        s.set(x, g + 1, z - 8, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH));
        // The scarecrow, wearing his shirt.
        s.set(x, g + 1, z + 3, Blocks.OAK_FENCE);
        s.set(x, g + 2, z + 3, Blocks.WOOL.pick(DyeColor.CYAN));
        s.set(x - 1, g + 2, z + 3, Blocks.OAK_FENCE);
        s.set(x + 1, g + 2, z + 3, Blocks.OAK_FENCE);
        s.set(x, g + 3, z + 3, Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        // The shed, east of the field.
        int sx = x + 12;
        s.fill(sx, g, z - 2, sx + 4, g, z + 2, Blocks.SPRUCE_PLANKS);
        for (int dx = 0; dx <= 4; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean wall = dx == 0 || dx == 4 || Math.abs(dz) == 2;
                if (!wall) continue;
                boolean corner = (dx == 0 || dx == 4) && Math.abs(dz) == 2;
                for (int y = g + 1; y <= g + 3; y++) s.set(sx + dx, y, z + dz, corner ? log(Blocks.SPRUCE_LOG, Direction.Axis.Y) : Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        s.air(sx, g + 1, z, sx, g + 2, z);
        for (int dx = -1; dx <= 5; dx++)
            for (int dz = -3; dz <= 3; dz++) s.set(sx + dx, g + 4, z + dz, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
        s.chest(sx + 3, g + 1, z + 1, Direction.WEST, "chests/forgotten_farm");
        s.set(sx + 3, g + 1, z - 1, Blocks.COMPOSTER);
        s.set(sx + 1, g + 1, z - 1, Blocks.HAY_BLOCK);
        s.lantern(sx + 2, g + 3, z, true);
        s.sign(sx - 1, g + 2, z + 1, Direction.WEST, "Wheat first.", "It's the only", "seed we have.", "- S");
        return s;
    }

    /** Still water, a dock, a bench on the shore and a jukebox that nobody has used. */
    private static Site lake() {
        DreamPlaces.Place p = DreamPlaces.LAKE;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z();
        int sea = DreamWorld.SEA;
        int start = x - p.radius() - 4;
        int end = x - 6;
        for (int dx = start; dx <= end; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                int ground = DreamWorld.height(dx, z + dz);
                s.air(dx, sea + 1, z + dz, dx, sea + 4, z + dz);
                s.set(dx, sea + 1, z + dz, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
                if ((dx - start) % 3 == 0) {
                    for (int y = ground + 1; y <= sea; y++)
                        s.set(dx, y, z + dz, Blocks.SPRUCE_FENCE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, y <= sea));
                }
            }
        }
        for (int dz = -1; dz <= 2; dz += 3) {
            s.set(end, sea + 2, z + dz, Blocks.SPRUCE_FENCE);
            s.lantern(end, sea + 3, z + dz, false);
        }
        // The shore: a bench facing the water, the jukebox, a barrel.
        int bx = start - 3;
        int bg = DreamWorld.height(bx, z - 3);
        s.clearRound(bx, z, 6, bg + 1, bg + 10);
        for (int dz = -4; dz <= 5; dz++) {
            int gy = DreamWorld.height(bx, z + dz);
            if (gy < bg) s.fill(bx - 2, gy + 1, z + dz, bx + 1, bg, z + dz, Blocks.DIRT);
        }
        for (int dz = -3; dz <= -1; dz++) s.set(bx, bg + 1, z + dz, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        s.set(bx - 1, bg + 1, z + 3, Blocks.JUKEBOX);
        s.barrel(bx - 1, bg + 1, z + 4, Direction.UP, "chests/quiet_lake");
        for (int dx = -p.radius(); dx <= p.radius(); dx++) {
            for (int dz = -p.radius(); dz <= p.radius(); dz++) {
                int h = hash(x + dx, z + dz);
                if (h % 37 != 0) continue;
                if (DreamWorld.height(x + dx, z + dz) < sea - 1 && dx * dx + dz * dz > 25) s.set(x + dx, sea + 1, z + dz, Blocks.LILY_PAD);
            }
        }
        return s;
    }

    /** Standing stones in a ring, where they waited for each other. */
    private static Site circle(DreamPlaces.Place p) {
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        DreamWorld.Region region = p.region();
        Block stone = region == DreamWorld.Region.HELL ? Blocks.POLISHED_BLACKSTONE_BRICKS
                : region == DreamWorld.Region.WOODS ? Blocks.MOSSY_COBBLESTONE : Blocks.MOSSY_STONE_BRICKS;
        Block alt = region == DreamWorld.Region.HELL ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS
                : region == DreamWorld.Region.WOODS ? Blocks.COBBLESTONE : Blocks.CRACKED_STONE_BRICKS;
        s.clearRound(x, z, 7, g + 1, g + 10);
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9;
            int sx = x + Mth.floor(Math.cos(a) * 5.5 + 0.5);
            int sz = z + Mth.floor(Math.sin(a) * 5.5 + 0.5);
            int h = 2 + hash(sx, sz) % 2;
            boolean fallen = region == DreamWorld.Region.HELL && i == 4;
            if (fallen) {
                s.set(sx, g + 1, sz, alt);
                s.set(sx + 1, g + 1, sz, stone);
                continue;
            }
            for (int y = g + 1; y <= g + h; y++) s.set(sx, y, sz, (y + i) % 2 == 0 ? stone : alt);
            if (region == DreamWorld.Region.WOODS) s.set(sx, g + h + 1, sz, Blocks.MOSS_CARPET);
        }
        s.set(x, g, z, Blocks.CHISELED_STONE_BRICKS);
        s.set(x, g + 1, z, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 4));
        if (region == DreamWorld.Region.PARADISE) {
            s.set(x + 1, g + 1, z + 1, ModBlocks.OLD_ROSE.defaultBlockState());
            s.set(x - 2, g + 1, z, ModBlocks.OLD_ROSE.defaultBlockState());
        }
        return s;
    }

    /** One in each corner of the world. The Cartographer's measurements are written inside. */
    private static Site tower(DreamPlaces.Place p) {
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        DreamWorld.Region region = p.region();
        Block wall = switch (region) {
            case HELL -> Blocks.POLISHED_BLACKSTONE_BRICKS;
            case WOODS -> Blocks.MOSSY_STONE_BRICKS;
            case REMAINS -> Blocks.CRACKED_STONE_BRICKS;
            default -> Blocks.STONE_BRICKS;
        };
        Block rail = region == DreamWorld.Region.HELL ? Blocks.POLISHED_BLACKSTONE_BRICK_WALL : Blocks.STONE_BRICK_WALL;
        s.clearRound(x, z, 4, g + 1, g + 18);
        int top = g + 15;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                s.set(x + dx, g, z + dz, wall);
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int y = g + 1; y < top; y++) s.set(x + dx, y, z + dz, edge ? wall : Blocks.AIR);
                s.set(x + dx, top, z + dz, wall);
                if (edge) s.set(x + dx, top + 1, z + dz, rail);
            }
        }
        // The way in faces the middle of the world.
        Direction in = Math.abs(x) > Math.abs(z) ? (x > 0 ? Direction.WEST : Direction.EAST) : (z > 0 ? Direction.NORTH : Direction.SOUTH);
        s.air(x + in.getStepX() * 2, g + 1, z + in.getStepZ() * 2, x + in.getStepX() * 2, g + 2, z + in.getStepZ() * 2);
        Direction back = in.getOpposite();
        int lx = x + back.getStepX(), lz = z + back.getStepZ();
        s.ladder(lx, g + 1, top, lz, in);
        s.lantern(x, top + 1, z, false);
        // Measurements, on the walls either side.
        Direction side = in.getClockWise();
        int sx = x + side.getStepX(), sz = z + side.getStepZ();
        s.sign(sx, g + 2, sz, side.getOpposite(), "From here to", "the far tower:", "512 paces.", "- C.");
        s.sign(sx, g + 3, sz, side.getOpposite(), "Week 30:", "511.", "Measured", "twice.");
        int ox = x - side.getStepX(), oz = z - side.getStepZ();
        s.sign(ox, g + 2, oz, side, "Week 41:", "506.", "Don't tell", "the others.");
        s.sign(ox, g + 3, oz, side, "Week 52:", "", "", "");
        return s;
    }

    // ---- the Woods ---------------------------------------------------------------------------------

    /** Beast Boy's tower over the trees, his sketches pinned to the posts. */
    private static Site lookout() {
        DreamPlaces.Place p = DreamPlaces.LOOKOUT;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        int deck = g + 18;
        s.clearRound(x, z, 6, g + 1, g + 24);
        BlockState post = log(Blocks.SPRUCE_LOG, Direction.Axis.Y);
        for (int dx : new int[]{-2, 2})
            for (int dz : new int[]{-2, 2})
                for (int y = g + 1; y <= deck + 3; y++) s.set(x + dx, y, z + dz, post);
        // Braces every six blocks.
        for (int y = g + 6; y < deck; y += 6) {
            for (int d = -1; d <= 1; d++) {
                s.set(x + d, y, z - 2, Blocks.SPRUCE_FENCE);
                s.set(x + d, y, z + 2, Blocks.SPRUCE_FENCE);
                s.set(x - 2, y, z + d, Blocks.SPRUCE_FENCE);
                s.set(x + 2, y, z + d, Blocks.SPRUCE_FENCE);
            }
        }
        for (int y = g + 1; y <= deck; y++) s.set(x, y, z + 1, Blocks.SPRUCE_PLANKS);
        s.ladder(x, g + 1, deck, z, Direction.NORTH);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                s.set(x + dx, deck, z + dz, Blocks.SPRUCE_PLANKS);
                if (Math.abs(dx) == 3 || Math.abs(dz) == 3) s.set(x + dx, deck + 1, z + dz, Blocks.SPRUCE_FENCE);
            }
        }
        s.set(x, deck + 1, z + 1, Blocks.AIR);
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) s.set(x + dx, deck + 4, z + dz, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
        // His sketches: one of the woods, and one of the tall figure at the edge of the trees.
        s.set(x - 1, deck + 2, z - 2, ModBlocks.OLD_MAP.defaultBlockState().setValue(OldMapBlock.FACING, Direction.EAST).setValue(OldMapBlock.VARIANT, 4));
        s.set(x + 1, deck + 2, z + 2, ModBlocks.OLD_MAP.defaultBlockState().setValue(OldMapBlock.FACING, Direction.WEST).setValue(OldMapBlock.VARIANT, 5));
        s.chest(x + 2, deck + 1, z - 1, Direction.WEST, "chests/lookout");
        s.set(x - 2, deck + 1, z + 1, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST));
        s.lantern(x, deck + 3, z - 1, true);
        return s;
    }

    /** A lean-to with a fire that's still going and a lantern he can't put out. */
    private static Site shelter() {
        DreamPlaces.Place p = DreamPlaces.SHELTER;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        s.clearRound(x, z, 6, g + 1, g + 10);
        s.fill(x - 3, g + 1, z - 2, x + 3, g + 3, z - 2, Blocks.SPRUCE_PLANKS);
        for (int dz = -2; dz <= 0; dz++) {
            s.fill(x - 3, g + 1, z + dz, x - 3, g + 2, z + dz, Blocks.SPRUCE_PLANKS);
            s.fill(x + 3, g + 1, z + dz, x + 3, g + 2, z + dz, Blocks.SPRUCE_PLANKS);
        }
        for (int y = g + 1; y <= g + 3; y++) {
            s.set(x - 3, y, z + 1, log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
            s.set(x + 3, y, z + 1, log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        }
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -3; dz <= 1; dz++) s.set(x + dx, g + 4, z + dz, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
            s.set(x + dx, g + 4, z + 2, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH).setValue(StairBlock.HALF, Half.BOTTOM));
        }
        s.set(x, g + 3, z - 1, ModBlocks.AMBER_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        s.fill(x - 2, g + 1, z - 1, x - 1, g + 1, z - 1, Blocks.CARPET.pick(DyeColor.WHITE).defaultBlockState());
        s.fill(x - 2, g + 1, z, x - 1, g + 1, z, Blocks.CARPET.pick(DyeColor.LIGHT_GRAY).defaultBlockState());
        s.barrel(x + 2, g + 1, z - 1, Direction.UP, "chests/wayfarers_shelter");
        s.set(x, g + 1, z + 4, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        s.set(x - 2, g + 1, z + 4, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z));
        s.set(x + 2, g + 1, z + 4, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z));
        s.sign(x + 1, g + 2, z - 1, Direction.SOUTH, "Rest here.", "He can't see", "in here.", "Don't stay.");
        return s;
    }

    /** Three tents that aren't theirs. Bedrolls for three, a dead fire, and a chest somebody meant to come back for. */
    private static Site camp() {
        DreamPlaces.Place p = DreamPlaces.CAMP;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        s.clearRound(x, z, 9, g + 1, g + 10);
        tent(s, x - 5, g, z - 3, DyeColor.LIGHT_GRAY, DyeColor.WHITE);
        tent(s, x + 4, g, z - 4, DyeColor.BROWN, DyeColor.RED);
        tent(s, x, g, z + 4, DyeColor.GREEN, DyeColor.BLUE);
        s.set(x, g + 1, z, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        for (Direction d : Direction.Plane.HORIZONTAL) s.set(x + d.getStepX() * 2, g + 1, z + d.getStepZ() * 2,
                log(Blocks.OAK_LOG, d.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X));
        s.chest(x + 6, g + 1, z + 3, Direction.WEST, "chests/silent_camp");
        s.standingSign(x + 1, g + 1, z - 2, 8, "We'll come", "back for", "these.");
        return s;
    }

    private static void tent(Site s, int x, int g, int z, DyeColor color, DyeColor bed) {
        BlockState wool = Blocks.WOOL.pick(color).defaultBlockState();
        for (int dz = 0; dz <= 3; dz++) {
            s.set(x - 1, g + 1, z + dz, wool);
            s.set(x + 1, g + 1, z + dz, wool);
            s.set(x, g + 2, z + dz, wool);
            s.set(x, g + 1, z + dz, Blocks.AIR);
        }
        s.set(x, g + 1, z + 1, Blocks.CARPET.pick(bed).defaultBlockState());
        s.set(x, g + 1, z + 2, Blocks.CARPET.pick(bed).defaultBlockState());
    }

    /** The moths' bowl: a fallen log, honeycomb, and an amber lantern on a stump. */
    private static Site hollows() {
        DreamPlaces.Place p = DreamPlaces.HOLLOWS;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z();
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                if (dx * dx + dz * dz > 100) continue;
                int gy = DreamWorld.height(x + dx, z + dz);
                s.air(x + dx, gy + 1, z + dz, x + dx, gy + 12, z + dz);
                int h = hash(x + dx, z + dz);
                if (h % 4 == 0) s.set(x + dx, gy + 1, z + dz, Blocks.MOSS_CARPET);
                if (h % 29 == 0) s.set(x + dx, gy, z + dz, Blocks.SHROOMLIGHT);
            }
        }
        int g = DreamWorld.height(x, z);
        s.set(x, g + 1, z, log(Blocks.OAK_LOG, Direction.Axis.Y));
        s.set(x, g + 2, z, ModBlocks.AMBER_LANTERN.defaultBlockState());
        for (int i = 2; i <= 7; i++) {
            int gy = DreamWorld.height(x + i, z + 3);
            s.set(x + i, gy + 1, z + 3, log(Blocks.OAK_LOG, Direction.Axis.X));
        }
        for (int[] o : new int[][]{{-3, -2}, {-2, -3}, {-4, 1}}) {
            int gy = DreamWorld.height(x + o[0], z + o[1]);
            s.set(x + o[0], gy + 1, z + o[1], Blocks.HONEYCOMB_BLOCK);
        }
        return s;
    }

    /** A Bramblefox den: a mound with a way in, and a barrel where the stolen things go. */
    private static Site den(DreamPlaces.Place p) {
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        s.clearRound(x, z, 4, g + 1, g + 8);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 3.2) continue;
                int h = (int) Math.round(2.6 - d * 0.55);
                for (int y = g + 1; y <= g + h; y++) s.set(x + dx, y, z + dz, y == g + h ? Blocks.MOSS_BLOCK : Blocks.ROOTED_DIRT);
            }
        }
        s.air(x - 1, g + 1, z - 1, x + 1, g + 1, z + 1);
        s.air(x, g + 1, z + 2, x, g + 1, z + 3);
        s.set(x, g + 2, z, Blocks.HANGING_ROOTS);
        s.barrel(x - 1, g + 1, z - 1, Direction.UP, "chests/bramblefox_den");
        return s;
    }

    // ---- Hell --------------------------------------------------------------------------------------

    /** Their first mine. A headframe, a shaft, two tunnels, and a room at the end that a gear would open. */
    private static Site mine() {
        DreamPlaces.Place p = DreamPlaces.MINE;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        int t = 40;
        s.clearRound(x, z, 6, g + 1, g + 10);
        BlockState post = log(Blocks.DARK_OAK_LOG, Direction.Axis.Y);
        for (int dx : new int[]{-2, 2})
            for (int dz : new int[]{-2, 2})
                for (int y = g + 1; y <= g + 4; y++) s.set(x + dx, y, z + dz, post);
        for (int d = -2; d <= 2; d++) {
            s.set(x + d, g + 5, z - 2, Blocks.DARK_OAK_PLANKS);
            s.set(x + d, g + 5, z + 2, Blocks.DARK_OAK_PLANKS);
            s.set(x, g + 5, z + d, Blocks.DARK_OAK_PLANKS);
        }
        s.set(x, g + 4, z, Blocks.IRON_CHAIN);
        s.lantern(x, g + 3, z, true);
        // The shaft, lined with planks, rungs on the north side.
        for (int y = t - 1; y <= g; y++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    if (rim) {
                        if ((y - t) % 4 == 0 || (dx == 0 && dz == -2)) s.set(x + dx, y, z + dz, Blocks.DARK_OAK_PLANKS);
                        else s.shell(x + dx, y, z + dz, Blocks.COBBLESTONE);
                    } else if (y >= t) {
                        s.set(x + dx, y, z + dz, Blocks.AIR);
                    } else {
                        s.set(x + dx, y, z + dz, Blocks.COBBLESTONE);
                    }
                }
            }
        }
        s.ladder(x, t, g, z - 1, Direction.SOUTH);
        s.sign(x + 1, g + 2, z - 2, Direction.SOUTH, "OURS.", "Dug by four.", "Keep the", "lamps lit.");
        // East tunnel, with rails, to the locked room.
        int east = x + 24;
        s.passage(x + 2, t, z - 1, east - 1, t + 2, z + 1, Blocks.STONE);
        for (int tx = x + 2; tx < east; tx++) {
            s.set(tx, t, z, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
            if ((tx - x) % 5 == 0) {
                s.set(tx, t, z - 1, Blocks.DARK_OAK_FENCE);
                s.set(tx, t + 1, z - 1, Blocks.DARK_OAK_FENCE);
                s.set(tx, t, z + 1, Blocks.DARK_OAK_FENCE);
                s.set(tx, t + 1, z + 1, Blocks.DARK_OAK_FENCE);
                s.fill(tx, t + 2, z - 1, tx, t + 2, z + 1, Blocks.DARK_OAK_PLANKS);
            } else if ((tx - x) % 5 == 2 && hash(tx, z) % 2 == 0) {
                s.set(tx, t + 2, z + 1, Blocks.COBWEB);
            }
            int h = hash(tx, z + 2);
            if (h % 6 == 0) s.set(tx, t + 1, z + 2, h % 12 == 0 ? Blocks.IRON_ORE : Blocks.COAL_ORE);
            if (h % 7 == 0) s.set(tx, t + 1, z - 2, Blocks.COAL_ORE);
        }
        s.lantern(x + 12, t + 2, z, true);
        // The door: rusted solid. The room behind it.
        s.fill(east, t, z - 1, east, t + 2, z + 1, ModBlocks.SEIZED_LOCK);
        s.passage(east + 1, t, z - 3, east + 7, t + 3, z + 3, Blocks.STONE_BRICKS);
        s.fill(east + 1, t - 1, z - 3, east + 7, t - 1, z + 3, Blocks.STONE_BRICKS);
        s.chest(east + 7, t, z, Direction.WEST, "chests/abandoned_mine_vault");
        s.set(east + 4, t, z, Blocks.CHISELED_STONE_BRICKS);
        s.set(east + 4, t + 1, z, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 2));
        s.sign(east + 4, t + 1, z - 3, Direction.SOUTH, "The first thing", "we dug up.", "We put it", "back.");
        // South tunnel, to where they stopped.
        s.passage(x - 1, t, z + 2, x + 1, t + 2, z + 18, Blocks.STONE);
        for (int tz = z + 4; tz <= z + 18; tz += 5) {
            s.set(x - 1, t, tz, Blocks.DARK_OAK_FENCE);
            s.set(x - 1, t + 1, tz, Blocks.DARK_OAK_FENCE);
            s.set(x + 1, t, tz, Blocks.DARK_OAK_FENCE);
            s.set(x + 1, t + 1, tz, Blocks.DARK_OAK_FENCE);
            s.fill(x - 1, t + 2, tz, x + 1, t + 2, tz, Blocks.DARK_OAK_PLANKS);
        }
        s.chest(x, t, z + 18, Direction.NORTH, "chests/abandoned_mine");
        return s;
    }

    /** A ruined wall around a vault that was sealed before any of them came. Stones stand in front of the door. */
    private static Site foundation() {
        DreamPlaces.Place p = DreamPlaces.FOUNDATION;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.y();
        s.clearRound(x, z, 11, g + 1, g + 12);
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -8; dz <= 8; dz++) {
                int h = hash(x + dx, z + dz);
                boolean ring = Math.abs(dx) == 8 || Math.abs(dz) == 8;
                if (ring) {
                    if (Math.abs(dx) <= 1 && dz == -8) continue;
                    int height = h % 5 == 0 ? 0 : 1 + h % 2;
                    for (int y = g + 1; y <= g + height; y++) s.set(x + dx, y, z + dz, h % 3 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
                } else if (h % 3 != 0) {
                    s.set(x + dx, g, z + dz, h % 4 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
                }
            }
        }
        // The vault.
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -2; dz <= 6; dz++) {
                boolean wall = Math.abs(dx) == 4 || dz == -2 || dz == 6;
                for (int y = g + 1; y <= g + 5; y++) s.set(x + dx, y, z + dz, wall ? Blocks.STONE_BRICKS : Blocks.AIR);
                s.set(x + dx, g, z + dz, Blocks.STONE_BRICKS);
                s.set(x + dx, g + 6, z + dz, slab(Blocks.STONE_BRICK_SLAB, SlabType.BOTTOM));
            }
        }
        s.fill(x - 1, g + 1, z - 2, x + 1, g + 3, z - 2, ModBlocks.SEIZED_LOCK);
        s.set(x, g, z + 3, Blocks.GRASS_BLOCK);
        s.set(x, g + 1, z + 3, ModBlocks.OLD_ROSE.defaultBlockState());
        s.chest(x, g + 1, z + 5, Direction.NORTH, "chests/sealed_foundation");
        s.sign(x - 2, g + 2, z + 5, Direction.NORTH, "THIS WAS HERE", "BEFORE", "THE SEED.");
        s.lantern(x + 2, g + 1, z + 4, false);
        return s;
    }

    // ---- the Floating Remains ----------------------------------------------------------------------

    /** Black Steve's bridge: from his island most of the way to the next one, and a stub from the other side. */
    private static Site bridge() {
        DreamPlaces.Place a = DreamPlaces.BRIDGE;
        DreamPlaces.Place b = DreamPlaces.BRIDGE_FAR;
        Site s = new Site(a.id());
        double dx = b.x() - a.x(), dz = b.z() - a.z();
        double len = Math.sqrt(dx * dx + dz * dz);
        double ux = dx / len, uz = dz / len;
        double px = -uz, pz = ux;
        double built = a.island() + (len - a.island() - b.island()) * 0.6;
        for (double t = a.island() - 4; t <= built; t += 0.5) {
            int y = a.top() + (int) Math.round((t - a.island()) / (len - a.island() - b.island()) * (b.top() - a.top()));
            y = Math.max(a.top(), y);
            for (int w = -1; w <= 1; w++) {
                int bx = Mth.floor(a.x() + ux * t + px * w + 0.5);
                int bz = Mth.floor(a.z() + uz * t + pz * w + 0.5);
                boolean gap = t > built - 6 && hash(bx, bz) % 3 == 0;
                if (!gap) s.set(bx, y, bz, Blocks.SPRUCE_PLANKS);
            }
            for (int w : new int[]{-2, 2}) {
                int rx = Mth.floor(a.x() + ux * t + px * w + 0.5);
                int rz = Mth.floor(a.z() + uz * t + pz * w + 0.5);
                if (t < built - 8) s.set(rx, y + 1, rz, Blocks.SPRUCE_FENCE);
                if (t > a.island() && ((int) t) % 9 == 0) for (int c = 1; c <= 3; c++) s.set(rx, y - c, rz, Blocks.IRON_CHAIN);
            }
        }
        // Where he stopped: scaffolding, and his tools on the last plank.
        int ex = Mth.floor(a.x() + ux * (built - 1) + 0.5), ez = Mth.floor(a.z() + uz * (built - 1) + 0.5);
        int ey = a.top() + (int) Math.round((built - 1 - a.island()) / (len - a.island() - b.island()) * (b.top() - a.top()));
        s.barrel(ex, ey + 1, ez, Direction.UP, "chests/unfinished_bridge_end");
        s.set(Mth.floor(ex + px * 1.5), ey + 1, Mth.floor(ez + pz * 1.5), Blocks.SCAFFOLDING);
        // The stub from the far side.
        for (double t = b.island() - 3; t <= b.island() + 4; t += 0.5) {
            for (int w = -1; w <= 1; w++) {
                int bx = Mth.floor(b.x() - ux * t + px * w + 0.5);
                int bz = Mth.floor(b.z() - uz * t + pz * w + 0.5);
                s.set(bx, b.top(), bz, Blocks.SPRUCE_PLANKS);
            }
        }
        // His work place on the near island.
        int cx = Mth.floor(a.x() - ux * 3 + 0.5), cz = Mth.floor(a.z() - uz * 3 + 0.5), g = a.top();
        s.clearRound(cx, cz, 5, g + 1, g + 8);
        s.set(cx, g + 1, cz, Blocks.CRAFTING_TABLE);
        s.chest(cx + 1, g + 1, cz, Direction.WEST, "chests/unfinished_bridge");
        for (int i = -1; i <= 1; i++) {
            s.set(cx - 2, g + 1, cz + i, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
            s.set(cx - 3, g + 1, cz + i, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
            s.set(cx - 2, g + 2, cz + i, log(Blocks.SPRUCE_LOG, Direction.Axis.X));
        }
        s.standingSign(cx, g + 1, cz - 2, 8, "412 planks.", "Cut: 260.", "Days left:", "?");
        return s;
    }

    /** Dug into an island so the void couldn't take it. Gears, counted. A back room with his own lock on it. */
    private static Site workshop() {
        DreamPlaces.Place p = DreamPlaces.WORKSHOP;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), top = p.top();
        int floor = top - 9;
        // Stairs down from the west.
        for (int i = 0; i <= 7; i++) {
            int sx = x - 9 + i;
            int y = top - i;
            s.passage(sx, y, z, sx, y + 2, z + 1, Blocks.STONE);
            s.set(sx, y - 1, z, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
            s.set(sx, y - 1, z + 1, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST));
        }
        s.set(x - 10, top + 1, z - 1, Blocks.SPRUCE_FENCE);
        s.set(x - 10, top + 1, z + 2, Blocks.SPRUCE_FENCE);
        s.lantern(x - 10, top + 2, z - 1, false);
        // The room.
        s.passage(x - 3, floor + 1, z - 3, x + 4, floor + 4, z + 3, Blocks.STONE);
        s.fill(x - 3, floor, z - 3, x + 4, floor, z + 3, Blocks.SPRUCE_PLANKS);
        s.air(x - 3, floor + 1, z, x - 2, floor + 3, z + 1);
        s.set(x - 3, floor + 1, z - 3, Blocks.SMITHING_TABLE);
        s.set(x - 2, floor + 1, z - 3, Blocks.CRAFTER);
        s.set(x - 1, floor + 1, z - 3, Blocks.GRINDSTONE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        s.set(x, floor + 1, z - 3, Blocks.PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        s.set(x + 1, floor + 1, z - 3, Blocks.STICKY_PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        s.chest(x + 2, floor + 1, z - 3, Direction.SOUTH, "chests/buried_workshop");
        s.barrel(x + 3, floor + 1, z - 3, Direction.UP, "chests/buried_workshop_parts");
        for (int dx = -2; dx <= 2; dx++) s.set(x + dx, floor + 1, z + 3, Blocks.COPPER_BULB.waxed().exposed());
        s.set(x - 1, floor + 2, z + 3, Blocks.LEVER.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH)
                .setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL));
        s.lantern(x, floor + 4, z, true);
        s.lantern(x + 3, floor + 4, z + 2, true);
        s.sign(x - 3, floor + 2, z + 2, Direction.EAST, "Gears: 1,204.", "Counted twice.", "One missing.", "- B.S.");
        // His own lock, and the room behind it.
        int bx = x + 5;
        s.fill(bx, floor + 1, z, bx, floor + 2, z, ModBlocks.SEIZED_LOCK);
        s.passage(bx + 1, floor + 1, z - 2, bx + 3, floor + 3, z + 2, Blocks.STONE);
        s.fill(bx + 1, floor, z - 2, bx + 3, floor, z + 2, Blocks.SPRUCE_PLANKS);
        s.chest(bx + 3, floor + 1, z, Direction.WEST, "chests/buried_workshop_vault");
        s.set(bx + 3, floor + 1, z + 2, Blocks.JUKEBOX);
        s.lantern(bx + 2, floor + 3, z, true);
        return s;
    }

    /** The Cartographer's hall: four maps of the same land, each smaller, and an empty hook for a fifth. */
    private static Site hall() {
        DreamPlaces.Place p = DreamPlaces.HALL;
        Site s = new Site(p.id());
        int x = p.x(), z = p.z(), g = p.top();
        s.clearRound(x, z, 12, g + 1, g + 14);
        int x0 = x - 7, x1 = x + 7, z0 = z - 5, z1 = z + 5;
        BlockState pillar = log(Blocks.SPRUCE_LOG, Direction.Axis.Y);
        for (int bx = x0; bx <= x1; bx++) {
            for (int bz = z0; bz <= z1; bz++) {
                s.set(bx, g, bz, Blocks.SPRUCE_PLANKS);
                boolean edgeX = bx == x0 || bx == x1;
                boolean edgeZ = bz == z0 || bz == z1;
                if (!edgeX && !edgeZ) continue;
                boolean post = (edgeX && edgeZ) || (edgeZ && (bx - x0) % 4 == 0) || (edgeX && (bz - z0) % 5 == 0);
                for (int y = g + 1; y <= g + 6; y++) {
                    boolean window = !post && y >= g + 3 && y <= g + 4 && edgeX;
                    s.set(bx, y, bz, post ? pillar : window ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
        }
        // The roof: ridge east to west.
        for (int step = 0; step <= 6; step++) {
            int y = g + 7 + step;
            int zn = z0 - 1 + step, zs = z1 + 1 - step;
            for (int bx = x0 - 1; bx <= x1 + 1; bx++) {
                if (zn < zs) {
                    s.set(bx, y, zn, stairs(Blocks.SPRUCE_STAIRS, Direction.SOUTH));
                    s.set(bx, y, zs, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH));
                    if (bx == x0 || bx == x1) for (int bz = zn + 1; bz < zs; bz++) s.set(bx, y, bz, Blocks.STONE_BRICKS);
                } else {
                    s.set(bx, y, zn, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
                }
            }
        }
        for (int bx = x0 + 1; bx < x1; bx++)
            for (int bz = z0 + 1; bz < z1; bz++) s.set(bx, g + 7, bz, Blocks.AIR);
        // The door, south.
        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        s.set(x, g + 1, z1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        s.set(x, g + 2, z1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // The four maps on the north wall, and the hook where a fifth would go.
        int[] mx = {x - 4, x - 2, x, x + 2};
        for (int i = 0; i < 4; i++)
            s.set(mx[i], g + 3, z0 + 1, ModBlocks.OLD_MAP.defaultBlockState().setValue(OldMapBlock.FACING, Direction.SOUTH).setValue(OldMapBlock.VARIANT, i));
        s.set(x + 4, g + 3, z0 + 1, Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(TripWireHookBlock.FACING, Direction.SOUTH));
        for (int i = 0; i < 4; i++) s.sign(mx[i], g + 2, z0 + 1, Direction.SOUTH, new String[]{"The first one.", "Year two.", "After the", "Last."}[i],
                new String[]{"All of it.", "The east", "The Woods", ""}[i], new String[]{"", "is gone.", "came apart.", ""}[i], "");
        // Tables, lecterns, shelves.
        s.set(x - 5, g + 1, z - 1, Blocks.CARTOGRAPHY_TABLE);
        s.set(x + 5, g + 1, z - 1, Blocks.CARTOGRAPHY_TABLE);
        s.set(x - 5, g + 1, z + 2, Blocks.LECTERN.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST));
        for (int bz = z0 + 1; bz <= z1 - 1; bz += 2) {
            s.set(x1 - 1, g + 1, bz, Blocks.BOOKSHELF);
            s.set(x1 - 1, g + 2, bz, Blocks.BOOKSHELF);
        }
        for (int bx = x - 2; bx <= x + 2; bx++) {
            s.set(bx, g + 1, z + 1, Blocks.SPRUCE_FENCE);
            s.set(bx, g + 2, z + 1, slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
        }
        s.set(x, g + 2, z + 1, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
        s.chest(x - 6, g + 1, z + 4, Direction.EAST, "chests/hall_of_maps");
        s.lantern(x - 3, g + 6, z, true);
        s.lantern(x + 3, g + 6, z, true);
        return s;
    }
}
