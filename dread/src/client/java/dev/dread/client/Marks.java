package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.client.api.DreadEyes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Where lightning is about to land. A ring as wide as the blow lies on the ground, a second one closes in on the middle,
 * and when they would meet, it hits. A hair of light already hangs in the air above it, the way the leader comes down
 * before the bolt.
 */
public final class Marks {
    private static final float RADIUS = 2.3F;
    private static final List<Mark> MARKS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Mark {
        final Vec3 at;
        final int length;
        int age;

        Mark(Vec3 at, int length) {
            this.at = at;
            this.length = length;
        }
    }

    private Marks() {}

    static void add(Vec3 at, int ticks) {
        MARKS.add(new Mark(at, Math.max(1, ticks)));
    }

    static void reset() {
        MARKS.clear();
    }

    static void tick(Minecraft mc) {
        for (Mark m : List.copyOf(MARKS)) {
            if (++m.age > m.length + 1) MARKS.remove(m);
            double a = RANDOM.nextDouble() * Math.PI * 2, r = RADIUS * Math.sqrt(RANDOM.nextDouble());
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, m.at.x + Math.cos(a) * r, m.at.y + 0.1, m.at.z + Math.sin(a) * r, 0, 0.12, 0);
        }
    }

    static void submit(LevelRenderContext context) {
        if (MARKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Mark m : MARKS) {
            float k = Mth.clamp((m.age + partial) / m.length, 0.0F, 1.0F);
            Vec3 c = m.at.subtract(cam);
            context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (p, buffer) -> {
                ring(buffer, c, RADIUS, 0.07F, 0.75F * Math.min(1.0F, k * 5.0F));
                ring(buffer, c, RADIUS, 0.4F, 0.14F);
                float in = RADIUS * (1.0F - k * k);
                ring(buffer, c, Math.max(0.05F, in), 0.05F, 0.9F);
                disc(buffer, c, 0.04F + 0.22F * k * k);
                // The leader: jagged, thin, a little lower every tick.
                RandomSource r = RandomSource.create((long) (m.at.x * 31 + m.at.z * 17) + m.age / 2);
                Vec3 q = c.add(0, 40, 0);
                double low = 40.0 * (1.0 - k);
                while (q.y > c.y + low) {
                    Vec3 next = new Vec3(c.x + (r.nextDouble() - 0.5) * 0.9, q.y - 2.5, c.z + (r.nextDouble() - 0.5) * 0.9);
                    DreadEyes.ribbon(buffer, q, next, 0.02F, 0.02F, 0.1F + 0.25F * k, 0.1F + 0.25F * k);
                    q = next;
                }
            });
        }
    }

    private static void ring(VertexConsumer b, Vec3 c, float radius, float width, float a) {
        int n = 40;
        float in = Math.max(0.0F, radius - width), y = (float) c.y + 0.04F;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            float[][] v = {{Mth.cos(a0) * in, Mth.sin(a0) * in}, {Mth.cos(a0) * radius, Mth.sin(a0) * radius}, {Mth.cos(a1) * radius, Mth.sin(a1) * radius}, {Mth.cos(a1) * in, Mth.sin(a1) * in}};
            quad(b, c, y, v, a);
        }
    }

    private static void disc(VertexConsumer b, Vec3 c, float a) {
        int n = 20;
        float y = (float) c.y + 0.035F;
        for (int i = 0; i < n; i++) {
            float a0 = Mth.TWO_PI * i / n, a1 = Mth.TWO_PI * (i + 1) / n;
            float[][] v = {{0, 0}, {Mth.cos(a0) * RADIUS, Mth.sin(a0) * RADIUS}, {Mth.cos(a1) * RADIUS, Mth.sin(a1) * RADIUS}, {0, 0}};
            quad(b, c, y, v, a);
        }
    }

    private static void quad(VertexConsumer b, Vec3 c, float y, float[][] v, float a) {
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                float[] q = v[face == 0 ? i : 3 - i];
                b.addVertex((float) c.x + q[0], y, (float) c.z + q[1]).setColor(0.72F, 0.8F, 1.0F, a);
            }
        }
    }
}
