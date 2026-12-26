package dev.leftbehind.entity;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Where Steve turns up when he has found you again: a place you could walk to from where you stand (in the mine with
 * you, not on the grass sixty blocks above it), and out of your sight if there is such a place, so he walks into view
 * instead of popping into it.
 */
public final class Arrival {
    private static final int MAX_STEPS = 4000;

    private Arrival() {}

    /** The best spot between min and max blocks away, or a closer one if that's all there is. Null if there's no ground. */
    public static @Nullable BlockPos near(ServerLevel level, ServerPlayer player, int min, int max) {
        BlockPos from = footing(level, player);
        if (from == null) return null;
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        open.add(from);
        seen.add(from.asLong());
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1f);
        BlockPos best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        // From a hillside you can step onto a treetop. That's no place to turn up, unless you're on one yourself.
        boolean inTree = SteveMoves.grown(level, from.below());
        int steps = 0;
        while (!open.isEmpty() && steps++ < MAX_STEPS) {
            BlockPos at = open.poll();
            double dist = Math.sqrt(at.distSqr(from));
            if (dist >= 2.5) {
                // In range first, then hidden, then behind you. A little chance, so it isn't the same corner every time.
                double score = level.getRandom().nextDouble();
                if (inTree && SteveMoves.grown(level, at.below())) score -= 20;
                if (dist >= min) score += 4;
                else score += dist / min * 2;
                Vec3 to = Vec3.atBottomCenterOf(at).add(0, 1.5, 0).subtract(eye);
                if (score + 5 > bestScore) {
                    if (to.normalize().dot(look) < 0.2) score += 2;
                    else if (!clear(level, player, eye, eye.add(to))) score += 3;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = at;
                }
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos side = at.relative(d);
                for (int dy : new int[]{0, 1, -1, -2, -3}) {
                    BlockPos next = side.above(dy);
                    if (next.distSqr(from) > (double) max * max || seen.contains(next.asLong())) continue;
                    if (dy > 0 && !SteveNavigation.passable(level, at.above(2))) continue;
                    if (dy < 0 && !SteveNavigation.passable(level, side.above())) break;
                    if (!level.hasChunkAt(next) || !SteveBody.standable(level, next)) continue;
                    if (!inTree && SteveMoves.grown(level, next.below())) continue;
                    seen.add(next.asLong());
                    open.add(next.immutable());
                    break;
                }
            }
        }
        return best;
    }

    /** Puts him there. False if there was nowhere to stand (you're out at sea, or in the air). */
    public static boolean put(ServerLevel level, Entity who, ServerPlayer player, int min, int max) {
        BlockPos pos = near(level, player, min, max);
        if (pos == null) return false;
        double dx = player.getX() - (pos.getX() + 0.5);
        double dz = player.getZ() - (pos.getZ() + 0.5);
        who.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0), 0f);
        return true;
    }

    /** The ground you're on (or just above: mid-jump, on a ladder, in shallow water). */
    private static @Nullable BlockPos footing(ServerLevel level, ServerPlayer player) {
        BlockPos feet = player.blockPosition();
        for (int down = 0; down <= 12; down++) {
            for (BlockPos p : BlockPos.betweenClosed(feet.offset(-1, -down, -1), feet.offset(1, -down, 1))) {
                if (SteveBody.standable(level, p)) return p.immutable();
            }
        }
        return null;
    }

    private static boolean clear(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }
}
