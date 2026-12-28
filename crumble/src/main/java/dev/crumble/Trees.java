package dev.crumble;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** A tree that is cut through falls over, away from whoever cut it, and its wood lies where it came down. */
public final class Trees {
    static final int MOST_LOGS = 320, MOST_LEAVES = 1600;
    private static final int FEWEST_LEAVES = 5;
    private static final List<Falling> FALLING = new ArrayList<>();

    private record Drop(Vec3 from, ItemStack stack) {}

    private static final class Falling {
        final ServerLevel level;
        final Topple how;
        final List<Drop> drops;
        int left;

        Falling(ServerLevel level, Topple how, List<Drop> drops, int left) {
            this.level = level;
            this.how = how;
            this.drops = drops;
            this.left = left;
        }

        void land() {
            for (Drop d : drops) {
                Vec3 at = how.at(d.from, how.end());
                BlockPos.MutableBlockPos pos = BlockPos.containing(at).mutable();
                int up = 0;
                while (up < 12 && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                    pos.move(Direction.UP);
                    up++;
                }
                ItemEntity item = new ItemEntity(level, at.x, up == 0 ? at.y : pos.getY() + 0.1, at.z, d.stack);
                item.setDefaultPickUpDelay();
                level.addFreshEntity(item);
            }
        }
    }

    private Trees() {}

    static void cut(ServerLevel level, ServerPlayer player, BlockPos cut, BlockState was) {
        if (!was.is(BlockTags.LOGS)) return;
        Map<BlockPos, BlockState> logs = logs(level, cut, was);
        if (logs == null || logs.isEmpty()) return;
        Map<BlockPos, BlockState> leaves = leaves(level, logs, cut);
        if (leaves.size() < FEWEST_LEAVES) return;

        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (BlockPos p : logs.keySet()) {
            low = Math.min(low, p.getY());
            high = Math.max(high, p.getY());
        }
        double x = 0, z = 0;
        int n = 0;
        for (BlockPos p : logs.keySet()) {
            if (p.getY() != low) continue;
            x += p.getX() + 0.5;
            z += p.getZ() + 0.5;
            n++;
        }
        // It comes down on the stump first, or on the ground.
        BlockPos.MutableBlockPos under = BlockPos.containing(x / n, low - 1, z / n).mutable();
        int gap = 0;
        while (gap < 3 && level.getBlockState(under).getCollisionShape(level, under).isEmpty()) {
            under.move(Direction.DOWN);
            gap++;
        }
        Topple how = way(level, logs, new Vec3(x / n, low - gap, z / n), Math.sqrt(n) * 0.5, high - low + 1, player.getYRot(), gap);

        boolean keep = !player.preventsBlockDrops();
        ItemStack tool = player.getMainHandItem();
        ItemStack cutWith = tool.copy();
        List<Drop> drops = new ArrayList<>();
        Map<BlockPos, BlockState> all = new LinkedHashMap<>(logs);
        all.putAll(leaves);
        if (keep) all.forEach((p, s) -> {
            for (ItemStack d : Block.getDrops(s, level, p, null, player, cutWith)) if (!d.isEmpty()) drops.add(new Drop(Vec3.atCenterOf(p), d));
        });
        BlockPos[] places = all.keySet().toArray(new BlockPos[0]);
        int[] states = new int[places.length];
        for (int i = 0; i < places.length; i++) states[i] = Block.getId(all.get(places[i]));
        FellPayload seen = new FellPayload(how, places, states);
        for (ServerPlayer p : PlayerLookup.around(level, how.foot(), 160)) if (ServerPlayNetworking.canSend(p, FellPayload.TYPE)) ServerPlayNetworking.send(p, seen);

        // The top goes first, so that nothing that hangs on it is left without it for longer than it has to be.
        for (int i = places.length - 1; i >= 0; i--) level.setBlock(places[i], states(all, places[i]), Block.UPDATE_ALL);
        // Every log is as much work for the axe as if it had been cut by itself.
        if (keep && tool.isDamageableItem()) tool.hurtAndBreak(logs.size(), player, InteractionHand.MAIN_HAND);
        FALLING.add(new Falling(level, how, drops, how.curve().length));
        Crumble.LOG.debug("A tree falls: {} logs, {} leaves, to {} degrees in {} ticks", logs.size(), leaves.size(), Math.toDegrees(how.end()), how.curve().length);
    }

    private static BlockState states(Map<BlockPos, BlockState> all, BlockPos p) {
        return all.get(p).getFluidState().createLegacyBlock();
    }

    /** Everything of the trunk that hung on the block that is gone, or null if it still stands on something, or was built. */
    private static @Nullable Map<BlockPos, BlockState> logs(ServerLevel level, BlockPos cut, BlockState was) {
        Map<BlockPos, BlockState> found = new LinkedHashMap<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        next.add(cut);
        while (!next.isEmpty()) {
            BlockPos from = next.poll();
            for (BlockPos q : BlockPos.betweenClosed(from.offset(-1, from.equals(cut) ? 0 : -1, -1), from.offset(1, 1, 1))) {
                // What is beside or under the cut stays, unless it hangs on something above it.
                if (q.equals(cut) || found.containsKey(q)) continue;
                BlockState s = level.getBlockState(q);
                if (!kin(s, was)) continue;
                BlockPos p = q.immutable();
                found.put(p, s);
                if (found.size() > MOST_LOGS) return null;
                next.add(p);
            }
        }
        for (BlockPos p : found.keySet()) {
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (found.containsKey(q)) continue;
                BlockState s = level.getBlockState(q);
                if (s.is(BlockTags.LEAVES) || !s.isCollisionShapeFullBlock(level, q)) continue;
                if (d == Direction.DOWN) return null;                                                   // it stands
                if (!s.is(BlockTags.LOGS) && !natural(s)) return null;                                  // a wall, a house
            }
        }
        return found;
    }

    private static boolean kin(BlockState s, BlockState was) {
        return s.is(BlockTags.LOGS) && s.getBlock() == was.getBlock();
    }

    private static boolean natural(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BEEHIVES) || s.is(BlockTags.MUD)
                || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) || s.is(net.minecraft.world.level.block.Blocks.MANGROVE_ROOTS)
                || s.is(net.minecraft.world.level.block.Blocks.CREAKING_HEART);
    }

    /** Its leaves. A leaf knows how far the nearest log is; if that is less than the way to this tree, it belongs to another. */
    private static Map<BlockPos, BlockState> leaves(ServerLevel level, Map<BlockPos, BlockState> logs, BlockPos cut) {
        Map<BlockPos, BlockState> found = new LinkedHashMap<>();
        Map<BlockPos, Integer> far = new HashMap<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>(logs.keySet());
        for (BlockPos p : logs.keySet()) far.put(p, 0);
        far.put(cut, 0);
        next.add(cut);
        while (!next.isEmpty() && found.size() < MOST_LEAVES) {
            BlockPos from = next.poll();
            int d = far.get(from) + 1;
            if (d > 6) continue;
            for (Direction to : Direction.values()) {
                BlockPos p = from.relative(to);
                if (far.containsKey(p)) continue;
                BlockState s = level.getBlockState(p);
                if (!(s.getBlock() instanceof LeavesBlock) || s.getValue(LeavesBlock.PERSISTENT) || s.getValue(LeavesBlock.DISTANCE) < d) continue;
                far.put(p, d);
                found.put(p, s);
                next.add(p);
            }
        }
        return found;
    }

    /** Away from the player, unless something is in the way there and not a little to the side. */
    private static Topple way(ServerLevel level, Map<BlockPos, BlockState> logs, Vec3 middle, double half, int length, float yaw, int gap) {
        Topple best = null;
        for (int turn : new int[] {0, 30, -30, 60, -60, 90, -90}) {
            double a = Math.toRadians(yaw + turn);
            Vec3 dir = new Vec3(-Math.sin(a), 0, Math.cos(a));
            Vec3 foot = middle.add(dir.scale(half));
            Topple open = new Topple(foot, dir, length, (float) Math.toRadians(105), gap);
            Topple t = new Topple(foot, dir, length, stop(level, logs, open), gap);
            if (best == null || t.end() > best.end() + 0.35F) best = t;
            if (best.end() > 1.2F) break;
        }
        return best;
    }

    /** How far it can lean before its trunk lies on something. */
    private static float stop(ServerLevel level, Map<BlockPos, BlockState> logs, Topple how) {
        for (float deg = 6; deg < 105; deg += 1.5F) {
            double a = Math.toRadians(deg);
            for (BlockPos p : logs.keySet()) {
                if (p.getY() - how.foot().y - how.gap() < 1.5) continue;
                Vec3 at = how.at(Vec3.atCenterOf(p), a).add(0, -0.35, 0);
                BlockPos q = BlockPos.containing(at);
                if (logs.containsKey(q)) continue;
                BlockState s = level.getBlockState(q);
                if (!s.is(BlockTags.LEAVES) && !s.getCollisionShape(level, q).isEmpty()) return (float) a;
            }
        }
        return how.end();
    }

    static void tick() {
        for (Iterator<Falling> it = FALLING.iterator(); it.hasNext(); ) {
            Falling f = it.next();
            if (--f.left > 0) continue;
            it.remove();
            f.land();
        }
    }

    static void finish() {
        FALLING.forEach(Falling::land);
        FALLING.clear();
    }
}
