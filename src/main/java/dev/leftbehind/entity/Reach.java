package dev.leftbehind.entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * What Steve can see and what he can get his hands on, by the rules you play by: from his eyes, no further than your own
 * arm, and never through another block. Everything he breaks, puts down or uses asks here first.
 *
 * <p>Grass, flowers and other things you walk through don't count as in the way.
 */
public final class Reach {
    /** How far a player's hand goes, from the eyes to the side of the block. */
    public static final double ARM = 4.5;
    private static final double EYES = 1.62;
    /** Where on a side he may aim: the middle, and well toward each corner. */
    private static final double[][] AIM = {{0.5, 0.5}, {0.12, 0.12}, {0.88, 0.12}, {0.12, 0.88}, {0.88, 0.88}};

    private Reach() {}

    /** Can he break, use or fill this one from where he stands? The middle of it no further than reach from his eyes. */
    public static boolean touches(ServerLevel level, OriginalSteve steve, BlockPos pos, double reach) {
        return touches(level, steve, steve.getEyePosition(), pos, reach);
    }

    public static boolean touches(ServerLevel level, OriginalSteve steve, Vec3 eye, BlockPos pos, double reach) {
        if (Vec3.atCenterOf(pos).distanceToSqr(eye) > (reach + 0.5) * (reach + 0.5)) return false;
        return level.getBlockState(pos).canBeReplaced() ? fills(level, steve, eye, pos, reach) : clear(level, steve, eye, pos, reach, ClipContext.Block.COLLIDER);
    }

    /** Nothing next to it that a block could go against. */
    static boolean alone(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockState state = level.getBlockState(pos.relative(d));
            if (!state.canBeReplaced() && !state.getShape(level, pos.relative(d)).isEmpty()) return false;
        }
        return true;
    }

    /**
     * Could he put a block here? It goes against the side of one that's there already, and that side he has to see: the floor
     * under it, the wall behind it. With nothing around it at all, seeing the spot will do.
     */
    public static boolean fills(ServerLevel level, OriginalSteve steve, Vec3 eye, BlockPos pos, double reach) {
        boolean alone = true;
        for (Direction d : Direction.values()) {
            BlockPos by = pos.relative(d);
            BlockState state = level.getBlockState(by);
            if (state.canBeReplaced() || state.getShape(level, by).isEmpty()) continue;
            alone = false;
            // The side of it that faces the spot, seen from the front.
            Vec3 side = Vec3.atCenterOf(pos).add(d.getStepX() * 0.5, d.getStepY() * 0.5, d.getStepZ() * 0.5);
            if ((side.x - eye.x) * d.getStepX() + (side.y - eye.y) * d.getStepY() + (side.z - eye.z) * d.getStepZ() <= 0) continue;
            for (double[] at : AIM) {
                double u = at[0] - 0.5, v = at[1] - 0.5;
                Vec3 to = side.add(d.getStepX() == 0 ? u : d.getStepX() * 0.004, d.getStepY() == 0 ? (d.getStepX() == 0 ? v : u) : d.getStepY() * 0.004,
                        d.getStepZ() == 0 ? v : d.getStepZ() * 0.004);
                if (to.distanceToSqr(eye) > reach * reach) continue;
                BlockHitResult hit = level.clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, steve));
                if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(by) || hit.getBlockPos().equals(pos)) return true;
            }
        }
        return alone && clear(level, steve, eye, pos, reach, ClipContext.Block.COLLIDER);
    }

    /** Is any side of it in plain sight from where he is? Through a window counts. */
    public static boolean sees(ServerLevel level, OriginalSteve steve, BlockPos pos, double far) {
        return clear(level, steve, steve.getEyePosition(), pos, far, ClipContext.Block.VISUAL);
    }

    /** From some other place, and not through a window. */
    public static boolean sees(ServerLevel level, OriginalSteve steve, Vec3 eye, BlockPos pos, double far) {
        return clear(level, steve, eye, pos, far, ClipContext.Block.COLLIDER);
    }

    private static boolean clear(ServerLevel level, OriginalSteve steve, Vec3 eye, BlockPos pos, double far, ClipContext.Block through) {
        for (Vec3 to : aims(level, eye, pos)) {
            if (to.distanceToSqr(eye) > far * far) continue;
            BlockHitResult hit = level.clip(new ClipContext(eye, to, through, ClipContext.Fluid.NONE, steve));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)) return true;
        }
        return false;
    }

    /** The block he would hit first if he went for this one anyway. Null if nothing is in the way. */
    public static @Nullable BlockPos inTheWay(ServerLevel level, OriginalSteve steve, BlockPos pos) {
        Vec3 eye = steve.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, Vec3.atCenterOf(pos), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, steve));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos) ? null : hit.getBlockPos().immutable();
    }

    /** Points on the sides that face him, just under the surface so the ray ends in the block and not beside it. */
    private static List<Vec3> aims(ServerLevel level, Vec3 eye, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        AABB box = (shape.isEmpty() ? new AABB(BlockPos.ZERO) : shape.bounds()).move(pos);
        List<Vec3> out = new ArrayList<>(15);
        for (double[] at : AIM) {
            for (Direction d : Direction.values()) {
                double side = switch (d) {
                    case WEST -> box.minX - eye.x;
                    case EAST -> eye.x - box.maxX;
                    case DOWN -> box.minY - eye.y;
                    case UP -> eye.y - box.maxY;
                    case NORTH -> box.minZ - eye.z;
                    case SOUTH -> eye.z - box.maxZ;
                };
                if (side <= 0) continue;
                double in = 0.004;
                double u = at[0], v = at[1];
                out.add(switch (d) {
                    case WEST -> new Vec3(box.minX + in, lerp(u, box.minY, box.maxY), lerp(v, box.minZ, box.maxZ));
                    case EAST -> new Vec3(box.maxX - in, lerp(u, box.minY, box.maxY), lerp(v, box.minZ, box.maxZ));
                    case DOWN -> new Vec3(lerp(u, box.minX, box.maxX), box.minY + in, lerp(v, box.minZ, box.maxZ));
                    case UP -> new Vec3(lerp(u, box.minX, box.maxX), box.maxY - in, lerp(v, box.minZ, box.maxZ));
                    case NORTH -> new Vec3(lerp(u, box.minX, box.maxX), lerp(v, box.minY, box.maxY), box.minZ + in);
                    case SOUTH -> new Vec3(lerp(u, box.minX, box.maxX), lerp(v, box.minY, box.maxY), box.maxZ - in);
                });
            }
        }
        if (out.isEmpty()) out.add(box.getCenter()); // his head is in it
        return out;
    }

    private static double lerp(double t, double a, double b) {
        return a + (b - a) * t;
    }

    /** Somewhere on the ground right by it, and how many blocks he has to put under himself there. */
    record Step(BlockPos at, int up) {}

    /**
     * For a spot too high to see from the ground: where he could get at it from one to three blocks further up. The fewest
     * blocks first, then the nearest.
     */
    static List<Step> steps(ServerLevel level, OriginalSteve steve, BlockPos pos, double reach, java.util.Set<Long> not, java.util.function.Predicate<BlockPos> keepFree) {
        List<Step> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -5, -3), pos.offset(3, 0, 3))) {
            if (p.getX() == pos.getX() && p.getZ() == pos.getZ() || not.contains(p.asLong())) continue;
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) continue;
            if (!SteveNavigation.passable(level, p) || !SteveNavigation.passable(level, p.above()) || !level.getFluidState(p).isEmpty()) continue;
            for (int up = 1; up <= 3; up++) {
                if (keepFree.test(p.above(up - 1)) || !SteveNavigation.passable(level, p.above(up + 1))) break;
                if (!touches(level, steve, Vec3.atBottomCenterOf(p).add(0, up + EYES, 0), pos, reach)) continue;
                out.add(new Step(p.immutable(), up));
                break;
            }
        }
        BlockPos feet = steve.blockPosition();
        out.sort(Comparator.comparingInt(Step::up).thenComparingDouble(s -> s.at().distSqr(feet)));
        return out;
    }

    /** Places to stand, nearest to him first, from which he could get at it. At most this many. */
    static List<BlockPos> stands(ServerLevel level, OriginalSteve steve, BlockPos pos, double reach, int most, java.util.Set<Long> not) {
        List<BlockPos> floor = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, -5, -4), pos.offset(4, 3, 4))) {
            if (p.equals(pos) || p.above().equals(pos) || not.contains(p.asLong())) continue;
            // On top of it only if there's nothing else.
            if (p.below().equals(pos)) continue;
            BlockState under = level.getBlockState(p.below());
            if (under.getCollisionShape(level, p.below()).isEmpty() && under.getFluidState().isEmpty()) continue;
            if (!SteveNavigation.passable(level, p) || !SteveNavigation.passable(level, p.above())) continue;
            if (Vec3.atBottomCenterOf(p).add(0, EYES, 0).distanceToSqr(Vec3.atCenterOf(pos)) > (reach + 0.5) * (reach + 0.5)) continue;
            floor.add(p.immutable());
        }
        BlockPos feet = steve.blockPosition();
        floor.sort(Comparator.comparingDouble(p -> p.distSqr(feet)));
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : floor) {
            if (!touches(level, steve, Vec3.atBottomCenterOf(p).add(0, EYES, 0), pos, reach)) continue;
            out.add(p);
            if (out.size() >= most) break;
        }
        BlockPos top = pos.above();
        if (out.isEmpty() && !not.contains(top.asLong()) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && SteveNavigation.passable(level, top) && SteveNavigation.passable(level, top.above())) out.add(top);
        return out;
    }
}
