package dev.dread;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Entities waiting to be removed once their vanish has played. */
public final class Removals {
    private static final List<Pending> PENDING = new ArrayList<>();

    private record Pending(Entity entity, Vec3 at, int[] left) {}

    private Removals() {}

    public static void schedule(Entity entity, int ticks) {
        if (entity instanceof Mob mob) mob.setNoAi(true);
        PENDING.add(new Pending(entity, entity.position(), new int[] {ticks}));
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (PENDING.isEmpty()) return;
            PENDING.removeIf(p -> {
                if (p.entity.isRemoved()) return true;
                p.entity.setDeltaMovement(Vec3.ZERO);
                if (--p.left[0] > 0) return false;
                p.entity.discard();
                return true;
            });
        });
    }
}
