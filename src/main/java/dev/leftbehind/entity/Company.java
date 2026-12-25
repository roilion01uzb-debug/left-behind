package dev.leftbehind.entity;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What each player is in the middle of, worked out from what they really do: walking somewhere, fighting, mining,
 * chopping, building, farming, or nothing much. Steve decides what to do from this first (see {@link SteveWork}): he
 * walks when you walk, fights when you fight, digs when you dig, and only gets on with his own life when you've settled.
 */
public final class Company {
    public enum Doing { TRAVEL, FIGHT, MINE, CHOP, BUILD, FARM, REST }

    private static final class Track {
        final ArrayDeque<Vec3> trail = new ArrayDeque<>();
        final ArrayDeque<Long> stone = new ArrayDeque<>();
        final ArrayDeque<Long> logs = new ArrayDeque<>();
        final ArrayDeque<Long> placed = new ArrayDeque<>();
        final ArrayDeque<Long> crops = new ArrayDeque<>();
        long fought = -100000;
        @Nullable Block with;
        long restingSince = -1;
    }

    private static final Map<UUID, Track> TRACKS = new HashMap<>();
    /** Seconds of walking he looks back over. */
    private static final int TRAIL = 12;

    private Company() {}

    public static void reset() {
        TRACKS.clear();
    }

    private static Track track(UUID id) {
        return TRACKS.computeIfAbsent(id, k -> new Track());
    }

    // ---- what they do -------------------------------------------------------------------------

    public static void broke(ServerPlayer player, BlockState state) {
        long now = player.level().getGameTime();
        Track t = track(player.getUUID());
        if (state.is(BlockTags.LOGS)) add(t.logs, now);
        else if (state.is(BlockTags.CROPS)) add(t.crops, now);
        else if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) add(t.stone, now);
    }

    public static void placed(ServerPlayer player, Block block) {
        long now = player.level().getGameTime();
        Track t = track(player.getUUID());
        BlockState state = block.defaultBlockState();
        if (state.is(BlockTags.CROPS)) {
            add(t.crops, now);
            return;
        }
        // A torch on the way down a mine isn't building.
        if (state.getLightEmission() > 0) return;
        add(t.placed, now);
        t.with = block;
    }

    private static void add(ArrayDeque<Long> times, long now) {
        times.addLast(now);
        while (times.size() > 12) times.removeFirst();
    }

    /** Once a second. */
    public static void second(ServerLevel level) {
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            Track t = track(p.getUUID());
            t.trail.addLast(p.position());
            while (t.trail.size() > TRAIL) t.trail.removeFirst();
            LivingEntity hit = p.getLastHurtMob();
            if (hit instanceof Enemy && hit.isAlive() && p.tickCount - p.getLastHurtMobTimestamp() < 100 && hit.distanceToSqr(p) < 20 * 20) t.fought = now;
            LivingEntity by = p.getLastHurtByMob();
            if (by instanceof Enemy && by.isAlive() && p.tickCount - p.getLastHurtByMobTimestamp() < 100 && by.distanceToSqr(p) < 20 * 20) t.fought = now;
            if (doing(p) == Doing.TRAVEL || doing(p) == Doing.FIGHT) t.restingSince = -1;
            else if (t.restingSince < 0) t.restingSince = now;
        }
    }

    // ---- what that makes it -------------------------------------------------------------------

    public static Doing doing(ServerPlayer p) {
        Track t = TRACKS.get(p.getUUID());
        if (t == null) return Doing.REST;
        long now = p.level().getGameTime();
        if (now - t.fought < 100) return Doing.FIGHT;
        if (covered(t) > 20) return Doing.TRAVEL;
        if (recent(t.logs, now, 300) >= 2) return Doing.CHOP;
        if (recent(t.stone, now, 240) >= 3) return Doing.MINE;
        if (recent(t.placed, now, 400) >= 4) return Doing.BUILD;
        if (recent(t.crops, now, 300) >= 2) return Doing.FARM;
        return Doing.REST;
    }

    /** How long (in ticks) they've been around the same place. */
    public static long settledFor(ServerPlayer p) {
        Track t = TRACKS.get(p.getUUID());
        return t == null || t.restingSince < 0 ? 0 : p.level().getGameTime() - t.restingSince;
    }

    /** What they've been building with. */
    public static @Nullable Block buildingWith(ServerPlayer p) {
        Track t = TRACKS.get(p.getUUID());
        return t == null ? null : t.with;
    }

    /** Down in the rock: no sky, and well under the surface. */
    public static boolean underground(ServerPlayer p) {
        ServerLevel level = p.level();
        if (level.canSeeSky(p.blockPosition().above())) return false;
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ());
        return p.getBlockY() < top - 8;
    }

    /** Straight-line distance between where they were and where they are, sideways. Pacing around a house doesn't count. */
    private static double covered(Track t) {
        if (t.trail.size() < 4) return 0;
        Vec3 a = t.trail.peekFirst();
        Vec3 b = t.trail.peekLast();
        // Shorter memory for someone who has just started: 4 seconds of running is a start.
        double d = Math.hypot(b.x - a.x, b.z - a.z);
        if (d <= 20 && t.trail.size() >= 5) {
            Vec3[] all = t.trail.toArray(new Vec3[0]);
            Vec3 c = all[all.length - 5];
            double lately = Math.hypot(b.x - c.x, b.z - c.z);
            if (lately > 13) return 21;
            // Stopped: the walk is over, even if the last twelve seconds were a long way.
            if (lately < 1.5) return 0;
        } else if (t.trail.size() >= 5) {
            Vec3[] all = t.trail.toArray(new Vec3[0]);
            Vec3 c = all[all.length - 5];
            if (Math.hypot(b.x - c.x, b.z - c.z) < 1.5) return 0;
        }
        return d;
    }

    private static int recent(ArrayDeque<Long> times, long now, long within) {
        int n = 0;
        for (long at : times) if (now - at <= within) n++;
        return n;
    }
}
