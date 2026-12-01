package dev.leftbehind.dream;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.dream.Witness;
import dev.leftbehind.fx.HallucinationPayload;
import dev.leftbehind.story.SteveVoice;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What each player sees and hears on their own, more as he gets stronger: one of the witnesses standing where
 * they can't be, or him; a voice from the trees, in a voice you know, saying something they never said. Nobody else
 * sees it. Steve, if he's with you, can tell you're looking at something.
 */
public final class Hallucinations {
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    /** Steve says something about it a little after: player, and when. */
    private static final Map<UUID, Long> REMARK = new HashMap<>();
    private static int remarks;

    private Hallucinations() {}

    static void reset() {
        NEXT.clear();
        REMARK.clear();
    }

    static void tick(MinecraftServer server, Expedition ex, ServerLevel dream, @Nullable OriginalSteve steve, List<ServerPlayer> inside, long now) {
        if (now % 20 != 0 || ex.phase == Expedition.ARRIVING) return;
        LoreLedger ledger = LoreLedger.get(server);
        int lost = 0;
        int met = 0;
        for (Witnesses.Who w : Witnesses.Who.values()) {
            int s = ledger.stage(w);
            if (s == LoreLedger.POSSESSED || s == LoreLedger.KILLED) lost++;
            if (s != LoreLedger.UNMET) met++;
        }
        if (met == 0) return;
        float strength = DimensionInfluence.strength(server);
        for (ServerPlayer p : inside) {
            Long remark = REMARK.get(p.getUUID());
            if (remark != null && now >= remark) {
                REMARK.remove(p.getUUID());
                if (steve != null && steve.distanceTo(p) < 16 && !SteveVoice.isSpeaking(steve)) {
                    SteveVoice.steve(steve, Testimony.PHANTOM.get(remarks++ % Testimony.PHANTOM.size()).text());
                }
            }
            long next = NEXT.computeIfAbsent(p.getUUID(), k -> now + 20L * (70 + dream.getRandom().nextInt(80)));
            if (now < next) continue;
            if (Witnesses.busy() || DimensionInfluence.approaching() || Witnesses.herobrineIn(dream)) {
                NEXT.put(p.getUUID(), now + 20 * 30);
                continue;
            }
            float gap = Math.max(60f, 220f - 110f * strength - 25f * lost);
            NEXT.put(p.getUUID(), now + (long) (20 * (gap + dream.getRandom().nextInt(60))));
            if (dream.getRandom().nextFloat() < 0.55f) phantom(dream, ledger, p, strength, now);
            else call(dream, ledger, p);
        }
    }

    /** Someone standing out there, facing you. */
    public static boolean phantom(ServerLevel dream, LoreLedger ledger, ServerPlayer p, float strength, long now) {
        if (!ServerPlayNetworking.canSend(p, HallucinationPayload.TYPE)) return false;
        RandomSource random = dream.getRandom();
        List<Integer> kinds = new ArrayList<>();
        for (Witnesses.Who w : Witnesses.Who.values()) {
            int s = ledger.stage(w);
            if (s == LoreLedger.KILLED || s == LoreLedger.POSSESSED) {
                kinds.add(w.ordinal());
                kinds.add(w.ordinal());
            } else if (s != LoreLedger.UNMET) {
                kinds.add(w.ordinal());
            }
        }
        if (kinds.isEmpty() || random.nextFloat() < strength * 0.35f) kinds.add(HallucinationPayload.HIM);
        int kind = kinds.get(random.nextInt(kinds.size()));
        Vec3 at = spotAhead(dream, p, 18, 30);
        if (at == null) return false;
        float yaw = (float) Math.toDegrees(Math.atan2(-(p.getX() - at.x), p.getZ() - at.z));
        int state = kind == HallucinationPayload.HIM ? 0 : ledger.stage(Witnesses.Who.of(kind)) == LoreLedger.KILLED ? Witness.FALTERING : Witness.POSSESSED;
        ServerPlayNetworking.send(p, new HallucinationPayload(kind, state, at.x, at.y, at.z, yaw, 20 * 12));
        REMARK.put(p.getUUID(), now + 20 * 5);
        LeftBehind.LOGGER.info("{} sees {} at {}", p.getName().getString(), kind == HallucinationPayload.HIM ? "him" : Witnesses.Who.of(kind).title, BlockPos.containing(at));
        return true;
    }

    /** A voice from behind, saying their name or yours. */
    public static void call(ServerLevel dream, LoreLedger ledger, ServerPlayer p) {
        List<Testimony.Line> lines = new ArrayList<>();
        for (Testimony.Line line : Testimony.CALLS) {
            Witnesses.Who who = whoOf(line.voice());
            if (who != null && ledger.stage(who) != LoreLedger.UNMET) lines.add(line);
        }
        if (lines.isEmpty()) lines.addAll(Testimony.CALLS);
        Testimony.Line line = lines.get(dream.getRandom().nextInt(lines.size()));
        Witnesses.Who who = whoOf(line.voice());
        if (who == null) return;
        SteveVoice.whisperAs(p, null, who.title, who.color, line.text(), Witnesses.voiceKey(line.voice()));
    }

    static Witnesses.@Nullable Who whoOf(Testimony.@Nullable Voice v) {
        if (v == null) return null;
        for (Witnesses.Who w : Witnesses.Who.values()) if (w.voice == v || w.possessed == v) return w;
        return null;
    }

    /** Ground in front of the player, a little to one side, far enough not to be sure. */
    private static @Nullable Vec3 spotAhead(ServerLevel dream, ServerPlayer p, int min, int max) {
        RandomSource random = dream.getRandom();
        for (int i = 0; i < 10; i++) {
            float yaw = p.getYRot() + (random.nextFloat() - 0.5f) * 70f;
            double d = min + random.nextDouble() * (max - min);
            double x = p.getX() - Math.sin(Math.toRadians(yaw)) * d;
            double z = p.getZ() + Math.cos(Math.toRadians(yaw)) * d;
            int bx = Mth.floor(x);
            int bz = Mth.floor(z);
            if (!dream.hasChunkAt(new BlockPos(bx, 0, bz))) continue;
            int y = dream.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
            BlockState below = dream.getBlockState(new BlockPos(bx, y - 1, bz));
            if (below.isAir() || !below.getFluidState().isEmpty() || Math.abs(y - p.getY()) > 12) continue;
            if (DreamWorld.wallDistance(bx, bz) <= 2) continue;
            return new Vec3(bx + 0.5, y, bz + 0.5);
        }
        return null;
    }

    /** For the test command. */
    public static boolean force(ServerLevel dream, ServerPlayer p, boolean seen) {
        LoreLedger ledger = LoreLedger.get(dream.getServer());
        if (seen) return phantom(dream, ledger, p, 1f, dream.getGameTime());
        call(dream, ledger, p);
        return true;
    }
}
