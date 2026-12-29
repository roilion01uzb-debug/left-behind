package dev.leftbehind.story;

import dev.dread.api.Dread;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Company;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Somebody walks behind you in the tunnels. One thing, from start to end, that you can work out and do something about:
 * <ol>
 *   <li><b>Far off</b>: steps a long way back, the way you came. Then nearer.</li>
 *   <li><b>Behind you</b>: he walks when you walk. When you stop, he takes one more step.</li>
 *   <li><b>The lights</b>: the torches you passed go out, the farthest first, coming towards you.</li>
 *   <li><b>There</b>: he's standing in the dark where the light stops. Look at him and he's gone, and the lights are back.</li>
 * </ol>
 * Turn round and walk at him before that, and he goes: that's the way to be rid of him, and the journal says so.
 *
 * <p>Everything is for that one player only. No block changes in the world: the torches only look out to them.
 */
public final class Tunnels {
    private Tunnels() {}

    public enum Stage { IDLE, FAR, BEHIND, LIGHTS, THERE }

    private static final class Walk {
        Stage stage = Stage.IDLE;
        /** When this stage started, and when the next walk may start. */
        long at;
        long next;
        /** Where they've been, a point every block or so, newest last. */
        final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        double stride;
        int still;
        int stops;
        int steps;
        /** Steps he still takes after they've stopped, and when. */
        final ArrayDeque<Long> late = new ArrayDeque<>();
        /** How far they've walked back at him, in blocks. */
        double facing;
        boolean spoke;
        List<BlockPos> toGo = new ArrayList<>();
        final List<BlockPos> out = new ArrayList<>();
        @Nullable Vec3 figure;
        int looked;
        @Nullable Vec3 last;
    }

    private static final Map<UUID, Walk> WALKS = new HashMap<>();

    static void resetTransient() {
        WALKS.clear();
    }

    /** Something is going on down here for them: nothing else should happen on top of it. */
    public static boolean active(ServerPlayer player) {
        Walk w = WALKS.get(player.getUUID());
        return w != null && w.stage != Stage.IDLE;
    }

    /** For testing. */
    public static Stage stage(ServerPlayer player) {
        Walk w = WALKS.get(player.getUUID());
        return w == null ? Stage.IDLE : w.stage;
    }

    /** How strongly they should feel him, 0 to 1. */
    static float near(ServerPlayer player) {
        return switch (stage(player)) {
            case IDLE -> 0f;
            case FAR -> 0.35f;
            case BEHIND -> 0.6f;
            case LIGHTS -> 0.85f;
            case THERE -> 1f;
        };
    }

    /** Once a second: who is down there, and is it time. */
    static void second(ServerLevel level, SteveMemory memory, long time) {
        for (ServerPlayer player : level.players()) {
            UUID id = player.getUUID();
            Walk w = WALKS.get(id);
            boolean below = !player.isSpectator() && Caves.underground(level, player);
            if (!below) {
                if (w != null && level.canSeeSky(player.blockPosition().above())) {
                    end(level, player, w, "left");
                    WALKS.remove(id);
                }
                continue;
            }
            if (w == null) {
                w = new Walk();
                // A few minutes of nothing first. That's when you stop listening.
                w.next = time + 20L * (memory.act() <= 1 ? 240 : 150) + level.getRandom().nextInt(20 * 90);
                WALKS.put(id, w);
            }
            if (w.stage != Stage.IDLE) {
                Dread.presence(player, near(player), w.figure != null ? w.figure : back(w, 8));
                continue;
            }
            if (time < w.next || Order.live(level) || Notice.level(player) == Notice.Level.NONE) continue;
            if (memory.act() < 1 || memory.flag("herobrine_gone") || StoryDirector.isHunted(player) || StoryDirector.activeHerobrine() != null
                    || Scenes.busy() || Caves.busy(player) || Company.doing(player) == Company.Doing.FIGHT || length(w) < 14) continue;
            begin(player, w, time);
        }
    }

    /** For testing: one now. */
    public static boolean force(ServerPlayer player) {
        Walk w = WALKS.computeIfAbsent(player.getUUID(), k -> new Walk());
        if (w.stage != Stage.IDLE) return false;
        begin(player, w, player.level().getGameTime());
        return true;
    }

    private static void begin(ServerPlayer player, Walk w, long time) {
        Haunt.hush(player, 100);
        w.stops = 0;
        w.steps = 0;
        w.still = 0;
        w.stride = 0;
        w.facing = 0;
        w.spoke = false;
        w.looked = 0;
        w.late.clear();
        stage(player, w, Stage.FAR, time);
    }

    private static void stage(ServerPlayer player, Walk w, Stage stage, long time) {
        w.stage = stage;
        w.at = time;
        LeftBehind.LOGGER.info("Tunnel: {} for {}", stage, player.getGameProfile().name());
    }

    /** Every tick. */
    public static void tick(MinecraftServer server) {
        if (WALKS.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Walk w = WALKS.get(player.getUUID());
            if (w == null) continue;
            ServerLevel level = player.level();
            long time = level.getGameTime();
            Vec3 at = player.position();
            double moved = w.last == null ? 0 : Math.hypot(at.x - w.last.x, at.z - w.last.z);
            w.last = at;
            if (moved > 8) w.trail.clear(); // teleported
            if (w.trail.isEmpty() || w.trail.peekLast().distanceToSqr(at) > 1.0) {
                if (!retrace(w.trail, at)) w.trail.addLast(at);
                while (w.trail.size() > 48) w.trail.pollFirst();
            }
            if (w.stage == Stage.IDLE) continue;
            if (!player.isAlive() || StoryDirector.isHunted(player) || StoryDirector.activeHerobrine() != null) {
                end(level, player, w, "interrupted");
                continue;
            }
            long t = time - w.at;
            boolean walking = moved > 0.03;
            w.still = walking ? 0 : w.still + 1;
            if (w.stage != Stage.THERE && facedDown(level, player, w, moved)) {
                // His steps, quick, going away.
                Vec3 from = back(w, 9);
                Vec3 to = back(w, 24);
                for (int i = 0; i < 3; i++) step(level, player, from.lerp(to, i / 2.0), 0.6f - i * 0.15f);
                if (w.spoke || w.stage == Stage.LIGHTS) whisper(player, HerobrineMind.facedDown(player));
                end(level, player, w, "faced");
                continue;
            }
            switch (w.stage) {
                case FAR -> {
                    if (t == 1) Fx.soundTo(player, back(w, 30), ModSounds.FAR_STEPS, SoundSource.HOSTILE, 0.7f, 0.9f);
                    if (t == 90) Fx.soundTo(player, back(w, 18), ModSounds.FAR_STEPS, SoundSource.HOSTILE, 0.9f, 1.0f);
                    if (t >= 180) stage(player, w, Stage.BEHIND, time);
                }
                case BEHIND -> behind(level, player, w, moved, walking, time, t);
                case LIGHTS -> {
                    if (t % 24 != 12) break;
                    if (w.toGo.isEmpty()) {
                        there(level, player, w, time);
                        break;
                    }
                    BlockPos torch = w.toGo.removeFirst();
                    if (!light(level.getBlockState(torch))) break;
                    player.connection.send(new ClientboundBlockUpdatePacket(torch, Blocks.AIR.defaultBlockState()));
                    w.out.add(torch);
                    Fx.soundTo(player, Vec3.atCenterOf(torch), ModSounds.TORCH_OUT, SoundSource.HOSTILE, 1.0f, 0.9f + player.getRandom().nextFloat() * 0.2f);
                }
                case THERE -> {
                    boolean looking = w.figure != null && sees(level, player, w.figure);
                    w.looked = looking ? w.looked + 1 : 0;
                    if (t % 50 == 20 && w.figure != null) Fx.soundTo(player, w.figure, ModSounds.BREATH, SoundSource.HOSTILE, 0.8f, 0.8f);
                    // The figure goes by itself once it's been looked at (HallucinationPayload.DARK); this is what comes with it.
                    if (w.looked >= 30 || t > 20 * 14) {
                        Fx.soundTo(player, w.figure == null ? Fx.behind(player, 3) : w.figure, ModSounds.VANISH, SoundSource.HOSTILE, 0.7f, 0.8f);
                        end(level, player, w, w.looked >= 30 ? "seen" : "gone");
                        if (Dread.hasClient(player)) Dread.frames(player, 14);
                        else Fx.blackout(player, 5);
                    }
                }
                default -> { }
            }
        }
    }

    private static void behind(ServerLevel level, ServerPlayer player, Walk w, double moved, boolean walking, long time, long t) {
        // He gets closer the longer it goes on.
        double gap = Mth.clamp(9.0 - w.steps * 0.18, 4.0, 9.0);
        if (walking) {
            w.stride += moved;
            if (w.stride > 2.1) {
                w.stride = 0;
                w.steps++;
                step(level, player, back(w, gap), 0.55f);
            }
        } else if (w.still == 7 && w.steps > w.stops * 4) {
            // You stopped. He didn't, quite.
            w.stops++;
            w.late.add(time + 5);
            if (w.stops >= 2) w.late.add(time + 15);
        }
        if (!w.late.isEmpty() && time >= w.late.peekFirst()) {
            w.late.pollFirst();
            step(level, player, back(w, gap - 1), 0.65f);
            w.steps++;
        }
        if (!w.spoke && (w.stops >= 2 && w.still == 45 || w.steps == 22)) {
            w.spoke = true;
            whisper(player, HerobrineMind.behindYou(player));
        }
        if (w.steps >= 28 || t > 20 * 70 || w.stops >= 3 && w.still > 50) {
            w.toGo = torches(level, player);
            stage(player, w, Stage.LIGHTS, time);
        }
    }

    /** Where the light stops: he's standing there, on the way you came. */
    private static void there(ServerLevel level, ServerPlayer player, Walk w, long time) {
        stage(player, w, Stage.THERE, time);
        w.figure = null;
        Vec3[] trail = w.trail.toArray(new Vec3[0]);
        for (int i = trail.length - 1; i >= 0; i--) {
            Vec3 p = trail[i];
            double d = p.distanceTo(player.position());
            if (d < 9 || d > 20) continue;
            BlockPos feet = BlockPos.containing(p);
            if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;
            if (!clear(level, player, p)) continue;
            w.figure = p;
            if (d > 11) break;
        }
        if (w.figure == null) {
            // No straight look back from here. Right behind you, then.
            Fx.soundTo(player, Fx.behind(player, 1.6), ModSounds.BREATH, SoundSource.HOSTILE, 1.0f, 0.8f);
            return;
        }
        float face = (float) Math.toDegrees(Math.atan2(w.figure.x - player.getX(), player.getZ() - w.figure.z));
        if (ServerPlayNetworking.canSend(player, HallucinationPayload.TYPE)) {
            ServerPlayNetworking.send(player, new HallucinationPayload(HallucinationPayload.HIM, HallucinationPayload.DARK,
                    w.figure.x, w.figure.y, w.figure.z, face, 20 * 14));
        }
        Fx.soundTo(player, w.figure, ModSounds.PRESENCE, SoundSource.HOSTILE, 0.8f, 0.7f);
    }

    /** They turned round and are walking at him: a few steps of that and he's not there any more. */
    private static boolean facedDown(ServerLevel level, ServerPlayer player, Walk w, double moved) {
        if (w.stage == Stage.FAR || w.trail.size() < 4) return false;
        Vec3 to = back(w, 6).subtract(player.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1) return false;
        Vec3 look = player.getViewVector(1f).multiply(1, 0, 1).normalize();
        // Turning away again starts it over. Standing still, looking, doesn't count either way.
        double dot = look.dot(to.normalize());
        if (dot < 0.2) w.facing = 0;
        else if (dot > 0.6) w.facing += moved;
        return w.facing > 4.5;
    }

    private static void end(ServerLevel level, ServerPlayer player, Walk w, String how) {
        // (Not when he has come for them himself: that would stop his stare.)
        if (w.stage != Stage.IDLE && !how.equals("interrupted")) Dread.stop(player);
        // The lights were never out.
        for (BlockPos pos : w.out) player.connection.send(new ClientboundBlockUpdatePacket(level, pos));
        w.out.clear();
        w.toGo.clear();
        w.late.clear();
        w.figure = null;
        if (w.stage == Stage.IDLE) return;
        boolean told = w.stage != Stage.FAR && !how.equals("interrupted") && !how.equals("left");
        w.stage = Stage.IDLE;
        SteveMemory memory = SteveMemory.get(level.getServer());
        int gap = 20 * 60 * (memory.act() <= 1 ? 14 : memory.act() == 2 ? 10 : 7);
        w.next = level.getGameTime() + gap + level.getRandom().nextInt(gap / 2);
        LeftBehind.LOGGER.info("Tunnel: over for {} ({})", player.getGameProfile().name(), how);
        if (!told) return;
        memory.addCounter("tunnel_walks", 1);
        boolean faced = how.equals("faced");
        if (faced) Notice.lower(player, 12f);
        else Notice.raise(player, 9f, Notice.Why.IGNORED);
        StoryLog.beat(level.getServer(), player, faced ? "tunnel+" : "tunnel-");
        if (memory.setFlag("tunnel_walk")) Journal.unlock(level.getServer(), "note_tunnel");
        OriginalSteve steve = StoryDirector.findSteve(level);
        if (steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 16 * 16) {
            if (how.equals("faced")) {
                Reactions.story(steve, "tunnel", 60, "You walked right at him. And he went. I never thought of that.", "That's it. That's how you do it. You don't let him stay behind you.");
            } else {
                Reactions.story(steve, "tunnel", 60, "He walks when you walk. Next time, turn around. Walk at him.", "I heard it too. Two of us, and three people walking.");
            }
        }
    }

    // ---- helpers ----------------------------------------------------------------------------------

    private static void whisper(ServerPlayer player, String line) {
        dev.leftbehind.entity.Herobrine.whisper(player, line);
    }

    /** A footstep on whatever the floor is there. */
    private static void step(ServerLevel level, ServerPlayer player, Vec3 at, float volume) {
        BlockPos feet = BlockPos.containing(at.x, at.y + 0.1, at.z);
        BlockState floor = level.getBlockState(feet.below());
        if (floor.isAir()) floor = level.getBlockState(player.blockPosition().below());
        var type = floor.getSoundType();
        Fx.soundTo(player, at, BuiltInRegistries.SOUND_EVENT.wrapAsHolder(type.getStepSound()), SoundSource.HOSTILE, volume, type.getPitch() * 0.85f);
    }

    /** The point this many blocks back along the way they came. */
    private static Vec3 back(Walk w, double blocks) {
        Vec3[] trail = w.trail.toArray(new Vec3[0]);
        if (trail.length == 0) return w.last == null ? Vec3.ZERO : w.last;
        Vec3 p = trail[trail.length - 1];
        double left = blocks;
        for (int i = trail.length - 2; i >= 0; i--) {
            double d = trail[i].distanceTo(p);
            if (d >= left) return p.lerp(trail[i], left / d);
            left -= d;
            p = trail[i];
        }
        return p;
    }

    private static double length(Walk w) {
        double d = 0;
        Vec3 p = null;
        for (Vec3 v : w.trail) {
            if (p != null) d += p.distanceTo(v);
            p = v;
        }
        return d;
    }

    /** Walking back along it takes it up again, so "the way they came" is always still behind them. */
    private static boolean retrace(ArrayDeque<Vec3> trail, Vec3 at) {
        Vec3[] all = trail.toArray(new Vec3[0]);
        for (int i = Math.max(0, all.length - 10); i < all.length - 1; i++) {
            if (all[i].distanceToSqr(at) > 1.3 * 1.3) continue;
            for (int gone = all.length - 1; gone > i; gone--) trail.pollLast();
            return true;
        }
        return false;
    }

    private static boolean light(BlockState state) {
        return state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH) || state.is(Blocks.SOUL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH)
                || state.is(Blocks.LANTERN);
    }

    /** The lights behind them, the farthest first. */
    private static List<BlockPos> torches(ServerLevel level, ServerPlayer player) {
        List<BlockPos> found = new ArrayList<>();
        BlockPos center = player.blockPosition();
        Vec3 look = player.getViewVector(1f).multiply(1, 0, 1).normalize();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-18, -5, -18), center.offset(18, 5, 18))) {
            if (!light(level.getBlockState(pos))) continue;
            Vec3 to = Vec3.atCenterOf(pos).subtract(player.position()).multiply(1, 0, 1);
            if (to.lengthSqr() > 4 && look.dot(to.normalize()) > 0.3) continue;
            found.add(pos.immutable());
        }
        found.sort(Comparator.comparingDouble((BlockPos p) -> p.distSqr(center)).reversed());
        // The last few of them, up to the one beside you.
        return new ArrayList<>(found.size() > 6 ? found.subList(found.size() - 6, found.size()) : found);
    }

    private static boolean clear(ServerLevel level, ServerPlayer player, Vec3 feet) {
        return level.clip(new ClipContext(player.getEyePosition(), feet.add(0, 1.6, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    private static boolean sees(ServerLevel level, ServerPlayer player, Vec3 feet) {
        Vec3 to = feet.add(0, 1.4, 0).subtract(player.getEyePosition());
        return player.getViewVector(1f).dot(to.normalize()) > 0.93 && clear(level, player, feet);
    }
}
