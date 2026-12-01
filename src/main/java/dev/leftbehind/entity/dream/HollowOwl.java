package dev.leftbehind.entity.dream;

import dev.leftbehind.dream.DimensionInfluence;
import dev.leftbehind.dream.DreamWorld;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.StoryDirector;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The Hollow Owl: a big night bird, grey-brown, with wide blocky wings and two empty sockets where its eyes
 * should be. It circles the islands of the Floating Remains and drops on anyone crossing in the open: on a bridge,
 * at an edge, under the night sky. Its call carries a long way, so you hear it long before it comes. Sometimes,
 * when he is here, it circles over wherever Steve is, as if pointing.
 */
public class HollowOwl extends PathfinderMob implements DreamCreature {
    public static final int CIRCLE = 0;
    public static final int STALK = 1;
    public static final int SWOOP = 2;
    public static final int CLIMB = 3;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(HollowOwl.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private @Nullable Vec3 center;
    private @Nullable ServerPlayer prey;
    private boolean overSteve;
    private double angle;
    private int modeTime;
    private int cooldown = 200;

    public HollowOwl(EntityType<? extends HollowOwl> type, Level level) {
        super(type, level);
        setNoGravity(true);
        angle = getRandom().nextDouble() * Math.PI * 2;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 16.0).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4.0).add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, CIRCLE);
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
        if (mode() != mode) {
            entityData.set(DATA_MODE, mode);
            modeTime = 0;
        }
    }

    public void setCenter(Vec3 center) {
        this.center = center;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (center == null) center = position();
        modeTime++;
        if (cooldown > 0) cooldown--;
        if (tickCount % 10 == 0) threat = Creatures.threat(this, 56);
        if (tickCount % 200 == 0) {
            // While he is here, it circles over Steve. Not every time.
            OriginalSteve steve = StoryDirector.findSteve(level);
            overSteve = StoryDirector.activeHerobrine() != null && steve != null && steve.distanceToSqr(this) < 96 * 96 && getRandom().nextFloat() < 0.5f;
        }
        Vec3 pivot = center;
        if (overSteve) {
            OriginalSteve steve = StoryDirector.findSteve(level);
            if (steve != null) pivot = steve.position();
        }
        switch (mode()) {
            case CIRCLE -> {
                angle += 0.022;
                double ground = Creatures.surface(level, Mth.floor(pivot.x), Mth.floor(pivot.z));
                if (ground < 20) ground = pivot.y;
                Vec3 want = new Vec3(pivot.x + Math.cos(angle) * 13, Math.max(ground, pivot.y) + 15, pivot.z + Math.sin(angle) * 13);
                steer(want, 0.32, 0.06);
                if (threat == null && !overSteve && cooldown <= 0 && tickCount % 20 == 0) {
                    prey = findPrey(level);
                    if (prey != null) {
                        setMode(STALK);
                        Fx.sound(this, ModSounds.OWL_HOOT, SoundSource.HOSTILE, 6.0f, 0.85f + getRandom().nextFloat() * 0.1f);
                    }
                }
                if (threat == null && getRandom().nextInt(500) == 0) Fx.sound(this, ModSounds.OWL_HOOT, SoundSource.HOSTILE, 5.0f, 0.9f);
            }
            case STALK -> {
                if (!valid(prey) || threat != null) {
                    setMode(CLIMB);
                    return;
                }
                angle += 0.05;
                Vec3 want = prey.position().add(Math.cos(angle) * 6, 10, Math.sin(angle) * 6);
                steer(want, 0.36, 0.08);
                if (modeTime > 70) {
                    setMode(SWOOP);
                    Fx.sound(this, ModSounds.OWL_SCREECH, SoundSource.HOSTILE, 3.0f, 1.0f);
                }
            }
            case SWOOP -> {
                if (!valid(prey) || threat != null || modeTime > 80) {
                    setMode(CLIMB);
                    return;
                }
                steer(prey.getEyePosition().add(0, -0.3, 0), 0.85, 0.2);
                if (distanceToSqr(prey) < 1.8 * 1.8) {
                    DamageSource source = damageSources().mobAttack(this);
                    float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
                    if (prey.hurtServer(level, source, damage)) {
                        Vec3 push = getDeltaMovement().multiply(1, 0, 1).normalize();
                        prey.knockback(1.2, -push.x, -push.z, source, damage);
                        prey.setDeltaMovement(prey.getDeltaMovement().add(0, 0.25, 0));
                        prey.syncVelocity = true;
                    }
                    setMode(CLIMB);
                }
            }
            case CLIMB -> {
                Vec3 up = position().add(getDeltaMovement().multiply(1, 0, 1).normalize().scale(4)).add(0, 4, 0);
                steer(up, 0.45, 0.1);
                if (modeTime > 40) {
                    setMode(CIRCLE);
                    prey = null;
                    cooldown = 200 + getRandom().nextInt(120);
                }
            }
            default -> setMode(CIRCLE);
        }
    }

    private void steer(Vec3 want, double speed, double grip) {
        Vec3 d = want.subtract(position());
        double len = d.length();
        Vec3 desired = len < 0.01 ? Vec3.ZERO : d.scale(Math.min(speed, len) / len);
        if (horizontalCollision) desired = desired.add(0, 0.3, 0);
        Vec3 m = getDeltaMovement();
        Vec3 next = m.add(desired.subtract(m).scale(grip));
        setDeltaMovement(next);
        if (next.horizontalDistanceSqr() > 1.0E-4) {
            float yaw = (float) (Mth.atan2(next.z, next.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(getYRot() + Mth.wrapDegrees(yaw - getYRot()) * 0.25F);
            yBodyRot = getYRot();
            yHeadRot = getYRot();
        }
    }

    private boolean valid(@Nullable ServerPlayer p) {
        return p != null && p.isAlive() && !p.isCreative() && !p.isSpectator() && p.level() == level() && p.distanceToSqr(this) < 64 * 64;
    }

    /** Somebody out in the open: on a bridge or an edge, or under the night sky in the Remains. */
    private @Nullable ServerPlayer findPrey(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (!valid(p) || p.distanceToSqr(this) > 40 * 40) continue;
            if (DreamWorld.is(level) && DreamWorld.region(p.getBlockX(), p.getBlockZ()) != DreamWorld.Region.REMAINS) continue;
            if (exposed(level, p)) return p;
        }
        return null;
    }

    static boolean exposed(ServerLevel level, ServerPlayer p) {
        if (!p.onGround() || !level.canSeeSky(p.blockPosition())) return false;
        int solid = 0;
        BlockPos feet = p.blockPosition().below();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!level.getBlockState(feet.offset(dx, 0, dz)).isAir()) solid++;
            }
        }
        return solid <= 12 || DimensionInfluence.night(level.getServer());
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt) {
            setMode(CLIMB);
            cooldown = 80;
        }
        return hurt;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.OWL_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.OWL_DEATH.value();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (center != null) {
            output.putDouble("cx", center.x);
            output.putDouble("cy", center.y);
            output.putDouble("cz", center.z);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        double cx = input.getDoubleOr("cx", Double.NaN);
        if (!Double.isNaN(cx)) center = new Vec3(cx, input.getDoubleOr("cy", 90), input.getDoubleOr("cz", 0));
    }
}
