package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * A hole burnt into the air, taller than he is. It eats its way open like a burning photograph, its rim glows and smokes and
 * is never still, and behind it there is nothing. He goes into one and steps out of another, and then it closes.
 */
public final class Rifts {
    private static final List<Rift> RIFTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Half as high as the picture of it is. */
    private static final float SIZE = 1.95F;

    private static final class Rift {
        final Vec3 at;
        final int length;
        final boolean mirrored = RANDOM.nextBoolean();
        final float first = RANDOM.nextFloat() * 28.0F;
        int age;

        Rift(Vec3 at, int length) {
            this.at = at;
            this.length = length;
        }

        /** The first eight pictures open it, and backwards they close it. In between it burns. */
        float frame(float t) {
            float closing = length - t;
            if (t < 7.0F) return t;
            return closing < 7.0F ? Math.max(0.0F, closing) : 8.0F + (first + t * 0.5F) % 27.0F;
        }
    }

    private Rifts() {}

    static void open(Vec3 at, int ticks) {
        RIFTS.add(new Rift(at, ticks));
        DreadSoundPlayer.at(DreadSounds.RIFT_OPEN, at.add(0, 1.3, 0), 0.94F + RANDOM.nextFloat() * 0.12F, 1.8F);
        Embers.burst(at.add(0, 1.2, 0), 10, 0.5);
    }

    public static int count() {
        return RIFTS.size();
    }

    static void reset() {
        RIFTS.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Rift> it = RIFTS.iterator(); it.hasNext(); ) {
            Rift r = it.next();
            if (++r.age > r.length) {
                it.remove();
                Embers.burst(r.at.add(0, 1.2, 0), 8, 0.6);
                continue;
            }
            if (r.age == r.length - 4) DreadSoundPlayer.at(DreadSounds.RIFT_SHUT, r.at.add(0, 1.3, 0), 0.95F + RANDOM.nextFloat() * 0.1F, 1.6F);
            // Ash falls into it, and sparks fall off it.
            Vec3 middle = r.at.add(0, 1.4, 0);
            for (int i = 0; i < 3; i++) {
                Vec3 p = middle.add((RANDOM.nextDouble() - 0.5) * 3.4, (RANDOM.nextDouble() - 0.5) * 3.0, (RANDOM.nextDouble() - 0.5) * 3.4);
                Ash.add(p, middle.subtract(p).scale(0.07), 13);
            }
            if (RANDOM.nextInt(2) == 0) Embers.burst(r.at.add(0, 0.4 + RANDOM.nextDouble() * 2.0, 0), 1, 0.25);
            if (r.age % 7 == 3) Fumes.wisp(r.at.add((RANDOM.nextDouble() - 0.5) * 0.5, 0.9 + RANDOM.nextDouble() * 1.2, (RANDOM.nextDouble() - 0.5) * 0.5), 0.7F, 34, 0.12F, 0.5F, 0);
        }
    }

    static void submit(LevelRenderContext context) {
        if (RIFTS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        Fx.draw(context.submitNodeCollector().order(2), pose, Fx.matter("rift"), (p, b) -> {
            for (Rift r : RIFTS) {
                Vec3 at = r.at.subtract(cam).add(0, SIZE * 0.72, 0);
                float frame = r.frame(r.age + partial);
                // One over the other: half of two pictures would let you see through it.
                Fx.frame(b, at, across(at), new Vec3(0, SIZE, 0), (int) frame, r.mirrored, 1.0F, 1.0F, 1.0F, 1.0F, LightCoordsUtil.FULL_BRIGHT, false, 1.0F);
                Fx.frame(b, at, across(at), new Vec3(0, SIZE, 0), (int) frame + 1, r.mirrored, 1.0F, 1.0F, 1.0F, frame - (int) frame, LightCoordsUtil.FULL_BRIGHT, false, 1.0F);
            }
        });
        Fx.draw(context.submitNodeCollector().order(4), pose, Fx.light("rift_fire"), (p, b) -> {
            for (Rift r : RIFTS) {
                float t = r.age + partial, flicker = 0.92F + 0.08F * Mth.sin(t * 1.7F);
                Vec3 at = r.at.subtract(cam).add(0, SIZE * 0.72, 0);
                Fx.frame(b, at.scale(0.998), across(at), new Vec3(0, SIZE, 0), r.frame(t), r.mirrored, 1.0F, 1.0F, 1.0F, flicker, LightCoordsUtil.FULL_BRIGHT, true, 1.0F);
            }
        });
        // Its light on the ground in front of it.
        Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("flare"), (p, b) -> {
            for (Rift r : RIFTS) {
                float t = r.age + partial, there = Mth.clamp(Math.min(t, r.length - t) / 6.0F, 0.0F, 1.0F);
                Vec3 at = r.at.subtract(cam).add(0, 0.03, 0);
                Fx.flat(b, at, 3.4F, 1.0F, 0.36F, 0.09F, 0.55F * there * (0.9F + 0.1F * Mth.sin(t * 1.3F)));
            }
        });
    }

    /** It always shows you all of its width. */
    private static Vec3 across(Vec3 at) {
        Vec3 flat = new Vec3(-at.z, 0, at.x);
        return flat.lengthSqr() < 0.001 ? new Vec3(SIZE, 0, 0) : flat.normalize().scale(SIZE);
    }
}
