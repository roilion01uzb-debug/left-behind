package dev.leftbehind.entity;

import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Herobrine without his commands. He's on your level now, which means he plays by the rules you play by: a sword that has
 * to recharge, a shield an axe can knock down, arrows that take time to draw, pearls, two golden apples and a stack of
 * cobblestone. He is only better at all of it. He circles, he times his hits with his jumps, he raises the shield when
 * you're about to swing and fetches an axe when you hide behind yours, he backs off to eat when he's hurt, and he climbs
 * after you if you climb.
 *
 * <p>Nothing here cheats: he never teleports, never hits through a wall, and everything he does can be seen coming.
 */
public final class Duel {
    /** What he's doing, for whoever comments on it. */
    public interface Watcher {
        default void hit(LivingEntity target) {}

        default void hurt(float left) {}

        default void eats() {}

        default void blocks() {}

        /** On his knees. */
        void beaten();
    }

    private static final double REACH = 3.0;
    private static final int SWORD = 18;
    private static final int AXE = 26;

    private final Herobrine him;
    private final Watcher watcher;
    private final RandomSource random;
    private @Nullable LivingEntity target;

    private int ticks;
    private int swingIn = 20;
    private int circle = 1;
    private int circleFor;
    private int shieldFor;
    private int shieldIn;
    private int eatFor;
    private int apples = 2;
    private int drawFor;
    private int bowIn = 60;
    private int pearlIn = 100;
    private int pearls = 6;
    private int backOff;
    private int hitsTaken;
    private int lastHurt = -100;
    private int stuck;
    private int digFor;
    private @Nullable BlockPos digging;
    private @Nullable Vec3 lastPos;
    private boolean beaten;

    public Duel(Herobrine him, float health, Watcher watcher) {
        this.him = him;
        this.watcher = watcher;
        this.random = him.getRandom();
        base(Attributes.MAX_HEALTH, health);
        base(Attributes.MOVEMENT_SPEED, 0.29);
        base(Attributes.ATTACK_DAMAGE, 0.0);
        base(Attributes.ARMOR, 12.0);
        base(Attributes.KNOCKBACK_RESISTANCE, 0.3);
        him.setHealth(health);
        him.setNoGravity(false);
        him.noPhysics = false;
        hold(Items.NETHERITE_SWORD);
        him.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        for (EquipmentSlot slot : EquipmentSlot.values()) him.setDropChance(slot, 0f);
    }

    private void base(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> what, double value) {
        AttributeInstance a = him.getAttribute(what);
        if (a != null) a.setBaseValue(value);
    }

    private void hold(Item item) {
        if (!him.getMainHandItem().is(item)) him.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
    }

    public boolean beaten() {
        return beaten;
    }

    public float left() {
        return him.getHealth() / him.getMaxHealth();
    }

    public @Nullable LivingEntity target() {
        return target;
    }

    /** What he's up to, in a word, for the log and the test. */
    public String doing() {
        return beaten ? "beaten" : eatFor > 0 ? "eating" : drawFor > 0 ? "drawing" : him.isBlocking() ? "blocking" : digging != null ? "digging"
                : backOff > 0 ? "backing off" : target == null ? "waiting" : "fighting";
    }

    /**
     * He put somebody down: he takes a breath too, but never back to where he was before the last time he noticed he was
     * losing. And he's not getting any younger: every round he wins makes him a little slower, so it always ends.
     */
    public void wonRound(float amount, float noHigherThan) {
        if (beaten) return;
        him.setHealth(Math.max(him.getHealth(), Math.min(him.getHealth() + amount, him.getMaxHealth() * noHigherThan)));
        tired = Math.min(tired + 2, 14);
    }

    private int tired;

    // ---- every tick --------------------------------------------------------------------------------------

    public void tick(ServerLevel level) {
        if (beaten) {
            him.getNavigation().stop();
            him.setDeltaMovement(0, him.getDeltaMovement().y, 0);
            return;
        }
        ticks++;
        if (swingIn > 0) swingIn--;
        if (shieldIn > 0) shieldIn--;
        if (bowIn > 0) bowIn--;
        if (pearlIn > 0) pearlIn--;
        if (backOff > 0) backOff--;
        if (ticks - lastHurt > 50) hitsTaken = 0;
        if (target == null || ticks % 10 == 0) target = pick(level);
        if (target == null) {
            stopUsing();
            him.getNavigation().stop();
            return;
        }
        him.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        double d = him.distanceTo(target);
        boolean sees = him.hasLineOfSight(target);
        watchForArrows(level);
        if (eatFor > 0) {
            eating(level, d);
            return;
        }
        if (drawFor > 0) {
            drawing(level, d, sees);
            return;
        }
        if (left() < 0.4f && apples > 0 && him.onGround()) {
            // Hurt, and there's something in his pocket for that. Not with you standing next to him, though.
            if (d > 7) {
                startEating();
                return;
            }
            if (pearls > 0 && pearlIn == 0) pearl(level, away(d));
            else backOff = Math.max(backOff, 20);
        }
        if (d > 15 && pearls > 0 && pearlIn == 0 && sees) {
            pearl(level, target.position());
        } else if (d > 9 && sees && bowIn == 0 && him.onGround()) {
            startDrawing();
            return;
        }
        pillar(level);
        reach(level, d, sees);
        if (d < 5) melee(level, d, sees);
        else if (shieldFor > 0 && --shieldFor == 0) stopUsing();
    }

    /** The nearest one still standing, or whoever is nearly down. Steve only if there's nobody else. */
    private @Nullable LivingEntity pick(ServerLevel level) {
        LivingEntity best = null;
        double low = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative() || dev.leftbehind.dream.LastFight.down(p)) continue;
            double d = p.distanceTo(him);
            if (d > 64) continue;
            double score = d + p.getHealth() * 0.3 + (p == target ? -4 : 0);
            if (score < low) {
                low = score;
                best = p;
            }
        }
        if (best != null) return best;
        List<OriginalSteve> steves = level.getEntitiesOfClass(OriginalSteve.class, him.getBoundingBox().inflate(32), s -> s.isAlive() && !s.down());
        return steves.isEmpty() ? null : steves.getFirst();
    }

    // ---- getting there -------------------------------------------------------------------------------------

    private void reach(ServerLevel level, double d, boolean sees) {
        if (target == null) return;
        boolean blocking = him.isBlocking();
        if (backOff > 0) {
            him.getNavigation().stop();
            him.setSprinting(false);
            him.getMoveControl().strafe(-0.9f, circle * 0.5f);
        } else if (d > 3.4 || !sees) {
            him.setSprinting(!blocking && d > 4.5);
            if (ticks % 5 == 0) him.getNavigation().moveTo(target, blocking ? 0.7 : 1.15);
        } else {
            // Close: round you, not at you, changing his mind about which way.
            him.getNavigation().stop();
            him.setSprinting(false);
            if (--circleFor <= 0) {
                circle = random.nextInt(3) == 0 ? circle : -circle;
                circleFor = 12 + random.nextInt(22);
            }
            him.getMoveControl().strafe(d < 2.1 ? -0.5f : swingIn < 4 ? 0.6f : 0.05f, circle * (blocking ? 0.35f : 0.7f));
        }
        if (ticks % 20 == 0) {
            boolean wants = backOff == 0 && (d > 4 || !sees);
            stuck = wants && lastPos != null && lastPos.distanceToSqr(him.position()) < 1.2 ? stuck + 20 : 0;
            lastPos = him.position();
        }
        if (digging != null) dig(level);
        else if (stuck >= 40) unstick(level);
    }

    /** What a player does when they can't get to you: climbs after you, or goes through the wall. */
    private void unstick(ServerLevel level) {
        if (target == null) return;
        Vec3 to = target.position().subtract(him.position());
        if (to.y > 1.5 && to.horizontalDistance() < 5 && him.onGround()) {
            BlockPos feet = him.blockPosition();
            if (level.getBlockState(feet.above(2)).isAir()) {
                him.jumpFromGround();
                climbing = 6;
                return;
            }
        }
        Vec3 dir = to.multiply(1, 0, 1).normalize();
        for (int up = 1; up >= 0; up--) {
            BlockPos at = BlockPos.containing(him.getX() + dir.x, him.getY() + up, him.getZ() + dir.z);
            BlockState s = level.getBlockState(at);
            float hard = s.getDestroySpeed(level, at);
            if (s.isAir() || s.getCollisionShape(level, at).isEmpty() || hard < 0 || hard > 5) continue;
            digging = at;
            digFor = 6 + (int) (hard * 6);
            hold(Items.NETHERITE_PICKAXE);
            return;
        }
        stuck = 0;
    }

    private int climbing;

    private void dig(ServerLevel level) {
        if (digging == null) return;
        if (ticks % 5 == 0) {
            him.swingForAttack(InteractionHand.MAIN_HAND);
            BlockState s = level.getBlockState(digging);
            level.playSound(null, digging, s.getSoundType().getHitSound(), SoundSource.HOSTILE, 0.5f, 0.8f);
        }
        if (--digFor > 0) return;
        level.destroyBlock(digging, false, him);
        digging = null;
        stuck = 20;
        hold(Items.NETHERITE_SWORD);
    }

    /** Called while he's in the air on his way up: a block goes under his feet. */
    private void pillar(ServerLevel level) {
        if (climbing <= 0) return;
        climbing--;
        if (him.getDeltaMovement().y > 0.05) return;
        BlockPos under = him.blockPosition().below();
        climbing = 0;
        if (level.getBlockState(under).canBeReplaced()) {
            level.setBlockAndUpdate(under, Blocks.COBBLESTONE.defaultBlockState());
            level.playSound(null, under, SoundEvents.STONE_PLACE, SoundSource.HOSTILE, 1f, 0.8f);
            him.swingForAttack(InteractionHand.OFF_HAND);
        }
    }

    // ---- sword, axe and shield ----------------------------------------------------------------------------

    private void melee(ServerLevel level, double d, boolean sees) {
        if (target == null || digging != null) return;
        boolean hiding = target.isBlocking();
        // You're behind your shield: he puts the sword away and takes the axe to it.
        if (swingIn <= 6) hold(hiding ? Items.NETHERITE_AXE : Items.NETHERITE_SWORD);
        boolean ready = swingIn == 0 && backOff == 0;
        if (him.isBlocking()) {
            if (--shieldFor <= 0 || ready && !aboutToSwing(d)) stopUsing();
            return;
        }
        if (!ready) {
            if (shieldIn == 0 && aboutToSwing(d)) raiseShield();
            return;
        }
        // From a little further out he jumps, and hits on the way down, like you'd do it.
        if (d > REACH && d < 4.4 && him.onGround() && sees && random.nextInt(3) == 0) {
            him.jumpFromGround();
            Vec3 to = target.position().subtract(him.position()).multiply(1, 0, 1).normalize().scale(0.28);
            him.setDeltaMovement(him.getDeltaMovement().add(to));
            return;
        }
        if (d > REACH || !sees) return;
        swing(level, hiding);
    }

    private void swing(ServerLevel level, boolean axe) {
        if (target == null) return;
        him.swingForAttack(InteractionHand.MAIN_HAND);
        boolean falling = !him.onGround() && him.getDeltaMovement().y < 0 && !him.isInWater();
        // A falling hit is worth half as much again, for him as for you.
        base(Attributes.ATTACK_DAMAGE, falling ? 3.5 : 0.0);
        boolean hurt = him.doHurtTarget(level, target);
        base(Attributes.ATTACK_DAMAGE, 0.0);
        swingIn = (axe ? AXE : SWORD) + random.nextInt(6) + tired;
        if (hurt) {
            if (falling) level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.6), target.getZ(), 10, 0.3, 0.4, 0.3, 0.2);
            level.playSound(null, him, falling ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 1f, 0.9f);
            watcher.hit(target);
        } else {
            level.playSound(null, him, SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.HOSTILE, 1f, 0.9f);
        }
    }

    /** You're looking at him, you're close enough, and your arm is ready. */
    private boolean aboutToSwing(double d) {
        if (d > 4 || target == null) return false;
        Vec3 look = target.getViewVector(1f);
        Vec3 to = him.getEyePosition().subtract(target.getEyePosition()).normalize();
        if (look.dot(to) < 0.8) return false;
        return !(target instanceof ServerPlayer p) || p.getAttackStrengthScale(0f) > 0.75f;
    }

    private void raiseShield() {
        him.startUsingItem(InteractionHand.OFF_HAND);
        shieldFor = 10 + random.nextInt(12);
        shieldIn = 50 + random.nextInt(50); // he can't hide behind it all day either
        watcher.blocks();
    }

    private void stopUsing() {
        if (him.isUsingItem()) him.stopUsingItem();
        shieldFor = 0;
    }

    // ---- bow, pearls, apples ------------------------------------------------------------------------------

    private void startDrawing() {
        stopUsing();
        hold(Items.BOW);
        him.startUsingItem(InteractionHand.MAIN_HAND);
        drawFor = 24;
        him.getNavigation().stop();
    }

    private void drawing(ServerLevel level, double d, boolean sees) {
        him.getMoveControl().strafe(0f, circle * 0.4f);
        if (d < 5 || !sees) {
            endBow(30);
            return;
        }
        if (--drawFor > 0 || target == null) return;
        // Where you'll be when it gets there, if you keep going the way you're going.
        double flight = d / 2.8;
        Vec3 aim = target.getEyePosition().subtract(0, 0.3, 0).add(target.getDeltaMovement().multiply(1, 0, 1).scale(flight * 0.8));
        Arrow arrow = new Arrow(level, him, new ItemStack(Items.ARROW), him.getMainHandItem());
        Vec3 to = aim.subtract(arrow.position());
        arrow.shoot(to.x, to.y + to.horizontalDistance() * 0.045, to.z, 2.8f, 2f);
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        level.addFreshEntity(arrow);
        level.playSound(null, him, SoundEvents.ARROW_SHOOT, SoundSource.HOSTILE, 1f, 0.8f);
        endBow(50 + random.nextInt(50));
    }

    private void endBow(int wait) {
        drawFor = 0;
        him.stopUsingItem();
        hold(Items.NETHERITE_SWORD);
        bowIn = wait;
    }

    private Vec3 away(double d) {
        Vec3 from = target == null ? him.getViewVector(1f) : target.position().subtract(him.position());
        Vec3 dir = from.multiply(-1, 0, -1).normalize();
        double turn = (random.nextDouble() - 0.5) * 1.6;
        dir = new Vec3(dir.x * Math.cos(turn) - dir.z * Math.sin(turn), 0, dir.x * Math.sin(turn) + dir.z * Math.cos(turn));
        return him.position().add(dir.scale(13));
    }

    private void pearl(ServerLevel level, Vec3 to) {
        ThrownEnderpearl pearl = new ThrownEnderpearl(level, him, new ItemStack(Items.ENDER_PEARL));
        Vec3 way = to.subtract(pearl.position());
        double flat = way.horizontalDistance();
        pearl.shoot(way.x, way.y + flat * 0.28, way.z, Math.min(1.5f, 0.7f + (float) flat * 0.04f), 1f);
        level.addFreshEntity(pearl);
        him.swingForAttack(InteractionHand.MAIN_HAND);
        level.playSound(null, him, SoundEvents.ENDER_PEARL_THROW, SoundSource.HOSTILE, 0.6f, 0.5f);
        pearls--;
        pearlIn = 160 + random.nextInt(80);
    }

    private void startEating() {
        stopUsing();
        hold(Items.GOLDEN_APPLE);
        him.startUsingItem(InteractionHand.MAIN_HAND);
        eatFor = 34;
        watcher.eats();
    }

    private void eating(ServerLevel level, double d) {
        him.getNavigation().stop();
        him.getMoveControl().strafe(d < 8 ? -0.6f : 0f, circle * 0.3f);
        if (eatFor % 5 == 0) level.playSound(null, him, SoundEvents.GENERIC_EAT.value(), SoundSource.HOSTILE, 0.7f, 0.9f);
        if (--eatFor > 0) return;
        apples--;
        him.stopUsingItem();
        him.heal(him.getMaxHealth() * 0.18f);
        level.playSound(null, him, SoundEvents.PLAYER_BURP, SoundSource.HOSTILE, 0.6f, 0.7f);
        hold(Items.NETHERITE_SWORD);
    }

    /** An arrow on its way to him: the shield goes up, or he steps aside. */
    private void watchForArrows(ServerLevel level) {
        if (ticks % 3 != 0 || him.isBlocking() || eatFor > 0 || drawFor > 0) return;
        for (Projectile p : level.getEntitiesOfClass(Projectile.class, him.getBoundingBox().inflate(9), p -> p.getOwner() != him && p.getDeltaMovement().lengthSqr() > 0.2)) {
            Vec3 to = him.getEyePosition().subtract(p.position());
            if (to.normalize().dot(p.getDeltaMovement().normalize()) < 0.9) continue;
            if (random.nextInt(3) == 0) return; // he isn't perfect
            if (shieldIn < 30) {
                him.lookAt(EntityAnchorArgument.Anchor.EYES, p.position());
                him.startUsingItem(InteractionHand.OFF_HAND);
                shieldFor = 12;
                shieldIn = Math.max(shieldIn, 40);
            } else if (him.onGround()) {
                Vec3 side = new Vec3(-to.z, 0, to.x).normalize().scale(0.45 * circle);
                him.setDeltaMovement(him.getDeltaMovement().add(side.x, 0.2, side.z));
            }
            return;
        }
    }

    // ---- being hit ----------------------------------------------------------------------------------------

    /** After a hit got through to him. */
    public void wasHurt(ServerLevel level, DamageSource source) {
        if (beaten) return;
        hitsTaken = ticks - lastHurt < 50 ? hitsTaken + 1 : 1;
        lastHurt = ticks;
        if (eatFor > 0 && random.nextInt(2) == 0) {
            // You knocked it out of his hand.
            eatFor = 0;
            him.stopUsingItem();
            hold(Items.NETHERITE_SWORD);
            level.sendParticles(ParticleTypes.SMOKE, him.getX(), him.getEyeY(), him.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
        }
        if (hitsTaken >= 3) {
            // He doesn't stand there and take it.
            hitsTaken = 0;
            backOff = 14 + random.nextInt(10);
            if (him.onGround()) {
                Vec3 back = him.position().subtract(source.getSourcePosition() == null ? him.position().add(him.getViewVector(1f)) : source.getSourcePosition())
                        .multiply(1, 0, 1).normalize().scale(0.55);
                him.setDeltaMovement(back.x, 0.32, back.z);
            }
        }
        watcher.hurt(Mth.clamp(left(), 0f, 1f));
    }

    /** That would have killed him. It puts him on his knees instead. */
    public void fall() {
        if (beaten) return;
        beaten = true;
        him.setHealth(1f);
        him.removeAllEffects();
        stopUsing();
        him.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        him.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        him.getNavigation().stop();
        him.setPose(Pose.SITTING); // on his knees, see PersonModel
        watcher.beaten();
    }
}
