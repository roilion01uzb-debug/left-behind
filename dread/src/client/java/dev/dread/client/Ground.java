package dev.dread.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Where the ground is, for everything that lies on it, runs along it or comes out of it. */
final class Ground {
    private Ground() {}

    /** The block one would stand on here, looking this far up and down, or null if there is none. */
    static @Nullable BlockPos block(Minecraft mc, Vec3 at, int far) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + far, at.z).mutable();
        for (int i = 0; i <= far * 2 + 1; i++) {
            BlockState s = mc.level.getBlockState(pos);
            if (!s.getCollisionShape(mc.level, pos).isEmpty() && s.getRenderShape() == RenderShape.MODEL
                    && mc.level.getBlockState(pos.above()).getCollisionShape(mc.level, pos.above()).isEmpty()) return pos.immutable();
            pos.move(0, -1, 0);
        }
        return null;
    }

    static double top(Minecraft mc, BlockPos pos) {
        var shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
        return pos.getY() + (shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y));
    }

    /** How high the ground is here, or NaN if there is none near. */
    static double height(Minecraft mc, Vec3 at, int far) {
        BlockPos pos = block(mc, at, far);
        return pos == null ? Double.NaN : top(mc, pos);
    }
}
