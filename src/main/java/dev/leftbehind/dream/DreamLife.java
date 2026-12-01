package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.dream.Amberwing;
import dev.leftbehind.entity.dream.Bramblefox;
import dev.leftbehind.entity.dream.Burrower;
import dev.leftbehind.entity.dream.Cairn;
import dev.leftbehind.entity.dream.HollowOwl;
import dev.leftbehind.entity.dream.Thornboar;
import dev.leftbehind.registry.ModEntities;
import java.util.List;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The animals of the World That Left Behind: who lives where, and keeping each region alive around the players
 * without filling it up. Places get their own residents the first time anyone comes near (the Cairns of the Sealed
 * Foundation, the foxes in their dens); the rest wander in and out around you.
 */
public final class DreamLife {
    /** Spawned to keep a region alive; cleared away again when nobody is near. */
    public static final String WILD = "leftbehind_wild";

    private DreamLife() {}

    public static void register() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel server && DreamWorld.is(level)) {
                Cairn.disturb(server, pos, player);
                Burrower.noise(server, pos);
            }
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level instanceof ServerLevel server && DreamWorld.is(level) && server.getBlockEntity(hit.getBlockPos()) instanceof Container) {
                Cairn.disturb(server, hit.getBlockPos(), player);
            }
            return InteractionResult.PASS;
        });
    }

    public static void reset() {
        Burrower.reset();
    }

    static void tick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (now % 20 != 7) return;
        for (ServerPlayer p : inside) {
            for (DreamPlaces.Place place : DreamPlaces.ALL) {
                if (place.contains(p.getBlockX(), p.getBlockZ(), 48) && ex.find("life_" + place.id())) settle(dream, place);
            }
        }
        if (now % 60 == 7) {
            for (ServerPlayer p : inside) wander(dream, ex, p);
        }
        if (now % 400 == 7) clearAway(dream, inside);
    }

    // ---- the residents of each place ------------------------------------------------------------

    private static void settle(ServerLevel dream, DreamPlaces.Place place) {
        int x = place.x();
        int z = place.z();
        switch (place.id()) {
            case "sealed_foundation" -> {
                cairn(dream, x - 3, z - 5);
                cairn(dream, x + 3, z - 5);
            }
            case "abandoned_mine" -> {
                cairn(dream, x + 20, z);
                for (int i = 0; i < 2; i++) {
                    Burrower b = spawn(ModEntities.BURROWER, dream, x + dream.getRandom().nextInt(17) - 8, z + 8 + dream.getRandom().nextInt(8), false);
                    if (b != null) b.bury();
                }
            }
            case "den_1", "den_2", "den_3" -> {
                int n = 1 + dream.getRandom().nextInt(2);
                for (int i = 0; i < n; i++) {
                    Bramblefox fox = spawn(ModEntities.BRAMBLEFOX, dream, x + 2 + i, z + 1, false);
                    if (fox != null) fox.setDen(place.center());
                }
            }
            case "forgotten_farm", "house_of_four", "ranas_garden", "foundation_pyramid" -> spawn(ModEntities.STONEBACK, dream, x + 6, z + 7, false);
            case "quiet_lake" -> {
                spawn(ModEntities.STONEBACK, dream, x + place.radius() + 2, z, false);
                spawn(ModEntities.MOSSBACK, dream, x - place.radius() - 3, z + 2, false);
                spawn(ModEntities.MOSSBACK, dream, x - place.radius() - 4, z - 2, false);
            }
            case "amberwing_hollows" -> {
                for (int i = 0; i < 7; i++) {
                    Amberwing a = spawn(ModEntities.AMBERWING, dream, x + dream.getRandom().nextInt(13) - 6, z + dream.getRandom().nextInt(13) - 6, false);
                    if (a != null) a.setAnchor(place.center());
                }
            }
            case "lookout" -> herd(dream, x + 18, z + 10, false);
            case "unfinished_bridge" -> {
                HollowOwl owl = spawn(ModEntities.HOLLOW_OWL, dream, 110, -100, false);
                if (owl != null) owl.setCenter(new Vec3(110, 86, -100));
            }
            case "hall_of_maps" -> {
                HollowOwl owl = spawn(ModEntities.HOLLOW_OWL, dream, x, z + 10, false);
                if (owl != null) owl.setCenter(new Vec3(x, place.y() + 2, z));
            }
            default -> { }
        }
    }

    private static void cairn(ServerLevel dream, int x, int z) {
        Cairn c = spawn(ModEntities.CAIRN, dream, x, z, false);
        if (c != null) c.setHome(c.blockPosition());
    }

    private static void herd(ServerLevel dream, int x, int z, boolean wild) {
        for (int i = 0; i < 2; i++) spawn(ModEntities.THORNBOAR, dream, x + i * 2, z, wild);
        int young = 1 + dream.getRandom().nextInt(2);
        for (int i = 0; i < young; i++) {
            Thornboar b = spawn(ModEntities.THORNBOAR, dream, x + 1, z + 2 + i, wild);
            if (b != null) b.setBaby(true);
        }
    }

    // ---- animals coming and going around a player -----------------------------------------------

    private static void wander(ServerLevel dream, Expedition ex, ServerPlayer p) {
        DreamWorld.Region region = DreamWorld.region(p.getBlockX(), p.getBlockZ());
        boolean night = ex.phase >= Expedition.FADING;
        AABB near = p.getBoundingBox().inflate(48, 32, 48);
        // The moths lead the way out once there is one.
        BlockPos gate = Crossing.awakeGate(dream.getServer());
        if (gate != null && count(dream, ModEntities.AMBERWING, p.getBoundingBox().inflate(28, 16, 28)) < 4) {
            Vec3 toward = Vec3.atCenterOf(gate).subtract(p.position()).multiply(1, 0, 1);
            if (toward.length() > 20) {
                Vec3 at = p.position().add(toward.normalize().scale(10 + dream.getRandom().nextInt(10)));
                Amberwing a = spawn(ModEntities.AMBERWING, dream, Mth.floor(at.x), Mth.floor(at.z), true);
                if (a != null) a.setAnchor(gate);
            }
        }
        if (dream.getRandom().nextInt(3) != 0) return;
        switch (region) {
            case PARADISE -> {
                if (count(dream, ModEntities.MOSSBACK, near) < 4) around(dream, p, ModEntities.MOSSBACK);
                else if (count(dream, ModEntities.STONEBACK, near) < 2) around(dream, p, ModEntities.STONEBACK);
                else if (count(dream, ModEntities.AMBERWING, near) < 3) around(dream, p, ModEntities.AMBERWING);
            }
            case WOODS -> {
                if (count(dream, ModEntities.MOSSBACK, near) < 2) around(dream, p, ModEntities.MOSSBACK);
                else if (count(dream, ModEntities.THORNBOAR, near) < 3 && dream.getRandom().nextInt(3) == 0) {
                    BlockPos at = spot(dream, p, 26, 40);
                    if (at != null) herd(dream, at.getX(), at.getZ(), true);
                } else if (count(dream, ModEntities.BRAMBLEFOX, near) < 2) around(dream, p, ModEntities.BRAMBLEFOX);
                else if (night && count(dream, ModEntities.BURROWER, near) < 1) burrower(dream, p);
            }
            case HELL -> {
                if (count(dream, ModEntities.BURROWER, near) < (night ? 3 : 2)) burrower(dream, p);
            }
            case REMAINS -> {
                if (count(dream, ModEntities.HOLLOW_OWL, p.getBoundingBox().inflate(64, 48, 64)) < (night ? 2 : 1)) {
                    BlockPos at = spot(dream, p, 30, 50);
                    if (at != null) {
                        HollowOwl owl = spawn(ModEntities.HOLLOW_OWL, dream, at.getX(), at.getZ(), true);
                        if (owl != null) {
                            owl.setPos(owl.getX(), at.getY() + 16, owl.getZ());
                            owl.setCenter(new Vec3(at.getX(), at.getY(), at.getZ()));
                        }
                    }
                }
            }
        }
    }

    private static void burrower(ServerLevel dream, ServerPlayer p) {
        BlockPos at = spot(dream, p, 14, 24);
        if (at == null) return;
        Burrower b = spawn(ModEntities.BURROWER, dream, at.getX(), at.getZ(), true);
        if (b != null) b.bury();
    }

    private static void around(ServerLevel dream, ServerPlayer p, EntityType<? extends Mob> type) {
        BlockPos at = spot(dream, p, 24, 44);
        if (at != null) spawn(type, dream, at.getX(), at.getZ(), true);
    }

    /** Somewhere on dry ground in a ring round the player, in the same region, behind them if possible. */
    private static @Nullable BlockPos spot(ServerLevel dream, ServerPlayer p, int min, int max) {
        DreamWorld.Region region = DreamWorld.region(p.getBlockX(), p.getBlockZ());
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        for (int i = 0; i < 10; i++) {
            double a = dream.getRandom().nextDouble() * Math.PI * 2;
            double dx = Math.cos(a);
            double dz = Math.sin(a);
            if (i < 6 && dx * look.x + dz * look.z > 0.3) continue;
            int d = min + dream.getRandom().nextInt(max - min);
            int x = p.getBlockX() + (int) (dx * d);
            int z = p.getBlockZ() + (int) (dz * d);
            if (!DreamWorld.inside(x, z) || DreamWorld.region(x, z) != region || DreamWorld.wallDistance(x, z) < 3) continue;
            if (!dream.hasChunkAt(new BlockPos(x, 0, z))) continue;
            int y = dream.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos ground = new BlockPos(x, y - 1, z);
            if (y <= 2 || !dream.getBlockState(ground).getFluidState().isEmpty() || dream.getBlockState(ground).isAir()) continue;
            return new BlockPos(x, y, z);
        }
        return null;
    }

    private static int count(ServerLevel dream, EntityType<?> type, AABB box) {
        return dream.getEntities(type, box, e -> e.isAlive()).size();
    }

    private static <T extends Mob> @Nullable T spawn(EntityType<T> type, ServerLevel dream, int x, int z, boolean wild) {
        if (!dream.hasChunkAt(new BlockPos(x, 0, z))) return null;
        int y = dream.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (y <= 1) return null;
        T mob = type.create(dream, EntitySpawnReason.NATURAL);
        if (mob == null) return null;
        mob.snapTo(x + 0.5, y, z + 0.5, dream.getRandom().nextFloat() * 360f, 0f);
        mob.finalizeSpawn(dream, dream.getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.NATURAL, null);
        if (wild) mob.addTag(WILD);
        else mob.setPersistenceRequired();
        dream.addFreshEntity(mob);
        return mob;
    }

    /** Wild animals nobody is near any more go back to wherever they came from. */
    private static void clearAway(ServerLevel dream, List<ServerPlayer> inside) {
        int removed = 0;
        for (var e : dream.getAllEntities()) {
            if (!(e instanceof Mob mob) || !mob.entityTags().contains(WILD)) continue;
            boolean near = false;
            for (ServerPlayer p : inside) if (p.distanceToSqr(mob) < 96 * 96) near = true;
            if (!near) {
                mob.discard();
                removed++;
            }
        }
        if (removed > 0) LeftBehind.LOGGER.debug("Cleared {} animals nobody was near in the dream", removed);
    }
}
