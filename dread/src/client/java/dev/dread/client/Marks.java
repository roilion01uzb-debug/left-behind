package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Where lightning is about to land. The ground there is charged: lightning crawls over it from the edge of what will be hit
 * in to the middle, and when it gets there, it strikes. Its way down can already be seen, faint, feeling down from
 * the clouds the way the leader comes before the bolt: the bolt will take exactly that one.
 */
public final class Marks {
    private static final float RADIUS = 2.3F;
    private static final List<Mark> MARKS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Mark {
        final Vec3 at;
        final int length;
        final Bolts.Shape shape;
        int age;

        Mark(Vec3 at, int length) {
            this.at = at;
            this.length = length;
            shape = new Bolts.Shape(at);
        }
    }

    private Marks() {}

    static void add(Vec3 at, int ticks) {
        MARKS.add(new Mark(at, Math.max(1, ticks)));
    }

    /** The way down that belongs to this place, or a new one. */
    static Bolts.Shape takeShape(Vec3 at) {
        for (Mark m : MARKS) if (m.at.distanceToSqr(at) < 1.0) return m.shape;
        return new Bolts.Shape(at);
    }

    static void reset() {
        MARKS.clear();
    }

    static void tick(Minecraft mc) {
        for (Mark m : List.copyOf(MARKS)) {
            // It is remembered a little longer than it is seen, until the bolt has come.
            if (++m.age > m.length + 10) MARKS.remove(m);
            if (m.age > m.length + 1) continue;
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
            if (m.age > m.length + 1) continue;
            float k = Mth.clamp((m.age + partial) / m.length, 0.0F, 1.0F);
            Vec3 c = m.at.subtract(cam);
            float there = Math.min(1.0F, k * 5.0F);
            Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("flare"), (p, b) -> Fx.flat(b, c.add(0, 0.03, 0), RADIUS * (1.7F - 0.5F * k), 0.5F, 0.6F, 1.0F, (0.12F + 0.8F * k * k * k) * there));
            // Never the same for longer than two ticks. They start at the edge of what will be hit, and reach the middle when it is.
            RandomSource r = RandomSource.create((long) (m.at.x * 31 + m.at.z * 17) + m.age / 2 * 7919L);
            double turned = r.nextDouble() * Math.PI * 2;
            for (int i = 0, n = 5 + Math.round(3 * k); i < n; i++) {
                float much = (0.35F + 0.65F * r.nextFloat()) * (0.55F + 0.45F * k) * there;
                Bolts.Shape arc = new Bolts.Shape(m.at.add(0, 0.09 + 0.01 * i, 0), turned + Math.PI * 2 * (i + 0.7 * r.nextDouble()) / n, RADIUS * 1.25F, r);
                arc.draw(context.submitNodeCollector().order(2), pose, cam, 0.45F + 0.55F * k, much, much, 0.72F, 0.78F, 1.0F);
            }
            float flicker = 0.6F + 0.4F * RandomSource.create(m.age * 31L + m.hashCode()).nextFloat();
            m.shape.draw(context.submitNodeCollector().order(2), pose, cam, k, (0.05F + 0.13F * k) * flicker, (0.25F + 0.35F * k) * flicker, 0.8F, 0.84F, 1.0F);
        }
    }
}
