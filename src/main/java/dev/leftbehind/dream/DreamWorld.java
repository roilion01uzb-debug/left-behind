package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.jspecify.annotations.Nullable;

/**
 * The World That Left Behind: where everything is, and what the ground looks like.
 *
 * <p>It is small and finite, like the worlds of early 2010: 512 by 512 blocks, from -256 to 255 on both axes. Past
 * the edge there is nothing but fog. Two walls of obsidian run along the X and Z axes and cross at 0,0, as the
 * walls of an early Infdev world did, and they cut the world into four regions:
 * <ul>
 *   <li>Paradise, "The Days We Had" (south-east, +X +Z): flowers, lakes, the House of Four, the brick pyramid.</li>
 *   <li>The Woods, "The Places We Hid" (south-west, -X +Z): dark, close trees.</li>
 *   <li>Hell, "The Place Without Morning" (north-west, -X -Z): dirt, gravel and lava under a red sky.</li>
 *   <li>The Floating Remains, "The Things We Lost" (north-east, +X -Z): islands over nothing.</li>
 * </ul>
 * The walls have fallen in at twelve places. Those breaches are the crossing points: when the dream is ending, one
 * of them wakes up, and that is the way home.
 *
 * <p>The terrain comes from a fixed seed, so it is the same world in every save. It is the one that was left behind.
 */
public final class DreamWorld {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, id("world_that_left_behind"));
    public static final ResourceKey<WorldClock> CLOCK = ResourceKey.create(Registries.WORLD_CLOCK, id("dream"));

    /** The world runs from -HALF to HALF - 1 on both axes. */
    public static final int HALF = 256;
    public static final int SEA = 62;
    public static final int WALL_TOP = 150;
    /** Where the breaches are, as distances from 0,0 along each arm of the walls. */
    public static final int[] GAPS = {44, 120, 196};
    private static final long SEED = 0x1EF7BE41DL;

    public enum Region {
        PARADISE("Paradise", "The Days We Had"), WOODS("The Woods", "The Places We Hid"),
        HELL("Hell", "The Place Without Morning"), REMAINS("The Floating Remains", "The Things We Lost");

        public final String title;
        public final String subtitle;

        Region(String title, String subtitle) {
            this.title = title;
            this.subtitle = subtitle;
        }
    }

    /** The four arms of the walls. A crossing point is an arm and one of the {@link #GAPS}. */
    public enum Arm {
        EAST(1, 0), WEST(-1, 0), SOUTH(0, 1), NORTH(0, -1);

        public final int dx;
        public final int dz;

        Arm(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }
    }

    /** One of the twelve breaches in the walls. */
    public record Crossing(Arm arm, int index) {
        /** The middle of the breach, on the ground. */
        public BlockPos pos() {
            int d = GAPS[index];
            int x = switch (arm) {
                case EAST -> d;
                case WEST -> -d - 1;
                default -> 0;
            };
            int z = switch (arm) {
                case SOUTH -> d;
                case NORTH -> -d - 1;
                default -> 0;
            };
            return new BlockPos(x, gapFloor(x, z, arm) + 1, z);
        }

        public String id() {
            return arm.name().charAt(0) + String.valueOf(index + 1);
        }

        public static @Nullable Crossing byId(String id) {
            for (Crossing c : all()) if (c.id().equalsIgnoreCase(id)) return c;
            return null;
        }

        public static java.util.List<Crossing> all() {
            java.util.List<Crossing> out = new java.util.ArrayList<>();
            for (Arm arm : Arm.values()) for (int i = 0; i < GAPS.length; i++) out.add(new Crossing(arm, i));
            return out;
        }
    }

    // ---- landmarks ----------------------------------------------------------------------------

    /** The House of Four: where you wake up. Its door faces north, towards the walls. */
    public static final int HOUSE_X = 40;
    public static final int HOUSE_Z = 48;
    /** The Foundation Pyramid, made of brick, out in the fields. Its way in faces west. */
    public static final int PYRAMID_X = 150;
    public static final int PYRAMID_Z = 140;
    public static final int PYRAMID_HALF = 11;

    private static final SimplexNoise N1;
    private static final SimplexNoise N2;
    private static final SimplexNoise N3;
    private static final SimplexNoise N4;
    private static final SimplexNoise N5;
    private static final SimplexNoise N6;
    private static final SimplexNoise N7;
    private static final SimplexNoise N8;

    static {
        LegacyRandomSource random = new LegacyRandomSource(SEED);
        N1 = new SimplexNoise(random);
        N2 = new SimplexNoise(random);
        N3 = new SimplexNoise(random);
        N4 = new SimplexNoise(random);
        N5 = new SimplexNoise(random);
        N6 = new SimplexNoise(random);
        N7 = new SimplexNoise(random);
        N8 = new SimplexNoise(random);
    }

    /** Ground height of the house and the pyramid: worked out once, from the land as it would have been. */
    public static final int HOUSE_Y = Math.max(SEA + 3, Mth.floor(rawHeight(HOUSE_X, HOUSE_Z, Region.PARADISE)));
    public static final int PYRAMID_Y = Math.max(SEA + 2, Mth.floor(rawHeight(PYRAMID_X, PYRAMID_Z, Region.PARADISE)));

    private DreamWorld() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, path);
    }

    public static boolean is(Level level) {
        return level.dimension().equals(LEVEL);
    }

    public static @Nullable ServerLevel level(MinecraftServer server) {
        return server.getLevel(LEVEL);
    }

    public static boolean inside(int x, int z) {
        return x >= -HALF && x < HALF && z >= -HALF && z < HALF;
    }

    public static Region region(int x, int z) {
        if (x >= 0) return z >= 0 ? Region.PARADISE : Region.REMAINS;
        return z >= 0 ? Region.WOODS : Region.HELL;
    }

    /** True for the two-block-thick walls along both axes. */
    public static boolean wallColumn(int x, int z) {
        return x == -1 || x == 0 || z == -1 || z == 0;
    }

    /** How far a column is from the nearest wall face (0 = touching it). */
    public static int wallDistance(int x, int z) {
        int dx = x >= 0 ? x - 1 : -x - 2;
        int dz = z >= 0 ? z - 1 : -z - 2;
        return Math.max(0, Math.min(dx, dz));
    }

    /** How far a column is from the edge of the world (0 = the outermost column). */
    public static int edgeDistance(int x, int z) {
        return Math.min(Math.min(x + HALF, HALF - 1 - x), Math.min(z + HALF, HALF - 1 - z));
    }

    // ---- the ground ------------------------------------------------------------------------------

    /** The land before anything was built on it. */
    static double rawHeight(int x, int z, Region region) {
        double a = N1.get(x / 96.0, z / 96.0);
        double b = N2.get(x / 34.0, z / 34.0);
        double c = N3.get(x / 12.0, z / 12.0);
        return switch (region) {
            case PARADISE -> 65.5 + a * 6.5 + b * 3.0 + c * 0.7;
            case WOODS -> 68.0 + a * 8.0 + b * 4.0 + c * 1.2;
            case HELL -> 64.5 + a * 9.0 + b * 5.0 + c * 1.8;
            case REMAINS -> SEA + 4 + b * 2.0 + c * 0.8;
        };
    }

    /** Smooth step from 1 (inside r0) to 0 (outside r1). */
    private static double flat(double d, double r0, double r1) {
        if (d <= r0) return 1;
        if (d >= r1) return 0;
        double t = (d - r0) / (r1 - r0);
        return 1 - t * t * (3 - 2 * t);
    }

    /** The y of the top solid block of the ground, or Integer.MIN_VALUE where there is none. */
    public static int height(int x, int z) {
        if (!inside(x, z)) return Integer.MIN_VALUE;
        Region region = region(x, z);
        int wall = wallDistance(x, z);
        if (region == Region.REMAINS && wall >= 7) return Integer.MIN_VALUE; // islands are separate, see island()
        double h = rawHeight(x, z, region);
        // Dry land along the walls and at the edge: nothing pours over the side, nothing floods a breach.
        if (wall < 6) h = Math.max(h, SEA + 2 + (6 - wall) * 0.15);
        int edge = edgeDistance(x, z);
        if (edge < 10) h = Math.max(h, SEA + 2 + (10 - edge) * 0.25);
        // The house and the pyramid stand on level ground.
        double house = flat(Math.hypot(x - HOUSE_X, z - HOUSE_Z), 10, 18);
        if (house > 0) h = Mth.lerp(house, h, HOUSE_Y);
        double pyramid = flat(Math.max(Math.abs(x - PYRAMID_X), Math.abs(z - PYRAMID_Z)), PYRAMID_HALF + 4, PYRAMID_HALF + 12);
        if (pyramid > 0) h = Mth.lerp(pyramid, h, PYRAMID_Y);
        // Every other place that was built on level ground.
        for (DreamPlaces.Place p : DreamPlaces.ALL) {
            if (Math.abs(x - p.x()) > p.pad() + 10 || Math.abs(z - p.z()) > p.pad() + 10) continue;
            double w = DreamPlaces.padWeight(p, x, z);
            if (w > 0) h = Mth.lerp(w, h, p.y());
        }
        // The Quiet Lake: a round, still basin.
        DreamPlaces.Place lake = DreamPlaces.LAKE;
        double dl = Math.hypot(x - lake.x(), z - lake.z());
        if (dl < lake.radius() + 12) {
            double shore = lake.radius() * (0.85 + 0.15 * N3.get(x / 11.0, z / 11.0));
            if (dl < shore) h = Math.min(h, SEA - 1 - Math.min(4, (shore - dl) * 0.6));
            else h = Mth.lerp(flat(dl - shore, 0, 10), h, SEA + 1.2);
        }
        // Amberwing Hollows: a bowl in the trees.
        DreamPlaces.Place hollows = DreamPlaces.HOLLOWS;
        double dh = Math.hypot(x - hollows.x(), z - hollows.z());
        if (dh < hollows.radius()) h -= 5 * (1 - (dh / hollows.radius()) * (dh / hollows.radius()));
        return Mth.floor(h);
    }

    /** For the Floating Remains: the top and bottom of an island at this column, or null. */
    public static int @Nullable [] island(int x, int z) {
        if (!inside(x, z) || region(x, z) != Region.REMAINS) return null;
        int wall = wallDistance(x, z);
        if (wall < 7) {
            // A ledge along the walls, hanging off them: the land they were holding up.
            int top = height(x, z);
            int bottom = top - 6 - (int) ((6 - wall) * 3.5) - (int) (Math.abs(N3.get(x / 6.0, z / 6.0)) * 6);
            return new int[]{top, Math.max(1, bottom)};
        }
        if (edgeDistance(x, z) < 4) return null;
        // The islands that something was built on: always there, always the same.
        for (DreamPlaces.Place p : DreamPlaces.ALL) {
            if (p.island() <= 0) continue;
            double d = Math.hypot(x - p.x(), z - p.z());
            double r = p.island() * (0.9 + 0.12 * N5.get(x / 7.0, z / 7.0));
            if (d < r) {
                int top = p.top();
                int bottom = Mth.floor(top - 3 - (r - d) * 1.7 - Math.abs(N3.get(x / 5.0, z / 5.0)) * 4);
                return new int[]{top, bottom};
            }
        }
        double m = N4.get(x / 58.0, z / 58.0) + 0.38 * N5.get(x / 19.0, z / 19.0);
        if (m > 0.34) {
            double s = m - 0.34;
            int top = Mth.floor(76 + 12 * N6.get(x / 90.0, z / 90.0) + s * 9);
            int bottom = Mth.floor(top - 3 - s * 55 - Math.abs(N3.get(x / 7.0, z / 7.0)) * 4);
            return new int[]{top, bottom};
        }
        double m2 = N7.get(x / 36.0, z / 36.0) + 0.3 * N8.get(x / 13.0, z / 13.0);
        if (m2 > 0.55) {
            double s = m2 - 0.55;
            int top = Mth.floor(104 + 8 * N6.get(x / 50.0 + 40, z / 50.0) + s * 8);
            int bottom = Mth.floor(top - 2 - s * 40);
            return new int[]{top, bottom};
        }
        return null;
    }

    /** The liquid that fills low ground here. */
    public static BlockState fluid(int x, int z) {
        return region(x, z) == Region.HELL ? Blocks.LAVA.defaultBlockState() : Blocks.WATER.defaultBlockState();
    }

    /** The block on top of the ground, by region and a little noise. */
    public static BlockState surface(int x, int z, int top) {
        Region region = region(x, z);
        double c = N3.get(x / 9.0 + 100, z / 9.0);
        boolean wet = top <= SEA;
        boolean shore = top <= SEA + 1;
        return switch (region) {
            case PARADISE -> wet ? (c > 0.3 ? Blocks.CLAY.defaultBlockState() : Blocks.SAND.defaultBlockState())
                    : shore ? Blocks.SAND.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            case WOODS -> wet ? Blocks.GRAVEL.defaultBlockState() : shore ? Blocks.COARSE_DIRT.defaultBlockState()
                    : c > 0.55 ? Blocks.PODZOL.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
            case HELL -> shore ? Blocks.GRAVEL.defaultBlockState() : c > 0.45 ? Blocks.COARSE_DIRT.defaultBlockState()
                    : c < -0.6 ? Blocks.GRAVEL.defaultBlockState() : N2.get(x / 20.0, z / 20.0 + 50) > 0.6 ? Blocks.STONE.defaultBlockState()
                    : Blocks.DIRT.defaultBlockState();
            case REMAINS -> Blocks.GRASS_BLOCK.defaultBlockState();
        };
    }

    public static BlockState under(int x, int z, int top) {
        Region region = region(x, z);
        if (top <= SEA + 1 && region == Region.PARADISE) return Blocks.SAND.defaultBlockState();
        if (region == Region.HELL && top <= SEA + 1) return Blocks.GRAVEL.defaultBlockState();
        return Blocks.DIRT.defaultBlockState();
    }

    // ---- the walls -------------------------------------------------------------------------------

    /** Which arm a wall column belongs to, or null at the crossing in the middle. */
    public static @Nullable Arm armOf(int x, int z) {
        boolean xWall = x == -1 || x == 0;
        boolean zWall = z == -1 || z == 0;
        if (xWall && zWall) return null;
        if (zWall) return x > 0 ? Arm.EAST : Arm.WEST;
        return z > 0 ? Arm.SOUTH : Arm.NORTH;
    }

    /** How far along its arm a wall column is, from 0,0. */
    private static int along(int x, int z, Arm arm) {
        return switch (arm) {
            case EAST -> x;
            case WEST -> -x - 1;
            case SOUTH -> z;
            case NORTH -> -z - 1;
        };
    }

    /** The floor of a breach: as high as the land on either side of the wall. */
    static int gapFloor(int x, int z, Arm arm) {
        int a;
        int b;
        if (arm == Arm.EAST || arm == Arm.WEST) {
            a = height(x, 1);
            b = height(x, -2);
        } else {
            a = height(1, z);
            b = height(-2, z);
        }
        return Math.max(Math.max(a, b), SEA + 2);
    }

    /** The top of the wall at this wall column. Below the ground it is always solid. Returns the floor height in a breach. */
    public static int wallTop(int x, int z) {
        Arm arm = armOf(x, z);
        if (arm == null) return WALL_TOP + 6; // the middle stands a little higher
        int d = along(x, z, arm);
        int best = Integer.MAX_VALUE;
        for (int gap : GAPS) best = Math.min(best, Math.abs(d - gap));
        if (best <= 1) return gapFloor(x, z, arm);
        if (best <= 9) {
            int floor = gapFloor(x, z, arm);
            double jag = N8.get(x / 3.0, z / 3.0) * 4;
            return Math.min(WALL_TOP, floor + (int) ((best - 1) * 7 + jag));
        }
        // Weathered: the top is uneven.
        return WALL_TOP - (int) (Math.abs(N7.get(x / 5.0, z / 5.0)) * 5);
    }

    /** The crossing point this position is standing in, if any (within the breach, near the floor). */
    public static @Nullable Crossing crossingAt(BlockPos pos) {
        for (Crossing c : Crossing.all()) {
            BlockPos p = c.pos();
            int dAlong = c.arm().dx != 0 ? Math.abs(pos.getX() - p.getX()) : Math.abs(pos.getZ() - p.getZ());
            int dAcross = c.arm().dx != 0 ? Math.abs(pos.getZ() * 2 + 1) : Math.abs(pos.getX() * 2 + 1);
            if (dAlong <= 1 && dAcross <= 3 && Math.abs(pos.getY() - p.getY()) <= 3) return c;
        }
        return null;
    }
}
