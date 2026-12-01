package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.registry.ModBlocks;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.StoryDirector;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Herobrine's hold on the World That Left Behind.
 *
 * <p>He doesn't simply appear in here. He comes: something moves towards you from a long way off, and the world
 * notices before you do. The animals leave. The moths come down. The Cairn sits back down. The birds stop, then
 * the wind, and the last thing you can hear is Steve breathing. Torches near him go out; only amber light holds.
 * In the Woods, the chalk marks you left stop pointing the way they did. Then he is standing there.
 *
 * <p>Everything here is server side: what you hear is real sound, sent to you, and the creatures react to where
 * he really is.
 */
public final class DimensionInfluence {
    /** Somewhere he is coming from, before he shows himself. */
    private static @Nullable Vec3 presence;
    private static @Nullable UUID presenceFor;
    private static long presenceSince;
    private static int approaches;
    private static final Map<UUID, Long> NEXT_AMBIENCE = new HashMap<>();
    private static final Map<UUID, Long> NEXT_BREATH = new HashMap<>();

    private DimensionInfluence() {}

    public static void reset() {
        presence = null;
        presenceFor = null;
        approaches = 0;
        NEXT_AMBIENCE.clear();
        NEXT_BREATH.clear();
    }

    // ---- what the rest of the mod asks ----------------------------------------------------------

    /** Where he is (or where he's coming from), if it is within range of this spot. */
    public static @Nullable Vec3 threat(Level level, Vec3 pos, double range) {
        Herobrine h = StoryDirector.activeHerobrine();
        if (h != null && h.isAlive() && h.level() == level && h.position().distanceToSqr(pos) < range * range) return h.position();
        if (presence != null && DreamWorld.is(level) && presence.distanceToSqr(pos) < range * range) return presence;
        return null;
    }

    /** How quiet the world is around this player: 0 normal, 1 nothing but breathing. */
    public static float hush(ServerPlayer player) {
        Vec3 t = threat(player.level(), player.position(), 72);
        if (t == null) return 0f;
        double d = Math.sqrt(t.distanceToSqr(player.position()));
        return (float) Mth.clamp(1.0 - (d - 22) / 46.0, 0, 1);
    }

    /** Evening or night in the dream. */
    public static boolean night(@Nullable MinecraftServer server) {
        if (server == null) return false;
        Expedition ex = Expedition.get(server);
        return ex.active && ex.phase >= Expedition.FADING;
    }

    /** How strong he is in here: more each crossing, and every time he wins one. */
    public static float strength(MinecraftServer server) {
        Expedition ex = Expedition.get(server);
        SteveMemory memory = SteveMemory.get(server);
        LoreLedger ledger = LoreLedger.get(server);
        int held = 0;
        for (Witnesses.Who who : Witnesses.Who.values()) if (ledger.stage(who) == LoreLedger.POSSESSED) held++;
        // Every one of them he still holds makes him stronger in here, and every one he took for good, more.
        return Mth.clamp(0.25f + 0.1f * ex.crossings + 0.08f * memory.counter("herobrine_strength") + 0.05f * held, 0f, 1f);
    }

    public static boolean approaching() {
        return presence != null;
    }

    /**
     * Starts him coming towards this player from far off. He shows himself when he is close enough to be seen.
     * Players resting at the Wayfarer's Shelter are left alone while the afternoon lasts.
     */
    public static boolean approach(ServerLevel dream, ServerPlayer target) {
        if (presence != null || StoryDirector.activeHerobrine() != null) return false;
        double a = dream.getRandom().nextDouble() * Math.PI * 2;
        Vec3 from = target.position().add(Math.cos(a) * 72, 0, Math.sin(a) * 72);
        int fx = Mth.clamp(Mth.floor(from.x), -DreamWorld.HALF + 8, DreamWorld.HALF - 8);
        int fz = Mth.clamp(Mth.floor(from.z), -DreamWorld.HALF + 8, DreamWorld.HALF - 8);
        presence = new Vec3(fx + 0.5, target.getY(), fz + 0.5);
        presenceFor = target.getUUID();
        presenceSince = dream.getGameTime();
        approaches++;
        LeftBehind.LOGGER.info("He is coming towards {} in the dream, from {}", target.getName().getString(), BlockPos.containing(presence));
        return true;
    }

    // ---- every tick of a crossing ---------------------------------------------------------------

    static void tick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        long t = now - ex.phaseStart;
        // When he comes, in the afternoon: once on the first crossing, twice later. At dusk, always.
        if (ex.phase == Expedition.EXPLORING && !inside.isEmpty()) {
            boolean due = ex.crossings <= 1 ? t == 20L * 60 * 4 + 30 * 20 : (t == 20L * 60 * 2 || t == 20L * 60 * 5 + 30 * 20);
            // Not while one of the witnesses is telling, or fighting him: he is already here, in them.
            if (due && !Witnesses.busy()) {
                ServerPlayer p = pick(dream, inside);
                if (p != null) approach(dream, p);
            }
        } else if (ex.phase == Expedition.FADING && t == 20 * 15 && !inside.isEmpty()) {
            ServerPlayer p = inside.get(dream.getRandom().nextInt(inside.size()));
            approach(dream, p);
        }
        if (presence != null) movePresence(server, dream, inside, now);
        if (now % 20 == 0) {
            Vec3 at = presence;
            Herobrine h = StoryDirector.activeHerobrine();
            if (h != null && h.level() == dream) at = h.position();
            if (at != null) snuffLights(dream, at);
        }
        for (ServerPlayer p : inside) ambience(dream, p, steve, now);
    }

    private static @Nullable ServerPlayer pick(ServerLevel dream, List<ServerPlayer> inside) {
        List<ServerPlayer> open = inside.stream().filter(p -> !DreamPlaces.SHELTER.contains(p.getBlockX(), p.getBlockZ(), 3)).toList();
        if (open.isEmpty()) return null;
        return open.get(dream.getRandom().nextInt(open.size()));
    }

    private static void movePresence(MinecraftServer server, ServerLevel dream, List<ServerPlayer> inside, long now) {
        ServerPlayer target = null;
        for (ServerPlayer p : inside) if (p.getUUID().equals(presenceFor)) target = p;
        if (target == null || StoryDirector.activeHerobrine() != null) {
            presence = null;
            return;
        }
        Vec3 to = target.position().subtract(presence).multiply(1, 0, 1);
        double d = to.length();
        double speed = 0.06 + 0.05 * strength(server);
        if (d > 1) presence = presence.add(to.scale(speed / d));
        int ground = dream.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(presence.x), Mth.floor(presence.z));
        presence = new Vec3(presence.x, Math.max(ground, 1), presence.z);
        // Close enough to be seen: there he is, standing where the quiet came from.
        if (d < 30 || now - presenceSince > 20 * 70) {
            BlockPos at = BlockPos.containing(presence);
            presence = null;
            presenceFor = null;
            StoryDirector.spawnHerobrineWatchingAt(dream, target, at);
        }
    }

    /** Torches, lanterns and fires near him go out. Amber lanterns don't. */
    private static void snuffLights(ServerLevel dream, Vec3 at) {
        BlockPos center = BlockPos.containing(at);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-7, -3, -7), center.offset(7, 4, 7))) {
            BlockState s = dream.getBlockState(p);
            if (s.isAir() || s.is(ModBlocks.AMBER_LANTERN) || DreamPlaces.SHELTER.contains(p.getX(), p.getZ(), 3)) continue;
            boolean light = s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN) || s.is(Blocks.SOUL_TORCH)
                    || s.is(Blocks.SOUL_WALL_TORCH) || s.is(Blocks.SOUL_LANTERN) || s.is(Blocks.COPPER_TORCH) || s.is(Blocks.COPPER_WALL_TORCH)
                    || (s.getBlock() instanceof CampfireBlock && s.getValue(CampfireBlock.LIT));
            if (!light) continue;
            double d = p.distSqr(center);
            if (d < bestD) {
                bestD = d;
                best = p.immutable();
            }
        }
        if (best == null) return;
        BlockState s = dream.getBlockState(best);
        if (s.getBlock() instanceof CampfireBlock) dream.setBlockAndUpdate(best, s.setValue(CampfireBlock.LIT, false));
        else dream.removeBlock(best, false);
        dream.sendParticles(ParticleTypes.SMOKE, best.getX() + 0.5, best.getY() + 0.6, best.getZ() + 0.5, 8, 0.1, 0.1, 0.1, 0.01);
        Fx.sound(dream, Vec3.atCenterOf(best), ModSounds.TORCH_OUT, SoundSource.BLOCKS, 0.8f, 1.0f);
    }

    /**
     * The sound of each region, sent to each player, fading out as he gets closer. When it has gone completely,
     * Steve's breathing is all that is left.
     */
    private static void ambience(ServerLevel dream, ServerPlayer p, @Nullable OriginalSteve steve, long now) {
        float hush = hush(p);
        UUID id = p.getUUID();
        if (hush < 0.7f && now >= NEXT_AMBIENCE.getOrDefault(id, 0L)) {
            NEXT_AMBIENCE.put(id, now + 90 + dream.getRandom().nextInt(160));
            DreamWorld.Region region = DreamWorld.region(p.getBlockX(), p.getBlockZ());
            boolean night = night(dream.getServer());
            Holder<SoundEvent> sound = switch (region) {
                case PARADISE -> night ? ModSounds.DREAM_CRICKETS : ModSounds.DREAM_BIRDS;
                case WOODS -> ModSounds.DREAM_LEAVES;
                case HELL -> ModSounds.DREAM_EMBERS;
                case REMAINS -> ModSounds.DREAM_VOID_WIND;
            };
            double a = dream.getRandom().nextDouble() * Math.PI * 2;
            Vec3 at = p.position().add(Math.cos(a) * 9, 3, Math.sin(a) * 9);
            Fx.soundTo(p, at, sound, SoundSource.AMBIENT, 0.9f * (1f - hush), 0.92f + dream.getRandom().nextFloat() * 0.16f);
        }
        if (hush > 0.6f && now >= NEXT_BREATH.getOrDefault(id, 0L)) {
            NEXT_BREATH.put(id, now + 70 + dream.getRandom().nextInt(30));
            if (steve != null && steve.distanceToSqr(p) < 14 * 14) {
                Fx.soundTo(p, steve.getEyePosition(), ModSounds.STEVE_BREATHING, SoundSource.PLAYERS, 0.7f, 1.0f);
            } else {
                Fx.soundTo(p, p.getEyePosition(), ModSounds.STEVE_BREATHING, SoundSource.PLAYERS, 0.35f, 0.92f);
            }
        }
        if (now % 40 == 0) {
            if (hush > 0.05f) Fx.dread(p, hush * 0.5f);
            // In the Woods, the paths stop being where you left them.
            if (hush > 0.3f && DreamWorld.region(p.getBlockX(), p.getBlockZ()) == DreamWorld.Region.WOODS) turnChalk(dream, p);
        }
    }

    private static void turnChalk(ServerLevel dream, ServerPlayer p) {
        BlockPos c = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-12, -4, -12), c.offset(12, 4, 12))) {
            BlockState s = dream.getBlockState(pos);
            if (s.is(ModBlocks.CHALK_MARK) && dream.getRandom().nextInt(3) == 0) {
                dream.setBlock(pos, s.setValue(HorizontalDirectionalBlock.FACING, s.getValue(HorizontalDirectionalBlock.FACING).getClockWise()), 2);
                return;
            }
        }
    }
}
