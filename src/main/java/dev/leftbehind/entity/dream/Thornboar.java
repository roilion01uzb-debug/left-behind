package dev.leftbehind.entity.dream;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModEntities;
import dev.leftbehind.registry.ModSounds;
import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Thornboar: a stocky wild boar with a ridge of jagged bristles and thick tusks. An ordinary, dangerous animal,
 * nothing supernatural about it. Come near its young, or stand in its way too long, and it lowers its head, paws
 * the ground, snorts, and then it charges. Back off when it warns you. When he is near, the herd bunches together
 * and backs away, and nobody charges anybody.
 */
public class Thornboar extends Animal implements DreamCreature {
    public static final int CALM = 0;
    public static final int WARN = 1;
    public static final int CHARGE = 2;
    public static final int HUDDLE = 3;
    private static final EntityDataAccessor<Integer> DATA_MODE = SynchedEntityData.defineId(Thornboar.class, EntityDataSerializers.INT);

    private final Clock clock = new Clock();
    private @Nullable Vec3 threat;
    private @Nullable LivingEntity foe;
    private int modeTime;
    private int cooldown;
    private Vec3 chargeDir = Vec3.ZERO;

    public Thornboar(EntityType<? extends Thornboar> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 22.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 6.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.4).add(Attributes.FOLLOW_RANGE, 16.0);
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

    private void setMode(int mode) {
        if (mode() != mode) {
            entityData.set(DATA_MODE, mode);
            modeTime = 0;
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Creatures.FleeThreatGoal(this, 1.2, () -> threat, () -> setMode(HUDDLE), () -> setMode(CALM)));
        goalSelector.addGoal(2, new PanicGoal(this, 1.6) {
            @Override
            public boolean canUse() {
                return isBaby() && super.canUse();
            }
        });
        goalSelector.addGoal(4, new FollowParentGoal(this, 1.1));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) clock.tick(mode());
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 10 == 0) threat = Creatures.threat(this, 36);
        modeTime++;
        if (cooldown > 0) cooldown--;
        if (isBaby()) return;
        if (threat != null) {
            foe = null;
            if (mode() == WARN || mode() == CHARGE) setMode(HUDDLE);
            return;
        }
        switch (mode()) {
            case CALM -> {
                if (cooldown > 0 || tickCount % 10 != 0) return;
                Player intruder = intruder(level);
                if (intruder != null) {
                    foe = intruder;
                    setMode(WARN);
                    Fx.sound(this, ModSounds.THORNBOAR_SNORT, SoundSource.NEUTRAL, 1.3f, 0.9f + getRandom().nextFloat() * 0.2f);
                }
            }
            case WARN -> {
                getNavigation().stop();
                if (foe == null || !foe.isAlive()) {
                    setMode(CALM);
                    return;
                }
                getLookControl().setLookAt(foe, 30, 30);
                if (modeTime % 14 == 0) Fx.sound(this, ModSounds.THORNBOAR_SNORT, SoundSource.NEUTRAL, 1.0f, 0.8f + getRandom().nextFloat() * 0.3f);
                // Backed off: fine. Still there after the warning: it goes.
                if (foe.distanceToSqr(this) > 9 * 9 && intruder(level) != foe) {
                    setMode(CALM);
                    foe = null;
                } else if (modeTime > 40) {
                    charge();
                }
            }
            case CHARGE -> {
                if (foe == null || !foe.isAlive() || modeTime > 32) {
                    endCharge();
                    return;
                }
                Vec3 want = foe.position().subtract(position()).multiply(1, 0, 1).normalize();
                // It can only turn a little while it runs.
                chargeDir = chargeDir.add(want.subtract(chargeDir).scale(0.12)).normalize();
                Vec3 m = getDeltaMovement();
                setDeltaMovement(chargeDir.x * 0.42, m.y, chargeDir.z * 0.42);
                setYRot((float) (Mth.atan2(chargeDir.z, chargeDir.x) * Mth.RAD_TO_DEG) - 90.0F);
                yBodyRot = getYRot();
                yHeadRot = getYRot();
                if (horizontalCollision && onGround()) jumpFromGround();
                if (foe.distanceToSqr(this) < 1.7 * 1.7) {
                    DamageSource source = damageSources().mobAttack(this);
                    float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
                    if (foe.hurtServer(level, source, damage)) {
                        foe.knockback(1.5, getX() - foe.getX(), getZ() - foe.getZ(), source, damage);
                        foe.setDeltaMovement(foe.getDeltaMovement().add(0, 0.35, 0));
                        foe.syncVelocity = true;
                    }
                    endCharge();
                }
            }
            case HUDDLE -> setMode(CALM);
            default -> setMode(CALM);
        }
    }

    private void charge() {
        if (foe == null) return;
        setMode(CHARGE);
        getNavigation().stop();
        chargeDir = foe.position().subtract(position()).multiply(1, 0, 1).normalize();
        Fx.sound(this, ModSounds.THORNBOAR_CHARGE, SoundSource.NEUTRAL, 1.6f, 0.9f + getRandom().nextFloat() * 0.15f);
    }

    private void endCharge() {
        setMode(CALM);
        cooldown = 50 + getRandom().nextInt(30);
        // Still too close? Another warning soon.
    }

    /** A player too close to the young, or standing right on top of this one. */
    private @Nullable Player intruder(ServerLevel level) {
        List<Thornboar> herd = level.getEntitiesOfClass(Thornboar.class, getBoundingBox().inflate(12), e -> e.isAlive());
        Player found = null;
        double best = Double.MAX_VALUE;
        for (Player p : level.players()) {
            if (p.isCreative() || p.isSpectator() || !p.isAlive()) continue;
            double self = p.distanceToSqr(this);
            boolean tooClose = self < 4 * 4;
            for (Thornboar b : herd) if (b.isBaby() && p.distanceToSqr(b) < 6 * 6) tooClose = true;
            if (tooClose && self < best) {
                best = self;
                found = p;
            }
        }
        return found;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && threat == null && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof Thornboar)) {
            // The whole herd answers.
            for (Thornboar b : level.getEntitiesOfClass(Thornboar.class, getBoundingBox().inflate(12), e -> !e.isBaby())) {
                b.foe = attacker;
                if (b.mode() != CHARGE) b.charge();
            }
        }
        return hurt;
    }

    @Override
    public boolean isFood(ItemStack itemStack) {
        return false;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return ModEntities.THORNBOAR.create(level, EntitySpawnReason.BREEDING);
    }

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return threat != null ? null : ModSounds.THORNBOAR_AMBIENT.value();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.THORNBOAR_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.THORNBOAR_DEATH.value();
    }

    @Override
    public float getVoicePitch() {
        return isBaby() ? 1.5F : 1.0F;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }
}
