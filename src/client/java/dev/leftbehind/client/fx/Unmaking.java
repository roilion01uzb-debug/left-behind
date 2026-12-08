package dev.leftbehind.client.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Nothing Left: the world comes apart, piece by piece, from the horizon in towards you. It only happens on this
 * screen. The server never changes a block, so the world is all still there, and the next time anyone joins (or the
 * host runs /steve restore) it comes back whole.
 */
public final class Unmaking {
    /** A piece of the world, and when it goes. */
    private record Piece(int sx, int sy, int sz, long at) {}

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    /** Each piece crumbles over this many ticks, a quarter of it at a time. */
    private static final int CRUMBLE = 8;

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final List<Piece> CRUMBLING = new ArrayList<>();
    private static long started = -1;
    private static long ticks;
    private static int total;
    private static boolean done;

    private Unmaking() {}

    public static void start(int seconds) {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null || client.player == null) return;
        reset();
        ticks = 0;
        total = Math.max(20, seconds * 20);
        int cx = SectionPos.blockToSectionCoord(client.player.getBlockX());
        int cy = SectionPos.blockToSectionCoord(client.player.getBlockY());
        int cz = SectionPos.blockToSectionCoord(client.player.getBlockZ());
        int reach = Math.min(12, client.options.getEffectiveRenderDistance() + 1);
        Random random = new Random(cx * 31L + cz);
        List<double[]> order = new ArrayList<>();
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx + x, cz + z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (int sy = level.getMinSectionY(); sy <= level.getMaxSectionY(); sy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir()) continue;
                    // The far edge goes first, the ground under your feet last; and never quite in a neat ring.
                    double d = Math.sqrt(x * x + (sy - cy) * (sy - cy) * 0.6 + z * z) + random.nextDouble() * 1.6;
                    order.add(new double[]{cx + x, sy, cz + z, d});
                }
            }
        }
        if (order.isEmpty()) return;
        order.sort((a, b) -> Double.compare(b[3], a[3]));
        double far = order.getFirst()[3];
        // Slowly at first, then faster: the last few seconds take everything that's left.
        int span = total - 40;
        for (double[] o : order) {
            double t = 1.0 - o[3] / Math.max(1.0, far);
            long at = Math.round(Math.pow(Math.max(0.0, t), 0.7) * span);
            PIECES.add(new Piece((int) o[0], (int) o[1], (int) o[2], at));
        }
        PIECES.sort((a, b) -> Long.compare(a.at(), b.at()));
        started = level.getGameTime();
    }

    public static boolean active() {
        return started >= 0 && !done;
    }

    /** How far it has gone, 0 to 1, for the screen to darken with it. */
    public static float progress() {
        if (started < 0) return 0.0F;
        return done ? 1.0F : Math.min(1.0F, ticks / (float) total);
    }

    public static void tick(Minecraft client) {
        if (started < 0 || done) return;
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            reset();
            return;
        }
        if (client.isPaused()) return;
        ticks++;
        while (!PIECES.isEmpty() && PIECES.getFirst().at() <= ticks) {
            CRUMBLING.add(new Piece(PIECES.getFirst().sx(), PIECES.getFirst().sy(), PIECES.getFirst().sz(), ticks));
            PIECES.removeFirst();
        }
        for (int i = CRUMBLING.size() - 1; i >= 0; i--) {
            Piece p = CRUMBLING.get(i);
            long age = ticks - p.at();
            if (age % (CRUMBLE / 4) != 0) continue;
            int pass = (int) (age / (CRUMBLE / 4));
            crumble(level, client, p, pass);
            if (pass >= 3) CRUMBLING.remove(i);
        }
        // Everything that moves goes too, as the edge passes it. Not you.
        double edge = edge(client);
        List<Entity> gone = new ArrayList<>();
        for (Entity e : level.entitiesForRendering()) {
            if (e == client.player || e == client.getCameraEntity()) continue;
            if (e.distanceTo(client.player) > edge) gone.add(e);
        }
        for (Entity e : gone) {
            for (int k = 0; k < 6; k++) {
                level.addParticle(ParticleTypes.ASH, e.getX(), e.getY() + level.getRandom().nextDouble() * e.getBbHeight(), e.getZ(), 0, 0, 0);
            }
            level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
        }
        if (ticks >= total && PIECES.isEmpty() && CRUMBLING.isEmpty()) done = true;
    }

    /** About how far out the world still is. */
    private static double edge(Minecraft client) {
        if (PIECES.isEmpty()) return 0.0;
        Piece next = PIECES.getFirst();
        double dx = next.sx() * 16 + 8 - client.player.getX();
        double dz = next.sz() * 16 + 8 - client.player.getZ();
        return Math.sqrt(dx * dx + dz * dz) + 8;
    }

    /** Takes one quarter of a piece away, so it falls apart instead of blinking out. */
    private static void crumble(ClientLevel level, Minecraft client, Piece p, int pass) {
        LevelChunk chunk = level.getChunkSource().getChunk(p.sx(), p.sz(), ChunkStatus.FULL, false);
        if (chunk == null) return;
        int index = level.getSectionIndexFromSectionY(p.sy());
        if (index < 0 || index >= chunk.getSections().length) return;
        LevelChunkSection section = chunk.getSection(index);
        int bx = p.sx() * 16;
        int by = p.sy() * 16;
        int bz = p.sz() * 16;
        boolean near = client.player.distanceToSqr(bx + 8, by + 8, bz + 8) < 56 * 56;
        int ash = 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (pass < 3 && ((x * 7 + y * 13 + z * 5 + (x ^ z) * 3) & 3) != pass) continue;
                    BlockState state = section.getBlockState(x, y, z);
                    if (state.isAir()) continue;
                    section.setBlockState(x, y, z, AIR, false);
                    if (state.hasBlockEntity()) chunk.removeBlockEntity(at.set(bx + x, by + y, bz + z));
                    if (near && ash < 10 && level.getRandom().nextInt(40) == 0) {
                        ash++;
                        level.addParticle(ParticleTypes.ASH, bx + x + 0.5, by + y + 0.5, bz + z + 0.5, 0, -0.02, 0);
                        level.addParticle(ParticleTypes.LARGE_SMOKE, bx + x + 0.5, by + y + 0.5, bz + z + 0.5, 0, 0.01, 0);
                    }
                }
            }
        }
        level.setSectionDirtyWithNeighbors(p.sx(), p.sy(), p.sz());
    }

    public static void reset() {
        PIECES.clear();
        CRUMBLING.clear();
        started = -1;
        ticks = 0;
        done = false;
    }
}
