package dev.leftbehind.dream;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * Every place in the World That Left Behind that somebody built or used: where it is, how big, what Steve says the
 * first time you find it together, and which journal entry it opens. The ground under each place is levelled by
 * {@link DreamWorld#height}, and in the Floating Remains each place gets an island of its own.
 */
public final class DreamPlaces {
    public enum Kind {
        /** Story places: the witnesses live here from 0.8.3. */
        MAJOR,
        SMALL,
        /** A Bramblefox den. Not announced. */
        DEN
    }

    /**
     * @param pad    how far out the ground is levelled (0: not at all)
     * @param island for the Floating Remains: the island's radius, 0 elsewhere
     * @param top    for an island, the y of its grass; elsewhere ignored
     * @param safe   somewhere Mossbacks walk to and Amberwings gather
     */
    public record Place(String id, String title, Kind kind, int x, int z, int radius, int pad, int island, int top, boolean safe,
                        @Nullable String steveLine, @Nullable String journal) {
        public DreamWorld.Region region() {
            return DreamWorld.region(x, z);
        }

        public BlockPos center() {
            return new BlockPos(x, y() + 1, z);
        }

        /** The y of the levelled ground (the top solid block). */
        public int y() {
            return DreamPlaces.y(this);
        }

        public boolean contains(int px, int pz, int margin) {
            int dx = px - x;
            int dz = pz - z;
            int r = radius + margin;
            return dx * dx + dz * dz <= r * r;
        }
    }

    public static final List<Place> ALL = new ArrayList<>();

    // ---- Paradise ----
    public static final Place HOUSE = add(new Place("house_of_four", "The House of Four", Kind.MAJOR, DreamWorld.HOUSE_X, DreamWorld.HOUSE_Z, 12, 0, 0, 0, true, null, null));
    public static final Place PYRAMID = add(new Place("foundation_pyramid", "The Foundation Pyramid", Kind.MAJOR, DreamWorld.PYRAMID_X, DreamWorld.PYRAMID_Z, 18, 0, 0, 0, true, null, null));
    public static final Place GARDEN = add(new Place("ranas_garden", "Rana's Garden", Kind.MAJOR, 96, 52, 12, 15, 0, 0, true,
            "Her garden. She'd sit right there and tell the roses what we'd done all day. ...somebody should still be telling them.", "place_garden"));
    public static final Place WELL = add(new Place("empty_well", "The Empty Well", Kind.SMALL, 124, 26, 4, 7, 0, 0, true,
            "The old well. It went dry the summer before... before. She said it still had something in it. I never looked.", "place_well"));
    public static final Place FARM = add(new Place("forgotten_farm", "The Forgotten Farm", Kind.SMALL, 206, 72, 12, 16, 0, 0, true,
            "I planted this. Every row. Wheat first, because it was the only seed we had. ...it never stopped growing, did it.", "place_farm"));
    public static final Place LAKE = add(new Place("quiet_lake", "The Quiet Lake", Kind.SMALL, 198, 200, 16, 0, 0, 0, true,
            "The quiet lake. Nothing ever happened here. That's why we came. ...sit with me a minute?", "place_lake"));
    public static final Place CIRCLE_PARADISE = add(new Place("stone_circle_paradise", "Stone Circle", Kind.SMALL, 98, 204, 6, 9, 0, 0, true,
            "When we lost each other, we came to the stones and waited. Whoever got here first waited longest.", "place_circles"));
    public static final Place TOWER_PARADISE = add(new Place("boundary_tower_paradise", "Boundary Tower", Kind.SMALL, 238, 238, 4, 7, 0, 0, false,
            "The towers were how we knew where the world stopped. The Cartographer measured it every week. It never got bigger.", "place_towers"));

    // ---- the Woods ----
    public static final Place LOOKOUT = add(new Place("lookout", "The Lookout", Kind.MAJOR, -72, 118, 6, 9, 0, 0, false,
            "Beast Boy built this. He sat up here for days. He said he was watching birds. He wasn't watching birds.", "place_lookout"));
    public static final Place SHELTER = add(new Place("wayfarers_shelter", "Wayfarer's Shelter", Kind.SMALL, -38, 206, 5, 8, 0, 0, true,
            "A shelter. Somebody kept the fire going here for a long time. ...we can rest. Not for long.", "place_shelter"));
    public static final Place CAMP = add(new Place("silent_camp", "The Silent Camp", Kind.SMALL, -190, 72, 8, 11, 0, 0, false,
            "These aren't ours. Somebody else came through here. Somebody who wasn't us. Don't touch anything. ...please.", "place_camp"));
    public static final Place HOLLOWS = add(new Place("amberwing_hollows", "Amberwing Hollows", Kind.SMALL, -148, 168, 11, 15, 0, 0, true,
            "The hollows. Follow the moths when it gets dark. They always know the way out. They knew before we did.", "place_hollows"));
    public static final Place DEN_1 = add(new Place("den_1", "A den", Kind.DEN, -104, 40, 3, 5, 0, 0, false, null, null));
    public static final Place DEN_2 = add(new Place("den_2", "A den", Kind.DEN, -214, 152, 3, 5, 0, 0, false, null, null));
    public static final Place DEN_3 = add(new Place("den_3", "A den", Kind.DEN, -118, 236, 3, 5, 0, 0, false, null, null));
    public static final Place CIRCLE_WOODS = add(new Place("stone_circle_woods", "Stone Circle", Kind.SMALL, -206, 222, 6, 9, 0, 0, true,
            "Another circle. Beast Boy moved one of these stones once, to see what would happen. Nothing did. He put it back anyway.", "place_circles"));
    public static final Place TOWER_WOODS = add(new Place("boundary_tower_woods", "Boundary Tower", Kind.SMALL, -239, 238, 4, 7, 0, 0, false,
            "The towers were how we knew where the world stopped. The Cartographer measured it every week. It never got bigger.", "place_towers"));

    // ---- Hell ----
    public static final Place MINE = add(new Place("abandoned_mine", "The Abandoned Mine", Kind.SMALL, -92, -100, 6, 10, 0, 0, false,
            "Our mine. Before this place was like this. Listen. ...do you hear digging? Then we shouldn't go down there. Let's go down there anyway.", "place_mine"));
    public static final Place FOUNDATION = add(new Place("sealed_foundation", "The Sealed Foundation", Kind.SMALL, -160, -172, 9, 13, 0, 0, false,
            "Don't touch those stones. Something sleeps in them. It was guarding that door before we got here.", "place_foundation"));
    public static final Place CIRCLE_HELL = add(new Place("stone_circle_hell", "Stone Circle", Kind.SMALL, -168, -52, 6, 9, 0, 0, false,
            "Even here. We used to meet here. It was green, then.", "place_circles"));
    public static final Place TOWER_HELL = add(new Place("boundary_tower_hell", "Boundary Tower", Kind.SMALL, -239, -239, 4, 7, 0, 0, false,
            "The towers were how we knew where the world stopped. The Cartographer measured it every week. It never got bigger.", "place_towers"));

    // ---- the Floating Remains ----
    public static final Place BRIDGE = add(new Place("unfinished_bridge", "The Unfinished Bridge", Kind.MAJOR, 70, -82, 12, 0, 13, 84, false,
            "Black Steve's bridge. He was going to join all of it back together, one island at a time. He got this far.", "place_bridge"));
    public static final Place BRIDGE_FAR = add(new Place("bridge_far_island", "The far island", Kind.DEN, 148, -118, 8, 0, 11, 86, false, null, null));
    public static final Place WORKSHOP = add(new Place("buried_workshop", "The Buried Workshop", Kind.SMALL, 212, -58, 8, 0, 11, 82, false,
            "His workshop. He buried it so the island wouldn't take it when it went. Mind the gears. He counted them.", "place_workshop"));
    public static final Place HALL = add(new Place("hall_of_maps", "The Hall of Maps", Kind.MAJOR, 170, -198, 14, 0, 17, 92, true,
            "The Hall of Maps. The Cartographer drew the world every time it changed. Look at them side by side. ...look at the edges.", "place_hall"));
    public static final Place TOWER_REMAINS = add(new Place("boundary_tower_remains", "Boundary Tower", Kind.SMALL, 236, -237, 4, 0, 7, 80, false,
            "The towers were how we knew where the world stopped. The Cartographer measured it every week. It never got bigger.", "place_towers"));

    private static final int[] Y_CACHE = new int[64];

    private DreamPlaces() {}

    private static Place add(Place p) {
        ALL.add(p);
        return p;
    }

    static synchronized int y(Place p) {
        int i = ALL.indexOf(p);
        if (i >= 0 && Y_CACHE[i] != 0) return Y_CACHE[i];
        int y;
        if (p == HOUSE) y = DreamWorld.HOUSE_Y;
        else if (p == PYRAMID) y = DreamWorld.PYRAMID_Y;
        else if (p.island > 0) y = p.top;
        else if (p == LAKE) y = DreamWorld.SEA - 3;
        else y = Math.max(DreamWorld.SEA + 3, Mth.floor(DreamWorld.rawHeight(p.x, p.z, p.region())));
        if (i >= 0) Y_CACHE[i] = y;
        return y;
    }

    /** The place at this spot, if any. */
    public static @Nullable Place at(int x, int z, int margin) {
        for (Place p : ALL) if (p.kind != Kind.DEN && p.contains(x, z, margin)) return p;
        return null;
    }

    /** A safe place in the same region, somewhere between min and max blocks away. */
    public static @Nullable BlockPos safeNear(BlockPos from, int min, int max, RandomSource random) {
        DreamWorld.Region region = DreamWorld.region(from.getX(), from.getZ());
        List<Place> options = new ArrayList<>();
        for (Place p : ALL) {
            if (!p.safe || p.island > 0) continue;
            if (p.region() != region && region != DreamWorld.Region.REMAINS) continue;
            double d = Math.hypot(p.x - from.getX(), p.z - from.getZ());
            if (d >= min && d <= max) options.add(p);
        }
        if (options.isEmpty()) return null;
        return options.get(random.nextInt(options.size())).center();
    }

    /** The nearest Bramblefox den, if one is near enough to be home. */
    public static @Nullable BlockPos denNear(BlockPos from) {
        Place best = null;
        double bestD = 80;
        for (Place p : ALL) {
            if (!p.id.startsWith("den_")) continue;
            double d = Math.hypot(p.x - from.getX(), p.z - from.getZ());
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best == null ? null : best.center();
    }

    /** Ground levelling: the pad height, and how strongly it applies here (0 none, 1 fully). */
    static double padWeight(Place p, int x, int z) {
        if (p.pad <= 0 || p.island > 0) return 0;
        double d = Math.hypot(x - p.x, z - p.z);
        double r0 = p.pad;
        double r1 = p.pad + 9;
        if (d <= r0) return 1;
        if (d >= r1) return 0;
        double t = (d - r0) / (r1 - r0);
        return 1 - t * t * (3 - 2 * t);
    }
}
