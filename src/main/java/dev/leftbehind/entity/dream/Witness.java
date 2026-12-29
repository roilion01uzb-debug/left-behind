package dev.leftbehind.entity.dream;

import dev.leftbehind.dream.DreamWorld;
import dev.leftbehind.dream.Possession;
import dev.leftbehind.dream.Witnesses;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One of the witnesses: Rana, Black Steve, Beast Boy or the Cartographer, as they are in the World That Left
 * Behind. Not ghosts, here: solid, warm, tired. What they do is decided by {@link Witnesses} (when they talk) and
 * {@link Possession} (when he has them); this is the body.
 *
 * <p>Nothing hurts them while they are themselves. While he has them, they can be beaten down until they falter,
 * and no further: a faltering witness can be held with a lead, or killed.
 */
public class Witness extends PathfinderMob {
    public static final int CALM = 0;
    public static final int TALKING = 1;
    public static final int TURNING = 2;
    public static final int POSSESSED = 3;
    public static final int FALTERING = 4;
    public static final int RESTRAINED = 5;

    public static final int ACT_NONE = 0;
    /** Both fists up, over a support. */
    public static final int ACT_WINDUP = 1;
    public static final int ACT_SMASH = 2;
    /** Arms out, shoving. */
    public static final int ACT_PUSH = 3;
    /** Hands on the wall, redrawing a map. */
    public static final int ACT_DRAW = 4;
    /** Frozen, because somebody is looking straight at him. */
    public static final int ACT_SEEN = 5;

    private static final int FALTER_TICKS = 160;
    private static final int HOLD_TICKS = 200;

    private static final EntityDataAccessor<Integer> DATA_WHO = SynchedEntityData.defineId(Witness.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(Witness.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_EYES = SynchedEntityData.defineId(Witness.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTION = SynchedEntityData.defineId(Witness.class, EntityDataSerializers.INT);

    private @Nullable BlockPos home;
    private int stateTicks;
    private int heldTicks;
    private int actionTicks;
    /** Client only: a phantom that only one player sees. */
    private boolean phantom;

    public Witness(EntityType<? extends Witness> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    /** A boat doesn't pick this one up. */
    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return false;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 3.0).add(Attributes.FOLLOW_RANGE, 40.0).add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_WHO, 0);
        builder.define(DATA_STATE, CALM);
        builder.define(DATA_EYES, 0);
        builder.define(DATA_ACTION, ACT_NONE);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    // ---- what they are ------------------------------------------------------------------------------

    public Witnesses.Who who() {
        return Witnesses.Who.of(entityData.get(DATA_WHO));
    }

    public void setWho(Witnesses.Who who) {
        entityData.set(DATA_WHO, who.ordinal());
        if (who == Witnesses.Who.BLACK_STEVE) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(60.0);
            getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6.0);
            getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.7);
            setHealth(60f);
        } else if (who == Witnesses.Who.BEAST_BOY) {
            getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.42);
            getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.5);
        }
    }

    public int witnessState() {
        return entityData.get(DATA_STATE);
    }

    public void setWitnessState(int state) {
        if (witnessState() != state) {
            entityData.set(DATA_STATE, state);
            stateTicks = 0;
            heldTicks = 0;
            setAction(ACT_NONE);
        }
    }

    public int eyes() {
        return entityData.get(DATA_EYES);
    }

    public void setEyes(int eyes) {
        entityData.set(DATA_EYES, Math.clamp(eyes, 0, 20));
    }

    public int action() {
        return entityData.get(DATA_ACTION);
    }

    public void setAction(int action) {
        if (action() != action) {
            entityData.set(DATA_ACTION, action);
            actionTicks = 0;
        }
    }

    public int actionTicks() {
        return actionTicks;
    }

    public int stateTicks() {
        return stateTicks;
    }

    public void setHome(BlockPos home) {
        this.home = home;
    }

    public BlockPos home() {
        return home != null ? home : blockPosition();
    }

    public void setPhantom(boolean phantom) {
        this.phantom = phantom;
    }

    public boolean isPhantom() {
        return phantom;
    }

    public boolean isPossessed() {
        int s = witnessState();
        return s == POSSESSED || s == FALTERING;
    }

    public static String stateName(int state) {
        return switch (state) {
            case CALM -> "calm";
            case TALKING -> "talking";
            case TURNING -> "turning";
            case POSSESSED -> "possessed";
            case FALTERING -> "faltering";
            case RESTRAINED -> "restrained";
            default -> "?";
        };
    }

    public void teleportHome() {
        BlockPos h = home();
        getNavigation().stop();
        teleportTo(h.getX() + 0.5, h.getY(), h.getZ() + 0.5);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    // ---- every tick -------------------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        actionTicks++;
        if (level().isClientSide()) return;
        stateTicks++;
        if (tickCount > 5 && !Witnesses.isCurrent(this)) {
            discard();
            return;
        }
        // Off an edge: the dream puts them back where they belong, as it does Steve.
        if (getY() < 12 && !isInWater()) teleportHome();
        if (witnessState() == TURNING && tickCount % 5 == 0) setEyes(eyes() + 1);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (home == null) home = blockPosition();
        switch (witnessState()) {
            case CALM, TALKING -> {
                if (!home.closerToCenterThan(position(), 2.5)) {
                    if (getNavigation().isDone() || tickCount % 40 == 0) getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.7);
                } else {
                    getNavigation().stop();
                }
            }
            case TURNING, RESTRAINED -> getNavigation().stop();
            case FALTERING -> faltering(level);
            default -> { }
        }
    }

    /** On their knees. He's still in there, but he's losing his grip on them, for a little while. */
    private void faltering(ServerLevel level) {
        getNavigation().stop();
        setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
        if (tickCount % 6 == 0) setEyes(eyes() > 8 ? 4 : 14);
        if (isLeashed()) {
            OriginalSteve steve = StoryDirector.findSteve(level);
            if (steve != null && steve.distanceTo(this) < 16) heldTicks++;
            if (heldTicks % 40 == 1) Fx.burst(this, net.minecraft.core.particles.ParticleTypes.SMOKE, 6);
            if (heldTicks >= HOLD_TICKS) {
                ServerPlayer by = getLeashHolder() instanceof ServerPlayer p ? p : null;
                Witnesses.settle(level, who(), dev.leftbehind.dream.LoreLedger.RESTRAINED, by);
            }
            return;
        }
        if (stateTicks > FALTER_TICKS) {
            // Nobody held on. He takes them back.
            setHealth(getMaxHealth() * 0.5f);
            setWitnessState(POSSESSED);
            setEyes(20);
            Fx.sound(this, ModSounds.POSSESSION_TAKE, SoundSource.HOSTILE, 1.2f, 1.2f);
        }
    }

    /** Beaten down as far as he lets them go. */
    public void falter() {
        if (witnessState() != POSSESSED) return;
        setWitnessState(FALTERING);
        getNavigation().stop();
        Fx.sound(this, ModSounds.WITNESS_FALTER, SoundSource.HOSTILE, 1.4f, 1.0f);
        Possession.faltered(this);
    }

    // ---- being hurt -------------------------------------------------------------------------------------

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage);
        switch (witnessState()) {
            case POSSESSED -> {
                if (Possession.blocks(this, source)) {
                    Fx.sound(this, ModSounds.HAMMER_BLOCK, SoundSource.HOSTILE, 1.0f, 0.9f + getRandom().nextFloat() * 0.2f);
                    return false;
                }
                float floor = getMaxHealth() * 0.25f;
                float allowed = Math.min(damage, Math.max(0f, getHealth() - floor));
                boolean hurt = super.hurtServer(level, source, allowed);
                if (hurt) Possession.hurt(this, source);
                if (getHealth() <= floor + 1f) falter();
                return hurt;
            }
            case FALTERING -> {
                return super.hurtServer(level, source, damage);
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel && !isRemoved()) Witnesses.died(this, source.getEntity());
        super.die(source);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level() instanceof ServerLevel level && player instanceof ServerPlayer sp && isPossessed()) {
            if (Possession.offered(level, this, sp, stack)) return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canBeLeashed() {
        return witnessState() == FALTERING;
    }

    /** Hits for real, with a swing you can see. */
    public boolean strike(ServerLevel level, LivingEntity target, float damage, double knock) {
        swingForAttack(InteractionHand.MAIN_HAND);
        DamageSource source = damageSources().mobAttack(this);
        if (!target.hurtServer(level, source, damage)) return false;
        target.knockback(knock, getX() - target.getX(), getZ() - target.getZ(), source, damage);
        target.syncVelocity = true;
        return true;
    }

    @Override
    public boolean isPushable() {
        return isPossessed() && super.isPushable();
    }

    @Override
    protected void doPush(Entity entity) {
        if (isPossessed()) super.doPush(entity);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    protected boolean shouldDropLoot(ServerLevel level) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
        return super.isInvulnerableTo(level, source) || (!isPossessed() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("who", who().ordinal());
        if (home != null) output.putLong("home", home.asLong());
        output.putInt("state", isPossessed() ? POSSESSED : CALM);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(DATA_WHO, input.getIntOr("who", 0));
        input.getLong("home").ifPresent(h -> home = BlockPos.of(h));
        entityData.set(DATA_STATE, input.getIntOr("state", CALM));
    }

    /** True in the dream; a witness has no reason to be anywhere else. */
    public boolean inDream() {
        return DreamWorld.is(level());
    }
}
