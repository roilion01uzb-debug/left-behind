package dev.leftbehind.entity.dream;

import dev.leftbehind.dream.Crossing;
import dev.leftbehind.dream.DreamPlaces;
import dev.leftbehind.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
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
 * Amberwing: a small brown-and-cream moth with a faint amber mark on each wing. They gather wherever the dream
 * still holds together, and when a way out opens they drift towards it, so they lead you without anyone having to
 * draw an arrow. When he is near they come down, fold their wings, and their marks go dark.
 */
public class Amberwing extends PathfinderMob implements DreamCreature {
    public static final int FLYING = 0;
    public static final int LANDED = 1;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Amberwing.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private @Nullable Vec3 target;
    private @Nullable BlockPos anchor;
    private int restless;

    public Amberwing(EntityType<? extends Amberwing> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 2.0).add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MODE, FLYING);
    }

    @Override
    public int mode() {
        return entityData.get(DATA_MODE);
    }

    @Override
    public int modeTicks() {
        return clock.ticks();
    }

    /** Where it wants to be: set by whoever spawned it (a trail towards the way out), or found by itself. */
    public void setAnchor(@Nullable BlockPos anchor) {
        this.anchor = anchor;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 10 == 0) {
            threat = Creatures.threat(this, 36);
            if (anchor == null || tickCount % 400 == 0) anchor = findAnchor(level);
        }
        if (threat != null) {
            // Down, wings folded, dark.
            if (mode() != LANDED) entityData.set(DATA_MODE, LANDED);
            setNoGravity(false);
            setDeltaMovement(getDeltaMovement().multiply(0.6, 1.0, 0.6));
            restless = 60 + getRandom().nextInt(80);
            return;
        }
        if (mode() == LANDED) {
            if (--restless > 0) return;
            entityData.set(DATA_MODE, FLYING);
        }
        setNoGravity(true);
        Vec3 home = anchor != null ? Vec3.atCenterOf(anchor).add(0, 2.5, 0) : position();
        if (target == null || getRandom().nextInt(40) == 0 || target.distanceToSqr(position()) < 1.5) {
            double spread = anchor != null && anchor.closerToCenterThan(position(), 10) ? 4 : 2;
            // Wander, but drift towards the anchor: a little at a time, the way moths do.
            Vec3 pull = home.subtract(position());
            double len = pull.length();
            Vec3 step = len > 6 ? pull.scale(6 / len) : pull;
            target = position().add(step).add(getRandom().nextGaussian() * spread, getRandom().nextGaussian() * 1.2, getRandom().nextGaussian() * spread);
            int ground = Creatures.surface(level, Mth.floor(target.x), Mth.floor(target.z));
            target = new Vec3(target.x, Mth.clamp(target.y, ground + 1.0, ground + 6.0), target.z);
        }
        Vec3 d = target.subtract(position());
        Vec3 m = getDeltaMovement();
        Vec3 next = m.add((Math.signum(d.x) * 0.22 - m.x) * 0.1, (Math.signum(d.y) * 0.18 - m.y) * 0.1, (Math.signum(d.z) * 0.22 - m.z) * 0.1);
        setDeltaMovement(next);
        float yaw = (float) (Mth.atan2(next.z, next.x) * Mth.RAD_TO_DEG) - 90.0F;
        setYRot(getYRot() + Mth.wrapDegrees(yaw - getYRot()) * 0.3F);
        yBodyRot = getYRot();
        zza = 0.5F;
    }

    private @Nullable BlockPos findAnchor(ServerLevel level) {
        BlockPos out = Crossing.awakeGate(level.getServer());
        if (out != null && out.closerToCenterThan(position(), 96)) return out;
        return DreamPlaces.safeNear(blockPosition(), 0, 48, getRandom());
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        target = position().add(getRandom().nextGaussian() * 5, 2, getRandom().nextGaussian() * 5);
        return super.hurtServer(level, source, damage);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected float getSoundVolume() {
        return 0.25F;
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return threat != null || mode() == LANDED ? null : ModSounds.AMBERWING_FLUTTER.value();
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.AMBERWING_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.AMBERWING_HURT.value();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (anchor != null) output.putLong("anchor", anchor.asLong());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.getLong("anchor").ifPresent(a -> anchor = BlockPos.of(a));
    }
}
