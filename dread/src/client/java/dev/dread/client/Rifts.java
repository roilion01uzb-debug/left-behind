package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import dev.dread.client.api.DreadEyes;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * A rip in the air, as tall as he is. The world has a back, and it is black. He goes into one and steps out of another;
 * the edges burn white for as long as it is open, and then it shuts like a mouth.
 */
public final class Rifts {
    private static final List<Rift> RIFTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Cut out, not blended: a hole has no half-dark edge. */
    private static final RenderType HOLE = RenderTypes.entityCutout(Identifier.fromNamespaceAndPath("dread", "textures/gui/glow.png"));
    private static final int POINTS = 15;
    private static final float TALL = 2.7F;

    private static final class Rift {
        final Vec3 at;
        final int length;
        /** How far each point of each edge is out, and how the whole of it bends. */
        final float[] left = new float[POINTS], right = new float[POINTS], bend = new float[POINTS];
        int age;

        Rift(Vec3 at, int length) {
            this.at = at;
            this.length = length;
            float b = 0.0F;
            for (int i = 0; i < POINTS; i++) {
                float t = i / (POINTS - 1.0F);
                float round = (float) Math.pow(Math.sin(Math.PI * t), 0.75);
                left[i] = round * (0.34F + RANDOM.nextFloat() * 0.3F);
                right[i] = round * (0.34F + RANDOM.nextFloat() * 0.3F);
                b = b * 0.6F + (RANDOM.nextFloat() - 0.5F) * 0.22F;
                bend[i] = b;
            }
        }

        float open(float partial) {
            float t = age + partial;
            float in = Mth.clamp(t / 5.0F, 0.0F, 1.0F), out = Mth.clamp((length - t) / 5.0F, 0.0F, 1.0F);
            return in * in * (3.0F - 2.0F * in) * out * out;
        }
    }

    private Rifts() {}

    static void open(Vec3 at, int ticks) {
        RIFTS.add(new Rift(at, ticks));
        DreadSoundPlayer.at(DreadSounds.RIFT_OPEN, at.add(0, 1.3, 0), 0.94F + RANDOM.nextFloat() * 0.12F, 1.8F);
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
                continue;
            }
            if (r.age == r.length - 4) DreadSoundPlayer.at(DreadSounds.RIFT_SHUT, r.at.add(0, 1.3, 0), 0.95F + RANDOM.nextFloat() * 0.1F, 1.6F);
            // Ash falls into it.
            for (int i = 0; i < 3; i++) {
                Vec3 p = r.at.add((RANDOM.nextDouble() - 0.5) * 3.2, RANDOM.nextDouble() * TALL, (RANDOM.nextDouble() - 0.5) * 3.2);
                Vec3 v = r.at.add(0, 1.3, 0).subtract(p).scale(0.09);
                mc.level.addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, v.x, v.y, v.z);
            }
        }
    }

    static void submit(LevelRenderContext context) {
        if (RIFTS.isEmpty() || ShaderPacks.drawingShadows()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Rift r : RIFTS) {
            float open = r.open(partial);
            if (open <= 0.01F) continue;
            Vec3 at = r.at.subtract(cam);
            Vec3 flat = at.multiply(1, 0, 1);
            Vec3 side = flat.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : new Vec3(-flat.z, 0, flat.x).normalize();
            float t = r.age + partial;
            // It tears from the middle outward.
            float reach = Mth.clamp(t / 4.0F, 0.0F, 1.0F);
            Vec3[] l = new Vec3[POINTS], ri = new Vec3[POINTS];
            for (int i = 0; i < POINTS; i++) {
                float k = i / (POINTS - 1.0F);
                double y = 0.05 + (0.5 + (k - 0.5) * reach) * TALL;
                float shiver = 0.02F * Mth.sin(t * 1.9F + i * 2.4F);
                l[i] = at.add(side.scale(r.bend[i] - (r.left[i] + shiver) * open)).add(0, y, 0);
                ri[i] = at.add(side.scale(r.bend[i] + (r.right[i] + shiver) * open)).add(0, y, 0);
            }
            context.submitNodeCollector().submitCustomGeometry(pose, HOLE, (p, b) -> {
                for (int i = 0; i + 1 < POINTS; i++) {
                    Vec3[] q = {l[i], ri[i], ri[i + 1], l[i + 1]};
                    for (int face = 0; face < 2; face++) {
                        for (int j = 0; j < 4; j++) {
                            Vec3 v = q[face == 0 ? j : 3 - j];
                            b.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(0.0F, 0.0F, 0.0F, 1.0F).setUv(0.5F, 0.5F)
                                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.pack(0, 0)).setNormal(0.0F, 1.0F, 0.0F);
                        }
                    }
                }
            });
            float burn = 0.55F + 0.45F * Mth.clamp(1.0F - (t - 4.0F) / 10.0F, 0.0F, 1.0F);
            Light.draw(context.submitNodeCollector(), pose, (p, b) -> {
                burning(b, l, ri, side, burn);
                // Threads that still hold the two sides together.
                RandomSource rnd = RandomSource.create(r.age / 2 * 31L + Double.hashCode(r.at.x));
                for (int n = 0; n < 3; n++) {
                    int i = 2 + rnd.nextInt(POINTS - 4);
                    Vec3 from = l[i], to = ri[Mth.clamp(i + rnd.nextInt(5) - 2, 1, POINTS - 2)];
                    Vec3 mid = from.lerp(to, 0.3 + rnd.nextDouble() * 0.4).add(0, (rnd.nextDouble() - 0.5) * 0.3, 0);
                    DreadEyes.ribbon(b, from, mid, 0.012F, 0.012F, 0.7F * burn, 0.7F * burn);
                    DreadEyes.ribbon(b, mid, to, 0.012F, 0.012F, 0.7F * burn, 0.7F * burn);
                }
            });
        }
    }

    /** All the way round the hole in one piece: a white-hot rim, and its light falling off outward and a little way in. */
    private static void burning(VertexConsumer b, Vec3[] left, Vec3[] right, Vec3 side, float burn) {
        int n = left.length * 2;
        Vec3[] ring = new Vec3[n], out = new Vec3[n];
        for (int i = 0; i < n; i++) ring[i] = i < left.length ? left[i] : right[n - 1 - i];
        for (int i = 0; i < n; i++) {
            Vec3 d = ring[(i + 1) % n].subtract(ring[(i + n - 1) % n]);
            // At right angles to the rim, in the plane of the hole.
            double along = d.dot(side), up = d.y;
            Vec3 o = side.scale(-up).add(0, along, 0);
            out[i] = o.lengthSqr() < 1.0E-8 ? new Vec3(0, i < left.length / 2 ? -1 : 1, 0) : o.normalize();
        }
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            band(b, ring[i], ring[j], out[i], out[j], -0.07F, 0.0F, 0.0F, 0.4F * burn);
            band(b, ring[i], ring[j], out[i], out[j], -0.016F, 0.022F, 0.95F * burn, 0.95F * burn);
            band(b, ring[i], ring[j], out[i], out[j], 0.02F, 0.13F, 0.42F * burn, 0.0F);
            // A pack makes its own haze, and of the last faint part of this one it makes an edge.
            if (!ShaderPacks.on()) band(b, ring[i], ring[j], out[i], out[j], 0.0F, 0.55F, 0.13F * burn, 0.0F);
        }
    }

    private static void band(VertexConsumer b, Vec3 from, Vec3 to, Vec3 outFrom, Vec3 outTo, float near, float far, float aNear, float aFar) {
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                int k = face == 0 ? i : 3 - i;
                Vec3 v = (k < 2 ? from : to).add((k < 2 ? outFrom : outTo).scale(k == 0 || k == 3 ? near : far));
                b.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(0.86F, 0.92F, 1.0F, k == 0 || k == 3 ? aNear : aFar);
            }
        }
    }
}
