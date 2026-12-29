package dev.dread;

import dev.dread.api.Dread;
import dev.dread.net.DreadPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * You are looking at him, and he isn't there any more. Then the ground trembles a little, somebody's shadow falls past your
 * feet, and you know where he is. Turn round and you see the last of him at the edge of your eye, because he has turned with
 * you. Turn round again and he is there.
 */
public final class BehindYou {
    /** What happens now, for the player's game to show. */
    public static final int OVER = 0, GONE = 1, THERE = 2, TURNED = 3, MET = 4, CLOSER = 5;
    /** Nothing at all for this long, and then he stands there for this long at most. */
    private static final int NOTHING = 36, STAYS = 190, LOOKS = 11;
    private static final double NEAR = 2.1;
    private static final List<BehindYou> NOW = new ArrayList<>();

    private final Entity who;
    private final ServerPlayer target;
    private final @Nullable Consumer<Boolean> end;
    /** How often he turns with you before he lets you see him. */
    private int turns;
    private int age, still;
    private int met = -1;
    /** You are turning, and he with you: until you have finished he is nowhere. */
    private int nowhere;
    private float yaw;

    private BehindYou(Entity who, ServerPlayer target, @Nullable Consumer<Boolean> end) {
        this.who = who;
        this.target = target;
        this.end = end;
        this.turns = 1 + target.getRandom().nextInt(2);
    }

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            for (BehindYou b : List.copyOf(NOW)) b.tick();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> NOW.clear());
    }

    public static void begin(Entity who, ServerPlayer target, @Nullable Consumer<Boolean> end) {
        Casting.interrupt(who);
        BehindYou b = new BehindYou(who, target, end);
        NOW.add(b);
        b.tell(GONE);
    }

    static boolean is(Entity who) {
        for (BehindYou b : NOW) if (b.who == who) return true;
        return false;
    }

    /** Without a word to whoever asked for it. */
    static void interrupt(Entity who) {
        for (BehindYou b : List.copyOf(NOW)) {
            if (b.who != who) continue;
            NOW.remove(b);
            b.tell(OVER);
        }
    }

    static void forget(ServerPlayer player) {
        NOW.removeIf(b -> b.target == player);
    }

    private void tell(int what) {
        Dread.sendTo(target, DreadPayload.of(DreadPayload.BEHIND, who.getId(), what));
    }

    private void end(boolean seen) {
        NOW.remove(this);
        tell(OVER);
        if (end != null) end.accept(seen);
    }

    private void tick() {
        if (who.isRemoved() || target.isRemoved() || !target.isAlive() || target.level() != who.level()) {
            end(false);
            return;
        }
        age++;
        who.setDeltaMovement(Vec3.ZERO);
        if (met >= 0) {
            if (++met > LOOKS) end(true);
            return;
        }
        if (age < NOTHING) return;
        if (age == NOTHING) {
            yaw = target.getYRot();
            if (place()) tell(THERE);
            else end(false);
            return;
        }
        still++;
        float turned = Math.abs(net.minecraft.util.Mth.wrapDegrees(target.getYRot() - yaw));
        yaw = target.getYRot();
        if (nowhere > 0) {
            if (turned > 5.0F && ++nowhere < 30) return;
            nowhere = 0;
            still = 0;
            if (place()) tell(THERE);
            else end(false);
            return;
        }
        Vec3 to = who.position().subtract(target.position()).multiply(1, 0, 1), look = back().scale(-1);
        double ahead = to.normalize().dot(look), far = to.length();
        if (ahead > 0.34 && turns > 0) {
            // You saw something move, there, at the edge. Now he is behind you again.
            turns--;
            nowhere = 1;
            tell(TURNED);
            return;
        }
        if (ahead > 0.86 && target.hasLineOfSight(who)) {
            met = 0;
            tell(MET);
            Dread.animate(who, Dread.TILT);
            return;
        }
        if (age > NOTHING + STAYS) {
            end(false);
            return;
        }
        // You walk, and he walks. One step, when you have taken three.
        if (still > 11 && ahead < 0.2 && (far > 3.3 || Math.abs(who.getY() - target.getY()) > 1.2)) {
            still = 0;
            if (place()) tell(CLOSER);
        }
        face();
    }

    /** Away from where he looks, along the ground. */
    private Vec3 back() {
        double yaw = Math.toRadians(target.getYRot());
        return new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
    }

    /** At his back, as near as there is room. */
    private boolean place() {
        Vec3 back = back();
        for (double turn : new double[] {0, 0.4, -0.4, 0.8, -0.8}) {
            for (double far = NEAR; far > 1.2; far -= 0.4) {
                double x = target.getX() + (back.x * Math.cos(turn) - back.z * Math.sin(turn)) * far, z = target.getZ() + (back.x * Math.sin(turn) + back.z * Math.cos(turn)) * far;
                for (int dy : new int[] {0, 1, -1, 2, -2}) {
                    BlockPos feet = BlockPos.containing(x, target.getY() + 0.1 + dy, z);
                    if (!target.level().getBlockState(feet.below()).isSolid() || !open(feet) || !open(feet.above())) continue;
                    who.snapTo(x, feet.getY(), z, who.getYRot(), 0.0F);
                    face();
                    return true;
                }
            }
        }
        return false;
    }

    private boolean open(BlockPos pos) {
        return target.level().getBlockState(pos).getCollisionShape(target.level(), pos).isEmpty() && target.level().getFluidState(pos).isEmpty();
    }

    private void face() {
        who.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        who.setYHeadRot(who.getYRot());
        who.setYBodyRot(who.getYRot());
    }
}
