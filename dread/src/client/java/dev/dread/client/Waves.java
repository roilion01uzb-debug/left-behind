package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The ground rolls like water: something far too heavy came down, and a ring of it runs outward from there. It is the ground
 * that is really there, every block of it lifted as the ring goes through and set down again, and the dust that comes off it.
 */
public final class Waves {
    private static final List<Wave> WAVES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** How wide the ring is to each side, how high it lifts a block, and how far from you it is still drawn block by block. */
    private static final float WIDE = 1.9F, HIGH = 0.85F, NEAR = 19.0F;
    private static final int MOST = 420;

    /** A block of the ground, and how far it is from where it began. */
    private record Piece(MovingBlockRenderState state, BlockPos pos, float far) {}

    private static final class Wave {
        final Vec3 from;
        final float speed, reach;
        float at, atO;
        boolean over;
        List<Piece> pieces = List.of();

        Wave(Vec3 from, float speed, float reach) {
            this.from = from;
            this.speed = speed;
            this.reach = reach;
        }

        float high(float far, float at) {
            float d = (far - at) / WIDE;
            if (d <= -1.0F || d >= 1.0F) return 0.0F;
            float c = Mth.cos(d * Mth.HALF_PI), left = 1.0F - at / reach;
            return HIGH * c * c * (0.35F + 0.65F * left);
        }
    }

    private Waves() {}

    static void begin(Vec3 from, float speed, float reach) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        WAVES.add(new Wave(from, speed, reach));
        float near = Mth.clamp(1.5F - (float) from.distanceTo(mc.player.position()) / 34.0F, 0.0F, 1.0F);
        DreadSoundPlayer.at(DreadSounds.CRACK_OPEN, from, 0.58F + RANDOM.nextFloat() * 0.06F, 7.0F);
        DreadSoundPlayer.at(DreadSounds.DEBRIS_THROW, from, 0.62F + RANDOM.nextFloat() * 0.08F, 5.0F);
        DreadShake.jolt(2.6F * near);
        Cracks.star(from, 3.6F);
        Fumes.burst(from, 2.4F);
        Debris.burst(from, 22, 1.5);
    }

    public static int count() {
        return WAVES.size();
    }

    static void reset() {
        WAVES.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            Wave w = it.next();
            w.atO = w.at;
            w.at += w.speed;
            if (w.at > w.reach || mc.player == null) {
                it.remove();
                continue;
            }
            collect(mc, w);
            Vec3 me = mc.player.position().subtract(w.from).multiply(1, 0, 1);
            double far = me.length(), toward = Math.atan2(me.z, me.x);
            // The dust comes off the front of it, most of it where you'll see it.
            for (int i = 0; i < 5; i++) {
                double a = i < 3 ? toward + (RANDOM.nextDouble() - 0.5) * 1.5 : RANDOM.nextDouble() * Math.PI * 2;
                Vec3 at = w.from.add(Math.cos(a) * w.at, 0, Math.sin(a) * w.at);
                double top = Ground.height(mc, at, 4);
                if (Double.isNaN(top)) continue;
                Fumes.puff(new Vec3(at.x, top + 0.35, at.z), 0.55F + 0.5F * RANDOM.nextFloat());
                if (i == 0) Debris.burst(new Vec3(at.x, top, at.z), 1, 0.55);
            }
            if (Math.floor(w.at / 4.0F) != Math.floor(w.atO / 4.0F)) {
                Vec3 at = w.from.add(Math.cos(toward) * w.at, 0, Math.sin(toward) * w.at);
                DreadSoundPlayer.at(DreadSounds.CRACK_RUN, at, 0.62F + RANDOM.nextFloat() * 0.1F, 2.6F * (1.0F - 0.5F * w.at / w.reach));
            }
            if (!w.over && w.at >= far - 0.4) {
                w.over = true;
                DreadShake.jolt(1.5F);
            }
        }
    }

    private static void collect(Minecraft mc, Wave w) {
        List<Piece> pieces = new ArrayList<>();
        Set<BlockPos> had = new HashSet<>();
        BlockPos me = mc.player.blockPosition();
        int near = (int) NEAR;
        float in = w.atO - WIDE, out = w.at + WIDE;
        for (int x = -near; x <= near; x++) {
            for (int z = -near; z <= near; z++) {
                if (x * x + z * z > NEAR * NEAR) continue;
                double bx = me.getX() + x + 0.5, bz = me.getZ() + z + 0.5;
                float far = (float) Math.hypot(bx - w.from.x, bz - w.from.z);
                if (far < in || far > out || pieces.size() >= MOST) continue;
                BlockPos pos = Ground.block(mc, new Vec3(bx, w.from.y, bz), 4);
                if (pos == null || !had.add(pos)) continue;
                MovingBlockRenderState state = new MovingBlockRenderState();
                state.randomSeedPos = pos;
                // It takes its light from the air above it.
                state.blockPos = pos.above();
                state.blockState = mc.level.getBlockState(pos);
                state.biome = mc.level.getBiome(pos);
                state.cardinalLighting = mc.level.cardinalLighting();
                state.lightEngine = mc.level.getLightEngine();
                pieces.add(new Piece(state, pos, far));
            }
        }
        w.pieces = pieces;
    }

    static void submit(LevelRenderContext context) {
        if (WAVES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = Still.partial(mc);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Wave w : WAVES) {
            float at = Mth.lerp(partial, w.atO, w.at);
            for (Piece p : w.pieces) {
                float high = w.high(p.far, at);
                if (high < 0.02F) continue;
                pose.pushPose();
                pose.translate(p.pos.getX() - cam.x, p.pos.getY() + high - cam.y, p.pos.getZ() - cam.z);
                context.submitNodeCollector().submitMovingBlock(pose, p.state, 0);
                pose.popPose();
            }
        }
    }
}
