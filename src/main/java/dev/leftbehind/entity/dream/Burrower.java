package dev.leftbehind.entity.dream;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Burrower: a big dark-brown digging insect with a segmented shell and spade claws. It lives under loose dirt and
 * gravel and comes for noise: mining, footsteps. You hear it digging, under you, before you ever see it. It digs
 * short tunnels while it hunts, and when it is hurt badly or loses you it goes back down. When he is near it stops,
 * mid-fight, and sinks into the ground, and doesn't come back up.
 */
public class Burrower extends PathfinderMob implements DreamCreature {
    public static final int SURFACE = 0;
    public static final int BURIED = 1;
    public static final int DIGGING = 2;
    public static final int EMERGING = 3;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Burrower.class, EntityDataSerializers.INT);
    /** Recent noises per level: where somebody broke a block, and when. */
    private static final Map<ResourceKey<Level>, Deque<long[]>> NOISE = new HashMap<>();

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private int modeTime;
    private int lonely;
    private @Nullable Vec3 heading;

    public Burrower(EntityType<? extends Burrower> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.ATTACK_DAMAGE, 5.0).add(Attributes.ARMOR, 4.0).add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, SURFACE);
    }

    @Override
    public int mode() {
        return entityData.get(DATA_MODE);
    }

    @Override
    public int modeTicks() {
        return clock.ticks();
    }

    private void setMode(int mode) {
        if (mode() == mode) return;
        entityData.set(DATA_MODE, mode);
        modeTime = 0;
        boolean under = mode == BURIED;
        setInvisible(under);
        noPhysics = under;
        setNoGravity(under);
        setSilent(under);
    }

    public boolean buried() {
        return mode() == BURIED;
    }

    /** Starts it off underground (how the dream spawns them). */
    public void bury() {
        setMode(BURIED);
        setPos(getX(), Creatures.surface(level(), getBlockX(), getBlockZ()) - 1.4, getZ());
    }

    /** Somebody broke a block: the Burrowers nearby feel it. */
    public static void noise(ServerLevel level, BlockPos pos) {
        Deque<long[]> list = NOISE.computeIfAbsent(level.dimension(), k -> new ArrayDeque<>());
        list.addLast(new long[]{pos.asLong(), level.getGameTime()});
        while (list.size() > 32) list.removeFirst();
    }

    public static void reset() {
        NOISE.clear();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false) {
            @Override
            public boolean canUse() {
                return mode() == SURFACE && threat == null && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return mode() == SURFACE && threat == null && super.canContinueToUse();
            }
        });
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 10 == 0) threat = Creatures.threat(this, 40);
        modeTime++;
        switch (mode()) {
            case BURIED -> underground(level);
            case DIGGING -> {
                setDeltaMovement(Vec3.ZERO);
                getNavigation().stop();
                if (modeTime % 4 == 0) dust(level, 8);
                if (modeTime == 2) Fx.sound(this, ModSounds.BURROWER_DIG, SoundSource.HOSTILE, 1.2f, 0.9f);
                if (modeTime >= 22) {
                    setMode(BURIED);
                    setPos(getX(), getY() - 1.4, getZ());
                }
            }
            case EMERGING -> {
                getNavigation().stop();
                if (modeTime % 3 == 0) dust(level, 10);
                if (modeTime >= 14) setMode(SURFACE);
            }
            default -> surface(level);
        }
    }

    /** Above ground: hunt, tunnel through soft ground in the way, go back down when it should. */
    private void surface(ServerLevel level) {
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            Player p = level.getNearestPlayer(this, 16);
            if (p != null && !p.isCreative() && !p.isSpectator() && threat == null) setTarget(target = p);
        }
        boolean lost = target == null || !target.isAlive() || target.distanceToSqr(this) > 28 * 28;
        lonely = lost ? lonely + 1 : 0;
        boolean wantsDown = threat != null || getHealth() < getMaxHealth() * 0.3f || lonely > 120;
        if (wantsDown) {
            setTarget(null);
            if (Creatures.soft(level.getBlockState(blockPosition().below()))) {
                setMode(DIGGING);
                return;
            }
            // Not soft here: scuttle off looking for somewhere it can dig.
            if (getNavigation().isDone() && tickCount % 20 == 0) {
                Vec3 away = threat != null ? net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this, 12, 5, threat)
                        : net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this, 10, 5);
                if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.3);
            }
            return;
        }
        // Tunnels: whatever soft block is in the way goes.
        if (horizontalCollision && tickCount % 6 == 0 && target != null) {
            Vec3 dir = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            BlockPos ahead = BlockPos.containing(getX() + dir.x * 0.9, getY() + 0.3, getZ() + dir.z * 0.9);
            for (BlockPos p : new BlockPos[]{ahead, ahead.above()}) {
                if (Creatures.soft(level.getBlockState(p))) {
                    level.destroyBlock(p, false, this);
                    break;
                }
            }
        }
    }

    /** Below ground: move towards noise, rise under whoever made it. */
    private void underground(ServerLevel level) {
        setDeltaMovement(Vec3.ZERO);
        Vec3 goal = null;
        Player prey = null;
        if (threat != null) {
            // Away, and down, and quiet.
            Vec3 away = position().subtract(threat).multiply(1, 0, 1);
            if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
            goal = position().add(away.normalize().scale(8));
        } else {
            double best = 24 * 24;
            for (Player p : level.players()) {
                if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
                double d = p.distanceToSqr(this);
                boolean moving = p.getDeltaMovement().horizontalDistanceSqr() > 0.002 && p.onGround();
                if (d < best && (moving || d < 6 * 6)) {
                    best = d;
                    prey = p;
                }
            }
            Deque<long[]> heard = NOISE.get(level.dimension());
            if (prey == null && heard != null) {
                for (long[] n : heard) {
                    if (level.getGameTime() - n[1] > 200) continue;
                    BlockPos at = BlockPos.of(n[0]);
                    if (at.closerToCenterThan(position(), 24)) goal = Vec3.atCenterOf(at);
                }
            }
            if (prey != null) goal = prey.position();
        }
        if (goal == null) {
            if (heading == null || getRandom().nextInt(100) == 0) {
                heading = position().add(getRandom().nextGaussian() * 8, 0, getRandom().nextGaussian() * 8);
            }
            goal = heading;
        }
        Vec3 flat = goal.subtract(position()).multiply(1, 0, 1);
        double dist = flat.length();
        double speed = threat != null ? 0.16 : prey != null ? 0.11 : 0.05;
        Vec3 step = dist > speed ? flat.scale(speed / dist) : flat;
        double nx = getX() + step.x;
        double nz = getZ() + step.z;
        int top = Creatures.surface(level, Mth.floor(nx), Mth.floor(nz));
        BlockState roof = level.getBlockState(new BlockPos(Mth.floor(nx), top - 1, Mth.floor(nz)));
        // It only travels under ground it can move through.
        if (!Creatures.soft(roof) && !roof.isAir() && modeTime > 20) {
            heading = null;
            return;
        }
        setPos(nx, top - 1.4, nz);
        if (dist > 0.05) setYRot((float) (Mth.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90.0F);
        if (threat == null) {
            if (tickCount % 5 == 0) dust(level, 2);
            if (tickCount % 22 == 0) Fx.sound(level, position().add(0, 1.3, 0), ModSounds.BURROWER_DIG, SoundSource.HOSTILE, prey != null ? 1.4f : 0.9f,
                    0.8f + getRandom().nextFloat() * 0.3f);
        }
        if (prey != null && dist < 2.0 && modeTime > 40 && Creatures.soft(roof)) emerge(level, prey);
        // It gave up on this place (nobody to hunt, or he passed by): it doesn't come back.
        if (threat != null && modeTime > 400) discard();
    }

    private void emerge(ServerLevel level, Player prey) {
        int top = Creatures.surface(level, getBlockX(), getBlockZ());
        BlockPos hole = new BlockPos(getBlockX(), top - 1, getBlockZ());
        if (Creatures.soft(level.getBlockState(hole))) level.destroyBlock(hole, false, this);
        setMode(EMERGING);
        setPos(getX(), hole.getY(), getZ());
        setTarget(prey);
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, prey.getEyePosition());
        Fx.sound(this, ModSounds.BURROWER_EMERGE, SoundSource.HOSTILE, 1.6f, 0.9f + getRandom().nextFloat() * 0.2f);
        dust(level, 30);
    }

    private void dust(ServerLevel level, int count) {
        int top = Creatures.surface(level, getBlockX(), getBlockZ());
        BlockState state = level.getBlockState(new BlockPos(getBlockX(), top - 1, getBlockZ()));
        if (state.isAir()) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), getX(), top + 0.05, getZ(), count, 0.35, 0.05, 0.35, 0.05);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (buried() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return false;
        return super.hurtServer(level, source, damage);
    }

    @Override
    public boolean isPickable() {
        return !buried() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return !buried() && super.isPushable();
    }

    @Override
    protected void doPush(Entity entity) {
        if (!buried()) super.doPush(entity);
    }

    @Override
    public boolean canBeCollidedWith(@Nullable Entity other) {
        return !buried() && super.canBeCollidedWith(other);
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return buried() || threat != null ? null : ModSounds.BURROWER_AMBIENT.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.BURROWER_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.BURROWER_DEATH.value();
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return true;
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("buried", mode() == BURIED || mode() == DIGGING);
    }

    @Override
    protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        if (input.getBooleanOr("buried", false)) setMode(BURIED);
    }
}
