package dev.leftbehind.entity;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * How Steve turns his head. The game turns a head at one speed and stops it dead, and nods it up or down within a single
 * tick. His sets off quickly and settles, up and down as well as sideways. His eyes are there first: the client gets to know
 * what he's looking at and moves them (SteveFace), and his head comes after.
 */
final class SteveLook extends LookControl {
    private final OriginalSteve steve;

    SteveLook(OriginalSteve steve) {
        super(steve);
        this.steve = steve;
    }

    @Override
    public void tick() {
        if (lookAtCooldown > 0) {
            lookAtCooldown--;
            getYRotD().ifPresent(yaw -> steve.yHeadRot = ease(steve.yHeadRot, yaw, yMaxRotSpeed * 1.4f));
            getXRotD().ifPresent(pitch -> steve.setXRot(ease(steve.getXRot(), Mth.clamp(pitch, -xMaxRotAngle, xMaxRotAngle), 14f)));
        } else {
            steve.yHeadRot = ease(steve.yHeadRot, steve.yBodyRot, 10f);
            steve.setXRot(ease(steve.getXRot(), 0f, 8f));
        }
        clampHeadRotationToBody();
    }

    private static float ease(float from, float to, float most) {
        float left = Mth.wrapDegrees(to - from);
        float step = Math.min(Math.abs(left), Math.min(most, Math.max(0.8f, Math.abs(left) * 0.32f)));
        return from + Math.copySign(step, left);
    }

    /** The point he has in view, or null when he isn't looking at anything in particular. */
    @Nullable Vec3 at() {
        return isLookingAtTarget() ? new Vec3(getWantedX(), getWantedY(), getWantedZ()) : null;
    }

    /**
     * Nothing to do: he looks about. At an animal that walks by, something that lives here and shouldn't, or how the land lies,
     * instead of at thin air a step away from his nose.
     */
    static final class AboutGoal extends Goal {
        private final OriginalSteve steve;
        /** True: only for something that has just turned up, and that comes before looking at you for no reason. */
        private final boolean news;
        /** What he has had a look at, and when. */
        private final java.util.Map<Integer, Integer> known = new java.util.HashMap<>();
        private @Nullable LivingEntity who;
        private Vec3 where = Vec3.ZERO;
        private int left;

        AboutGoal(OriginalSteve steve, boolean news) {
            this.steve = steve;
            this.news = news;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            who = null;
            if (news) return turnedUp();
            if (steve.getRandom().nextFloat() >= 0.03f) return false;
            if (steve.getRandom().nextFloat() < 0.5f) {
                List<LivingEntity> near = steve.level().getEntitiesOfClass(LivingEntity.class, steve.getBoundingBox().inflate(12, 4, 12),
                        e -> e != steve && e.isAlive() && !e.isInvisible() && !(e instanceof Player p && p.isSpectator()) && steve.getSensing().hasLineOfSight(e));
                if (!near.isEmpty()) who = near.get(steve.getRandom().nextInt(near.size()));
            }
            if (who == null) {
                float yaw = steve.yBodyRot + (steve.getRandom().nextFloat() - 0.5f) * 170f;
                float pitch = -8f + steve.getRandom().nextFloat() * 20f;
                Vec3 eye = steve.getEyePosition();
                Vec3 far = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(24));
                var hit = steve.level().clip(new ClipContext(eye, far, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, steve));
                where = hit.getType() == HitResult.Type.MISS ? far : hit.getLocation();
                // His nose against a wall: that's not worth looking at.
                if (where.distanceToSqr(eye) < 2 * 2) return false;
            }
            return true;
        }

        /** Something alive came near that wasn't there before. */
        private boolean turnedUp() {
            if ((steve.tickCount + steve.getId()) % 8 != 0) return false;
            known.values().removeIf(at -> steve.tickCount - at > 20 * 40);
            for (LivingEntity e : steve.level().getEntitiesOfClass(LivingEntity.class, steve.getBoundingBox().inflate(8, 3, 8),
                    e -> e != steve && e.isAlive() && !e.isInvisible() && !(e instanceof Player))) {
                boolean before = known.containsKey(e.getId());
                if (!before && !steve.getSensing().hasLineOfSight(e)) continue;
                known.put(e.getId(), steve.tickCount);
                if (!before && who == null) who = e;
            }
            return who != null;
        }

        @Override
        public void start() {
            left = news ? 60 + steve.getRandom().nextInt(60) : 24 + steve.getRandom().nextInt(who == null ? 40 : 70);
        }

        @Override
        public boolean canContinueToUse() {
            return left > 0 && (who == null || who.isAlive() && steve.distanceToSqr(who) < 15 * 15);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            left--;
            Vec3 at = who == null ? where : who.getEyePosition();
            steve.getLookControl().setLookAt(at.x, at.y, at.z);
        }
    }
}
