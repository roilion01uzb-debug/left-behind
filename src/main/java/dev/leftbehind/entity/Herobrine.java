package dev.leftbehind.entity;

import dev.dread.Casting;
import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModDamage;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Freed;
import dev.leftbehind.story.HerobrineMind;
import dev.leftbehind.story.Dialogue;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Notice;
import dev.leftbehind.story.Progress;
import dev.leftbehind.story.Relics;
import dev.leftbehind.story.Sense;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import dev.leftbehind.story.StoryLog;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Herobrine. He was never added, so he could never be removed.
 * He watches Steve. If you make him notice you instead, he comes for you, and he does not stop.
 */
public class Herobrine extends PathfinderMob {
    /** GUIDE: part of a scene with Steve (see {@link dev.leftbehind.story.Scenes}), which moves him and decides when he goes. */
    public enum Mode { WATCH_STEVE, WATCH_PLAYER, HUNT, GUIDE }

    private static final EntityDataAccessor<Boolean> DATA_HUNTING = SynchedEntityData.defineId(Herobrine.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_MASKED = SynchedEntityData.defineId(Herobrine.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> DATA_FORM = SynchedEntityData.defineId(Herobrine.class, EntityDataSerializers.BYTE);

    private Mode mode = Mode.WATCH_STEVE;
    private @Nullable UUID targetId;
    private int lifetime = 900;
    private int contactTicks;
    private boolean breachDone;
    private int huntTicks;
    /** How long he stares at you before he comes. */
    private int stareTicks = 50;
    /** The hunt: where he last saw you, how long neither of you has seen the other, and whether he's lost you. */
    private @Nullable Vec3 lastSeen;
    private int unseen;
    private boolean searching;
    private int blinkCooldown;
    private int stuckTicks;
    private boolean whispered;
    private @Nullable Vec3 lastPos;
    private boolean stalk;
    private boolean glimpse;
    private int unseenTicks;
    private int lookedTicks;
    private int stalkSteps;

    /** The last fight: his commands are gone, and he fights like a player (see {@link Duel}). */
    private @Nullable Duel duel;

    public @Nullable Duel duel() {
        return duel;
    }

    public Duel startDuel(float health, Duel.Watcher watcher) {
        mode = Mode.GUIDE;
        lifetime = Integer.MAX_VALUE;
        this.entityData.set(DATA_HUNTING, false);
        setForm(Form.MORTAL);
        duel = new Duel(this, health, watcher);
        return duel;
    }

    /** The stare before a hunt: he stands there, and it's your eyes that matter, not your legs. */
    public boolean staring() {
        return mode == Mode.HUNT && huntTicks < stareTicks;
    }

    /** Somebody stronger than you got between you and him. */
    public void thrown(Vec3 away) {
        getNavigation().stop();
        taking = 0;
        blinkCooldown = 60;
        Dread.interrupt(this);
        setDeltaMovement(away.x * 1.5, 0.45, away.z * 1.5);
        markHurt();
        Fx.vanishPuff(this);
    }

    public Herobrine(EntityType<? extends Herobrine> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setSilent(true);
    }

    /** A boat doesn't pick this one up. */
    @Override
    protected boolean canRide(net.minecraft.world.entity.Entity vehicle) {
        return false;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.ATTACK_DAMAGE, 1.0)
                .add(Attributes.ATTACK_KNOCKBACK, 0.0)
                .add(Attributes.FOLLOW_RANGE, 96.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_HUNTING, false);
        builder.define(DATA_MASKED, false);
        builder.define(DATA_FORM, (byte) Form.GHOST.ordinal());
    }

    /** Set by hand (a scene, a fight, a test) instead of by how far the story is. */
    private @Nullable Form fixedForm;

    /** A ghost of himself, or all of him (see {@link Freed}). Only all of him has the command block. */
    public Form form() {
        return Form.of(this.entityData.get(DATA_FORM));
    }

    /** From now on he is this, whatever the story says. */
    public void setForm(Form form) {
        fixedForm = form;
        this.entityData.set(DATA_FORM, (byte) form.ordinal());
    }

    private void updateForm(ServerLevel level) {
        if (fixedForm == null) this.entityData.set(DATA_FORM, (byte) (Freed.real(level) ? Form.REAL : Form.GHOST).ordinal());
    }

    /** Wearing Steve's face: the eyes are not white. Only ever for a glimpse. */
    public boolean isMasked() {
        return this.entityData.get(DATA_MASKED);
    }

    public void setMasked(boolean masked) {
        this.entityData.set(DATA_MASKED, masked);
    }

    public boolean isHunting() {
        return this.entityData.get(DATA_HUNTING);
    }

    public Mode mode() {
        return mode;
    }

    public @Nullable UUID targetId() {
        return targetId;
    }

    public void watchPlayer(ServerPlayer player, int ticks) {
        watchPlayer(player, ticks, false);
    }

    /** Stalking: while you aren't looking, he comes closer. He is never where you last saw him. */
    public void watchPlayer(ServerPlayer player, int ticks, boolean stalk) {
        mode = Mode.WATCH_PLAYER;
        targetId = player.getUUID();
        lifetime = ticks;
        this.stalk = stalk;
        this.glimpse = false;
    }

    /** A glimpse: far off, still, gone the moment you look at him properly or walk towards him. */
    public void glimpse(ServerPlayer player, int ticks) {
        watchPlayer(player, ticks, false);
        this.glimpse = true;
    }

    public void watchSteve(int ticks) {
        mode = Mode.WATCH_STEVE;
        lifetime = ticks;
    }

    public void guide(int ticks) {
        mode = Mode.GUIDE;
        lifetime = ticks;
    }

    /** Only acting (see {@link dev.leftbehind.story.Show}): he stands where he is put, and nothing you do to him matters. */
    private boolean performing;

    public boolean performing() {
        return performing;
    }

    public void perform() {
        guide(Integer.MAX_VALUE);
        performing = true;
        setNoAi(true);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage);
        if (duel != null) {
            if (duel.beaten()) return false;
            boolean hurt = super.hurtServer(level, source, damage);
            if (hurt) duel.wasHurt(level, source);
            return hurt;
        }
        if (performing) return false;
        // You can't hurt him. You can only make him look at you.
        if (source.getEntity() instanceof ServerPlayer && mode == Mode.GUIDE) {
            vanish(level, false);
            return false;
        }
        if (source.getEntity() instanceof ServerPlayer player && mode != Mode.HUNT) {
            Fx.burst(this, net.minecraft.core.particles.ParticleTypes.SMOKE, 12);
            dev.leftbehind.story.Notice.raise(player, 40f, dev.leftbehind.story.Notice.Why.HIT);
            if (StoryDirector.huntAllowed(level)) startHunt(level, player);
            else vanish(level, true);
        }
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(level() instanceof ServerLevel) || !(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || mode == Mode.HUNT || gone() || performing) return InteractionResult.PASS;
        if (mode == Mode.GUIDE) {
            vanish(serverPlayer.level(), false);
            return InteractionResult.SUCCESS_SERVER;
        }
        // Close enough to touch. He lets you ask one thing.
        Dialogue.openHerobrine(this, serverPlayer);
        lifetime = Math.max(lifetime, tickCount + 400);
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive() || leaving) return;
        if (duel != null) {
            duel.tick(level);
            return;
        }
        if (tickCount % 10 == 1) updateForm(level);
        switch (mode) {
            case HUNT -> huntTick(level);
            case WATCH_PLAYER -> watchPlayerTick(level);
            case WATCH_STEVE -> watchSteveTick(level);
            case GUIDE -> {
                if (tickCount > lifetime) discard(); // no puff, no sound: he was just never there
            }
        }
        if (eyesWarned > 0 && --eyesWarned % 20 == 9 && targetId != null && level.getServer().getPlayerList().getPlayer(targetId) instanceof ServerPlayer p) {
            p.sendOverlayMessage(Component.literal("Don't look at his eyes.").withStyle(ChatFormatting.WHITE));
        }
    }

    // ---- watching ------------------------------------------------------------------

    private void watchSteveTick(ServerLevel level) {
        if (tickCount > lifetime) {
            vanish(level, false);
            return;
        }
        ServerPlayer watcher = tickCount % 5 == 0 ? senseTick(level) : null;
        if (gone() || mode != Mode.WATCH_STEVE) return;
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (watcher != null) {
            // Someone is staring at him. He looks back, and for a moment he forgets about Steve.
            if (tickCount % 5 == 0 && random.nextInt(24) == 0) Dread.animate(this, Dread.TILT);
            getLookControl().setLookAt(watcher, 30f, 30f);
            lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, watcher.getEyePosition());
            if (contactTicks > 0) contactTicks--;
            return;
        }
        if (steve == null || steve.inEpisode()) return;
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, steve.getEyePosition());
        // Eye contact: Steve sees him, and he is looking back.
        if (!breachDone && steve.distanceToSqr(this) < 64 * 64 && steve.hasLineOfSight(this)) {
            steve.getLookControl().setLookAt(this, 30f, 30f);
            steve.getNavigation().stop();
            steve.setState(OriginalSteve.STATE_STARE);
            contactTicks++;
            if (contactTicks == 1) {
                Fx.sound(steve, ModSounds.PRESENCE, SoundSource.HOSTILE, 1.2f, 1.0f);
                SteveVoice.steve(steve, steve.getRandom(), "...", "Wait.", "Who is that?");
            }
            if (contactTicks >= 80) {
                breachDone = true;
                StoryDirector.memoryBreach(level, steve, this);
                vanish(level, false);
            }
        } else if (contactTicks > 0) {
            contactTicks--;
        }
    }

    private void watchPlayerTick(ServerLevel level) {
        ServerPlayer target = targetId == null ? null : level.getServer().getPlayerList().getPlayer(targetId);
        if (tickCount > lifetime || target == null || target.level() != level) {
            vanish(level, true);
            return;
        }
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        if (warning > 0) {
            if (tickCount >= warning) vanish(level, false);
            return;
        }
        double dist = target.distanceTo(this);
        boolean looked = isLookedAtBy(target, dist);
        if (glimpse) {
            // You saw something. Look properly, or walk over, and there's nothing there.
            if (looked) lookedTicks++;
            if (lookedTicks > 12 || dist < 24) {
                if (isMasked()) dev.leftbehind.story.Haunt.afterOtherSteve(level, target, dist < 24);
                else dev.leftbehind.story.Stalker.afterGlimpse(level, target);
                discard();
            }
            return;
        }
        // On his way through you (see below).
        if (Dread.casting(this)) return;
        // He doesn't let you walk up to him.
        if (dist < 14 && !breachDone) {
            // A ghost has another way of leaving: the one that leads through you.
            if (form() == Form.GHOST && !isMasked() && random.nextInt(5) < 2 && SteveMemory.get(level.getServer()).act() >= 2 && hasLineOfSight(target) && Dread.hasClient(target)) {
                Dread.through(this, target, through -> vanish(level, true));
                return;
            }
            if (getsBehind(level, target, 2)) return;
            vanish(level, true);
            return;
        }
        // You look back at him, for long enough to be sure. Then he isn't there any more, and you know where he is.
        lookedBack = looked ? lookedBack + 1 : 0;
        if (lookedBack == 26 && getsBehind(level, target, 2)) return;
        if (stalk && !looked) {
            unseenTicks++;
            Vec3 view = target.getViewVector(1f);
            Vec3 toMe = position().subtract(target.position()).normalize();
            if (unseenTicks > 80 && view.dot(toMe) < 0.1 && dist > 22 && stalkSteps < 4) stalkCloser(level, target, dist);
        } else {
            unseenTicks = 0;
        }
        // You look at each other for a while, and his head goes a little to one side.
        if (looked && random.nextInt(140) == 0) Dread.animate(this, Dread.TILT);
        if (tickCount % 5 == 0) senseTick(level);
    }

    /** How long you have been looking back at him. */
    private int lookedBack;
    /** He only tries it once each time he comes. */
    private boolean behindDone;
    /** In a hunt: where he was before he went behind you, and where he goes back to. */
    private @Nullable Vec3 cameFrom;

    /**
     * Dread: he goes out of your sight, and then he is at your back. It does nothing to you, in a hunt either: afterwards he
     * is gone, or as far off as he was. The first time for certain, after that one time in so many, some minutes apart.
     */
    private boolean getsBehind(ServerLevel level, ServerPlayer target, int oneIn) {
        if (behindDone || isMasked() || performing || !Dread.hasClient(target) || Dread.casting(this)) return false;
        if (!target.onGround() || target.isPassenger() || target.isSleeping() || target.isInWater()) return false;
        behindDone = true;
        SteveMemory memory = SteveMemory.get(level.getServer());
        String me = target.getUUID().toString();
        if (memory.flag("behind_" + me) && random.nextInt(oneIn) != 0) return false;
        if (!memory.cooldown("behind_" + me, level.getGameTime(), 20 * 60 * 6)) return false;
        memory.setFlag("behind_" + me);
        getNavigation().stop();
        if (mode == Mode.HUNT) {
            cameFrom = position();
            Fx.stopSound(target, ModSounds.CHASE);
            Dread.behindYou(target, this, seen -> { });
        } else {
            lifetime = Math.max(lifetime, tickCount + 400);
            Dread.behindYou(target, this, seen -> {
                if (seen) StoryLog.beat(level.getServer(), target, "behind");
                vanish(level, false);
            });
        }
        dev.leftbehind.LeftBehind.LOGGER.info("Herobrine: behind {} ({})", target.getName().getString(), mode);
        return true;
    }

    /** The hunt goes on, and not from two steps away: from where he was, or further. */
    private void backToTheHunt(ServerLevel level, ServerPlayer target) {
        Vec3 from = cameFrom;
        cameFrom = null;
        if (from == null) return;
        Dread.stepOut(this);
        snapTo(from.x, from.y, from.z, getYRot(), 0f);
        if (distanceToSqr(target) < 12 * 12) blinkNear(level, target, 13, 19);
        lastSeen = target.position();
        unseen = 20;
        stuckTicks = 0;
        lastPos = null;
        commandIn = Math.max(commandIn, 60);
        Fx.soundTo(target, ModSounds.CHASE, SoundSource.HOSTILE, 0.9f, 1.0f);
    }

    /** Comes a few blocks closer along the line to you, while your back is turned. */
    private void stalkCloser(ServerLevel level, ServerPlayer target, double dist) {
        Vec3 from = target.position();
        Vec3 dir = position().subtract(from);
        dir = new Vec3(dir.x, 0, dir.z).normalize();
        double want = Math.max(18, dist - 8 - random.nextInt(5));
        // A little to the side, so he isn't simply where he was, only nearer.
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(random.nextInt(9) - 4);
        Vec3 spot = from.add(dir.scale(want)).add(side);
        int x = net.minecraft.util.Mth.floor(spot.x);
        int z = net.minecraft.util.Mth.floor(spot.z);
        if (!level.hasChunkAt(new BlockPos(x, 0, z))) return;
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - target.getY()) > 10 && target.getY() > level.getSeaLevel() - 10) return;
        BlockPos feet = new BlockPos(x, y, z);
        if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir() || !level.getFluidState(feet.below()).isEmpty()) return;
        snapTo(x + 0.5, y, z + 0.5, getYRot(), 0f);
        stalkSteps++;
        unseenTicks = 0;
        lifetime = Math.max(lifetime, tickCount + 400);
        // One step you weren't meant to hear. A ghost has none.
        if (form() != Form.GHOST && random.nextBoolean()) Fx.soundTo(target, position(), ModSounds.STALK_STEP, SoundSource.HOSTILE, 0.5f, 1.0f);
    }

    /**
     * Fills the sense meter of every player who is drawing his attention.
     * Returns the player he is most aware of, if someone is looking straight at him.
     */
    private @Nullable ServerPlayer senseTick(ServerLevel level) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        ServerPlayer watcher = null;
        float highest = 0f;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            double dist = player.distanceTo(this);
            if (dist > 72) continue;
            boolean looking = isLookedAtBy(player, dist);
            float gain = 0f;
            if (looking) gain += dist < 16 ? 2.4f : dist < 32 ? 1.4f : 0.8f;
            if (dist < 10) gain += 2.2f;
            else if (dist < 26 && player.isSprinting()) gain += 0.7f;
            if (player.isShiftKeyDown()) gain *= 0.5f;
            if (gain <= 0f) continue;
            float before = Sense.get(player);
            Sense.add(player, gain);
            float now = Sense.get(player);
            if (looking && now > highest) {
                highest = now;
                watcher = player;
            }
            if (before < 8f && now >= 8f) {
                if (memory.setFlag("watched")) Journal.unlock(level.getServer(), "note_watching");
                Freed.seen(level);
                Dread.animate(this, Dread.NOTICE);
                Progress.grant(player, "watched");
                Fx.soundTo(player, ModSounds.PRESENCE, SoundSource.HOSTILE, 0.8f, 1.0f);
            }
            if (before < 30f && now >= 30f) dev.leftbehind.story.Notice.raise(player, 8f, dev.leftbehind.story.Notice.Why.LOOKED);
            if (before < 30f && now >= 30f && !whispered) {
                whispered = true;
                whisper(player, HerobrineMind.whisperFor(level, player));
            }
            if (now >= 50f && (memory.act() <= 2 || !StoryDirector.huntAllowed(level))) {
                // Too early in the story. He decides you are not worth it yet.
                whisper(player, "not yet");
                Fx.staticFlash(player, 8);
                Sense.set(player, 20f);
                vanish(level, true);
                return null;
            }
            if (now >= 100f) {
                startHunt(level, player);
                return null;
            }
        }
        return watcher;
    }

    private String pick(String... lines) {
        return lines[random.nextInt(lines.length)];
    }

    public static void whisper(ServerPlayer player, String line) {
        dev.leftbehind.story.SteveVoice.whisper(player, StoryDirector.activeHerobrine(), "???", dev.leftbehind.story.SteveVoice.HEROBRINE_COLOR, line);
    }

    public boolean isLookedAtBy(ServerPlayer player) {
        return isLookedAtBy(player, player.distanceTo(this));
    }

    private boolean isLookedAtBy(ServerPlayer player, double dist) {
        Vec3 view = player.getViewVector(1.0f).normalize();
        Vec3 toMe = new Vec3(getX() - player.getX(), getEyeY() - 0.4 - player.getEyeY(), getZ() - player.getZ());
        double dot = view.dot(toMe.normalize());
        double limit = 1.0 - Math.min(0.06, 0.35 / Math.max(dist, 1.0));
        return dot > limit && player.hasLineOfSight(this);
    }

    // ---- the hunt ------------------------------------------------------------------

    public void startHunt(ServerLevel level, ServerPlayer player) {
        if (mode == Mode.HUNT) return;
        mode = Mode.HUNT;
        targetId = player.getUUID();
        huntTicks = 0;
        blinkCooldown = 60;
        commandIn = 50;
        updateForm(level);
        getNavigation().stop();
        lastSeen = player.position();
        unseen = 0;
        searching = false;
        this.entityData.set(DATA_HUNTING, true);
        Sense.set(player, 100f);
        Fx.dread(player, 1.0f);
        // He's had enough. First the stare: lightning that blinds everything but him, and, if it is all of him, what he is
        // about to do to you, written in the white. Don't look him in the face, or get out of his sight before it runs. Then
        // he comes. Where there's no room for him to be seen there is no stare: nobody is caught by what they can't see.
        if (Dread.hasClient(player) && inSight(level, player)) {
            lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            stareTicks = Dread.stare(player, this, form(), 0, caught -> {
                if (caught && mode == Mode.HUNT && !gone()) gaze((ServerLevel) level(), player);
            }) + 2;
            warnOfHisEyes(player);
        } else {
            stareTicks = 50;
            Fx.soundTo(player, ModSounds.STING, SoundSource.HOSTILE, 1.0f, 1.0f);
            Fx.eyes(player, 16);
            Fx.darkness(player, 120);
            Fx.title(player, Component.empty(), Component.literal("He sees you.").withStyle(ChatFormatting.WHITE), 0, 50, 20);
        }
        whisper(player, HerobrineMind.huntBegins(player));
        SteveMemory memory = SteveMemory.get(level.getServer());
        memory.addCounter("hunts", 1);
        if (memory.setFlag("hunted")) Journal.unlock(level.getServer(), "note_hunt");
        dev.leftbehind.story.StoryLog.beat(level.getServer(), player, "hunt");
        Progress.grant(player, "hunted");
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 40 * 40) {
            if (dev.leftbehind.story.Notice.why(player) == dev.leftbehind.story.Notice.Why.LOOKED) SteveVoice.steve(steve, steve.getRandom(), "RUN!", "Why did you LOOK at him?!");
            else SteveVoice.steve(steve, steve.getRandom(), "RUN!", "Don't let him touch you!");
        }
    }

    /**
     * He has noticed you, but it's too early in the story for a hunt. He steps in front of you and lets you see what he
     * is, the drone, the lightning and all, and then he's gone.
     */
    public void warn(ServerLevel level, ServerPlayer player) {
        watchPlayer(player, 200);
        breachDone = true; // no walking up to him, and no talking to him
        boolean seen = inSight(level, player);
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        int ticks = 60;
        updateForm(level);
        if (Dread.hasClient(player) && seen) {
            warnOfHisEyes(player);
            // It is a warning, whatever he is: he stares like the ghost, and it costs what the ghost's costs.
            ticks = Dread.stare(player, this, Form.GHOST, 0, caught -> {
                if (caught && !gone()) drain(player);
            });
        } else {
            Fx.soundTo(player, ModSounds.STING, SoundSource.HOSTILE, 1.0f, 1.0f);
            Fx.eyes(player, 16);
        }
        warning = tickCount + ticks;
        lifetime = warning + 20;
        whisper(player, HerobrineMind.warns(player));
        StoryLog.beat(level.getServer(), player, "warned");
    }

    /** The first few times it says what to do about it. After that you know. */
    private void warnOfHisEyes(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        if (memory.counter("stares_" + player.getUUID()) >= 3) return;
        memory.addCounter("stares_" + player.getUUID(), 1);
        eyesWarned = 90;
    }

    /** How much longer the words about his eyes stay up. */
    private int eyesWarned;

    /** You looked him in the face, and you were still looking when it ran. */
    private void gaze(ServerLevel level, ServerPlayer player) {
        if (form() == Form.GHOST) {
            drain(player);
            Notice.huntOver(player, false);
            Sense.set(player, 0f);
            Fx.dread(player, 0f);
            vanish(level, false);
            return;
        }
        // The first time ever, he lets you live, so that you know. And then he goes: it wouldn't be letting you live otherwise.
        if (SteveMemory.get(level.getServer()).setFlag("death_stare_seen")) {
            drain(player);
            whisper(player, "i let you look. once.");
            if (dev.leftbehind.dream.LastFight.active()) return;
            Fx.stopSound(player, ModSounds.CHASE);
            Notice.huntOver(player, false);
            Sense.set(player, 0f);
            Fx.dread(player, 0f);
            vanish(level, false);
            return;
        }
        remove(level, player);
    }

    /** What a ghost of him can do to you: half of what you have. It never kills. */
    private void drain(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return;
        float half = Math.max(1f, player.getHealth() / 2f);
        if (player.getHealth() > 1f) player.hurtServer(player.level(), ModDamage.removed(player.level(), this), 0.5f);
        if (player.isAlive()) player.setHealth(Math.max(1f, Math.min(player.getHealth(), half)));
        Fx.soundTo(player, ModSounds.HEARTBEAT, SoundSource.HOSTILE, 1.0f, 0.8f);
    }

    /** When the warning is over, in his own ticks. 0 if this isn't one. */
    private int warning;

    /**
     * Where they can see him. If you are looking at each other already, however far off, he does it from where he stands.
     * Otherwise he comes to where he's near, on your screen, with nothing in between. False if there's no room for that.
     */
    private boolean inSight(ServerLevel level, ServerPlayer player) {
        double dist = distanceTo(player);
        if (dist < 10 && Dread.looksAt(player, this, 50f) || dist < Dread.MEETS_WITHIN && isLookedAtBy(player, dist)) return true;
        return comeInFront(level, player) || dist < Dread.MEETS_WITHIN && Dread.looksAt(player, this, 45f);
    }

    /**
     * He was far off. Now he's a few steps in front of you, close enough to see what's wrong with him. Off to one side, not
     * where your eyes already are: whether you look at his face is up to you.
     */
    private boolean comeInFront(ServerLevel level, ServerPlayer player) {
        double side = random.nextBoolean() ? 1 : -1;
        if (comeTo(level, player, new double[]{8, 9, 7, 10, 6, 11}, 0.6 * side, -0.6 * side, 0.75 * side, -0.75 * side, 0.48 * side, -0.48 * side)) return true;
        // In a tunnel there is no side. Then he's straight ahead, a little further off, and you have a moment to look away.
        return comeTo(level, player, new double[]{11, 10, 12, 9, 8, 7}, 0.3 * side, -0.3 * side, 0.15 * side, -0.15 * side, 0);
    }

    private boolean comeTo(ServerLevel level, ServerPlayer player, double[] distances, double... aside) {
        Vec3 look = player.getViewVector(1f);
        double base = Math.atan2(look.z, look.x);
        for (double d : distances) {
            for (double off : aside) {
                BlockPos at = BlockPos.containing(player.getX() + Math.cos(base + off) * d, player.getY(), player.getZ() + Math.sin(base + off) * d);
                for (int dy = 1; dy >= -3; dy--) {
                    BlockPos feet = at.above(dy);
                    if (!level.getBlockState(feet.below()).isSolid() || !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                            || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;
                    Vec3 old = position();
                    Dread.stepOut(this);
                    snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, getYRot(), 0f);
                    if (player.hasLineOfSight(this)) return true;
                    snapTo(old.x, old.y, old.z, getYRot(), 0f);
                    break;
                }
            }
        }
        return false;
    }

    private void huntTick(ServerLevel level) {
        ServerPlayer target = targetId == null ? null : level.getServer().getPlayerList().getPlayer(targetId);
        if (target == null || target.level() != level || !target.isAlive() || target.isSpectator()) {
            if (target != null) {
                Sense.set(target, 0f);
                Fx.stopSound(target, ModSounds.CHASE);
            }
            vanish(level, false);
            return;
        }
        if (cameFrom != null) {
            if (Dread.casting(this)) return;
            backToTheHunt(level, target);
        }
        huntTicks++;
        Sense.set(target, 100f);
        if (taking > 0) {
            taking(level, target);
            return;
        }
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        if (huntTicks < stareTicks) return; // He lets you understand what is about to happen.
        if (huntTicks == stareTicks) Dread.animate(this, Dread.LUNGE);
        boolean ghost = form() == Form.GHOST;
        double gap = target.distanceTo(this);
        // Your heart: faster the closer he is. His steps: never hurried, always the same distance apart. A ghost has none.
        int beat = gap < 8 ? 9 : gap < 16 ? 13 : gap < 28 ? 18 : 26;
        if (huntTicks % beat == 0) Fx.soundTo(target, ModSounds.HEARTBEAT, SoundSource.HOSTILE, searching ? 0.5f : 0.9f, 1.0f);
        if (!ghost && huntTicks % 9 == 0 && getDeltaMovement().horizontalDistanceSqr() > 0.003 && gap < 40) {
            Fx.soundTo(target, position(), ModSounds.STALK_STEP, SoundSource.HOSTILE, searching ? 0.6f : 1.0f, 0.92f + random.nextFloat() * 0.12f);
        }
        // Each of you either sees the other or doesn't. Out of sight long enough, far enough, and he loses you.
        // Close by, he hears you move. Keep still, or crouch, and he doesn't.
        boolean heard = gap < 6 && !target.isShiftKeyDown() && target.getDeltaMovement().horizontalDistanceSqr() > 0.0025;
        boolean sees = hasLineOfSight(target) || target.hasLineOfSight(this) && gap < 24 || heard;
        if (sees) {
            lastSeen = target.position();
            unseen = 0;
            if (searching) {
                searching = false;
                Fx.soundTo(target, ModSounds.STING, SoundSource.HOSTILE, 1.0f, 1.1f);
                Fx.soundTo(target, ModSounds.CHASE, SoundSource.HOSTILE, 0.9f, 1.0f);
                Fx.dread(target, 1.0f);
                whisper(target, HerobrineMind.found(target));
                Dread.animate(this, Dread.NOTICE);
            }
        } else {
            unseen++;
            // You got a wall between you, and you stop to listen.
            if (unseen == 45 && !searching && gap > 7 && huntTicks < 900 && !dev.leftbehind.dream.LastFight.active() && getsBehind(level, target, 2)) return;
        }
        if (!searching && unseen > 20 * 6) {
            searching = true;
            Dread.interrupt(this);
            // Dread: under the open sky he has another way of looking for you.
            if (level.canSeeSky(target.blockPosition())) Dread.sky(target, 130, position());
            Fx.stopSound(target, ModSounds.CHASE);
            Fx.dread(target, 0.55f);
            whisper(target, HerobrineMind.lostSight(target));
            getNavigation().stop();
        }
        if (searching) {
            search(level, target);
            return;
        }
        if ((huntTicks - stareTicks) % 250 == 1) Fx.soundTo(target, ModSounds.CHASE, SoundSource.HOSTILE, 0.9f, 1.0f);
        if (huntTicks % 40 == 0) Fx.shake(target, gap < 10 ? 30 : 15);
        if (huntTicks % 100 == 75) Fx.soundTo(target, Fx.behind(target, 2.5), ModSounds.BREATH, SoundSource.HOSTILE, 0.9f, 1.0f);

        // The one thing that can stop it: Steve, if he cares enough about you to take your place.
        // (Not in the last fight: there he needs all of himself for something else.)
        if (huntTicks % 10 == 0 && !dev.leftbehind.dream.LastFight.active()) {
            OriginalSteve steve = StoryDirector.findSteve(level);
            SteveMemory memory = SteveMemory.get(level.getServer());
            if (steve != null && !steve.inEpisode() && memory.trust(target.getUUID()) >= 60f
                    && (steve.distanceToSqr(target) < 14 * 14 || steve.distanceToSqr(this) < 14 * 14)) {
                SteveVoice.steve(steve, "Not them. Look at ME.");
                steve.getLookControl().setLookAt(this, 30f, 30f);
                Fx.stopSound(target, ModSounds.CHASE);
                Sense.set(target, 0f);
                Fx.dread(target, 0f);
                Progress.grant(target, "saved");
                memory.relationship(target.getUUID()).addTrust(5f);
                dev.leftbehind.story.Notice.huntOver(target, true);
                StoryDirector.memoryBreach(level, steve, this);
                vanish(level, false);
                return;
            }
        }

        double dist = target.distanceTo(this);
        boolean late = huntTicks > 900;
        if (dist < 2.3 && (late || hasLineOfSight(target))) {
            if (Dread.hasClient(target)) take(level, target);
            else remove(level, target);
            return;
        }
        // All of him doesn't chase, he decides. While he writes it he stands still, and that is your moment.
        if (writes(level, target, dist)) return;
        // He walks at you while he can see you; out of sight, he walks to where you were. He has never needed to run.
        if (huntTicks % 6 == 0) {
            if (unseen < 40 || lastSeen == null) getNavigation().moveTo(target, 1.1);
            else getNavigation().moveTo(lastSeen.x, lastSeen.y, lastSeen.z, 1.1);
        }
        if (huntTicks % 20 == 0) {
            if (lastPos != null && lastPos.distanceToSqr(position()) < 1.5) stuckTicks += 20;
            else stuckTicks = 0;
            lastPos = position();
        }
        if (blinkCooldown > 0) blinkCooldown--;
        // Walls, water and distance only slow him down for a moment.
        // He only jumps closer while he knows where you are.
        if (blinkCooldown == 0 && unseen < 40 && (dist > 22 || stuckTicks >= 40 || late)) {
            if (blinkNear(level, target, late ? 1 : 4, late ? 2 : 8)) {
                blinkCooldown = late ? 30 : 70;
                stuckTicks = 0;
            }
        }
    }

    /** Until he writes the next command, and what the last one was. */
    private int commandIn = 50;
    private @Nullable Command lastCommand;

    /** His commands during a hunt: which one, and when. True while he is busy writing. */
    private boolean writes(ServerLevel level, ServerPlayer target, double dist) {
        if (Dread.casting(this)) {
            getNavigation().stop();
            stuckTicks = 0;
            return true;
        }
        if (form() != Form.REAL || !Dread.hasClient(target) || --commandIn > 0) return false;
        if (dist < 5 || dist > 40 || !hasLineOfSight(target)) {
            commandIn = 12;
            return false;
        }
        Command command = choose(level, target, dist);
        lastCommand = command;
        commandIn = 90 + random.nextInt(120);
        getNavigation().stop();
        Dread.command(target, this, command, random.nextLong(), 0.35f, 0.12f, how -> {
            if (how == Casting.End.RAN && (command == Command.BEHIND || command == Command.COME)) blinkCooldown = 80;
        });
        return true;
    }

    /** What would be worst for you right now, most of the time. */
    private Command choose(ServerLevel level, ServerPlayer target, double dist) {
        java.util.List<Command> bag = new java.util.ArrayList<>();
        boolean far = dist > 15;
        add(bag, Command.STRIKE, far ? 2 : 4);
        add(bag, Command.BEHIND, 3);
        add(bag, Command.COME, far ? 4 : 1);
        add(bag, Command.LIFT, far ? 1 : 2);
        add(bag, Command.DARK, 2);
        add(bag, Command.COPIES, far ? 1 : 3);
        add(bag, Command.SILENCE, 1);
        BlockPos at = target.blockPosition();
        // Dread: the ground only splits where the two of you stand on the same piece of it.
        if (dist < 22 && target.onGround() && Math.abs(target.getY() - getY()) < 3) add(bag, Command.CRACK, 4);
        if (level.canSeeSky(at)) add(bag, Command.STORM, far ? 3 : 2);
        // Dread: as big as that he needs the sky over him, and ground you both stand on for it to roll along.
        if (dist > 8 && dist < 26 && level.canSeeSky(blockPosition().above(2)) && Math.abs(target.getY() - getY()) < 4) add(bag, Command.GIANT, 3);
        if (dist < 18) add(bag, Command.FREEZE, 3);
        // If you won't look at him, he sees to it that you do.
        boolean looking = target.getViewVector(1f).dot(getEyePosition().subtract(target.getEyePosition()).normalize()) > 0.4;
        add(bag, Command.TURN, looking ? 1 : 4);
        if (level.canSeeSky(at) && !level.isDarkOutside()) add(bag, Command.NIGHT, 3);
        if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at) >= 7) add(bag, Command.LIGHTS, 4);
        bag.removeIf(c -> c == lastCommand);
        return bag.get(random.nextInt(bag.size()));
    }

    private static void add(java.util.List<Command> bag, Command command, int times) {
        for (int i = 0; i < times; i++) bag.add(command);
    }

    /** He's lost you: he walks to where he last saw you and looks around. Stay hidden and he gives up. */
    private void search(ServerLevel level, ServerPlayer target) {
        Vec3 to = lastSeen == null ? target.position() : lastSeen;
        if (huntTicks % 60 == 0) {
            // Where you were, then here and there around it, slowly, looking.
            if (position().distanceToSqr(to) > 3 * 3) getNavigation().moveTo(to.x, to.y, to.z, 0.75);
            else getNavigation().moveTo(to.x + random.nextInt(17) - 8, to.y, to.z + random.nextInt(17) - 8, 0.6);
        }
        if (huntTicks % 30 == 15 && getNavigation().isDone()) {
            setYRot(getYRot() + 60f + random.nextInt(120));
            setYHeadRot(getYRot());
        }
        if (huntTicks % 100 == 40) whisper(target, HerobrineMind.searching(target));
        if (unseen > 20 * 20) lose(level, target);
    }

    /** You hid well enough. He's gone, for now. */
    private void lose(ServerLevel level, ServerPlayer target) {
        Dread.stop(target);
        Fx.stopSound(target, ModSounds.CHASE);
        Sense.set(target, 0f);
        Fx.dread(target, 0f);
        whisper(target, HerobrineMind.givesUp(target));
        Fx.title(target, Component.empty(), Component.literal("He lost you.").withStyle(ChatFormatting.GRAY), 10, 50, 30);
        SteveMemory memory = SteveMemory.get(level.getServer());
        memory.addCounter("hunts_escaped", 1);
        dev.leftbehind.story.Notice.huntOver(target, true);
        dev.leftbehind.story.StoryLog.beat(level.getServer(), target, "escaped");
        dev.leftbehind.LeftBehind.LOGGER.info("Hunt: {} hid until he lost them", target.getName().getString());
        vanish(level, false);
    }

    private boolean blinkNear(ServerLevel level, ServerPlayer target, int min, int max) {
        Vec3 look = target.getViewVector(1f);
        for (int attempt = 0; attempt < 24; attempt++) {
            // Prefer somewhere the player isn't looking.
            double base = Math.atan2(-look.z, -look.x);
            double angle = base + (random.nextDouble() - 0.5) * (attempt < 12 ? Math.PI : Math.PI * 2);
            double d = min + random.nextDouble() * (max - min);
            BlockPos pos = BlockPos.containing(target.getX() + Math.cos(angle) * d, target.getY(), target.getZ() + Math.sin(angle) * d);
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos feet = pos.above(dy);
                BlockState below = level.getBlockState(feet.below());
                if (below.isSolid() && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                        && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                    // What was there comes apart, and he is put together here.
                    Dread.stepOut(this);
                    Fx.sound(this, ModSounds.VANISH, SoundSource.HOSTILE, 0.8f, 1.0f);
                    snapTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5, getYRot(), 0f);
                    getNavigation().stop();
                    Fx.sound(this, ModSounds.VANISH, SoundSource.HOSTILE, 0.8f, 1.2f);
                    Fx.staticFlash(target, 5);
                    return true;
                }
            }
        }
        return false;
    }

    /** How long until he has you. */
    private int taking;

    /** He has hold of them. */
    public boolean taking() {
        return taking > 0;
    }

    /** He reaches you: face to face, his hand coming up, and nothing you do is quite fast enough. */
    private void take(ServerLevel level, ServerPlayer target) {
        taking = 18;
        Dread.interrupt(this);
        getNavigation().stop();
        Fx.stopSound(target, ModSounds.CHASE);
        whisper(target, HerobrineMind.takes(target));
        Vec3 look = target.getViewVector(1f).multiply(1, 0, 1);
        Vec3 face = look.lengthSqr() < 0.01 ? position() : target.position().add(look.normalize().scale(1.3));
        BlockPos feet = BlockPos.containing(face.x, target.getY() + 0.1, face.z);
        if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
            snapTo(face.x, target.getY(), face.z, getYRot(), 0f);
        }
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, 20, 6, true, false, false));
        Dread.shadow(this, 40);
        Dread.animate(this, Dread.REACH);
        Dread.frames(target, 18);
        Fx.soundTo(target, position(), ModSounds.BREATH, SoundSource.HOSTILE, 1.0f, 0.7f);
    }

    private void taking(ServerLevel level, ServerPlayer target) {
        lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        if (--taking > 0) return;
        // Something threw you clear (a pearl, a fall, a friend): he has to come after you again.
        if (distanceToSqr(target) > 5 * 5) {
            whisper(target, HerobrineMind.found(target));
            return;
        }
        if (form() == Form.GHOST) {
            // His hand goes through you. It takes half of what you have with it, and he's gone.
            drain(target);
            Sense.set(target, 0f);
            Fx.dread(target, 0f);
            Dread.frames(target, 24);
            Notice.huntOver(target, false);
            vanish(level, false);
            return;
        }
        remove(level, target);
    }

    private void remove(ServerLevel level, ServerPlayer target) {
        SteveMemory memory = SteveMemory.get(level.getServer());
        Fx.stopSound(target, ModSounds.CHASE);
        Sense.set(target, 0f);
        Fx.dread(target, 0f);
        if (target.isCreative() && memory.flag("set_no_creative_kill")) {
            Fx.blackout(target, 40);
            Fx.staticFlash(target, 20);
            whisper(target, "not yet");
            vanish(level, false);
            return;
        }
        if (!Dread.hasClient(target)) whisper(target, HerobrineMind.takes(target));
        Fx.soundTo(target, ModSounds.KILL, SoundSource.HOSTILE, 1.0f, 1.0f);
        if (!Dread.hasClient(target)) Fx.eyes(target, 30);
        Fx.blackout(target, 80);
        Dread.bolt(target, target.position(), true);
        LightningBolt bolt = net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
        if (bolt != null) {
            bolt.snapTo(target.getX(), target.getY(), target.getZ(), 0f, 0f);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        target.hurtServer(level, ModDamage.removed(level, this), Float.MAX_VALUE);
        memory.addCounter("removed", 1);
        dev.leftbehind.story.Notice.huntOver(target, false);
        Progress.grant(target, "removed");
        vanish(level, false);
    }

    public void vanish(@Nullable ServerLevel level, boolean leaveMark) {
        if (gone()) return;
        Dread.interrupt(this);
        if (level != null) {
            Fx.sound(this, ModSounds.VANISH, SoundSource.HOSTILE, 0.7f, 1.0f);
            if (leaveMark && random.nextInt(3) == 0) Relics.leaveMark(level, blockPosition());
        }
        leave();
    }

    /** On his way out: still to be seen for a moment, but he does nothing any more and counts as gone. */
    private boolean leaving;

    public boolean gone() {
        return leaving || isRemoved();
    }

    /** Left half gone in a chunk that unloads, he would be standing there again when it loads. */
    @Override
    public boolean shouldBeSaved() {
        return !leaving && !performing && super.shouldBeSaved();
    }

    /** He comes apart, from the feet up, and he isn't there (players without the mod just see him go). */
    private void leave() {
        leaving = true;
        entityData.set(DATA_HUNTING, false);
        Dread.vanish(this);
    }
}
