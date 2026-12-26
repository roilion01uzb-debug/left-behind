package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Sparks out of split ground and struck earth: thin streaks as long as they are fast, white, then orange, then dark, blown
 * about on their way down. And smoke, which keeps out of your face.
 */
final class Embers {
    private static final int MOST = 260;
    private static final List<Ember> EMBERS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Ember {
        Vec3 pos, posO, speed;
        final int life;
        final float size;
        int age;

        Ember(Vec3 pos, Vec3 speed, int life, float size) {
            this.pos = pos;
            this.posO = pos;
            this.speed = speed;
            this.life = life;
            this.size = size;
        }
    }

    private Embers() {}

    static void burst(Vec3 at, int count, double power) {
        for (int i = 0; i < count && EMBERS.size() < MOST; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, out = power * RANDOM.nextDouble() * 0.16;
            Vec3 speed = new Vec3(Math.cos(a) * out, power * (0.12 + RANDOM.nextDouble() * 0.4), Math.sin(a) * out);
            EMBERS.add(new Ember(at.add(Math.cos(a) * 0.1, 0.05, Math.sin(a) * 0.1), speed, 16 + RANDOM.nextInt(34), 0.012F + RANDOM.nextFloat() * 0.016F));
        }
    }

    /** Smoke is a flat picture: from close by it is a wall of squares, so there isn't any there. */
    static void smoke(Vec3 at, double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        double far = at.distanceTo(mc.gameRenderer.mainCamera().position());
        if (far < 3.5) return;
        mc.level.addParticle(far < 7.0 ? ParticleTypes.SMOKE : ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, x, y, z);
    }

    static void reset() {
        EMBERS.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Ember> it = EMBERS.iterator(); it.hasNext(); ) {
            Ember e = it.next();
            e.posO = e.pos;
            if (++e.age > e.life || !mc.level.getBlockState(net.minecraft.core.BlockPos.containing(e.pos)).getCollisionShape(mc.level, net.minecraft.core.BlockPos.containing(e.pos)).isEmpty()) {
                it.remove();
                continue;
            }
            e.speed = e.speed.scale(0.95).add((RANDOM.nextDouble() - 0.5) * 0.018, -0.018, (RANDOM.nextDouble() - 0.5) * 0.018);
            e.pos = e.pos.add(e.speed);
        }
    }

    static void submit(LevelRenderContext context) {
        if (EMBERS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        Light.draw(context.submitNodeCollector(), pose, (p, b) -> {
            for (Ember e : EMBERS) {
                Vec3 at = e.posO.lerp(e.pos, partial).subtract(cam);
                // One that flies right past you is still only a spark.
                float near = Mth.clamp(((float) at.length() - 0.6F) / 4.0F, 0.0F, 1.0F);
                if (near <= 0.0F) continue;
                Vec3 back = at.subtract(e.speed.scale(0.55 * near));
                Vec3 side = back.subtract(at).cross(at);
                if (side.lengthSqr() < 1.0E-8) continue;
                float heat = 1.0F - (e.age + partial) / e.life;
                streak(b, at, back, side.normalize().scale(e.size * near), 1.0F, 0.2F + 0.7F * heat * heat, 0.04F + 0.7F * heat * heat * heat, Mth.clamp(heat * 1.6F, 0.0F, 1.0F));
                streak(b, at, back, side.normalize().scale(e.size * 4.0F * near), 1.0F, 0.35F, 0.08F, 0.13F * heat);
            }
        });
    }

    /** Bright where it is, nothing where it was. */
    private static void streak(VertexConsumer b, Vec3 at, Vec3 back, Vec3 side, float red, float green, float blue, float a) {
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                int k = face == 0 ? i : 3 - i;
                Vec3 v = k == 0 ? at.subtract(side) : k == 1 ? at.add(side) : k == 2 ? back.add(side) : back.subtract(side);
                b.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(red, green, blue, k < 2 ? a : 0.0F);
            }
        }
    }
}
