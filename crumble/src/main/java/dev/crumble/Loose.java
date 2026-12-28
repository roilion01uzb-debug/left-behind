package dev.crumble;

import dev.crumble.mixin.FallingBlockInvoker;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ConcretePowderBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Loose ground where somebody digs. Sand and gravel don't stand in a wall: where there is nothing beside them they slide down.
 * Earth holds together, but not when it has nothing under it and hardly anything beside it. Only what is dug at moves, and
 * one dig never sets off more than {@link #MOST} blocks.
 */
public final class Loose {
    private static final int MOST = 40;
    private static final List<Look> LOOKS = new ArrayList<>();

    private static final class Look {
        final ServerLevel level;
        final BlockPos pos;
        final int[] left;
        int wait;

        Look(ServerLevel level, BlockPos pos, int[] left, int wait) {
            this.level = level;
            this.pos = pos;
            this.left = left;
            this.wait = wait;
        }
    }

    private Loose() {}

    static void disturbed(ServerLevel level, BlockPos pos) {
        int[] left = {MOST};
        around(level, pos, left, 3);
        // What the game itself lets fall into the hole comes to rest there, and then may slide on.
        if (grain(level.getBlockState(pos.above()))) rest(level, pos, left);
    }

    private static void around(ServerLevel level, BlockPos pos, int[] left, int wait) {
        LOOKS.add(new Look(level, pos.above(), left, wait));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            LOOKS.add(new Look(level, pos.relative(d), left, wait + 1));
            LOOKS.add(new Look(level, pos.relative(d).above(), left, wait + 2));
        }
    }

    /** Looks again at whatever falls down here, once it has landed. */
    private static void rest(ServerLevel level, BlockPos pos, int[] left) {
        BlockPos.MutableBlockPos p = pos.mutable();
        int fell = 0;
        while (fell < 64 && FallingBlock.isFree(level.getBlockState(p.below())) && p.getY() > level.getMinY()) {
            p.move(Direction.DOWN);
            fell++;
        }
        for (int i = 0; i < 3; i++) LOOKS.add(new Look(level, p.above(i).immutable(), left, 8 + (int) Math.sqrt((fell + 1) * 50) + i * 2));
    }

    static boolean grain(BlockState s) {
        return !s.hasBlockEntity() && (s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.getBlock() instanceof ConcretePowderBlock);
    }

    static boolean earth(BlockState s) {
        return !s.hasBlockEntity() && (s.is(BlockTags.DIRT) || s.is(BlockTags.MUD) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) && !s.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    static void tick() {
        if (LOOKS.isEmpty()) return;
        List<Look> due = new ArrayList<>();
        LOOKS.removeIf(l -> --l.wait <= 0 && due.add(l));
        for (Look l : due) look(l);
    }

    static void clear() {
        LOOKS.clear();
    }

    private static void look(Look l) {
        ServerLevel level = l.level;
        BlockPos pos = l.pos;
        if (l.left[0] <= 0 || !level.isLoaded(pos)) return;
        BlockState s = level.getBlockState(pos);
        boolean grain = grain(s);
        if (!grain && !earth(s)) return;
        boolean under = FallingBlock.isFree(level.getBlockState(pos.below()));
        if (under) {
            if (!grain) {
                int held = 0;
                for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(pos.relative(d)).isCollisionShapeFullBlock(level, pos.relative(d))) held++;
                if (held >= 2) return;
            }
            fall(l, s, pos);
            return;
        }
        if (!grain) return;
        Direction first = Direction.Plane.HORIZONTAL.getRandomDirection(level.getRandom());
        for (int i = 0; i < 4; i++, first = first.getClockWise()) {
            BlockPos side = pos.relative(first);
            BlockState there = level.getBlockState(side);
            if (!FallingBlock.isFree(there) || !there.getFluidState().isEmpty() || !FallingBlock.isFree(level.getBlockState(side.below()))) continue;
            // One at a time: two that come down in the same place at once would break each other.
            if (!level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(side).expandTowards(0, -4, 0).inflate(-0.1, 0.5, -0.1)).isEmpty()) {
                LOOKS.add(new Look(level, pos, l.left, 5));
                return;
            }
            fall(l, s, side);
            return;
        }
    }

    private static void fall(Look l, BlockState s, BlockPos to) {
        l.left[0]--;
        l.level.setBlock(l.pos, s.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
        if (!to.equals(l.pos)) l.level.destroyBlock(to, true);                                           // the grass that grows there
        FallingBlockEntity e = FallingBlockInvoker.crumble$create(l.level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, s);
        e.setStartPos(l.pos);                                                                            // it is drawn sliding over from here
        l.level.addFreshEntity(e);
        around(l.level, l.pos, l.left, 3);
        rest(l.level, to, l.left);
    }
}
