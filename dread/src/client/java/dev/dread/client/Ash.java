package dev.dread.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Flakes of something burnt. They turn over and over, and hang in the air more than they fall. */
final class Ash {
    private static final int MOST = 220;
    private static final List<Flake> FLAKES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Flake {
        Vec3 pos, posO;
        final Vec3 speed;
        final int life, picture = RANDOM.nextInt(4);
        final float size = 0.018F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.04F, a = RANDOM.nextFloat() * 6.3F, b = RANDOM.nextFloat() * 6.3F;
        int age;

        Flake(Vec3 pos, Vec3 speed, int life) {
            this.pos = pos;
            this.posO = pos;
            this.speed = speed;
            this.life = life;
        }
    }

    private Ash() {}

    static void add(Vec3 at, Vec3 speed, int life) {
        if (FLAKES.size() < MOST) FLAKES.add(new Flake(at, speed, life));
    }

    static void reset() {
        FLAKES.clear();
    }

    static void tick() {
        for (Iterator<Flake> it = FLAKES.iterator(); it.hasNext(); ) {
            Flake f = it.next();
            f.posO = f.pos;
            f.pos = f.pos.add(f.speed).add(0.006 * Math.sin(f.age * 0.13 + f.a), 0, 0.006 * Math.sin(f.age * 0.11 + f.b));
            if (++f.age > f.life) it.remove();
        }
    }

    static void submit(LevelRenderContext context) {
        if (FLAKES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        Fx.draw(context.submitNodeCollector().order(3), context.poseStack(), Fx.matter("ash"), (p, to) -> {
            for (Flake f : FLAKES) {
                Vec3 at = f.posO.lerp(f.pos, partial).subtract(cam);
                float t = f.age + partial, near = Mth.clamp((float) at.length() - 0.8F, 0.0F, 1.0F), alpha = near * Math.min(1.0F, Math.min(t / 6.0F, (f.life - t) / 8.0F));
                if (alpha < 0.02F) continue;
                double a = f.a + t * 0.09, b = f.b + t * 0.06;
                Vec3 u = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)).scale(f.size), v = new Vec3(-Math.sin(a), 0.4 * Math.cos(b), Math.cos(a)).normalize().scale(f.size);
                int light = LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(f.pos));
                float x = f.picture / 4.0F;
                Fx.point(to, at.x - u.x - v.x, at.y - u.y - v.y, at.z - u.z - v.z, x + 0.004F, 1, 0.5F, 0.5F, 0.5F, alpha, light);
                Fx.point(to, at.x + u.x - v.x, at.y + u.y - v.y, at.z + u.z - v.z, x + 0.246F, 1, 0.5F, 0.5F, 0.5F, alpha, light);
                Fx.point(to, at.x + u.x + v.x, at.y + u.y + v.y, at.z + u.z + v.z, x + 0.246F, 0, 0.5F, 0.5F, 0.5F, alpha, light);
                Fx.point(to, at.x - u.x + v.x, at.y - u.y + v.y, at.z - u.z + v.z, x + 0.004F, 0, 0.5F, 0.5F, 0.5F, alpha, light);
            }
        });
    }
}
