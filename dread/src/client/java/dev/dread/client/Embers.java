package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Sparks out of split ground and struck earth: points of light with a streak behind them, white, then orange, then dark, blown
 * about on their way down.
 */
final class Embers {
    private static final int MOST = 260;
    private static final List<Ember> EMBERS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Ember {
        Vec3 pos, posO, speed;
        final int life;
        final float size;
        /** Off lightning, and not off a fire. */
        boolean cold;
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
            EMBERS.add(new Ember(at.add(Math.cos(a) * 0.1, 0.05, Math.sin(a) * 0.1), speed, 16 + RANDOM.nextInt(34), 0.008F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.016F));
        }
    }

    /** Sparks of electricity, which jump and are gone. */
    static void sparks(Vec3 at, int count, double power) {
        int before = EMBERS.size();
        burst(at, count, power);
        for (Ember e : EMBERS.subList(before, EMBERS.size())) {
            e.cold = true;
            e.age = e.life / 2;
        }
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
        Vec3 left = new Vec3(mc.gameRenderer.mainCamera().leftVector()), up = new Vec3(mc.gameRenderer.mainCamera().upVector());
        PoseStack pose = context.poseStack();
        for (int part = 0; part < 2; part++) {
            boolean spot = part == 1;
            // The streak it draws, and the point of light that it is.
            Fx.draw(context.submitNodeCollector().order(4), pose, Fx.light(spot ? "flare" : "beam"), (p, b) -> {
                for (Ember e : EMBERS) {
                    Vec3 at = e.posO.lerp(e.pos, partial).subtract(cam);
                    // One that flies right past you is still only a spark.
                    float near = Mth.clamp(((float) at.length() - 0.5F) / 5.0F, 0.0F, 1.0F), heat = 1.0F - (e.age + partial) / e.life;
                    if (near <= 0.02F || heat <= 0.0F) continue;
                    // It doesn't glow evenly: air gets at it, and it flares up.
                    float much = Math.min(1.0F, heat * 1.8F) * (0.75F + 0.25F * Mth.sin(e.age * 1.3F + e.life));
                    float g = e.cold ? 0.75F : 0.30F + 0.6F * heat * heat, bl = e.cold ? 1.0F : 0.07F + 0.6F * heat * heat * heat, r = e.cold ? 0.6F : 1.0F;
                    if (spot) {
                        float s = e.size * 6.5F * (0.35F + 0.65F * near);
                        Vec3 u = left.scale(s), v = up.scale(s);
                        Fx.glow(b, at.add(u).subtract(v), 0, 1, r, g, bl, much);
                        Fx.glow(b, at.subtract(u).subtract(v), 1, 1, r, g, bl, much);
                        Fx.glow(b, at.subtract(u).add(v), 1, 0, r, g, bl, much);
                        Fx.glow(b, at.add(u).add(v), 0, 0, r, g, bl, much);
                    } else {
                        Fx.beam(b, at, at.subtract(e.speed.scale(0.8)), e.size * 3.2F * near, e.size * 1.2F * near, r, g, bl, 0.9F * much, 0.0F);
                    }
                }
            });
        }
    }
}
