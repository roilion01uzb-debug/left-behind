package dev.leftbehind.entity.dream;

import dev.leftbehind.dream.DreamPlaces;
import dev.leftbehind.registry.ModSounds;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Bramblefox: a compact red-brown forest fox with big ears and a thick cream-tipped tail. Neutral: it bites back.
 * It steals food that's been dropped and carries it home to its den, along with any small thing it finds, so its
 * dens are full of other people's belongings. When he is near, it drops whatever it has and runs for the den.
 */
public class Bramblefox extends PathfinderMob implements DreamCreature {
    public static final int CALM = 0;
    public static final int HIDING = 1;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Bramblefox.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private @Nullable BlockPos den;
    private @Nullable ItemEntity eyeing;

    public Bramblefox(EntityType<? extends Bramblefox> type, Level level) {
        super(type, level);
        setDropChance(EquipmentSlot.MAINHAND, 1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 3.0).add(Attributes.FOLLOW_RANGE, 16.0);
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

    @Override
    public int modeTicks() {
        return clock.ticks();
    }

    public void setDen(@Nullable BlockPos den) {
        this.den = den;
    }

    public @Nullable BlockPos den() {
        return den;
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        if (den == null) den = DreamPlaces.denNear(blockPosition());
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new RunHomeGoal());
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.3, true));
        goalSelector.addGoal(3, new CarryHomeGoal());
        goalSelector.addGoal(4, new StealGoal());
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.9));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
        else if (tickCount % 10 == 0) threat = Creatures.threat(this, 36);
    }

    boolean carrying() {
        return !getMainHandItem().isEmpty();
    }

    /** Puts what it is carrying into the den's stash, or leaves it on the floor of the den. */
    private void stash(ServerLevel level) {
        ItemStack held = getMainHandItem();
        if (held.isEmpty()) return;
        if (den != null) {
            for (BlockPos p : BlockPos.betweenClosed(den.offset(-2, -2, -2), den.offset(2, 1, 2))) {
                if (level.getBlockEntity(p) instanceof Container box) {
                    for (int i = 0; i < box.getContainerSize(); i++) {
                        if (box.getItem(i).isEmpty()) {
                            box.setItem(i, held.copy());
                            box.setChanged();
                            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                            return;
                        }
                    }
                }
            }
        }
        spawnAtLocation(level, held.copy());
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (carrying() && getRandom().nextBoolean()) {
            spawnAtLocation(level, getMainHandItem().copy());
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 480;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return threat != null ? null : ModSounds.BRAMBLEFOX_AMBIENT.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.BRAMBLEFOX_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.BRAMBLEFOX_DEATH.value();
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (den != null) output.putLong("den", den.asLong());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.getLong("den").ifPresent(d -> den = BlockPos.of(d));
    }

    /** He's near: drop it, go home, lie flat in the den until it passes. */
    private final class RunHomeGoal extends Goal {
        RunHomeGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return threat != null;
        }

        @Override
        public void start() {
            setTarget(null);
            if (carrying() && level() instanceof ServerLevel level) {
                spawnAtLocation(level, getMainHandItem().copy());
                setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            }
        }

        @Override
        public void tick() {
            if (den != null && !den.closerToCenterThan(position(), 2.5)) {
                if (getNavigation().isDone()) getNavigation().moveTo(den.getX() + 0.5, den.getY(), den.getZ() + 0.5, 1.5);
                if (mode() != CALM) entityData.set(DATA_MODE, CALM);
            } else {
                getNavigation().stop();
                if (mode() != HIDING) entityData.set(DATA_MODE, HIDING);
            }
        }

        @Override
        public void stop() {
            entityData.set(DATA_MODE, CALM);
        }
    }

    /** Something to eat, lying on the ground with nobody watching it. */
    private final class StealGoal extends Goal {
        StealGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (carrying() || threat != null || getTarget() != null || tickCount % 10 != 0) return false;
            List<ItemEntity> items = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(14, 4, 14),
                    e -> e.isAlive() && !e.getItem().isEmpty() && e.getItem().has(DataComponents.FOOD) && e.getAge() > 30);
            eyeing = null;
            double best = Double.MAX_VALUE;
            for (ItemEntity e : items) {
                double d = e.distanceToSqr(Bramblefox.this);
                if (d < best) {
                    best = d;
                    eyeing = e;
                }
            }
            return eyeing != null;
        }

        @Override
        public void start() {
            if (eyeing != null) getNavigation().moveTo(eyeing, 1.25);
        }

        @Override
        public boolean canContinueToUse() {
            return eyeing != null && eyeing.isAlive() && !carrying() && threat == null;
        }

        @Override
        public void tick() {
            if (eyeing == null) return;
            if (eyeing.distanceToSqr(Bramblefox.this) < 2.0) {
                ItemStack stack = eyeing.getItem();
                setItemSlot(EquipmentSlot.MAINHAND, stack.split(1));
                if (stack.isEmpty()) eyeing.discard();
                else eyeing.setItem(stack);
                eyeing = null;
            } else if (getNavigation().isDone()) {
                getNavigation().moveTo(eyeing, 1.25);
            }
        }
    }

    /** Home with it. */
    private final class CarryHomeGoal extends Goal {
        CarryHomeGoal() {
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return carrying() && threat == null && getTarget() == null;
        }

        @Override
        public void tick() {
            if (den == null || den.closerToCenterThan(position(), 2.5)) {
                if (level() instanceof ServerLevel level) stash(level);
                return;
            }
            if (getNavigation().isDone()) {
                Vec3 to = Vec3.atBottomCenterOf(den);
                if (to.distanceTo(position()) > 24) {
                    Vec3 step = net.minecraft.world.entity.ai.util.LandRandomPos.getPosTowards(Bramblefox.this, 16, 6, to);
                    if (step != null) to = step;
                }
                getNavigation().moveTo(to.x, to.y, to.z, 1.1);
            }
        }
    }
}
