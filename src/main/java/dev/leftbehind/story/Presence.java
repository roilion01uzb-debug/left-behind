package dev.leftbehind.story;

import dev.dread.api.Dread;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Something is always near, and you never find it. Each player has a presence level from 0 to 1: it rises in thick
 * trees, in the dark, underground and when Steve is far away, and the act sets how high it can go. The client hears
 * it as a low drone and sees the edges of the screen close in. Now and then it does something: a twig snaps behind
 * you, a tree shakes as if something went through it, footsteps keep pace with yours, something breathes, a shape
 * passes the corner of your eye, and late in the story a figure stands between the trees until you look at it.
 */
public final class Presence {
    private static final Map<UUID, Float> LEVEL = new HashMap<>();
    private static final Map<UUID, Float> SENT = new HashMap<>();
    private static final Map<UUID, Float> FOREST = new HashMap<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    private Presence() {}

    public static void resetTransient() {
        LEVEL.clear();
        SENT.clear();
        FOREST.clear();
        NEXT.clear();
    }

    public static float get(ServerPlayer player) {
        return LEVEL.getOrDefault(player.getUUID(), 0f);
    }

    /** For the test: makes the next event come now. */
    public static void soon(ServerPlayer player) {
        NEXT.put(player.getUUID(), 0L);
    }

    /** Once a second, from the story director. */
    static void second(ServerLevel level, SteveMemory memory, long time) {
        OriginalSteve steve = StoryDirector.findSteve(level);
        for (ServerPlayer player : level.players()) {
            UUID id = player.getUUID();
            if (time % 40 == 0 || !FOREST.containsKey(id)) FOREST.put(id, forest(level, player));
            float target = target(level, memory, player, steve, FOREST.get(id));
            float now = LEVEL.getOrDefault(id, 0f);
            // It comes on slowly and leaves slowly.
            now += (target - now) * (target > now ? 0.06f : 0.1f);
            if (now < 0.01f) now = 0f;
            LEVEL.put(id, now);
            float sent = SENT.getOrDefault(id, -1f);
            if (Math.abs(sent - now) > 0.04f || now == 0f && sent != 0f) {
                SENT.put(id, now);
                Fx.presence(player, now);
            }
            if (now < 0.25f || Tunnels.active(player)) continue;
            long next = NEXT.computeIfAbsent(id, k -> time + 20 * 20);
            if (time < next || Order.live(level)) continue;
            RandomSource random = level.getRandom();
            NEXT.put(id, time + (long) (20 * (20 + random.nextInt(35)) / Math.max(0.35f, now)));
            happen(level, memory, player, steve, now, FOREST.get(id), random);
        }
    }

    private static float target(ServerLevel level, SteveMemory memory, ServerPlayer player, @Nullable OriginalSteve steve, float forest) {
        if (player.isSpectator() || memory.flag("herobrine_gone") || level.dimension() != Level.OVERWORLD || StoryDirector.isHunted(player)
                || Scenes.busy() || memory.counter("act") < 1) return 0f;
        boolean dark = level.isDarkOutside() || level.getMaxLocalRawBrightness(player.blockPosition()) < 6;
        boolean under = player.getY() < 50 && !level.canSeeSky(player.blockPosition());
        boolean alone = steve == null || steve.distanceToSqr(player) > 24 * 24;
        float v = forest * (dark ? 0.85f : 0.3f) + (dark ? 0.15f : 0f) + (under ? 0.25f : 0f);
        if (!alone) v *= 0.6f;
        // The less Steve holds together, the more there is out there.
        if (memory.sanity < 40f) v += 0.1f;
        int act = memory.act();
        float cap = act == 1 ? 0.45f : act == 2 ? 0.65f : act == 3 ? 0.85f : 1f;
        // Somebody walking behind you in a tunnel has its own, stronger version of this (Tunnels, Dread.presence).
        return Tunnels.active(player) ? 0f : Mth.clamp(v, 0f, cap);
    }

    /** 0 in the open, 1 deep in the trees: logs and leaves around you, and leaves over your head. */
    private static float forest(ServerLevel level, ServerPlayer player) {
        BlockPos at = player.blockPosition();
        int n = 0;
        for (int dx = -8; dx <= 8; dx += 2) {
            for (int dz = -8; dz <= 8; dz += 2) {
                for (int dy = -1; dy <= 8; dy += 3) {
                    BlockState st = level.getBlockState(at.offset(dx, dy, dz));
                    if (st.is(BlockTags.LEAVES) || st.is(BlockTags.LOGS)) n++;
                }
            }
        }
        boolean canopy = false;
        for (int dy = 2; dy < 12 && !canopy; dy++) canopy = level.getBlockState(at.above(dy)).is(BlockTags.LEAVES);
        return Mth.clamp(n / 45f + (canopy ? 0.25f : 0f), 0f, 1f);
    }

    private static void happen(ServerLevel level, SteveMemory memory, ServerPlayer player, @Nullable OriginalSteve steve, float now, float forest,
                               RandomSource random) {
        int act = memory.act();
        int roll = random.nextInt(100);
        String what;
        // Now and then in the dark, once he has been out here for a while: it isn't one pair of eyes.
        if (act >= 2 && now > 0.5f && level.isDarkOutside() && random.nextInt(4) == 0 && memory.cooldown("presence_eyes", level.getGameTime(), 20 * 60 * 25)) {
            Dread.watched(player, 170 + random.nextInt(80), 9 + random.nextInt(8));
            what = "eyes";
        } else if (forest > 0.3f && roll < 30) what = twig(level, player, random) ? "twig" : null;
        else if (forest > 0.3f && roll < 55) what = shake(level, player, random) ? "shake" : null;
        else if (act >= 2 && roll < 70 && Notice.get(player) >= Notice.Level.FOLLOWING.from) what = Haunt.force(level, player, "footsteps") ? "steps" : null;
        else if (now > 0.55f && roll < 80) what = breath(player) ? "breath" : null;
        else if (act >= 2 && now > 0.45f && roll < 92) what = edge(player, random) ? "edge" : null;
        else if (act >= 3 && now > 0.65f && forest > 0.3f && memory.cooldown("presence_figure", level.getGameTime(), 20 * 60 * 8)) {
            what = figure(level, player, random) ? "figure" : null;
        } else what = twig(level, player, random) ? "twig" : null;
        if (what == null) return;
        dev.leftbehind.LeftBehind.LOGGER.info("Presence: {} for {} ({})", what, player.getName().getString(), Math.round(now * 100));
        memory.addCounter("presence_events", 1);
        if (memory.counter("presence_events") == 6) StoryLog.beat(level.getServer(), player, "presence");
        // Steve hears it too, if he's with you.
        if (steve != null && !steve.inEpisode() && steve.distanceToSqr(player) < 16 * 16 && random.nextInt(3) == 0) {
            Reactions.story(steve, "presence", 240, "Did you hear that? ...Keep walking. Don't run. Running makes it worse.",
                    "There's something in the trees. It's been there the whole time.", "Don't look for it. It likes it when you look for it.",
                    "It's not him. It's... the part of him that stays behind.");
        }
    }

    /** A twig snaps behind you, a little to one side, on the ground. */
    private static boolean twig(ServerLevel level, ServerPlayer player, RandomSource random) {
        Vec3 at = behind(level, player, random, 9 + random.nextInt(8), 70);
        if (at == null) return false;
        Fx.soundTo(player, at, ModSounds.TWIG, SoundSource.AMBIENT, 1.0f, 0.85f + random.nextFloat() * 0.3f);
        return true;
    }

    /** A tree off to the side shakes, as if something went through it: leaves fall, the branches rustle. */
    private static boolean shake(ServerLevel level, ServerPlayer player, RandomSource random) {
        Vec3 look = player.getViewVector(1f);
        BlockPos center = player.blockPosition();
        for (int attempt = 0; attempt < 40; attempt++) {
            BlockPos p = center.offset(random.nextInt(29) - 14, random.nextInt(9) + 1, random.nextInt(29) - 14);
            if (p.distSqr(center) < 7 * 7) continue;
            BlockState st = level.getBlockState(p);
            if (!st.is(BlockTags.LEAVES)) continue;
            Vec3 to = Vec3.atCenterOf(p).subtract(player.getEyePosition()).normalize();
            // Not where you're looking: you turn, and it's already still.
            if (look.dot(to) > 0.5) continue;
            Vec3 c = Vec3.atCenterOf(p);
            level.sendParticles(player, new BlockParticleOption(ParticleTypes.BLOCK, st), false, true, c.x, c.y, c.z, 18, 1.2, 0.8, 1.2, 0.05);
            level.sendParticles(player, ParticleTypes.FALLING_SPORE_BLOSSOM, false, true, c.x, c.y, c.z, 4, 1.0, 0.5, 1.0, 0.0);
            Fx.soundTo(player, c, ModSounds.RUSTLE, SoundSource.AMBIENT, 1.0f, 0.8f + random.nextFloat() * 0.3f);
            return true;
        }
        return false;
    }

    private static boolean breath(ServerPlayer player) {
        Fx.soundTo(player, Fx.behind(player, 2.2), ModSounds.BREATH, SoundSource.AMBIENT, 0.35f, 0.8f);
        return true;
    }

    /** Something passes the corner of your eye: on the screen edge, with a rush of air on that side. */
    private static boolean edge(ServerPlayer player, RandomSource random) {
        boolean right = random.nextBoolean();
        Fx.edge(player, right);
        float yaw = (float) Math.toRadians(player.getYRot() + (right ? 75 : -75));
        Vec3 side = player.position().add(-Math.sin(yaw) * 4, 1.2, Math.cos(yaw) * 4);
        Fx.soundTo(player, side, ModSounds.PASS, SoundSource.AMBIENT, 0.8f, 0.9f + random.nextFloat() * 0.2f);
        return true;
    }

    /** Late on: a figure between the trees, off to one side. Look straight at it and it isn't there. */
    private static boolean figure(ServerLevel level, ServerPlayer player, RandomSource random) {
        if (!ServerPlayNetworking.canSend(player, HallucinationPayload.TYPE)) return false;
        float side = random.nextBoolean() ? 1 : -1;
        for (int attempt = 0; attempt < 12; attempt++) {
            float yaw = (float) Math.toRadians(player.getYRot() + side * (50 + random.nextInt(25)));
            double d = 18 + random.nextInt(9);
            int x = Mth.floor(player.getX() - Math.sin(yaw) * d);
            int z = Mth.floor(player.getZ() + Math.cos(yaw) * d);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - player.getBlockY()) > 6) continue;
            BlockPos feet = new BlockPos(x, y, z);
            if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) continue;
            float face = (float) Math.toDegrees(Math.atan2(x + 0.5 - player.getX(), player.getZ() - (z + 0.5)));
            ServerPlayNetworking.send(player, new HallucinationPayload(HallucinationPayload.HIM, HallucinationPayload.SHY, x + 0.5, y, z + 0.5,
                    face, 20 * 10));
            return true;
        }
        return false;
    }

    /** A spot on the ground behind you (more than {@code minAngle} degrees from where you look). */
    private static @Nullable Vec3 behind(ServerLevel level, ServerPlayer player, RandomSource random, double d, int minAngle) {
        for (int attempt = 0; attempt < 10; attempt++) {
            float off = minAngle + random.nextInt(180 - minAngle + 1);
            float yaw = (float) Math.toRadians(player.getYRot() + (random.nextBoolean() ? off : -off));
            double x = player.getX() - Math.sin(yaw) * d;
            double z = player.getZ() + Math.cos(yaw) * d;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
            if (Math.abs(y - player.getY()) > 8) continue;
            return new Vec3(x, y + 0.2, z);
        }
        return null;
    }
}
