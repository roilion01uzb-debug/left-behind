package dev.leftbehind.dream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.registry.ModBlocks;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;

/**
 * Builds the World That Left Behind column by column: bedrock, stone, the ground of each region, water (lava in
 * Hell), the obsidian walls with their breaches, islands in the Floating Remains, and Rana's rose trails.
 * Trees, flowers and ores come from the biomes; the house and the pyramid from {@link DreamBuild}.
 */
public final class DreamGenerator extends ChunkGenerator {
    public static final MapCodec<DreamGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource)
    ).apply(i, i.stable(DreamGenerator::new)));

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState OBSIDIAN = Blocks.OBSIDIAN.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState PATH = Blocks.DIRT_PATH.defaultBlockState();

    /**
     * Rana's trails: from the door of the House of Four to the pyramid and to the two nearest breaches. She left
     * roses along them so nobody would lose their way. Pairs of points, x then z.
     */
    static final int[][] TRAILS = {
            {40, 41, 66, 50, 104, 88, 137, 140},
            {40, 41, 43, 22, 44, 3},
            {40, 41, 22, 44, 3, 44},
    };

    public DreamGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    // ---- the ground ------------------------------------------------------------------------------

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState randomState, StructureManager structureManager,
                                                       BiomeManager biomeManager, @Nullable WorldGenRegion carverBiomeRegion, Set<Holder<Biome>> possibleBiomes) {
        Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        BlockState[] column = new BlockState[getGenDepth()];
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = minX + lx;
                int z = minZ + lz;
                if (!fill(x, z, column)) continue;
                for (int y = 0; y < column.length; y++) {
                    BlockState state = column[y];
                    if (state == AIR) continue;
                    pos.set(lx, y, lz);
                    chunk.setBlockState(pos, state);
                    oceanFloor.update(lx, y, lz, state);
                    worldSurface.update(lx, y, lz, state);
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    /** Fills a column with what belongs there. False if it is empty. */
    static boolean fill(int x, int z, BlockState[] column) {
        Arrays.fill(column, AIR);
        if (!DreamWorld.inside(x, z)) return false;
        if (DreamWorld.wallColumn(x, z)) {
            int top = DreamWorld.wallTop(x, z);
            column[0] = BEDROCK;
            for (int y = 1; y <= top && y < column.length; y++) column[y] = OBSIDIAN;
            return true;
        }
        DreamWorld.Region region = DreamWorld.region(x, z);
        if (region == DreamWorld.Region.REMAINS) {
            int[] island = DreamWorld.island(x, z);
            if (island == null) return false;
            int top = island[0];
            for (int y = Math.max(0, island[1]); y <= top; y++) {
                column[y] = y == top ? DreamWorld.surface(x, z, top) : y >= top - 3 ? DIRT : STONE;
            }
            trail(x, z, top, column);
            return true;
        }
        int top = DreamWorld.height(x, z);
        column[0] = BEDROCK;
        for (int y = 1; y < top - 3; y++) column[y] = STONE;
        BlockState under = DreamWorld.under(x, z, top);
        for (int y = Math.max(1, top - 3); y < top; y++) column[y] = under;
        column[top] = DreamWorld.surface(x, z, top);
        if (top < DreamWorld.SEA) {
            BlockState fluid = DreamWorld.fluid(x, z);
            for (int y = top + 1; y <= DreamWorld.SEA; y++) column[y] = fluid;
        } else {
            trail(x, z, top, column);
        }
        return true;
    }

    /** Paths and roses. Only on grass, in Paradise mostly. */
    private static void trail(int x, int z, int top, BlockState[] column) {
        if (!column[top].is(Blocks.GRASS_BLOCK) || top + 1 >= column.length) return;
        int hash = hash(x, z);
        double d = trailDistance(x, z);
        if (d < 0.9) {
            if ((hash & 3) != 0) column[top] = PATH;
            return;
        }
        if (d >= 1.4 && d < 2.4 && hash % 7 == 0) {
            column[top + 1] = ModBlocks.OLD_ROSE.defaultBlockState();
            return;
        }
        // A few more, anywhere in Paradise, where she must have been walking.
        if (DreamWorld.region(x, z) == DreamWorld.Region.PARADISE && hash % 211 == 0) {
            column[top + 1] = ModBlocks.OLD_ROSE.defaultBlockState();
        }
    }

    static double trailDistance(double x, double z) {
        double best = Double.MAX_VALUE;
        for (int[] trail : TRAILS) {
            for (int i = 0; i + 3 < trail.length; i += 2) {
                best = Math.min(best, segment(x, z, trail[i], trail[i + 1], trail[i + 2], trail[i + 3]));
            }
        }
        return best;
    }

    private static double segment(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax;
        double dz = bz - az;
        double len = dx * dx + dz * dz;
        double t = len == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len));
        double cx = ax + t * dx - px;
        double cz = az + t * dz - pz;
        return Math.sqrt(cx * cx + cz * cz);
    }

    static int hash(int x, int z) {
        int h = x * 73428767 ^ z * 912931 ^ 0x5bd1e995;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    // ---- decoration --------------------------------------------------------------------------------

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
        super.applyBiomeDecoration(level, chunk, structureManager);
        DreamBuild.place(level, chunk);
        DreamSites.place(level, chunk);
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        var center = region.getCenter();
        BlockPos source = center.getWorldPosition().atY(region.getMaxY());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
        random.setDecorationSeed(region.getSeed(), center.getMinBlockX(), center.getMinBlockZ());
        NaturalSpawner.spawnMobsForChunkGeneration(region, source, center, random);
    }

    // ---- what other code asks about the ground ----------------------------------------------------

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor heightAccessor, RandomState randomState) {
        BlockState[] column = new BlockState[getGenDepth()];
        if (!fill(x, z, column)) return getMinY();
        for (int y = column.length - 1; y >= 0; y--) {
            if (type.isOpaque().test(column[y])) return y + 1;
        }
        return getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heightAccessor, RandomState randomState) {
        BlockState[] column = new BlockState[getGenDepth()];
        fill(x, z, column);
        return new NoiseColumn(getMinY(), column);
    }

    @Override
    public void addDebugScreenInfo(List<String> result, RandomState randomState, BlockPos feetPos, SamplerContext samplerContext) {
        result.add("The World That Left Behind: " + DreamWorld.region(feetPos.getX(), feetPos.getZ()).title);
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getGenDepth() {
        return 256;
    }

    @Override
    public int getSeaLevel() {
        return DreamWorld.SEA;
    }
}
