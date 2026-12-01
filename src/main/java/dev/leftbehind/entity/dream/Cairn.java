package dev.leftbehind.entity.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModSounds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The Cairn: a broad, heavy guardian of layered stone, clay and old brick, its body like the foundation of a ruin.
 * Most of the time it is a ruin: crouched, still, easy to walk past. Disturb what it guards (break its stones,
 * open its chests, hit it, stand too long at its door) and it rises. It is slow, and its blows are enormous and
 * easy to see coming: it lifts both arms first. Stand still and attack it, and you lose. When he is near, even the
 * Cairn sinks back down and waits for him to pass.
 */
public class Cairn extends PathfinderMob implements DreamCreature {
    public static final int DORMANT = 0;
    public static final int AWAKE = 1;
    public static final int WINDUP = 2;
    public static final int SLAM = 3;
    private static final int WINDUP_TICKS = 24;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Cairn.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private @Nullable BlockPos home;
    private int modeTime;
    private int cooldown;
    private int idle;
    private int lingering;

    public Cairn(EntityType<? extends Cairn> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 80.0).add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.ATTACK_DAMAGE, 12.0).add(Attributes.ARMOR, 8.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 24.0).add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, DORMANT);
    }

    @Override
    public int mode() {
        return entityData.get(DATA_MODE);
    }

    @Override
    public int modeTicks() {
        return clock.ticks();
    }

    @Override
    public int lastMode() {
        return clock.previous();
    }

    private void setMode(int mode) {
        if (mode() != mode) {
            entityData.set(DATA_MODE, mode);
            modeTime = 0;
        }
    }

    public void setHome(BlockPos home) {
        this.home = home;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    /** Somebody broke, opened or moved something near here. Any Cairn guarding the place wakes up. */
    public static void disturb(ServerLevel level, BlockPos pos, Player player) {
        if (player.isCreative() || player.isSpectator()) return;
        List<Cairn> near = level.getEntitiesOfClass(Cairn.class, new AABB(pos).inflate(14));
        for (Cairn cairn : near) cairn.wake(player);
    }

    public void wake(LivingEntity by) {
        if (threat != null) return;
        setTarget(by);
        idle = 0;
        if (mode() == DORMANT) {
            setMode(AWAKE);
            Fx.sound(this, ModSounds.CAIRN_WAKE, SoundSource.HOSTILE, 2.0f, 0.9f);
            if (level() instanceof ServerLevel level) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState()),
                        getX(), getY() + 1.2, getZ(), 40, 0.8, 1.0, 0.8, 0.15);
            }
            LeftBehind.LOGGER.info("A Cairn woke up at {}", blockPosition());
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == null) home = blockPosition();
        if (tickCount % 10 == 0) threat = Creatures.threat(this, 40);
        modeTime++;
        if (cooldown > 0) cooldown--;
        if (threat != null && mode() != DORMANT) {
            // Even this lies down when he passes.
            setTarget(null);
            getNavigation().stop();
            setMode(DORMANT);
            Fx.sound(this, ModSounds.CAIRN_WAKE, SoundSource.HOSTILE, 1.2f, 0.6f);
            return;
        }
        LivingEntity target = getTarget();
        switch (mode()) {
            case DORMANT -> {
                getNavigation().stop();
                setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
                if (threat == null && tickCount % 20 == 0) {
                    Player near = level.getNearestPlayer(this, 3.5);
                    if (near != null && !near.isCreative() && !near.isSpectator()) {
                        if (++lingering >= 6) wake(near);
                    } else {
                        lingering = 0;
                    }
                }
            }
            case AWAKE -> {
                if (!valid(target)) {
                    setTarget(null);
                    if (home.closerToCenterThan(position(), 2.5)) {
                        getNavigation().stop();
                        if (++idle > 200) setMode(DORMANT);
                    } else if (getNavigation().isDone() || tickCount % 40 == 0) {
                        getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.9);
                    }
                    return;
                }
                idle = 0;
                getLookControl().setLookAt(target, 20, 20);
                double d = distanceToSqr(target);
                if (d < 3.4 * 3.4 && cooldown <= 0) {
                    getNavigation().stop();
                    setMode(WINDUP);
                    Fx.sound(this, ModSounds.CAIRN_WINDUP, SoundSource.HOSTILE, 1.6f, 0.9f + getRandom().nextFloat() * 0.15f);
                } else if (tickCount % 10 == 0) {
                    getNavigation().moveTo(target, 1.0);
                }
            }
            case WINDUP -> {
                getNavigation().stop();
                if (target != null) getLookControl().setLookAt(target, 10, 10);
                if (modeTime >= WINDUP_TICKS) slam(level);
            }
            case SLAM -> {
                getNavigation().stop();
                if (modeTime >= 12) {
                    setMode(AWAKE);
                    cooldown = 26;
                }
            }
            default -> setMode(DORMANT);
        }
    }

    private boolean valid(@Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target.level() != level()) return false;
        if (target instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return home == null || target.distanceToSqr(Vec3.atCenterOf(home)) < 30 * 30;
    }

    /** Both arms down at once, onto whatever is in front of it. */
    private void slam(ServerLevel level) {
        setMode(SLAM);
        Vec3 forward = Vec3.directionFromRotation(0, getYRot());
        Vec3 at = position().add(forward.scale(1.9));
        Fx.sound(level, at, ModSounds.CAIRN_SLAM, SoundSource.HOSTILE, 2.5f, 0.85f + getRandom().nextFloat() * 0.2f);
        BlockState ground = level.getBlockState(BlockPos.containing(at.x, getY() - 0.5, at.z));
        if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, getY() + 0.1, at.z, 60, 1.4, 0.1, 1.4, 0.2);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, getY() + 0.4, at.z, 1, 0, 0, 0, 0);
        DamageSource source = damageSources().mobAttack(this);
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(2.1, 1.6, 2.1),
                e -> e != this && !(e instanceof Cairn) && e.isAlive())) {
            if (hit instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
            if (hit.hurtServer(level, source, damage)) {
                hit.knockback(1.6, getX() - hit.getX(), getZ() - hit.getZ(), source, damage);
                hit.setDeltaMovement(hit.getDeltaMovement().add(0, 0.45, 0));
                hit.syncVelocity = true;
            }
        }
        for (ServerPlayer p : level.players()) if (p.distanceToSqr(this) < 12 * 12) Fx.shake(p, 8);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof Cairn)) wake(attacker);
        return hurt;
    }

    @Override
    public boolean isPushable() {
        return mode() != DORMANT && super.isPushable();
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return mode() == DORMANT || threat != null ? null : ModSounds.CAIRN_AMBIENT.value();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.CAIRN_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.CAIRN_DEATH.value();
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.CAIRN_STEP.value(), 0.8F, 0.8F + getRandom().nextFloat() * 0.2F);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (home != null) output.putLong("guards", home.asLong());
        output.putInt("mode", mode() == DORMANT ? DORMANT : AWAKE);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.getLong("guards").ifPresent(h -> home = BlockPos.of(h));
        entityData.set(DATA_MODE, input.getIntOr("mode", DORMANT) == DORMANT ? DORMANT : AWAKE);
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
        if (mode() != DORMANT) super.doPush(entity);
    }
}
