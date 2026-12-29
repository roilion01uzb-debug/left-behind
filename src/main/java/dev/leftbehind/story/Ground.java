package dev.leftbehind.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.leftbehind.LeftBehind;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

/**
 * What the ground was like before one of the places turned up on it. Nobody went there, so it goes away again and stands
 * somewhere else the next day, and there is grass where it was, block for block.
 */
public final class Ground extends SavedData {
    /** One place: what was there, in the order it was covered, and what was put there instead. */
    private record Kept(List<BlockState> palette, List<Long> at, List<Integer> was, List<Integer> put) {
        static final Codec<Kept> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.listOf().fieldOf("palette").forGetter(Kept::palette),
                Codec.LONG.listOf().fieldOf("at").forGetter(Kept::at),
                Codec.INT.listOf().fieldOf("was").forGetter(Kept::was),
                Codec.INT.listOf().fieldOf("put").forGetter(Kept::put)
        ).apply(i, Kept::new));
    }

    private static final Codec<Ground> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.STRING, Kept.CODEC).optionalFieldOf("places", Map.of()).forGetter(g -> g.places)
    ).apply(i, Ground::new));

    public static final SavedDataType<Ground> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "ground"), Ground::new, CODEC, null);

    private final Map<String, Kept> places;

    /** The place being built right now, and what it has covered so far. */
    private static @Nullable Map<BlockPos, BlockState> covering;

    public Ground() {
        this(Map.of());
    }

    private Ground(Map<String, Kept> places) {
        this.places = new HashMap<>(places);
    }

    private static Ground get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    /** Builds something and remembers everything it covers. */
    static void cover(ServerLevel level, String key, Runnable build) {
        Map<BlockPos, BlockState> before = new java.util.LinkedHashMap<>();
        covering = before;
        try {
            build.run();
        } finally {
            covering = null;
        }
        sweep(level, before.keySet());
        Map<BlockState, Integer> index = new HashMap<>();
        Kept kept = new Kept(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        java.util.function.ToIntFunction<BlockState> number = state -> index.computeIfAbsent(state, s -> {
            kept.palette.add(s);
            return kept.palette.size() - 1;
        });
        before.forEach((pos, state) -> {
            kept.at.add(pos.asLong());
            kept.was.add(number.applyAsInt(state));
            kept.put.add(number.applyAsInt(level.getBlockState(pos)));
        });
        Ground ground = get(level.getServer());
        ground.places.put(key, kept);
        ground.setDirty();
    }

    /** The grass and flowers it was built over don't leave seeds and petals lying about on the floor. */
    private static void sweep(ServerLevel level, java.util.Set<BlockPos> built) {
        if (built.isEmpty()) return;
        net.minecraft.world.phys.AABB box = null;
        for (BlockPos p : built) {
            net.minecraft.world.phys.AABB one = new net.minecraft.world.phys.AABB(p);
            box = box == null ? one : box.minmax(one);
        }
        for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box.inflate(1.5), e -> e.tickCount == 0)) item.discard();
    }

    /** Everything the story puts down goes through here. */
    static void set(ServerLevel level, BlockPos pos, BlockState state) {
        if (covering != null) covering.putIfAbsent(pos.immutable(), level.getBlockState(pos));
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    static boolean has(ServerLevel level, String key) {
        return get(level.getServer()).places.containsKey(key);
    }

    /** It stays: what was under it doesn't matter any more. */
    static void forget(ServerLevel level, String key) {
        Ground ground = get(level.getServer());
        if (ground.places.remove(key) != null) ground.setDirty();
    }

    /** As if it had never been there. What somebody has changed since is theirs. Returns false if nobody knows what was. */
    static boolean putBack(ServerLevel level, String key) {
        Ground ground = get(level.getServer());
        Kept kept = ground.places.remove(key);
        if (kept == null) return false;
        ground.setDirty();
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        List<BlockPos> all = new ArrayList<>();
        for (int i = 0; i < kept.at.size(); i++) {
            BlockPos pos = BlockPos.of(kept.at.get(i));
            level.getChunk(pos); // it may have gone to sleep since
            if (!level.getBlockState(pos).is(kept.palette.get(kept.put.get(i)).getBlock())) continue;
            all.add(pos);
            if (level.getBlockEntity(pos) instanceof Clearable things) things.clearContent();
            level.setBlock(pos, kept.palette.get(kept.was.get(i)), quiet);
        }
        // Water that was held back by it flows again.
        for (BlockPos pos : all) {
            BlockState now = level.getBlockState(pos);
            if (!now.getFluidState().isEmpty()) level.scheduleTick(pos, now.getFluidState().getType(), 5);
        }
        return true;
    }
}
