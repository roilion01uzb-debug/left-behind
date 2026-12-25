package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dread.DreadSounds;
import dev.dread.client.api.DreadLook;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * More of him than there are. Three copies stand around you, turned about you like reflections, so they walk when he walks
 * and stop when he stops. Look straight at one for a moment and it comes apart. None of them has a command block.
 * The shape he leaves behind when he steps from one place to another is a copy too.
 */
public final class Copies {
    private static final List<Copy> COPIES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Copy {
        final int who;
        /** Turned this far round you, in degrees; or standing still at a place. */
        final float angle;
        final Vec3 place;
        final float yaw;
        int left;
        float apart, apartO;
        int looked;

        Copy(int who, float angle, Vec3 place, float yaw, int left, float apart) {
            this.who = who;
            this.angle = angle;
            this.place = place;
            this.yaw = yaw;
            this.left = left;
            this.apart = apart;
            this.apartO = apart;
        }
    }

    private Copies() {}

    static void begin(int who, int ticks) {
        COPIES.removeIf(c -> c.place == null);
        for (int i = 1; i <= 3; i++) COPIES.add(new Copy(who, 90.0F * i + RANDOM.nextInt(30) - 15, null, 0.0F, ticks + RANDOM.nextInt(40), 1.0F));
    }

    /** He is about to be somewhere else: what stays here falls apart. */
    static void leaveBehind(Entity e) {
        float yaw = e instanceof LivingEntity living ? living.yBodyRot : e.getYRot();
        COPIES.add(new Copy(e.getId(), 0.0F, e.position(), yaw, 0, 0.0F));
        DreadSoundPlayer.at(DreadSounds.VANISH, e.position().add(0, 1, 0), 1.0F, 0.9F);
    }

    /** How many of them stand there now. */
    public static int count() {
        return COPIES.size();
    }

    static void reset() {
        COPIES.clear();
    }

    private static Vec3 where(Minecraft mc, Copy c, Entity who, float partial) {
        if (c.place != null) return c.place;
        Vec3 me = mc.player.getPosition(partial);
        Vec3 d = who.getPosition(partial).subtract(me);
        float cos = Mth.cos(c.angle * Mth.DEG_TO_RAD), sin = Mth.sin(c.angle * Mth.DEG_TO_RAD);
        Vec3 at = me.add(d.x * cos - d.z * sin, 0, d.x * sin + d.z * cos);
        return new Vec3(at.x, ground(mc, at.x, who.getY(), at.z), at.z);
    }

    private static double ground(Minecraft mc, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, y + 3, z).mutable();
        for (int i = 0; i < 7; i++) {
            var shape = mc.level.getBlockState(pos).getCollisionShape(mc.level, pos);
            if (!shape.isEmpty()) return pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            pos.move(0, -1, 0);
        }
        return y;
    }

    static void tick(Minecraft mc) {
        for (Iterator<Copy> it = COPIES.iterator(); it.hasNext(); ) {
            Copy c = it.next();
            c.apartO = c.apart;
            Entity who = mc.level.getEntity(c.who);
            if (who == null || mc.player == null) {
                it.remove();
                continue;
            }
            if (c.place == null && c.left > 0) {
                Vec3 to = where(mc, c, who, 1.0F).add(0, 1.4, 0).subtract(mc.player.getEyePosition());
                boolean seen = mc.player.getViewVector(1.0F).dot(to.normalize()) > Math.cos(Math.toRadians(5));
                c.looked = seen ? c.looked + 1 : Math.max(0, c.looked - 1);
                if (c.looked > 9 && c.apart < 0.1F) {
                    c.left = 0;
                    DreadSoundPlayer.at(DreadSounds.VANISH, where(mc, c, who, 1.0F).add(0, 1, 0), 1.05F, 0.8F);
                }
            }
            if (c.left > 0) c.left--;
            c.apart = Mth.clamp(c.apart + (c.left > 0 ? -0.07F : 0.055F), 0.0F, 1.0F);
            if (c.left <= 0 && c.apart >= 1.0F) it.remove();
        }
    }

    static void submit(LevelRenderContext context) {
        if (COPIES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Copy c : COPIES) {
            Entity who = mc.level.getEntity(c.who);
            if (who == null) continue;
            DreadLook.copyPass(true, Mth.lerp(partial, c.apartO, c.apart));
            try {
                EntityRenderState state = mc.getEntityRenderDispatcher().extractEntity(who, partial);
                state.nameTag = null;
                state.shadowPieces.clear();
                if (state instanceof LivingEntityRenderState living) {
                    if (c.place != null) living.bodyRot = c.yaw;
                    else living.bodyRot += c.angle;
                }
                Vec3 at = where(mc, c, who, partial).subtract(cam);
                mc.getEntityRenderDispatcher().submit(state, context.levelState().cameraRenderState, at.x, at.y, at.z, pose, context.submitNodeCollector());
            } finally {
                DreadLook.copyPass(false, 0.0F);
            }
        }
    }
}
