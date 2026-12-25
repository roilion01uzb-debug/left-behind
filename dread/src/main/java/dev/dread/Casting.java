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

        Strike(ServerLevel level, Entity who, ServerPlayer target, Vec3 at, int in, int more) {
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

    private static final class Gaze {
        final ServerPlayer player;
        final Entity who;
        final Consumer<Boolean> end;
        int left;

        Gaze(ServerPlayer player, Entity who, int left, Consumer<Boolean> end) {
            this.player = player;
            this.who = who;
            this.left = left;
            this.end = end;
        }
    }

    private Casting() {}

    static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Casting::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            CASTS.clear();
            STRIKES.clear();
            DARKS.clear();
            GAZES.clear();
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

    public static boolean casting(Entity who) {
        return CASTS.containsKey(who.getUUID());
    }

    public static void interrupt(Entity who) {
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
        GAZES.removeIf(g -> g.player == player);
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
            if (s.target.isRemoved() || s.target.level() != s.level) continue;
            Dread.bolt(s.target, s.at, false);
            for (ServerPlayer p : s.level.players()) if (p != s.target && p.distanceToSqr(s.at) < 96 * 96) Dread.bolt(p, s.at, false);
            for (ServerPlayer p : s.level.players()) {
                if (p.distanceToSqr(s.at) < 2.3 * 2.3 && !p.isSpectator()) {
                    p.hurtServer(s.level, s.level.damageSources().lightningBolt(), 6.0F);
                }
            }
            if (s.more > 0) STRIKES.add(new Strike(s.level, s.who, s.target, s.target.position(), 15, s.more - 1));
        }
        for (Iterator<Dark> it = DARKS.iterator(); it.hasNext(); ) {
            Dark d = it.next();
            boolean gone = d.player.isRemoved() || d.player.level() != d.level;
            if (!gone && --d.left > 0) continue;
            if (!gone) for (BlockPos pos : d.torches) d.player.connection.send(new ClientboundBlockUpdatePacket(d.level, pos));
            it.remove();
        }
        for (Gaze g : List.copyOf(GAZES)) {
            if (--g.left > 0 && !g.player.isRemoved() && !g.who.isRemoved()) continue;
            if (!GAZES.remove(g)) continue;
            if (g.player.isRemoved()) continue;
            boolean caught = !g.who.isRemoved() && Dread.looksAt(g.player, g.who, 40.0F);
            Dread.sendTo(g.player, DreadPayload.of(DreadPayload.STARE_END, g.who.getId(), caught ? 1.0F : 0.0F));
            g.end.accept(caught);
        }
    }

    private static boolean run(Cast c) {
        ServerLevel level = (ServerLevel) c.who.level();
        ServerPlayer p = c.target;
        // Aimed at you, and he can't see you: it finds nobody.
        if (c.script.command.aimed && !(c.who instanceof Mob mob ? mob.hasLineOfSight(p) : p.hasLineOfSight(c.who))) return false;
        switch (c.script.command) {
            case STRIKE -> STRIKES.add(new Strike(level, c.who, p, p.position(), 14, 2));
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
            case LIFT -> p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 50, 2, true, false, false), c.who);
            case DARK -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 110, 0, true, false, false), c.who);
            case LIGHTS -> lights(level, p);
            default -> { } // COPIES, SILENCE, NIGHT: only something the client sees or hears
        }
        return true;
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
