package dev.leftbehind.dream;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;

/**
 * Keeps the dream's trees off its places. A tree that grows next to the Wayfarer's Shelter hides it under its
 * leaves, and the places are cleared before the chunk next door has grown its trees, so the trees have to stay
 * away by themselves: no trunk closer than a few blocks outside a place's levelled ground.
 */
public final class AwayFromPlaces implements PlacementFilter {
    private static final AwayFromPlaces INSTANCE = new AwayFromPlaces();
    public static final MapCodec<AwayFromPlaces> CODEC = MapCodec.unit(() -> INSTANCE);

    private AwayFromPlaces() {}

    public static void register() {
        Registry.register(BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, DreamWorld.id("away_from_places"), CODEC);
    }

    /** True when a tree may grow here. */
    public static boolean clear(int x, int z) {
        for (DreamPlaces.Place p : DreamPlaces.ALL) {
            int margin = p.kind() == DreamPlaces.Kind.DEN ? 2 : Math.max(p.pad() - p.radius(), 0) + 6;
            if (p.contains(x, z, margin)) return false;
        }
        return true;
    }

    @Override
    public boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos origin) {
        return clear(origin.getX(), origin.getZ());
    }

    @Override
    public MapCodec<AwayFromPlaces> codec() {
        return CODEC;
    }
}
