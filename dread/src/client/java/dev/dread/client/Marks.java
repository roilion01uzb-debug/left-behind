package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.client.api.DreadEyes;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Where lightning is about to land. The ground there is charged: small arcs crawl over it in a ring as wide as the blow, the
 * ring closes in on the middle, and when it has closed, it hits. A hair of light already feels its way down from the
 * clouds, the way the leader comes before the bolt.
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
            if (RANDOM.nextInt(2) == 0) Embers.sparks(m.at.add(Math.cos(a) * r, 0.05, Math.sin(a) * r), 1, 0.35);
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
            float there = Math.min(1.0F, k * 5.0F), in = Math.max(0.15F, RADIUS * (1.0F - k * k));
            Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("flare"), (p, b) -> Fx.flat(b, c.add(0, 0.03, 0), RADIUS * (1.7F - 0.5F * k), 0.5F, 0.6F, 1.0F, (0.12F + 0.8F * k * k * k) * there));
            Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("beam"), (p, b) -> {
                // Never the same for longer than two ticks.
                RandomSource r = RandomSource.create((long) (m.at.x * 31 + m.at.z * 17) + m.age / 2 * 7919L);
                ring(b, r, c, RADIUS, 0.55F * there);
                ring(b, r, c, in, (0.6F + 0.4F * k) * there);
                for (int i = 0; i < 3 + 5 * k; i++) {
                    double a = r.nextDouble() * Math.PI * 2, e = a + (r.nextDouble() - 0.5) * 1.6;
                    arc(b, r, c.add(Math.cos(a) * RADIUS, 0.05, Math.sin(a) * RADIUS), c.add(Math.cos(e) * in * 0.6, 0.05, Math.sin(e) * in * 0.6), 0.35F + 0.5F * r.nextFloat());
                }
                // The leader, a little lower every tick.
                Vec3 q = c.add((r.nextDouble() - 0.5) * 3, 40, (r.nextDouble() - 0.5) * 3);
                double low = c.y + 40.0 * (1.0 - k);
                while (q.y > low) {
                    double left = (q.y - c.y) / 40.0;
                    Vec3 next = new Vec3(Mth.lerp(0.12, q.x, c.x) + (r.nextDouble() - 0.5) * 0.7 * left, q.y - 0.5 - r.nextDouble() * 0.6, Mth.lerp(0.12, q.z, c.z) + (r.nextDouble() - 0.5) * 0.7 * left);
                    float wide = 0.45F * Mth.clamp((float) q.length() / 12.0F, 0.1F, 1.0F);
                    Fx.beam(b, q, next, wide, wide, 0.66F, 0.72F, 1.0F, 0.16F + 0.4F * k, 0.16F + 0.4F * k);
                    q = next;
                }
            });
        }
    }

    /** Arcs jumping along a circle. */
    private static void ring(VertexConsumer b, RandomSource r, Vec3 c, float radius, float much) {
        int n = Math.max(5, Math.round(radius * 9.0F));
        Vec3 last = null, first = null;
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * 2 * i / n, off = radius * (1.0 + (r.nextDouble() - 0.5) * 0.16);
            Vec3 at = i == n ? first : c.add(Math.cos(a) * off, 0.04 + r.nextDouble() * r.nextDouble() * 0.16, Math.sin(a) * off);
            if (last == null) first = at;
            else if (r.nextInt(6) > 0) Fx.beam(b, last, at, 0.16F, 0.16F, 0.66F, 0.74F, 1.0F, much * (0.4F + 0.6F * r.nextFloat()), much * (0.4F + 0.6F * r.nextFloat()));
            last = at;
        }
    }

    private static void arc(VertexConsumer b, RandomSource r, Vec3 from, Vec3 to, float much) {
        int n = 7;
        Vec3 last = from;
        for (int i = 1; i <= n; i++) {
            double t = (double) i / n, wild = Math.sin(Math.PI * t) * 0.34;
            Vec3 at = from.lerp(to, t).add((r.nextDouble() - 0.5) * wild, r.nextDouble() * wild * 0.7, (r.nextDouble() - 0.5) * wild);
            Fx.beam(b, last, at, 0.13F, 0.13F, 0.66F, 0.74F, 1.0F, much, i == n ? 0.0F : much);
            last = at;
        }
    }
}
