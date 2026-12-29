package dev.leftbehind.entity;

import dev.leftbehind.story.StoryDirector;
import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Alex, in the True ending: someone who walked up from the hill one morning and stayed. She isn't a memory and
 * she isn't from before. She keeps near Steve, looks at the view, and doesn't ask him about the past.
 */
public class Alex extends PathfinderMob {
    /** Somewhere she has been asked to walk to (the morning she arrives), or null to go where she likes. */
    private @Nullable Vec3 walkTo;

    public Alex(EntityType<? extends Alex> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    /** A boat doesn't pick this one up. */
    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return false;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.3));
        goalSelector.addGoal(2, new WalkTo());
        goalSelector.addGoal(3, new NearSteve());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    public void walkTo(@Nullable Vec3 at) {
        this.walkTo = at;
    }

    public boolean arrived() {
        return walkTo == null || position().distanceTo(walkTo) < 2.5;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    /** Walking somewhere on purpose (the scene in the morning). */
    private class WalkTo extends Goal {
        WalkTo() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return walkTo != null && !arrived();
        }

        @Override
        public void tick() {
            if (walkTo != null && (getNavigation().isDone() || tickCount % 40 == 0)) getNavigation().moveTo(walkTo.x, walkTo.y, walkTo.z, 0.55);
            if (walkTo != null) getLookControl().setLookAt(walkTo.x, walkTo.y + 1.5, walkTo.z);
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    /** She doesn't wander far from him. */
    private class NearSteve extends Goal {
        private @Nullable OriginalSteve steve;

        NearSteve() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (!(level() instanceof ServerLevel server) || tickCount % 20 != 0) return false;
            steve = StoryDirector.findSteve(server);
            return steve != null && steve.distanceToSqr(Alex.this) > 12 * 12;
        }

        @Override
        public boolean canContinueToUse() {
            return steve != null && steve.isAlive() && steve.level() == level() && steve.distanceToSqr(Alex.this) > 5 * 5;
        }

        @Override
        public void tick() {
            if (steve != null && (getNavigation().isDone() || tickCount % 30 == 0)) getNavigation().moveTo(steve, 0.7);
        }

        @Override
        public void stop() {
            getNavigation().stop();
            steve = null;
        }
    }
}
