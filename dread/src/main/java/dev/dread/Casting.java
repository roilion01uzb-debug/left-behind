package dev.dread;

import dev.dread.api.Command;
import dev.dread.api.Dread;
import dev.dread.net.DreadPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The server's side of his commands and of his stare: when they run, whether they find you, and what they do. */
public final class Casting {
    /** How it ended. */
    public enum End { RAN, MISSED, CHANGED_HIS_MIND, INTERRUPTED }

    private static final Map<UUID, Cast> CASTS = new HashMap<>();
    private static final List<Strike> STRIKES = new ArrayList<>();
    private static final List<Dark> DARKS = new ArrayList<>();
    private static final List<Gaze> GAZES = new ArrayList<>();
    private static final List<Split> SPLITS = new ArrayList<>();
    private static final List<Giant> GIANTS = new ArrayList<>();
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final List<Still> STILLS = new ArrayList<>();
    private static final List<Pass> PASSES = new ArrayList<>();
    /** How big he gets, for how long, and when his foot begins to come up. */
    public static final float GIANT = 7.0F;
    public static final int GIANT_TICKS = 196;
    private static final int FIRST_STEP = 40, STEPS = 46;
    private static final float ROLLS = 0.52F, ROLLS_FAR = 30.0F;
    /** How long time stands still, and how often he takes a step in it. */
    public static final int STILL_TICKS = 170;
    private static final int STILL_STEP = 21;
    private static final java.util.Set<java.util.UUID> HARMLESS = new java.util.HashSet<>();
    /** How long the crack needs to reach you and open. */
    private static final int OPENS = 24;

    private static final class Cast {
        final Entity who;
        final ServerPlayer target;
        final Script script;
        final @Nullable Consumer<End> end;
        int age;

        Cast(Entity who, ServerPlayer target, Script script, @Nullable Consumer<End> end) {
            this.who = who;
            this.target = target;
            this.script = script;
            this.end = end;
        }
    }

    /** Lightning on its way: marked on the ground first, and it hits the mark, not you. */
    private static final class Strike {
        final ServerLevel level;
        final ServerPlayer target;
        final Entity who;
        final Vec3 at;
        int in;
        final int more;
        /** The rest of a storm: how far from you each one comes down, or 0 to follow your steps. */
        final double spread;

        Strike(ServerLevel level, Entity who, ServerPlayer target, Vec3 at, int in, int more, double spread) {
            this.spread = spread;
            this.level = level;
            this.who = who;
            this.target = target;
            this.at = at;
            this.in = in;
            this.more = more;
            Dread.mark(target, at, in);
        }
    }

    /** Torches this player sees as gone, until they light again. */
    private static final class Dark {
        final ServerPlayer player;
        final ServerLevel level;
        final List<BlockPos> torches;
        int left;

        Dark(ServerPlayer player, ServerLevel level, List<BlockPos> torches, int left) {
            this.player = player;
            this.level = level;
            this.torches = torches;
            this.left = left;
        }
    }

    /** The ground on its way open, from here to there. */
    private static final class Split {
        final ServerLevel level;
        final Entity who;
        final Vec3 from, to;
        int in = OPENS;

        Split(ServerLevel level, Entity who, Vec3 from, Vec3 to) {
            this.level = level;
            this.who = who;
            this.from = from;
            this.to = to;
        }

        /** How far from the line, along the ground. */
        double off(Vec3 at) {
            Vec3 d = to.subtract(from).multiply(1, 0, 1), p = at.subtract(from).multiply(1, 0, 1);
            double t = Math.max(0.0, Math.min(1.0, p.dot(d) / Math.max(0.01, d.lengthSqr())));
            return p.subtract(d.scale(t)).length();
        }
    }

    private static final class Giant {
        final ServerLevel level;
        final ServerPlayer target;
        final Entity who;
        int age;

        Giant(ServerLevel level, Entity who, ServerPlayer target) {
            this.level = level;
            this.who = who;
            this.target = target;
        }
    }

    /** The ground, rolling. It goes over everybody once. */
    private static final class Wave {
        final ServerLevel level;
        final Vec3 from;
        final java.util.Set<UUID> over = new java.util.HashSet<>();
        float at;

        Wave(ServerLevel level, Vec3 from) {
            this.level = level;
            this.from = from;
        }
    }

    private static final class Still {
        final ServerLevel level;
        final ServerPlayer target;
        final Entity who;
        int age;

        Still(ServerLevel level, Entity who, ServerPlayer target) {
            this.level = level;
            this.who = who;
            this.target = target;
        }
    }

    /** A ghost on his way through somebody. */
    private static final class Pass {
        final ServerPlayer target;
        final Entity who;
        final @Nullable Consumer<Boolean> end;
        /** The way he goes, once he can't turn any more. */
        @Nullable Vec3 way;
        boolean through;
        int age, after;

        Pass(Entity who, ServerPlayer target, @Nullable Consumer<Boolean> end) {
            this.who = who;
            this.target = target;
            this.end = end;
        }
    }

    private static final class Gaze {
        final ServerPlayer player;
        final Entity who;
        final Consumer<Boolean> end;
        int left;
        /** They have looked him in the face themselves. Until then he has nothing to hold them by. */
        boolean met;
        int looking;
        /** Until this much is left, looking doesn't count yet. */
        final int from;

        Gaze(ServerPlayer player, Entity who, int left, Consumer<Boolean> end) {
            this.player = player;
            this.who = who;
            this.left = left;
            this.from = Math.round(left * (1.0F - Dread.MEETS_AFTER / 0.95F));
            this.end = end;
        }
    }

    private Casting() {}

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Casting::tick);
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> HARMLESS.remove(handler.player.getUUID()));
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CASTS.clear();
            STRIKES.clear();
            DARKS.clear();
            GAZES.clear();
            SPLITS.clear();
            GIANTS.clear();
            WAVES.clear();
            STILLS.clear();
            PASSES.clear();
            HARMLESS.clear();
        });
    }

    /** @return ticks until it runs, or -1 if he will change his mind */
    public static int start(ServerPlayer target, Entity who, Command command, long seed, float feints, float mercy, @Nullable Consumer<End> end) {
        interrupt(who);
        seed &= 0xFFFFFFFFFFFFL; // travels as a double: both sides must read the same script
        Script script = new Script(command, name(target), seed, feints, mercy);
        CASTS.put(who.getUUID(), new Cast(who, target, script, end));
        Dread.sendTracking(who, target, new DreadPayload(DreadPayload.COMMAND, who.getId(), feints, mercy, (double) seed, command.ordinal(), target.getId(), name(target)));
        return script.runs;
    }

    private static String name(ServerPlayer player) {
        return player.getGameProfile().name();
    }

    /** Is he writing, or still busy with what he wrote? */
    public static boolean casting(Entity who) {
        return CASTS.containsKey(who.getUUID()) || GIANTS.stream().anyMatch(g -> g.who == who) || STILLS.stream().anyMatch(s -> s.who == who) || PASSES.stream().anyMatch(p -> p.who == who) || BehindYou.is(who);
    }

    public static void through(Entity who, ServerPlayer target, @Nullable Consumer<Boolean> end) {
        PASSES.removeIf(p -> p.who == who);
        PASSES.add(new Pass(who, target, end));
        Dread.animate(who, Dread.RECEDE);
    }

    public static void interrupt(Entity who) {
        BehindYou.interrupt(who);
        for (Giant g : List.copyOf(GIANTS)) {
            if (g.who != who) continue;
            GIANTS.remove(g);
            Dread.giant(who, g.target, 0, 1.0F);
        }
        for (Still s : List.copyOf(STILLS)) {
            if (s.who != who) continue;
            STILLS.remove(s);
            Dread.still(s.target, who, 0);
        }
        PASSES.removeIf(p -> p.who == who);
        Cast old = CASTS.remove(who.getUUID());
        if (old == null) return;
        Dread.sendTracking(who, old.target, DreadPayload.of(DreadPayload.COMMAND_END, who.getId(), End.INTERRUPTED.ordinal()));
        if (old.end != null) old.end.accept(End.INTERRUPTED);
    }

    public static void gaze(ServerPlayer player, Entity who, int ticks, Consumer<Boolean> end) {
        GAZES.removeIf(g -> g.player == player);
        GAZES.add(new Gaze(player, who, ticks, end));
    }

    public static void forget(ServerPlayer player) {
        BehindYou.forget(player);
        GAZES.removeIf(g -> g.player == player);
        STRIKES.removeIf(s -> s.target == player);
        STILLS.removeIf(s -> s.target == player);
        GIANTS.removeIf(g -> g.target == player);
        PASSES.removeIf(p -> p.target == player);
        // It rolls on under everybody else.
        for (Wave w : WAVES) w.over.add(player.getUUID());
        for (Dark d : DARKS) if (d.player == player) d.left = 0;
    }

    private static void tick(MinecraftServer server) {
        if (!CASTS.isEmpty()) {
            for (Cast c : List.copyOf(CASTS.values())) {
                if (c.who.isRemoved() || c.target.isRemoved() || c.target.level() != c.who.level() || !c.target.isAlive()) {
                    interrupt(c.who);
                    continue;
                }
                c.age++;
                if (c.age == c.script.runs) {
                    End how = run(c) ? End.RAN : End.MISSED;
                    Dread.sendTracking(c.who, c.target, DreadPayload.of(DreadPayload.COMMAND_END, c.who.getId(), how.ordinal()));
                    if (c.end != null) c.end.accept(how);
                }
                if (c.age >= c.script.length) {
                    CASTS.remove(c.who.getUUID(), c);
                    if (c.script.runs < 0 && c.end != null) c.end.accept(End.CHANGED_HIS_MIND);
                }
            }
        }
        for (Strike s : List.copyOf(STRIKES)) {
            if (--s.in > 0) continue;
            STRIKES.remove(s);
            // His storm goes when he does.
            if (s.target.isRemoved() || s.target.level() != s.level || s.who.isRemoved()) continue;
            Dread.bolt(s.target, s.at, false);
            for (ServerPlayer p : s.level.players()) if (p != s.target && p.distanceToSqr(s.at) < 96 * 96) Dread.bolt(p, s.at, false);
            for (ServerPlayer p : s.level.players()) {
                if (p.distanceToSqr(s.at) < 2.3 * 2.3 && !p.isSpectator()) {
                    if (hit(p, s.level, s.level.damageSources().lightningBolt(), 6.0F)) Dread.glass(p, 0.5F);
                }
            }
            if (s.more > 0) STRIKES.add(new Strike(s.level, s.who, s.target, near(s.level, s.target, s.spread, s.more), 15, s.more - 1, s.spread));
        }
        for (Split s : List.copyOf(SPLITS)) {
            if (--s.in > 0) continue;
            SPLITS.remove(s);
            for (ServerPlayer p : s.level.players()) {
                // In the air over it is as good as beside it.
                if (p.isSpectator() || p.position().distanceToSqr(s.who.position()) < 1.0 || s.off(p.position()) > 1.25 || Math.abs(p.getY() - s.to.y) > 6 || !p.onGround()) continue;
                if (hit(p, s.level, s.level.damageSources().magic(), 7.0F)) {
                    softly(p);
                    p.setDeltaMovement(p.getDeltaMovement().add(0, 0.85, 0));
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
                    Dread.glass(p, 0.6F);
                }
            }
        }
        for (Giant g : List.copyOf(GIANTS)) giant(g);
        for (Wave w : List.copyOf(WAVES)) wave(w);
        for (Still s : List.copyOf(STILLS)) still(s);
        for (Pass p : List.copyOf(PASSES)) pass(p);
        for (Iterator<Dark> it = DARKS.iterator(); it.hasNext(); ) {
            Dark d = it.next();
            boolean gone = d.player.isRemoved() || d.player.level() != d.level;
            if (!gone && --d.left > 0) continue;
            if (!gone) for (BlockPos pos : d.torches) d.player.connection.send(new ClientboundBlockUpdatePacket(d.level, pos));
            it.remove();
        }
        for (Gaze g : List.copyOf(GAZES)) {
            if (!g.met && !g.who.isRemoved() && !g.player.isRemoved()) {
                g.looking = g.left <= g.from && Dread.meets(g.player, g.who) ? g.looking + 1 : 0;
                g.met = g.looking >= Dread.MEETS_FOR;
            }
            if (--g.left > 0 && !g.player.isRemoved() && !g.who.isRemoved()) continue;
            if (!GAZES.remove(g)) continue;
            if (g.player.isRemoved()) continue;
            boolean caught = g.met && !g.who.isRemoved() && Dread.looksAt(g.player, g.who, 25.0F);
            Dread.sendTo(g.player, DreadPayload.of(DreadPayload.STARE_END, g.who.getId(), caught ? 1.0F : 0.0F));
            g.end.accept(caught);
        }
    }

    private static void giant(Giant g) {
        if (g.who.isRemoved() || ++g.age >= GIANT_TICKS) {
            GIANTS.remove(g);
            return;
        }
        int in = g.age - FIRST_STEP, step = in / STEPS;
        if (in < 0 || step > 2) return;
        boolean left = step % 2 == 1;
        if (in % STEPS == 0) Dread.animate(g.who, left ? Dread.STOMP_LEFT : Dread.STOMP);
        if (in % STEPS != Dread.STOMP_LANDS) return;
        // Where his foot is, at that size.
        Vec3 side = Vec3.directionFromRotation(0, g.who.getYRot() + (left ? -90 : 90)).scale(0.13 * GIANT), ahead = Vec3.directionFromRotation(0, g.who.getYRot()).scale(0.1 * GIANT);
        Vec3 foot = g.who.position().add(side).add(ahead);
        WAVES.add(new Wave(g.level, foot));
        for (ServerPlayer p : g.level.players()) if (p.distanceToSqr(foot) < 96 * 96) Dread.wave(p, foot, ROLLS, ROLLS_FAR);
    }

    private static void wave(Wave w) {
        w.at += ROLLS;
        if (w.at > ROLLS_FAR) WAVES.remove(w);
        for (ServerPlayer p : w.level.players()) {
            Vec3 d = p.position().subtract(w.from);
            double far = d.multiply(1, 0, 1).length();
            if (p.isSpectator() || far > w.at + 0.4 || far < w.at - 1.2 || Math.abs(d.y) > 5 || w.over.contains(p.getUUID())) continue;
            // In the air when it passes: it rolls on under you.
            if (far < w.at - 0.7) w.over.add(p.getUUID());
            if (!p.onGround() || !w.over.add(p.getUUID())) continue;
            if (!hit(p, w.level, w.level.damageSources().magic(), 4.0F)) continue;
            softly(p);
            Vec3 out = d.multiply(1, 0, 1).normalize().scale(0.5);
            p.setDeltaMovement(p.getDeltaMovement().add(out.x, 0.7, out.z));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
            Dread.glass(p, 0.4F);
        }
    }

    private static void still(Still s) {
        if (s.who.isRemoved() || s.target.isRemoved() || !s.target.isAlive() || s.target.level() != s.level || ++s.age >= STILL_TICKS) {
            STILLS.remove(s);
            return;
        }
        s.who.setDeltaMovement(Vec3.ZERO);
        if (s.age < 34 || (s.age - 34) % STILL_STEP != 0) return;
        Vec3 to = s.target.position().subtract(s.who.position());
        double far = to.multiply(1, 0, 1).length();
        if (far < 2.6 && Math.abs(to.y) < 2.5) {
            // He has all the time in the world, and now he is here.
            STILLS.remove(s);
            Dread.still(s.target, s.who, 0);
            if (hit(s.target, s.level, s.level.damageSources().magic(), 6.0F)) {
                softly(s.target);
                Vec3 out = to.multiply(1, 0, 1).normalize().scale(1.1);
                s.target.setDeltaMovement(out.x, 0.45, out.z);
                s.target.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(s.target));
                Dread.glass(s.target, 0.8F);
            }
            return;
        }
        // Never the same step twice, but slower than you walk. A wall stops him.
        double next = Math.max(2.2, far - 1.9 - s.target.getRandom().nextDouble() * 0.9);
        Vec3 spot = stand(s.level, s.target.position(), to.multiply(-1, 0, -1).normalize(), next);
        if (spot == null || spot.distanceTo(s.who.position()) > 7 || s.target.position().distanceTo(spot) < 1.8) return;
        s.who.snapTo(spot.x, spot.y, spot.z, s.who.getYRot(), 0.0F);
        face(s.who, s.target);
    }

    /** He draws back, comes, can't turn once he is close, and is gone a few steps behind you. */
    private static void pass(Pass p) {
        if (p.who.isRemoved() || p.target.isRemoved() || !p.target.isAlive() || p.target.level() != p.who.level() || ++p.age > 120) {
            PASSES.remove(p);
            if (p.end != null) p.end.accept(false);
            return;
        }
        Vec3 to = p.target.position().subtract(p.who.position());
        if (p.age < 22) {
            face(p.who, p.target);
            Vec3 back = to.multiply(1, 0, 1).normalize().scale(-0.045);
            p.who.setPos(p.who.position().add(back));
            return;
        }
        if (p.age == 22) Dread.animate(p.who, Dread.LUNGE);
        if (p.way == null && to.length() < 3.2) p.way = to.normalize();
        Vec3 way = p.way == null ? to.normalize() : p.way;
        double speed = Math.min(0.95, 0.18 + (p.age - 22) * 0.09);
        p.who.setDeltaMovement(Vec3.ZERO);
        p.who.setPos(p.who.position().add(way.scale(speed)));
        if (p.way == null) face(p.who, p.target);
        boolean near = p.who.position().distanceTo(p.target.position()) < 1.15;
        if (near && !p.through) {
            p.through = true;
            Dread.sendTo(p.target, new DreadPayload(DreadPayload.THROUGH, p.who.getId(), 0.0F, 0.0F, way.x, way.y, way.z, ""));
            hit(p.target, (ServerLevel) p.who.level(), p.who.level().damageSources().freeze(), 2.0F);
            p.target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2, true, false, false), p.who);
        }
        if (p.way != null && ++p.after > 8) {
            PASSES.remove(p);
            Dread.animate(p.who, "auto");
            if (p.end != null) p.end.accept(p.through);
        }
    }

    /** Did it hit? Somebody in creative feels it as well, it just costs them nothing. */
    private static boolean hit(ServerPlayer p, ServerLevel level, net.minecraft.world.damagesource.DamageSource how, float damage) {
        if (HARMLESS.contains(p.getUUID()) || p.getAbilities().invulnerable) return true;
        // What he writes wears you down. What ends you is his eyes, or his hand.
        float most = Math.min(damage, p.getHealth() + p.getAbsorptionAmount() - 1.0F);
        return most <= 0.0F || p.hurtServer(level, how, most);
    }

    /** He throws you in the air. With little left in you, you come down softly: the fall isn't what kills you either. */
    private static void softly(ServerPlayer p) {
        if (p.getHealth() <= 8.0F) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, true, false, false));
    }

    /** From now on (or no longer) what he does to this player looks the same and costs nothing. */
    public static void harmless(ServerPlayer player, boolean on) {
        if (on) HARMLESS.add(player.getUUID());
        else HARMLESS.remove(player.getUUID());
    }

    private static boolean run(Cast c) {
        ServerLevel level = (ServerLevel) c.who.level();
        ServerPlayer p = c.target;
        // Aimed at you, and he can't see you: it finds nobody.
        if (c.script.command.aimed && !(c.who instanceof Mob mob ? mob.hasLineOfSight(p) : p.hasLineOfSight(c.who))) return false;
        switch (c.script.command) {
            case STRIKE -> STRIKES.add(new Strike(level, c.who, p, p.position(), 14, 2, 0.0));
            case BEHIND -> {
                Vec3 look = p.getViewVector(1.0F).multiply(1, 0, 1);
                if (look.lengthSqr() < 1.0E-3) look = Vec3.directionFromRotation(0, p.getYRot());
                Vec3 spot = stand(level, p.position(), look.normalize().scale(-1), 5.0);
                if (spot == null) return false;
                Dread.sendTracking(c.who, p, DreadPayload.of(DreadPayload.STEP_OUT, c.who.getId(), 0.0F));
                c.who.snapTo(spot.x, spot.y, spot.z, c.who.getYRot(), 0.0F);
                face(c.who, p);
            }
            case COME -> {
                Vec3 to = p.position().subtract(c.who.position()).multiply(1, 0, 1);
                Vec3 spot = stand(level, c.who.position(), to.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : to.normalize(), 5.0);
                if (spot == null) return false;
                Vec3 d = c.who.getEyePosition().subtract(spot.add(0, p.getEyeHeight(), 0));
                float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0F;
                p.stopRiding();
                p.teleportTo(level, spot.x, spot.y, spot.z, java.util.Set.of(), yaw, 0.0F, false);
                p.resetFallDistance();
            }
            case LIFT -> {
                p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 50, 2, true, false, false), c.who);
                softly(p);
            }
            case DARK -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 110, 0, true, false, false), c.who);
            case LIGHTS -> lights(level, p);
            case STORM -> {
                Dread.sky(p, 110, c.who.position());
                // Three at a time, one after another: there is always a way through.
                for (int i = 0; i < 3; i++) STRIKES.add(new Strike(level, c.who, p, near(level, p, 7.5, i + 1), 20 + i * 5, 6, 7.5));
            }
            case CRACK -> {
                Vec3 d = p.position().subtract(c.who.position()).multiply(1, 0, 1);
                double length = Math.min(26.0, d.length() + 4.0);
                Vec3 to = c.who.position().add(d.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : d.normalize().scale(length));
                Dread.crack(c.who, p, to, OPENS);
                SPLITS.add(new Split(level, c.who, c.who.position(), to));
            }
            case TURN -> {
                Vec3 d = c.who.position().subtract(p.position()).multiply(1, 0, 1);
                Dread.turn(p, c.who);
                // Half as far away as he was, or six steps: whichever is further.
                if (d.length() > 8.0) {
                    Vec3 spot = stand(level, p.position(), d.normalize(), Math.max(6.0, d.length() * 0.5));
                    if (spot != null) {
                        Dread.sendTracking(c.who, p, DreadPayload.of(DreadPayload.STEP_OUT, c.who.getId(), 0.0F));
                        c.who.snapTo(spot.x, spot.y, spot.z, c.who.getYRot(), 0.0F);
                        face(c.who, p);
                    }
                }
            }
            case GIANT -> {
                Dread.giant(c.who, p, GIANT_TICKS, GIANT);
                GIANTS.add(new Giant(level, c.who, p));
            }
            case FREEZE -> {
                Dread.still(p, c.who, STILL_TICKS);
                STILLS.add(new Still(level, c.who, p));
            }
            default -> { } // COPIES, SILENCE, NIGHT: only something the client sees or hears
        }
        return true;
    }

    /** Where the next one comes down: where you are, or somewhere round you. Every third one of a storm means you. */
    private static Vec3 near(ServerLevel level, ServerPlayer p, double spread, int n) {
        if (spread <= 0.0 || n % 3 == 0) return p.position();
        double a = p.getRandom().nextDouble() * Math.PI * 2, r = 2.5 + p.getRandom().nextDouble() * (spread - 2.5);
        double x = p.getX() + Math.cos(a) * r, z = p.getZ() + Math.sin(a) * r;
        BlockPos.MutableBlockPos pos = BlockPos.containing(x, p.getY() + 5, z).mutable();
        for (int i = 0; i < 12 && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty(); i++) pos.move(0, -1, 0);
        return new Vec3(x, pos.getY(), z);
    }

    private static void face(Entity who, Entity at) {
        who.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
        who.setYHeadRot(who.getYRot());
        who.setYBodyRot(who.getYRot());
    }

    /** Somewhere to stand about this far away in this direction, or a little nearer, or a little to the side. */
    private static @Nullable Vec3 stand(ServerLevel level, Vec3 from, Vec3 dir, double far) {
        for (double d = far; d >= 2.5; d -= 0.5) {
            for (double turn : new double[] {0, 0.35, -0.35, 0.7, -0.7}) {
                double x = from.x + (dir.x * Math.cos(turn) - dir.z * Math.sin(turn)) * d;
                double z = from.z + (dir.x * Math.sin(turn) + dir.z * Math.cos(turn)) * d;
                for (int dy : new int[] {0, 1, -1, 2, -2, -3}) {
                    BlockPos feet = BlockPos.containing(x, from.y + 0.1 + dy, z);
                    if (!level.getBlockState(feet.below()).isSolid()) continue;
                    if (!open(level, feet) || !open(level, feet.above())) continue;
                    return new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
                }
            }
        }
        return null;
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
    }

    private static void lights(ServerLevel level, ServerPlayer p) {
        List<BlockPos> torches = new ArrayList<>();
        BlockPos c = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-14, -7, -14), c.offset(14, 9, 14))) {
            BlockState s = level.getBlockState(pos);
            if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.SOUL_TORCH) || s.is(Blocks.SOUL_WALL_TORCH) || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_LANTERN)) {
                torches.add(pos.immutable());
            }
            if (torches.size() >= 200) break;
        }
        for (BlockPos pos : torches) p.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()));
        DARKS.add(new Dark(p, level, torches, 220));
    }
}
