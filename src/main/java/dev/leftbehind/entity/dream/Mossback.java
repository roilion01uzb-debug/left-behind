package dev.leftbehind.entity.dream;

import dev.leftbehind.dream.DreamPlaces;
import dev.leftbehind.dream.DreamWorld;
import dev.leftbehind.registry.ModSounds;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Mossback: a small deer with moss on its back and short wooden antlers. Passive, in Paradise and the Woods.
 * Mossbacks walk the old paths from one safe place to the next, so following one is a way to find somewhere.
 * When he is near they stop grazing, lift their heads, and leave without a sound.
 */
public class Mossback extends PathfinderMob implements DreamCreature {
    public static final int CALM = 0;
    public static final int GRAZE = 1;
    public static final int ALERT = 2;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Mossback.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private @Nullable BlockPos destination;
    private int restUntil;

    public Mossback(EntityType<? extends Mossback> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 12.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 20.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, CALM);
    }

    @Override
    public int mode() {
        return entityData.get(DATA_MODE);
    }

    void setMode(int mode) {
        entityData.set(DATA_MODE, mode);
    }

    @Override
    public int modeTicks() {
        return clock.ticks();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Creatures.FleeThreatGoal(this, 1.45, () -> threat, () -> setMode(ALERT), () -> setMode(CALM)));
        goalSelector.addGoal(2, new PanicGoal(this, 1.7));
        goalSelector.addGoal(4, new WalkTheOldPathGoal());
        goalSelector.addGoal(5, new GrazeGoal());
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
        else if (tickCount % 10 == 0) threat = Creatures.threat(this, 40);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 320;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return threat != null ? null : ModSounds.MOSSBACK_AMBIENT.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.MOSSBACK_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.MOSSBACK_DEATH.value();
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    /** Head down in the grass for a few seconds. */
    private final class GrazeGoal extends Goal {
        private int time;

        GrazeGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return threat == null && getRandom().nextInt(tickCount < restUntil ? 60 : 240) == 0
                    && level().getBlockState(blockPosition().below()).is(Blocks.GRASS_BLOCK);
        }

        @Override
        public void start() {
            time = 60 + getRandom().nextInt(60);
            getNavigation().stop();
            setMode(GRAZE);
        }

        @Override
        public boolean canContinueToUse() {
            return time > 0 && threat == null;
        }

        @Override
        public void tick() {
            time--;
        }

        @Override
        public void stop() {
            if (mode() == GRAZE) setMode(CALM);
        }
    }

    /** Off to the next safe place, along the way it always goes, one stretch at a time. */
    private final class WalkTheOldPathGoal extends Goal {
        private int stuck;

        WalkTheOldPathGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (threat != null || tickCount < restUntil || !DreamWorld.is(level()) || getRandom().nextInt(80) != 0) return false;
            if (destination == null || destination.closerToCenterThan(position(), 8)) {
                destination = DreamPlaces.safeNear(blockPosition(), 40, 160, getRandom());
            }
            return destination != null;
        }

        @Override
        public void start() {
            stuck = 0;
            step();
        }

        private void step() {
            if (destination == null) return;
            Vec3 toward = LandRandomPos.getPosTowards(Mossback.this, 14, 6, Vec3.atBottomCenterOf(destination));
            if (toward != null) getNavigation().moveTo(toward.x, toward.y, toward.z, 0.85);
            else stuck++;
        }

        @Override
        public boolean canContinueToUse() {
            return threat == null && destination != null && stuck < 6 && !destination.closerToCenterThan(position(), 8);
        }

        @Override
        public void tick() {
            if (getNavigation().isDone()) step();
        }

        @Override
        public void stop() {
            if (destination != null && destination.closerToCenterThan(position(), 8)) {
                // Arrived. Graze here for a while before moving on.
                restUntil = tickCount + 600 + getRandom().nextInt(900);
                destination = null;
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        destination = null;
        return super.hurtServer(level, source, damage);
    }
}
