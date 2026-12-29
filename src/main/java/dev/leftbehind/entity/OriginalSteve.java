package dev.leftbehind.entity;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Mood;
import dev.leftbehind.memory.Relationship;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Dialogue;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.Scenes;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Original Steve. Not a monster. He watches, learns, remembers, and sometimes the remembering is too much.
 */
public class OriginalSteve extends PathfinderMob {
    /** What his body is doing, sent to clients so they can pose him. */
    public static final int STATE_NORMAL = 0;
    public static final int STATE_COWER = 1;
    public static final int STATE_STARE = 2;
    public static final int STATE_PANIC = 3;
    public static final int STATE_RAMPAGE = 4;
    /** Sitting on the ground, knees up, after a crossing. */
    public static final int STATE_SIT = 5;
    /** Badly hurt, on the ground, waiting for help. */
    public static final int STATE_HURT = 6;

    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(OriginalSteve.class, EntityDataSerializers.INT);
    /** What he has his eyes on, for his face. Far below the world: nothing in particular. */
    private static final EntityDataAccessor<org.joml.Vector3fc> DATA_EYES = SynchedEntityData.defineId(OriginalSteve.class, EntityDataSerializers.VECTOR3);
    private static final org.joml.Vector3fc NOTHING = new org.joml.Vector3f(0f, -10000f, 0f);

    /** How far he runs from everyone before he lets himself fall apart. */
    private static final double FLEE_DISTANCE = 52.0;
    /** How close you can stand and watch before he notices you. */
    public static final double NOTICE_DISTANCE = 8.0;
    /** How far away his state can still be seen clearly. */
    public static final double WITNESS_DISTANCE = 20.0;

    private int imitateCooldown = 600;
    private int wakeTicks;
    /** Asleep (or about to be) in his own bed for the night: the dark doesn't wake him. Not saved. */
    private boolean homeNight;
    /** "Go home": until then (game time) he goes to his house even in the day. Not saved. */
    private long goHomeUntil;
    private final SteveWork work = new SteveWork(this);
    private final SteveBody body = new SteveBody(this);
    private final SteveBoat boat = new SteveBoat(this);
    private final SteveMoves moves = new SteveMoves(this);
    private int provokeCooldown = 1200;
    private int idleLineCooldown = 1200;

    private @Nullable UUID talkingTo;
    private int talkTicks;
    private @Nullable UUID followId;
    /** Walking to find someone who went far away (see StoryDirector). Not saved. */
    private @Nullable UUID seekId;
    private @Nullable BlockPos stayAt;
    private int stayTicks;

    // Episode state. Not saved: if the world closes mid-episode he simply starts the trauma again where he stands.
    private int action = -1;
    private int actionTicks;
    private int comfortTicks;
    private int buildIndex;
    private int stuckTicks;
    private @Nullable Vec3 apparition;
    private @Nullable BlockPos traumaSpot;
    private @Nullable BlockPos smashTarget;
    private @Nullable Vec3 lastRampagePos;
    /** Testing only: holds him in one pose. */
    private int debugPose = -1;
    /** Badly hurt: on the ground, until this many ticks have passed or somebody comes to help. Not saved. */
    private int downTicks;
    private int helpTicks;
    /** What is hurting him right now (only while the hit is being worked out). */
    private @Nullable DamageSource incoming;
    /** Somewhere he keeps looking: the water, the fire, you. Not saved. */
    private @Nullable Vec3 gaze;

    public OriginalSteve(EntityType<? extends OriginalSteve> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        // He starts with nothing, like anyone. What he holds is whatever he has made.
        this.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
        // What he wears is his, and real: if he dies, it falls where he fell.
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
            this.setDropChance(slot, 1.0f);
        }
        this.lookControl = new SteveLook(this);
        // He would rather walk around running water than through it, and around water than swim, but he will swim.
        this.setPathfindingMalus(SteveNavigation.CURRENT, 14.0f);
        this.setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER, 6.0f);
        this.setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.WATER_BORDER, 2.0f);
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new SteveNavigation(this, level);
    }

    @Override
    protected net.minecraft.world.entity.ai.control.BodyRotationControl createBodyControl() {
        return new SteveTurn(this);
    }

    /** Asleep, he lies still. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || isSleeping();
    }

    /** Boats and carts don't pick him up by themselves. See {@link SteveBoat}. */
    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return boat.lets(vehicle) && super.canRide(vehicle);
    }

    /** Sitting in a boat he goes nowhere on his own feet. */
    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (isPassenger()) {
            goalSelector.setControlFlag(Goal.Flag.MOVE, false);
            goalSelector.setControlFlag(Goal.Flag.JUMP, false);
        }
    }

    public SteveBody body() {
        return body;
    }

    public SteveMoves moves() {
        return moves;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 64.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STATE, STATE_NORMAL);
        builder.define(DATA_EYES, NOTHING);
    }

    public int getState() {
        return this.entityData.get(DATA_STATE);
    }

    public void setState(int state) {
        if (getState() != state) this.entityData.set(DATA_STATE, state);
    }

    /** The point he's looking at, also on the client. Null when his eyes are on nothing in particular. */
    public @Nullable Vec3 eyesOn() {
        org.joml.Vector3fc at = this.entityData.get(DATA_EYES);
        return at.y() < -5000f ? null : new Vec3(at.x(), at.y(), at.z());
    }

    private void tellEyes() {
        Vec3 at = getLookControl() instanceof SteveLook look && !isSleeping() ? look.at() : null;
        Vec3 told = eyesOn();
        if (at == null ? told == null : told != null && told.distanceToSqr(at) < 0.12 * 0.12) return;
        this.entityData.set(DATA_EYES, at == null ? NOTHING : at.toVector3f());
    }

    public void setDebugPose(int pose) {
        this.debugPose = pose;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new DownGoal());
        this.goalSelector.addGoal(0, new BodyGoal());
        this.goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                // Not while he is diving after you, or swimming for his life (that steers itself).
                return super.canUse() && !body.diving() && body.danger() == null;
            }
        });
        this.goalSelector.addGoal(1, new EpisodeGoal());
        this.goalSelector.addGoal(1, new SceneGoal());
        this.goalSelector.addGoal(2, new TalkGoal());
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.addGoal(4, new AvoidEntityGoal<>(this, Player.class,
                p -> p instanceof Player player && anger(player).atLeast(AngerStage.RESENTMENT) && !anger(player).atLeast(AngerStage.TERRITORIAL),
                10.0F, 0.9, 1.1, e -> true));
        this.goalSelector.addGoal(5, new ProvokeGoal());
        this.goalSelector.addGoal(6, new StayGoal());
        this.goalSelector.addGoal(7, new HomeGoal());
        this.goalSelector.addGoal(7, new WorkGoal());
        this.goalSelector.addGoal(8, new FollowPlayerGoal());
        this.goalSelector.addGoal(9, new OpenDoorGoal(this, true));
        this.goalSelector.addGoal(10, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                return !dancing() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !dancing() && super.canContinueToUse();
            }

            private boolean dancing() {
                return dev.leftbehind.story.Discs.dance(OriginalSteve.this) != null;
            }
        });
        this.goalSelector.addGoal(10, new SteveLook.AboutGoal(this, true));
        this.goalSelector.addGoal(11, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(12, new SteveLook.AboutGoal(this, false));
    }

    // ---- memory helpers -------------------------------------------------

    public @Nullable SteveMemory memory() {
        return level() instanceof ServerLevel server ? SteveMemory.get(server.getServer()) : null;
    }

    private AngerStage anger(Player player) {
        SteveMemory memory = memory();
        return memory == null ? AngerStage.CALM : memory.anger(player.getUUID());
    }

    public boolean inEpisode() {
        SteveMemory memory = memory();
        return memory != null && memory.mood().inEpisode();
    }

    private boolean canGrief(ServerLevel level) {
        return StoryDirector.griefingAllowed(level);
    }

    public void say(String... lines) {
        SteveVoice.steve(this, random, lines);
    }

    // ---- conversation and orders ---------------------------------------------

    public void startTalking(ServerPlayer player) {
        talkingTo = player.getUUID();
        talkTicks = 400;
    }

    /** Keeps his eyes on one place (null lets him look around again). */
    public void gaze(@Nullable Vec3 at) {
        this.gaze = at;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        // After the goals have had their say, before his head turns: what he's looking at wins.
        if (gaze != null && !dev.leftbehind.dream.Aftermath.withdrawn() && !dev.leftbehind.dream.FalseHome.steveSitting()
                && !dev.leftbehind.dream.Endings.steveSitting()) gaze = null;
        if (gaze != null) getLookControl().setLookAt(gaze.x, gaze.y, gaze.z, 10f, 40f);
        tellEyes();
        if (tickCount % 40 == 0) work.lookAround(level);
        // On a ladder with the next step straight overhead, Minecraft's walking picks a random direction and he runs
        // off the side of it. He just goes up: hands, feet.
        var move = getMoveControl();
        if (onClimbable() && move.hasWanted()) {
            double dx = move.getWantedX() - getX();
            double dz = move.getWantedZ() - getZ();
            BlockPos rung = blockPosition();
            // With more ladder above him he stays on it, wherever the path thinks the next step is.
            double near = level.getBlockState(rung.above()).is(net.minecraft.tags.BlockTags.CLIMBABLE) ? 1.6 : 0.55;
            if (dx * dx + dz * dz < near * near && move.getWantedY() > getY() + 0.3) {
                move.setWantedPosition(getX(), getY(), getZ(), move.getSpeedModifier());
                getJumpControl().jump();
                // And in the middle of it, so nothing pushes him off the side halfway up.
                double cx = net.minecraft.util.Mth.clamp((rung.getX() + 0.5 - getX()) * 0.25, -0.1, 0.1);
                double cz = net.minecraft.util.Mth.clamp((rung.getZ() + 0.5 - getZ()) * 0.25, -0.1, 0.1);
                setDeltaMovement(cx, getDeltaMovement().y, cz);
            }
        }
    }

    public boolean isTalking() {
        return talkTicks > 0;
    }

    /** You asked him for something: he finishes his sentence, and then he goes and does it. */
    void offToWork() {
        talkTicks = Math.min(talkTicks, 50);
    }

    public void stopTalking() {
        talkTicks = 0;
        talkingTo = null;
    }

    public void orderFollow(ServerPlayer player) {
        followId = player.getUUID();
        stayAt = null;
        // Whatever he was off doing on his own can wait (what you asked him for doesn't).
        if (work.goals().trip() != null || work.request() == null) {
            work.goals().abort();
            work.cancel();
        }
        // He can talk and walk at the same time. Standing there chatting while you climb away was the bug.
        stopTalking();
    }

    public void orderStay() {
        stayAt = blockPosition();
        stayTicks = 20 * 60 * 10;
        followId = null;
    }

    public @Nullable UUID followingId() {
        return followId;
    }

    /** Scripted: walk to a spot and wait there for a while (the Quiet Lake). */
    public void stayAt(BlockPos pos, int ticks) {
        stayAt = pos;
        stayTicks = ticks;
        followId = null;
    }

    public boolean isStaying() {
        return stayAt != null;
    }

    public void orderNothing() {
        followId = null;
        stayAt = null;
    }

    public void stopStaying() {
        stayAt = null;
    }

    /** Somebody needs him: the night at home (or "go home") is over. */
    public void stopGoingHome() {
        goHomeUntil = 0;
        if (isSleeping()) stopSleeping();
    }

    // ---- badly hurt --------------------------------------------------------------------------------

    /** On the ground, badly hurt. */
    public boolean down() {
        return downTicks > 0;
    }

    /**
     * The world can hurt him, but it can't take him away from you: a creeper in a cave you never saw used to be the end
     * of him for two days. Now he goes down, and gets up again, sooner if you help him. Only a player can kill him,
     * and the rules of the World That Left Behind are its own (see Crossing).
     */
    private boolean spared(DamageSource source) {
        return level() instanceof ServerLevel level && (level.dimension() == Level.OVERWORLD || dev.leftbehind.dream.LastFight.active())
                && (!(source.getEntity() instanceof Player) || dev.leftbehind.dream.LastFight.active())
                && !source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL);
    }

    @Override
    public void setHealth(float health) {
        if (health <= 0f && incoming != null && spared(incoming)) {
            super.setHealth(1f);
            goDown((ServerLevel) level(), incoming);
            return;
        }
        super.setHealth(health);
    }

    private void goDown(ServerLevel level, DamageSource source) {
        if (downTicks > 0) return;
        downTicks = 20 * (dev.leftbehind.dream.LastFight.active() ? 12 : 50);
        helpTicks = 0;
        setTarget(null);
        clearFire();
        getNavigation().stop();
        stopTalking();
        if (isSleeping()) stopSleeping();
        work.goals().abort();
        work.cancel();
        moves.reset();
        SteveMemory memory = memory();
        if (memory != null) {
            memory.addCounter("steve_downs", 1);
            memory.addSanity(-5f);
            if (memory.mood().inEpisode()) memory.setMood(Mood.NORMAL);
        }
        // Not where it happened, if that was fire, water, the void, or the inside of a wall.
        boolean bad = isInWater() || isInLava() || isInWall() || getY() < level.getMinY() + 1 || !level.getBlockState(blockPosition()).getFluidState().isEmpty();
        if (bad || source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) {
            BlockPos out = body.safeLand(level, 10);
            ServerPlayer near = nearestPlayer(level);
            if (out != null) snapTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5, getYRot(), 0f);
            else if (near != null) Arrival.put(level, this, near, 10, 22);
            setDeltaMovement(Vec3.ZERO);
        }
        for (Mob mob : level.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(24.0), m -> m.getTarget() == this)) mob.setTarget(null);
        SteveVoice.interrupt(this);
        SteveVoice.shout(this, random, "I'm hurt! I need help!", "Help! I can't get up!");
        dev.leftbehind.LeftBehind.LOGGER.info("Steve is down at {} ({})", blockPosition().toShortString(), source.getMsgId());
    }

    /** It's over (the last fight): he's on his feet again, whatever state he was in. */
    public void backUp() {
        if (downTicks > 0 && level() instanceof ServerLevel level) getUp(level, SteveMemory.get(level.getServer()), null);
    }

    private void downTick(ServerLevel level, SteveMemory memory) {
        downTicks--;
        setState(STATE_HURT);
        if (getHealth() < 4f && tickCount % 40 == 0) super.setHealth(getHealth() + 1f);
        ServerPlayer near = nearestPlayer(level);
        boolean helped = near != null && near.distanceToSqr(this) < 3.2 * 3.2 && !memory.anger(near.getUUID()).atLeast(AngerStage.RESENTMENT);
        if (helped) {
            helpTicks++;
            getLookControl().setLookAt(near, 20f, 20f);
            if (helpTicks % 10 == 0) Fx.burst(this, ParticleTypes.HAPPY_VILLAGER, 2);
            if (helpTicks == 20) Reactions.tell(this, "down_helped", 5, "You came.", "It's you. Good. It's you.");
        }
        if (helpTicks >= 80) getUp(level, memory, near);
        else if (downTicks <= 0) getUp(level, memory, null);
    }

    /** On his feet again: with your help, or on his own. */
    public void getUp(ServerLevel level, SteveMemory memory, @Nullable ServerPlayer helper) {
        downTicks = 0;
        setState(STATE_NORMAL);
        super.setHealth(helper != null ? 24f : 14f);
        if (helper != null) {
            memory.relationship(helper.getUUID()).addTrust(6f);
            memory.addSanity(6f);
            Fx.burst(this, ParticleTypes.HEART, 5);
            SteveVoice.steve(this, random, "Okay. I'm up. Thank you. I thought that was it.", "You came back for me. Nobody ever comes back for me.",
                    "I'm alright. You didn't have to do that. ...I'm glad you did.");
            Journal.unlock(level.getServer(), "note_down");
            dev.leftbehind.LeftBehind.LOGGER.info("Steve is up again, helped by {}", helper.getName().getString());
        } else {
            SteveVoice.steve(this, random, "I'm up. I'm okay. That was too close.", "Still here. Ow. Still here.");
            dev.leftbehind.LeftBehind.LOGGER.info("Steve is up again on his own");
            // After something like that he doesn't want to be on his own.
            ServerPlayer near = nearestPlayer(level);
            if (near != null && !near.isSpectator() && near.distanceToSqr(this) > 12 * 12 && !memory.anger(near.getUUID()).atLeast(AngerStage.RESENTMENT)
                    && !dev.leftbehind.dream.Aftermath.withdrawn()) seek(near);
        }
        memory.setDirty();
    }

    // ---- lifecycle --------------------------------------------------------

    @Override
    public void tick() {
        // There is only one Original Steve. An older copy that wakes up in an unloaded chunk fades away, before
        // anything can happen to it (it must not burn or drown and count as him).
        if (level() instanceof ServerLevel) {
            SteveMemory early = memory();
            if (early != null && early.steveId != null && !early.steveId.equals(getUUID())) {
                discard();
                return;
            }
        }
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        SteveMemory memory = memory();
        if (imitateCooldown > 0) imitateCooldown--;
        if (provokeCooldown > 0) provokeCooldown--;
        if (idleLineCooldown > 0) idleLineCooldown--;
        if (talkTicks > 0) talkTicks--;
        if (memory == null) return;
        if (tickCount % 20 == 0 && !memory.mood().inEpisode()) memory.addCounter("steve_age", 20);
        dev.leftbehind.face.Expression.tick(this, memory);
        // A copy of what he carries goes into the world's memory, so it can't be lost with him.
        if (tickCount % 200 == 0 && isAlive()) {
            memory.belongings = work.snapshot();
            memory.setDirty();
        }
        if (debugPose >= 0) {
            setState(debugPose);
            getNavigation().stop();
            return;
        }
        if (downTicks > 0) {
            downTick(level, memory);
            return;
        }
        boolean episode = memory.mood().inEpisode();
        if (isSleeping()) {
            // He gets up when you do.
            boolean anyoneAsleep = false;
            for (ServerPlayer p : level.players()) if (p.isSleeping() && p.distanceToSqr(this) < 32 * 32) anyoneAsleep = true;
            if (anyoneAsleep || level.isDarkOutside() && (homeNight || tickCount % 20 != 0)) {
                wakeTicks = 0;
            } else if (++wakeTicks > 30) {
                stopSleeping();
                wakeTicks = 0;
                // "Come to my house" was for the night: the morning ends it.
                goHomeUntil = 0;
                Reactions.remark(this, "woke", 600, "Morning. I slept. I actually slept.", "I dreamed about a house. It had a red door.");
            }
        } else {
            boat.tick(level, memory);
            body.tick(level, memory);
        }
        if (!episode) {
            dev.leftbehind.story.Glances.tick(level, this, memory);
            if (getState() != STATE_NORMAL && !Scenes.sleepwalking() && !(getState() == STATE_SIT && (dev.leftbehind.dream.Aftermath.sitting() || dev.leftbehind.dream.FalseHome.steveSitting()
                    || dev.leftbehind.dream.Endings.steveSitting() || work.chores().together().sitting()))) {
                setState(STATE_NORMAL);
            }
            if (isSprinting()) setSprinting(false);
            if (idleLineCooldown == 0 && !Scenes.busy() && !dev.leftbehind.dream.Aftermath.withdrawn() && !work.chores().together().hiding()) {
                idleLineCooldown = 2400 + random.nextInt(2400);
                Reactions.idleThought(this, memory, level);
            }
            // You're leaving: whatever he was doing for himself can wait. He comes with you instead of being left behind.
            if (tickCount % 20 == 0 && work.busy()) work.comeAlong(level, memory);
            // He keeps half an eye on anything that goes for someone he trusts.
            if (tickCount % 20 == 0 && getTarget() == null && tickCount >= noFightUntil) lookForThreats(level, memory);
            if (getTarget() != null && (!getTarget().isAlive() || getTarget().distanceToSqr(this) > 24 * 24)) setTarget(null);
            if (getTarget() != null && tickCount % 20 == 0 && outOfReach(getTarget())) setTarget(null);
            // In a fight he holds his sword, not his pickaxe.
            if (getTarget() != null && tickCount % 10 == 0) {
                ItemStack weapon = work.bestWeapon();
                if (!weapon.isEmpty() && !ItemStack.isSameItem(weapon, getMainHandItem())) setItemSlot(EquipmentSlot.MAINHAND, weapon);
            }
        }
    }

    /**
     * Your fights are his fights: whatever goes for you, and whatever you go for. He doesn't need to know you well to
     * step in, only not to be angry with you, and to be in a state to fight.
     */
    private void lookForThreats(ServerLevel level, SteveMemory memory) {
        boolean armed = !work.bestWeapon().isEmpty();
        if (getHealth() < getMaxHealth() * (armed ? 0.3f : 0.6f)) return;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.distanceToSqr(this) > 20 * 20 || memory.anger(player.getUUID()).atLeast(AngerStage.RESENTMENT)) continue;
            LivingEntity yours = player.getLastHurtMob();
            Mob best = yours instanceof Mob mob && fightable(mob) && player.tickCount - player.getLastHurtMobTimestamp() < 100
                    && mob.distanceToSqr(this) < 18 * 18 ? mob : null;
            double close = Double.MAX_VALUE;
            for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(12.0), m -> m.getTarget() == player && fightable(m))) {
                double d = mob.distanceToSqr(player);
                if (d < close) {
                    close = d;
                    best = mob;
                }
            }
            if (best == null) continue;
            setTarget(best);
            Reactions.warn(this, "defend", 300, "Leave them alone!", "Not this one.", "Behind you!");
            return;
        }
    }

    /** Where he last got anywhere in this fight, how many seconds ago that was, and until when he leaves fights alone. */
    private Vec3 foughtFrom = Vec3.ZERO;
    private int foughtFor;
    private int noFightUntil;

    /**
     * A fight he can't get to: it's outside and he's shut in, or it's across a gap. He doesn't stand there wanting it, he
     * does something else. And a creeper that only stood in his way is no business of his once it's gone.
     */
    private boolean outOfReach(LivingEntity target) {
        if (target instanceof net.minecraft.world.entity.monster.Creeper && target.distanceToSqr(this) > 7 * 7) return true;
        if (target.distanceToSqr(this) < 3.5 * 3.5 || position().subtract(foughtFrom).horizontalDistanceSqr() > 2 * 2) {
            foughtFrom = position();
            foughtFor = 0;
            return false;
        }
        if (++foughtFor < 8) return false;
        foughtFor = 0;
        noFightUntil = tickCount + 200;
        return true;
    }

    /** Not creepers (he runs from those), not endermen, and not him. */
    private static boolean fightable(Mob mob) {
        return mob.isAlive() && (mob instanceof Enemy || mob.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER) && !(mob instanceof net.minecraft.world.entity.monster.Creeper)
                && !(mob instanceof net.minecraft.world.entity.monster.Enderman) && !(mob instanceof Herobrine);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        // Down is down: nothing keeps hitting him. (A player can. That's on them.)
        if (downTicks > 0 && spared(source)) return false;
        boolean hurt;
        incoming = source;
        try {
            hurt = super.hurtServer(level, source, damage);
        } finally {
            incoming = null;
        }
        if (downTicks > 0) return hurt;
        if (hurt && isSleeping()) stopSleeping();
        if (hurt && isAlive() && !(source.getEntity() instanceof Player)) body.hurtBy(source);
        // A monster went for him: he fights back, if he has something to fight with (creepers he runs from).
        if (hurt && isAlive() && source.getEntity() instanceof Mob mob && mob instanceof Enemy
                && !(mob instanceof net.minecraft.world.entity.monster.Creeper) && getTarget() == null && !inEpisode()
                && (!work.bestWeapon().isEmpty() || getHealth() > getMaxHealth() * 0.5f)) {
            setTarget(mob);
        }
        if (!hurt || !isAlive() || !(source.getEntity() instanceof ServerPlayer player)) return hurt;
        SteveMemory memory = memory();
        if (memory == null) return hurt;
        Relationship r = memory.relationship(player.getUUID());
        Mood mood = memory.mood();
        if (mood == Mood.RAMPAGE) {
            return hurt; // He isn't here. He won't remember it, and it won't count against you.
        }
        if (mood.inEpisode()) {
            r.addTrust(-12f);
            memory.addSanity(-4f);
            say("No, no, no, no", "Not you too!", "Please!");
            beginFlee(level, memory, 300);
            return hurt;
        }
        AngerStage before = r.stage();
        r.timesHurt++;
        r.addAnger(12f);
        r.addTrust(-8f);
        AngerStage after = r.stage();
        if (after != before) {
            SteveVoice.steve(this, switch (after) {
                case RESENTMENT -> "Why would you do that?";
                case PROVOCATION -> "I'll remember this. I remember everything.";
                case RETALIATION -> "You think this is your world?";
                case TERRITORIAL -> "This was my house first.";
                case ESCALATION -> "Fine.";
                default -> "...";
            });
            if (after.atLeast(AngerStage.RESENTMENT)) Journal.unlock(level.getServer(), "note_anger");
            if (after.atLeast(AngerStage.RETALIATION)) Progress.grant(player, "angry");
        } else if (r.trust >= 50f && r.anger < 20f && dev.leftbehind.story.WitBook.say(this, "hit_me", dev.leftbehind.story.Manners.Why.NEED, 1200)) {
            return hurt;
        } else if (random.nextInt(3) == 0) {
            say("Stop.", "Hey!", "That hurt.", "...again?");
        }
        // Push him far enough and he hits back.
        if (after.atLeast(AngerStage.RETALIATION) && player.distanceToSqr(this) < 3.5 * 3.5 && !player.isCreative()) {
            swingArm();
            player.hurtServer(level, damageSources().mobAttack(this), 3f);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) work.dropAll(level);
        SteveMemory memory = memory();
        if (memory != null) memory.belongings = new java.util.ArrayList<>();
        if (memory != null && level() instanceof ServerLevel level) {
            memory.steveDead = true;
            memory.setMood(Mood.NORMAL);
            memory.setDirty();
            SteveVoice.steve(this, "...not again.");
            StoryDirector.onSteveDeath(level, this, source);
        }
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(level() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        SteveMemory memory = memory();
        if (memory == null) return InteractionResult.PASS;
        if (downTicks > 0) {
            // A hand up. Something to eat is even better.
            ItemStack held = player.getItemInHand(hand);
            if (held.has(net.minecraft.core.component.DataComponents.FOOD)) {
                if (!player.getAbilities().instabuild) held.shrink(1);
                helpTicks = 80;
            } else {
                helpTicks += 25;
            }
            return InteractionResult.SUCCESS_SERVER;
        }
        Relationship r = memory.relationship(player.getUUID());
        Mood mood = memory.mood();
        if (mood == Mood.RAMPAGE) {
            Reactions.tell(this, "rampage_touch", 5, "...", "It was right here. It was RIGHT HERE.", "Who put this here? Who put YOU here?");
            return InteractionResult.SUCCESS_SERVER;
        }
        if (mood == Mood.FLEEING || mood == Mood.TRAUMA) {
            if (r.trust >= 60f) {
                Reactions.tell(this, "trauma_touch", 4, "Don't go.", "Is it you? Is it really you?", "Just... stay. Don't say anything.");
                comfortTicks += 60;
            } else {
                say("Don't touch me!", "Get back!");
                beginFlee(level, memory, 200);
            }
            return InteractionResult.SUCCESS_SERVER;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (!stack.isEmpty() && !player.isShiftKeyDown() && Reactions.item(this, serverPlayer, memory, r, stack)) {
            return InteractionResult.SUCCESS_SERVER;
        }
        dev.leftbehind.talk.Talk.interact(this, serverPlayer);
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("imitate_cooldown", imitateCooldown);
        work.save(output);
        output.putInt("provoke_cooldown", provokeCooldown);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        imitateCooldown = input.getIntOr("imitate_cooldown", 600);
        work.load(input);
        provokeCooldown = input.getIntOr("provoke_cooldown", 1200);
    }

    public SteveWork work() {
        return work;
    }

    public void swingArm() {
        swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    @Nullable ServerPlayer nearestPlayer(ServerLevel level) {
        ServerPlayer best = null;
        double bestDist = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            double d = p.distanceToSqr(this);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    // ---- episodes ---------------------------------------------------------

    /** He runs. Not to hide: to be far enough away that nobody gets hurt. */
    public void beginFlee(ServerLevel level, SteveMemory memory, int ticks) {
        memory.setMood(Mood.FLEEING);
        memory.setCounter("flee_until", level.getGameTime() + ticks);
        action = -1;
        comfortTicks = 0;
        stopTalking();
        setTarget(null);
        getNavigation().stop();
    }

    private void beginTrauma(SteveMemory memory) {
        memory.setMood(Mood.TRAUMA);
        traumaSpot = blockPosition();
        double angle = random.nextDouble() * Math.PI * 2;
        apparition = position().add(Math.cos(angle) * 9, 1.0, Math.sin(angle) * 9);
        action = -1;
        actionTicks = 0;
        buildIndex = 0;
        setSprinting(false);
        getNavigation().stop();
    }

    /** The episode is over. He walks back as if he had only gone for a walk. */
    public void beginReturn(ServerLevel level, SteveMemory memory) {
        boolean rampaged = memory.mood() == Mood.RAMPAGE;
        memory.setMood(Mood.RETURNING);
        memory.setCounter("return_until", level.getGameTime() + 1200);
        setState(STATE_NORMAL);
        setSprinting(false);
        action = -1;
        // The morning-after consequence: he left his axe at the place he doesn't remember visiting.
        ItemStack axe = getMainHandItem();
        if (rampaged && !axe.isEmpty() && !memory.nightLog.isEmpty()) {
            spawnAtLocation(level, axe.copy());
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
    }

    private void finishEpisode(ServerLevel level, SteveMemory memory, boolean comforted) {
        memory.setMood(Mood.NORMAL);
        setState(STATE_NORMAL);
        setSprinting(false);
        action = -1;
        comfortTicks = 0;
        if (comforted) {
            say("...thank you for staying. Nobody ever stayed.", "You didn't leave. Why didn't you leave?");
            memory.addSanity(18f);
            Journal.unlock(level.getServer(), "mem_stay");
            Fx.memoryDust(this, 24);
        } else if (memory.nightLog.isEmpty()) {
            say("Morning.", "I had a bad dream. I think.", "Sorry. I went for a walk. Did I miss anything?");
        } else {
            say("Good morning! ...why are you looking at me like that?",
                    "Morning. Did something happen last night?", "Hey. Sleep okay? I slept great.");
            Journal.unlock(level.getServer(), "mem_morning");
            Progress.grantAll(level.getServer(), "morning");
            dev.leftbehind.story.StoryLog.beat(level.getServer(), null, "morning_after");
        }
    }

    private void episodeTick(ServerLevel level, SteveMemory memory) {
        long time = level.getGameTime();
        switch (memory.mood()) {
            case FLEEING -> fleeTick(level, memory, time);
            case TRAUMA -> traumaTick(level, memory, time);
            case RAMPAGE -> rampageTick(level, memory, time);
            case RETURNING -> returnTick(level, memory, time);
            default -> { }
        }
    }

    private void fleeTick(ServerLevel level, SteveMemory memory, long time) {
        setState(STATE_PANIC);
        setSprinting(true);
        ServerPlayer nearest = nearestPlayer(level);
        double dist = nearest == null ? 999.0 : nearest.distanceTo(this);
        if (dist >= FLEE_DISTANCE || time >= memory.counter("flee_until")) {
            beginTrauma(memory);
            return;
        }
        if (getNavigation().isDone() || tickCount % 30 == 0) {
            Vec3 from = nearest != null ? nearest.position() : position();
            Vec3 to = LandRandomPos.getPosAway(this, 20, 7, from);
            if (to == null) to = DefaultRandomPos.getPosAway(this, 16, 7, from);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 1.2);
        }
        if (tickCount % 50 == 0) Fx.sound(this, ModSounds.PANIC_BREATH, SoundSource.NEUTRAL, 1.0f, 1.1f);
        if (tickCount % 6 == 0) Fx.tears(this);
    }

    private static final int ACT_COWER = 0;
    private static final int ACT_PACE = 1;
    private static final int ACT_STARE = 2;
    private static final int ACT_LASH = 3;
    private static final int ACT_BUILD = 4;

    private void traumaTick(ServerLevel level, SteveMemory memory, long time) {
        if (traumaSpot == null || apparition == null) beginTrauma(memory);
        setSprinting(false);
        if (--actionTicks <= 0) chooseAction(level);
        switch (action) {
            case ACT_COWER -> {
                setState(STATE_COWER);
                getNavigation().stop();
                if (tickCount % 70 == 0) Fx.sound(this, ModSounds.PANIC_BREATH, SoundSource.NEUTRAL, 0.9f, 0.95f + random.nextFloat() * 0.15f);
                if (tickCount % 8 == 0) Fx.tears(this);
                if (tickCount % 160 == 0) {
                    say("It's not real. It's not real. It's not real.", "I didn't break it. I didn't. I didn't.",
                            "Please. I stayed. I always stayed.", "Don't reset. Don't reset. Don't...", "I can't find the door. There was a door.");
                }
            }
            case ACT_PACE -> {
                setState(STATE_NORMAL);
                if (getNavigation().isDone() && traumaSpot != null) {
                    BlockPos to = traumaSpot.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
                    getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.75);
                }
                if (tickCount % 90 == 0) Fx.sound(this, ModSounds.MUTTER, SoundSource.NEUTRAL, 0.9f, 0.9f + random.nextFloat() * 0.2f);
                if (tickCount % 170 == 0) {
                    say("Count the blocks. One. Two. One. Two.", "The house was here. It was right here.",
                            "Where did they go? They were all right here.", "Somebody moved the sun again.");
                }
            }
            case ACT_STARE -> {
                setState(STATE_STARE);
                getNavigation().stop();
                if (apparition != null) {
                    getLookControl().setLookAt(apparition.x, apparition.y + 0.6, apparition.z, 30f, 30f);
                    if (tickCount % 6 == 0) {
                        // What he is looking at. There is nothing there. There is nearly nothing there.
                        Fx.particles(level, ParticleTypes.SMOKE, apparition, 3, 0.12, 0.002);
                        Fx.particles(level, ParticleTypes.SMOKE, apparition.add(0, 0.7, 0), 2, 0.1, 0.002);
                    }
                }
                if (tickCount % 150 == 0) {
                    say("He's standing right there. Can't you see him?", "Stop looking at me.", "I know what you want. You can't have this one.");
                }
            }
            case ACT_LASH -> {
                setState(STATE_NORMAL);
                if (apparition != null) {
                    getLookControl().setLookAt(apparition.x, apparition.y, apparition.z, 30f, 30f);
                    if (distanceToSqr(apparition) > 3 * 3 && getNavigation().isDone()) {
                        getNavigation().moveTo(apparition.x, apparition.y - 1, apparition.z, 1.1);
                    }
                }
                if (tickCount % 11 == 0) {
                    swingArm();
                    Vec3 front = getEyePosition().add(getViewVector(1f).scale(1.6));
                    Fx.particles(level, ParticleTypes.CRIT, front, 5, 0.25, 0.1);
                    level.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.NEUTRAL, 0.6f, 0.8f);
                }
                if (tickCount % 120 == 0) say("GET OUT!", "You're not me! You're NOT me!", "I won't do it again! I WON'T!");
            }
            case ACT_BUILD -> {
                setState(STATE_NORMAL);
                getNavigation().stop();
                if (tickCount % 14 == 0 && traumaSpot != null) {
                    // A wall on three sides. The side facing whoever is watching stays open: he never finishes it.
                    int[][] ring = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
                    if (buildIndex < ring.length) {
                        int[] offset = ring[buildIndex];
                        BlockPos pos = blockPosition().offset(offset[0], 0, offset[1]);
                        buildIndex++;
                        ServerPlayer watcher = nearestPlayer(level);
                        boolean facesWatcher = false;
                        if (watcher != null) {
                            Vec3 toWatcher = watcher.position().subtract(position());
                            facesWatcher = toWatcher.x * offset[0] + toWatcher.z * offset[1] > 0.25 * toWatcher.horizontalDistance();
                        }
                        BlockState at = level.getBlockState(pos);
                        if (!facesWatcher && canGrief(level) && at.canBeReplaced() && at.getFluidState().isEmpty()
                                && level.getBlockState(pos.below()).isSolid()) {
                            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 3);
                            level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.8f, 0.8f);
                            getLookControl().setLookAt(Vec3.atCenterOf(pos));
                            swingArm();
                        }
                    } else {
                        Journal.unlock(level.getServer(), "mem_shelter");
                        actionTicks = 0;
                    }
                }
                if (tickCount % 140 == 0) say("Walls. Need walls before dark.", "Dirt is fine. Dirt is enough. Just until morning.");
            }
            default -> { }
        }

        if (tickCount % 10 == 0) noticePlayers(level, memory, time);

        // After enough of these, staying away isn't enough any more. He goes back to the place that matters.
        long since = time - memory.counter("episode_start");
        if (level.isDarkOutside() && since > 1200 && (memory.breaches >= 3 || memory.sanity < 30f) && canGrief(level) && comfortTicks == 0) {
            memory.setMood(Mood.RAMPAGE);
            smashTarget = null;
            stuckTicks = 0;
            Fx.sound(this, ModSounds.BREACH, SoundSource.NEUTRAL, 1.2f, 0.7f);
            SteveVoice.steve(this, "It was MY house.");
        }
    }

    private void chooseAction(ServerLevel level) {
        int previous = action;
        int roll = random.nextInt(100);
        if (roll < 34) action = ACT_COWER;
        else if (roll < 56) action = ACT_PACE;
        else if (roll < 74) action = ACT_STARE;
        else if (roll < 88) action = ACT_LASH;
        else action = buildIndex == 0 ? ACT_BUILD : ACT_COWER;
        if (previous == -1) action = ACT_COWER;
        actionTicks = action == ACT_LASH ? 80 + random.nextInt(60) : 140 + random.nextInt(140);
        if (action == ACT_BUILD) actionTicks = 200;
    }

    private void noticePlayers(ServerLevel level, SteveMemory memory, long time) {
        ServerPlayer nearest = nearestPlayer(level);
        if (nearest == null) return;
        double dist = nearest.distanceTo(this);
        if (dist > WITNESS_DISTANCE || !nearest.hasLineOfSight(this)) {
            if (comfortTicks > 0) comfortTicks = Math.max(0, comfortTicks - 5);
            return;
        }
        // Someone has followed him out here and is watching.
        if (memory.setFlag("trauma_seen")) Journal.unlock(level.getServer(), "note_trauma");
        Progress.grant(nearest, "witness");
        if (dist > NOTICE_DISTANCE) return;
        float trust = memory.trust(nearest.getUUID());
        if (trust >= 60f && !nearest.isSprinting()) {
            if (comfortTicks == 0) say("...you came after me.", "You shouldn't be here. ...don't go.");
            comfortTicks += 10;
            action = ACT_COWER;
            actionTicks = Math.max(actionTicks, 40);
            getLookControl().setLookAt(nearest, 20f, 20f);
            if (comfortTicks % 100 == 0) {
                Fx.memoryDust(this, 6);
                say("It's quieter when you're here.", "I can hear the grass again.", "Is the sun still there? Good. Good.");
            }
            if (comfortTicks >= 400) {
                memory.relationship(nearest.getUUID()).addTrust(10f);
                Progress.grant(nearest, "stay");
                finishEpisode(level, memory, true);
            }
        } else if (memory.cooldown("stay_back", time, 100)) {
            say("Stay back!", "Don't come closer! I don't know what I'll do!", "Go away! Please!");
            beginFlee(level, memory, 160);
        }
    }

    private void rampageTick(ServerLevel level, SteveMemory memory, long time) {
        setState(STATE_RAMPAGE);
        ServerPlayer trusted = StoryDirector.mostTrusted(level, memory);
        if (trusted == null) return;
        BlockPos home = StoryDirector.homeOf(trusted, level);
        BlockPos center = home != null ? home : trusted.blockPosition();
        double distSqr = blockPosition().distSqr(center);
        if (distSqr > 14 * 14) {
            setSprinting(true);
            if (getNavigation().isDone() || tickCount % 40 == 0) {
                Vec3 goal = Vec3.atBottomCenterOf(center);
                Vec3 step = distSqr > 30 * 30 ? DefaultRandomPos.getPosTowards(this, 20, 7, goal, Math.PI / 2) : goal;
                if (step != null) getNavigation().moveTo(step.x, step.y, step.z, 1.15);
            }
            // If the ground won't let him through, the memory carries him. Only when nobody is close enough to see it.
            if (tickCount % 20 == 0) {
                if (lastRampagePos != null && lastRampagePos.distanceToSqr(position()) < 1.0) stuckTicks += 20;
                else stuckTicks = 0;
                lastRampagePos = position();
                ServerPlayer nearest = nearestPlayer(level);
                if (stuckTicks >= 200 && (nearest == null || nearest.distanceToSqr(this) > 32 * 32)) {
                    StoryDirector.moveNear(level, this, center, 10, 14);
                    stuckTicks = 0;
                }
            }
            return;
        }
        setSprinting(false);
        // Anyone who gets in the way is just another thing in the house.
        if (tickCount % 20 == 0) {
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(this) < 2.6 * 2.6 && !player.isCreative() && !player.isSpectator()) {
                    swingArm();
                    player.hurtServer(level, damageSources().mobAttack(this), 4f);
                    Reactions.tell(this, "rampage_hit", 8, "Get out of my house.", "You're not supposed to be here.", "...");
                }
            }
        }
        if (smashTarget == null) {
            if (tickCount % 40 == 0) {
                smashTarget = StoryDirector.findSmashable(level, center, random);
                if (smashTarget == null && random.nextInt(3) == 0) {
                    level.playSound(null, blockPosition(), SoundEvents.WOOD_STEP, SoundSource.HOSTILE, 0.8f, 0.8f);
                    if (getNavigation().isDone()) {
                        BlockPos to = center.offset(random.nextInt(13) - 6, 0, random.nextInt(13) - 6);
                        getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.9);
                    }
                }
            }
            return;
        }
        Vec3 target = Vec3.atCenterOf(smashTarget);
        getLookControl().setLookAt(target);
        if (distanceToSqr(target) > 3.2 * 3.2 || !Reach.touches(level, this, smashTarget, Reach.ARM)) {
            if (getNavigation().isDone() || tickCount % 20 == 0) getNavigation().moveTo(target.x, target.y, target.z, 1.0);
            if (++stuckTicks > 160) {
                smashTarget = null;
                stuckTicks = 0;
            }
            return;
        }
        stuckTicks = 0;
        if (tickCount % 12 == 0) swingArm();
        if (tickCount % 36 == 0) {
            String what = StoryDirector.describeSmash(level.getBlockState(smashTarget));
            if (what != null) {
                level.destroyBlock(smashTarget, false, this);
                memory.nightLog.add(what + " at " + smashTarget.getX() + " " + smashTarget.getY() + " " + smashTarget.getZ());
                memory.setDirty();
                if (random.nextInt(3) == 0) say("Not mine. Not mine. Not mine.", "They changed it. They always change it.", "Where's MY door?");
            }
            smashTarget = null;
        }
    }

    private void returnTick(ServerLevel level, SteveMemory memory, long time) {
        setState(STATE_NORMAL);
        ServerPlayer trusted = StoryDirector.mostTrusted(level, memory);
        if (trusted == null || trusted.distanceToSqr(this) < 8 * 8 || time >= memory.counter("return_until")) {
            if (trusted != null && trusted.distanceToSqr(this) > 48 * 48 && !trusted.hasLineOfSight(this)) {
                StoryDirector.moveNear(level, this, trusted.blockPosition(), 14, 22);
            }
            finishEpisode(level, memory, false);
            return;
        }
        if (getNavigation().isDone() || tickCount % 40 == 0) {
            Vec3 goal = trusted.position();
            Vec3 step = trusted.distanceToSqr(this) > 30 * 30 ? DefaultRandomPos.getPosTowards(this, 20, 7, goal, Math.PI / 2) : goal;
            if (step != null) getNavigation().moveTo(step.x, step.y, step.z, 0.95);
        }
    }

    // ---- goals --------------------------------------------------------------

    /** Badly hurt: he stays where he is. */
    class DownGoal extends Goal {
        DownGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return downTicks > 0;
        }

        @Override
        public void start() {
            getNavigation().stop();
        }

        @Override
        public void stop() {
            setState(STATE_NORMAL);
        }
    }

    /** Getting himself out of trouble: the current, the dark water, fire, lava, a creeper. Before anything else. */
    class BodyGoal extends Goal {
        BodyGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return body.danger() != null && !isSleeping() && downTicks <= 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            getNavigation().stop();
            // Shut in under water, what he has already dug stays dug.
            if (!isInWater() || !moves.underWay()) moves.reset();
        }

        @Override
        public void tick() {
            if (level() instanceof ServerLevel level) body.steer(level);
        }

        @Override
        public void stop() {
            setSprinting(false);
        }
    }

    /** Everything he does while the memory has him. */
    class EpisodeGoal extends Goal {
        EpisodeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return inEpisode();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            setTarget(null);
        }

        @Override
        public void tick() {
            SteveMemory memory = memory();
            if (memory != null && level() instanceof ServerLevel level) episodeTick(level, memory);
        }

        @Override
        public void stop() {
            setState(STATE_NORMAL);
            setSprinting(false);
            getNavigation().stop();
        }
    }

    /** While a scene has him (the hill, the sleepwalk), the scene moves him. */
    class SceneGoal extends Goal {
        SceneGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return Scenes.busy() && !inEpisode();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            setTarget(null);
        }

        @Override
        public void tick() {
            if (level() instanceof ServerLevel level) Scenes.steveTick(level, OriginalSteve.this);
        }

        @Override
        public void stop() {
            if (!inEpisode()) setState(STATE_NORMAL);
        }
    }

    /** Stands still and looks at whoever he is talking to. */
    class TalkGoal extends Goal {
        private @Nullable Player partner;

        TalkGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (talkTicks <= 0 || talkingTo == null) return false;
            partner = level().getPlayerByUUID(talkingTo);
            return partner != null && partner.distanceToSqr(OriginalSteve.this) < 8 * 8 && !walkingOff(partner);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        /** You told him to follow and you're leaving: he comes along and keeps talking on the way. */
        private boolean walkingOff(Player partner) {
            return partner.getUUID().equals(followId) && partner.distanceToSqr(OriginalSteve.this) > 4 * 4;
        }

        @Override
        public void start() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            if (partner != null) getLookControl().setLookAt(partner, 30f, 30f);
        }

        @Override
        public void stop() {
            partner = null;
        }
    }

    /** "Stay here." He does, for a while. */
    class StayGoal extends Goal {
        StayGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return stayAt != null;
        }

        @Override
        public void tick() {
            if (stayAt == null) return;
            if (--stayTicks <= 0) {
                stayAt = null;
                return;
            }
            if (stayAt.distToCenterSqr(position()) > 3 * 3 && getNavigation().isDone()) {
                getNavigation().moveTo(stayAt.getX() + 0.5, stayAt.getY(), stayAt.getZ() + 0.5, 0.8);
            }
        }
    }

    /** "Go home": he goes to his own house for a while, day or night. False if he has none. */
    public boolean goHome(int ticks) {
        SteveMemory memory = memory();
        if (memory == null || !SteveHome.built(memory)) return false;
        followId = null;
        stayAt = null;
        goHomeUntil = level().getGameTime() + ticks;
        return true;
    }

    public boolean atHome() {
        return homeNight;
    }

    /** You went far off: he walks after you, the whole way, instead of appearing at your side. */
    public void seek(@Nullable ServerPlayer player) {
        seekId = player == null ? null : player.getUUID();
    }

    public boolean seeking() {
        return seekId != null;
    }

    /** Game time he last tried to walk after someone. */
    private long followTriedAt = -1000;

    /** Has he been trying to get to someone just now (and not standing still by choice)? */
    public boolean tryingToFollow() {
        return level().getGameTime() - followTriedAt < 60;
    }

    /**
     * Nights in his own house. When it gets dark and you're home too (near his house, or asleep), and nobody needs him,
     * he walks over, goes in, and sleeps in his bed if it's still there. In the morning he comes out again.
     */
    class HomeGoal extends Goal {
        private int ticks;
        private boolean slept;
        private @Nullable BlockPos bed;

        HomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        private boolean wanted() {
            SteveMemory memory = memory();
            if (memory == null || !(level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return false;
            if (!SteveHome.built(memory) || inEpisode() || Scenes.busy() || stayAt != null || followId != null || seekId != null || getTarget() != null) return false;
            if (work.goals().trip() != null || work.chores().build().building() || work.request() != null) return false;
            if (dev.leftbehind.dream.Aftermath.withdrawn()) return false;
            BlockPos center = SteveHome.center(memory);
            if (center == null || center.distSqr(blockPosition()) > 64 * 64) return false;
            if (level.getGameTime() < goHomeUntil) return true;
            if (level.isBrightOutside()) return false;
            // Only with you nearby for the night too: he doesn't leave you alone out there for his bed.
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator() && (p.blockPosition().distSqr(center) < 40 * 40 || p.isSleeping() && p.distanceToSqr(OriginalSteve.this) < 64 * 64)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canUse() {
            return tickCount % 20 == 0 && talkTicks <= 0 && wanted();
        }

        @Override
        public boolean canContinueToUse() {
            return wanted();
        }

        @Override
        public void start() {
            ticks = 0;
            slept = false;
            bed = null;
            homeNight = true;
            SteveMemory memory = memory();
            if (memory != null && level() instanceof ServerLevel level && !level.isBrightOutside()) {
                Reactions.tell(OriginalSteve.this, "home_night", 2400, "I'm going home for the night. I'm just over there.",
                        "Goodnight. I'll be in my house. Knock if you need me.", "I'll sleep at my place. It's close.");
            }
        }

        @Override
        public void tick() {
            SteveMemory memory = memory();
            if (memory == null || !(level() instanceof ServerLevel level)) return;
            ticks++;
            if (isSleeping()) {
                slept = true;
                return;
            }
            if (ticks % 40 == 1) bed = SteveHome.bed(level, memory);
            BlockPos center = SteveHome.center(memory);
            if (center == null) return;
            boolean in = SteveHome.inside(memory, position());
            BlockPos to = in && bed != null ? bed : center;
            if (ticks % 20 == 0 && (getNavigation().isDone() || !in)) {
                getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 0.9);
            }
            if (in && bed != null && !level.isBrightOutside() && distanceToSqr(Vec3.atCenterOf(bed)) < 2.6 * 2.6) {
                BlockState st = level.getBlockState(bed);
                if (st.is(net.minecraft.tags.BlockTags.BEDS) && !st.getValue(net.minecraft.world.level.block.BedBlock.OCCUPIED)) {
                    getNavigation().stop();
                    startSleeping(bed);
                }
            }
        }

        @Override
        public void stop() {
            homeNight = false;
            if (isSleeping()) stopSleeping();
            getNavigation().stop();
            if (slept && level() instanceof ServerLevel level && level.isBrightOutside()) {
                Reactions.remark(OriginalSteve.this, "home_morning", 6000, "Morning. I slept in my own bed. ...I have a bed.",
                        "I slept at home. In my house. It still sounds strange.");
            }
        }
    }

    /** Follows whoever asked him to, or else the player he trusts most, from a respectful distance. */
    class FollowPlayerGoal extends Goal {
        private @Nullable Player target;
        private boolean ordered;

        FollowPlayerGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        // Every tick. Otherwise Minecraft only ticks it every other tick, and for half of all Steves (it depends on the
        // entity id he gets when he comes back) the "every 20 ticks" below never lined up: he stood there forever.
        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public boolean canUse() {
            SteveMemory memory = memory();
            if (memory == null) return false;
            target = null;
            ordered = false;
            if (seekId != null) {
                Player player = level().getPlayerByUUID(seekId);
                if (player != null && !player.isSpectator() && player.level() == level()) {
                    target = player;
                    ordered = true;
                    if (distanceToSqr(target) > 8 * 8) return true;
                }
                seekId = null;
            }
            if (followId != null) {
                Player player = level().getPlayerByUUID(followId);
                if (player != null && !player.isSpectator() && player.distanceToSqr(OriginalSteve.this) < 48 * 48
                        && !memory.anger(followId).atLeast(AngerStage.RESENTMENT)) {
                    target = player;
                    ordered = true;
                    // Helping you with something, he may step away from your side to do it.
                    return distanceToSqr(target) > (work.busy() ? 14 * 14 : 5 * 5);
                }
            }
            Player best = null;
            float bestTrust = 5f;
            for (Player player : level().players()) {
                if (player.isSpectator() || player.distanceToSqr(OriginalSteve.this) > 56 * 56) continue;
                Relationship r = memory.relationships.get(player.getUUID());
                if (r == null || r.stage().atLeast(AngerStage.RESENTMENT)) continue;
                if (r.trust > bestTrust) {
                    bestTrust = r.trust;
                    best = player;
                }
            }
            target = best;
            if (target == null) return false;
            // Between two blocks of a house he's building he stays where he is, unless you're off somewhere.
            if (work.chores().build().onSite() && !(target instanceof ServerPlayer p && Company.doing(p) == Company.Doing.TRAVEL)) return false;
            // Closer when you're on the move or down in the dark; more room when you've settled somewhere.
            double room = target instanceof ServerPlayer p && (Company.doing(p) == Company.Doing.TRAVEL || Company.doing(p) == Company.Doing.MINE
                    || Company.underground(p)) ? 5 : 9;
            return distanceToSqr(target) > room * room;
        }

        /** How long there has been no way to walk to them. */
        private int noWay;
        /** Where he has been floating without getting anywhere, and since when. */
        private Vec3 floatsAt = Vec3.ZERO;
        private int floatsSince;

        @Override
        public boolean canContinueToUse() {
            return target != null && target.isAlive() && distanceToSqr(target) > (ordered ? 3 * 3 : 4 * 4) && !inEpisode();
        }

        @Override
        public void start() {
            // Coming up for air in a flooded hole doesn't make it a new hole: he goes on where he was.
            if (!isInWater() || level().getGameTime() - followTriedAt > 200) noWay = 0;
        }

        @Override
        public void tick() {
            if (target == null) return;
            if (!isInWater() || position().subtract(floatsAt).horizontalDistanceSqr() > 0.8 * 0.8) {
                floatsAt = position();
                floatsSince = tickCount;
            }
            followTriedAt = level().getGameTime();
            getLookControl().setLookAt(target, 10f, getMaxHeadXRot());
            boolean flying = target instanceof Player p && (p.getAbilities().flying || p.isFallFlying());
            // Far off (looking for you): too far to plan the whole way, so a stretch at a time, toward you.
            if (distanceToSqr(target) > 40 * 40) {
                if (tickCount % 20 == 0 && (getNavigation().isDone() || tickCount % 100 == 0) || tickCount % 5 == 0 && leadsAway(target)) {
                    Vec3 dir = target.position().subtract(position()).multiply(1, 0, 1).normalize();
                    int x = (int) Math.floor(getX() + dir.x * 24);
                    int z = (int) Math.floor(getZ() + dir.z * 24);
                    int y = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    getNavigation().moveTo(x + 0.5, y, z + 0.5, 1.35);
                }
                return;
            }
            if (seekId != null && distanceToSqr(target) < 8 * 8) seekId = null;
            if (tickCount % 20 == 0) {
                net.minecraft.world.level.pathfinder.Path path = getNavigation().createPath(target, 1);
                // Floating at the top of a flooded shaft it looks as if he could just walk off. He digs that block out first.
                boolean reachable = path != null && path.canReach() && !(isInWater() && (moves.underWay() || tickCount - floatsSince > 60));
                noWay = reachable || flying ? 0 : noWay + 20;
                if (!moves.active() || reachable) getNavigation().moveTo(path, pace(distanceToSqr(target)));
                if (reachable) moves.reset();
            }
            // No path: up a cliff, down a hole, across a gap, into the rock. He finds his own way, like you did.
            if (noWay >= 40 && distanceToSqr(target) < 28 * 28 && level() instanceof ServerLevel level && memory() != null) {
                if (!moves.toward(level, memory(), target.blockPosition())) noWay = 0;
            }
        }

        /** The way he's on ends further from them than where he is now: they turned round, or jumped somewhere else. */
        private boolean leadsAway(Player player) {
            BlockPos end = getNavigation().getTargetPos();
            if (end == null || getNavigation().isDone()) return false;
            double dx = end.getX() + 0.5 - player.getX();
            double dz = end.getZ() + 0.5 - player.getZ();
            double mx = getX() - player.getX();
            double mz = getZ() - player.getZ();
            return dx * dx + dz * dz > mx * mx + mz * mz;
        }

        /** He walks when you're close, jogs when you're ahead, and runs when he's losing you. */
        private double pace(double distSqr) {
            boolean fast = target != null && (target.isSprinting() || seekId != null);
            if (distSqr > 14 * 14) return fast ? 1.38 : 1.25;
            if (distSqr > 8 * 8) return fast ? 1.28 : 1.1;
            return fast ? 1.15 : 0.9;
        }

        @Override
        public void stop() {
            target = null;
            getNavigation().stop();
            // The water has him for a moment: what he has already dug stays dug.
            if (!isInWater() || !moves.underWay()) moves.reset();
        }
    }

    /** His part: gathering, crafting, mining, lighting the dark, bringing you what he finds. See {@link SteveWork}. */
    class WorkGoal extends Goal {
        WorkGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private boolean free() {
            return !inEpisode() && !Scenes.busy() && stayAt == null && seekId == null && talkTicks <= 0 && getTarget() == null
                    && (followId == null || work.request() != null || work.busy() || work.chores().build().forYou() || besideThem());
        }

        /** Told to follow you, and you've stopped to do something: he does it with you. */
        private boolean besideThem() {
            Player player = level().getPlayerByUUID(followId);
            return player instanceof ServerPlayer p && p.distanceToSqr(OriginalSteve.this) < 14 * 14 && Company.doing(p) != Company.Doing.TRAVEL;
        }

        @Override
        public boolean canUse() {
            SteveMemory memory = memory();
            return memory != null && level() instanceof ServerLevel level && free() && work.wantsToWork(level, memory);
        }

        @Override
        public boolean canContinueToUse() {
            return work.busy() && free();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            SteveMemory memory = memory();
            if (memory != null && level() instanceof ServerLevel level) work.tick(level, memory);
        }

        @Override
        public void stop() {
            // Interrupted (someone talks to him, a monster): he picks it up again afterwards.
            getNavigation().stop();
            ItemStack best = work.bestHeld();
            setItemSlot(EquipmentSlot.MAINHAND, best);
        }
    }

    /**
     * Anger made personal: goes to the player's home and does something that will upset them.
     * Provocation: takes a torch. Retaliation: breaks the door. Escalation: takes the bed.
     */
    class ProvokeGoal extends Goal {
        private @Nullable ServerPlayer victim;
        private @Nullable BlockPos home;
        private int ticks;

        ProvokeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (provokeCooldown > 0 || !(level() instanceof ServerLevel level) || !canGrief(level)) return false;
            SteveMemory memory = memory();
            if (memory == null) return false;
            provokeCooldown = 200;
            for (ServerPlayer player : level.players()) {
                Relationship r = memory.relationships.get(player.getUUID());
                if (r == null || !r.stage().atLeast(AngerStage.PROVOCATION)) continue;
                BlockPos bed = StoryDirector.homeOf(player, level);
                if (bed != null && bed.distSqr(blockPosition()) < 64 * 64) {
                    victim = player;
                    home = bed;
                    return true;
                }
            }
            return false;
        }

        @Override
        public void start() {
            ticks = 0;
            if (home != null) getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return home != null && victim != null && ticks < 600 && !inEpisode();
        }

        @Override
        public void tick() {
            ticks++;
            if (home == null || victim == null || !(level() instanceof ServerLevel level)) return;
            if (home.distToCenterSqr(position()) > 4 * 4) {
                if (getNavigation().isDone()) getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.0);
                return;
            }
            SteveMemory memory = memory();
            if (memory == null) return;
            AngerStage stage = memory.relationship(victim.getUUID()).stage();
            String act = StoryDirector.provoke(level, OriginalSteve.this, victim, home, stage);
            if (act != null) {
                swingArm();
                home = null;
            }
        }

        @Override
        public void stop() {
            victim = null;
            home = null;
            provokeCooldown = 2400 + random.nextInt(2400);
        }
    }

    /** Used by the melee goal: he only ever fights things that go for his friends. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target instanceof Player) return;
        if (target != null && target != getTarget()) {
            foughtFrom = position();
            foughtFor = 0;
        }
        super.setTarget(target);
    }
}
