package dev.leftbehind.entity;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.BodyRotationControl;

/**
 * How his body comes round after his head. The game lets a head turn 75 degrees and more before the shoulders move at all,
 * which makes an owl of him when you walk round him. He turns his shoulders once it gets uncomfortable, and ends up facing
 * what he keeps looking at.
 */
final class SteveTurn extends BodyRotationControl {
    private final OriginalSteve steve;
    private int looked;
    private boolean turning;

    SteveTurn(OriginalSteve steve) {
        super(steve);
        this.steve = steve;
    }

    @Override
    public void clientTick() {
        double dx = steve.getX() - steve.xo, dz = steve.getZ() - steve.zo;
        if (dx * dx + dz * dz > 2.5e-7 || steve.isPassenger()) {
            looked = 0;
            turning = false;
            super.clientTick();
            return;
        }
        float off = Mth.wrapDegrees(steve.yHeadRot - steve.yBodyRot);
        float far = Math.abs(off);
        looked = far > 14f ? looked + 1 : 0;
        // Far round, at once. A little to the side, only when he keeps looking there.
        if (far > 48f || looked > 24) turning = true;
        else if (far < 5f) turning = false;
        if (!turning) return;
        float step = Math.min(far, Mth.clamp(far * 0.16f, 1.2f, 11f));
        steve.yBodyRot += Math.copySign(step, off);
    }
}
