package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Real-looking lightning: a jagged main channel that forks into branches, drawn as glowing ribbons that always
 * face you (a white-hot core inside two softer glows). For its first few ticks it re-strikes along a slightly
 * different path, like a real return stroke, then leaves a fading afterimage.
 */
public final class Bolts {
    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final int LIFE = 14;
    /** How long the sky and screen kick lasts after a strike, for the camera shake. */
    private static float kick;

    private Bolts() {}

    private static final class Bolt {
        final Vec3 ground;
        final double height;
        long seed;
        int age;
        final List<float[]> segments = new ArrayList<>();

        Bolt(Vec3 ground) {
            this.ground = ground;
            this.height = 70 + RANDOM.nextInt(40);
            this.seed = RANDOM.nextLong();
            build();
        }

        void build() {
            segments.clear();
            RandomSource r = RandomSource.create(seed);
            Vec3 top = new Vec3((r.nextDouble() - 0.5) * 24, height, (r.nextDouble() - 0.5) * 24);
            channel(r, top, Vec3.ZERO, 7, 2.6, 1.0F, true);
        }

        /** Midpoint displacement: split the line, push the middle sideways, repeat; fork now and then. */
        void channel(RandomSource r, Vec3 a, Vec3 b, int depth, double spread, float width, boolean trunk) {
            if (depth == 0) {
                segments.add(new float[] {(float) a.x, (float) a.y, (float) a.z, (float) b.x, (float) b.y, (float) b.z, width});
                return;
            }
            double len = a.distanceTo(b);
            Vec3 mid = a.add(b).scale(0.5).add((r.nextDouble() - 0.5) * spread * len * 0.18, (r.nextDouble() - 0.5) * len * 0.06,
                    (r.nextDouble() - 0.5) * spread * len * 0.18);
            channel(r, a, mid, depth - 1, spread, width, trunk);
            channel(r, mid, b, depth - 1, spread, width * (trunk ? 0.97F : 0.9F), trunk);
            if (depth >= 2 && depth <= 5 && r.nextFloat() < (trunk ? 0.45F : 0.2F)) {
                Vec3 dir = b.subtract(a);
                Vec3 end = mid.add(dir.x * 0.6 + (r.nextDouble() - 0.5) * len * 0.9, dir.y * (0.4 + r.nextDouble() * 0.5),
                        dir.z * 0.6 + (r.nextDouble() - 0.5) * len * 0.9);
                channel(r, mid, end, depth - 1, spread * 1.2, width * 0.45F, false);
            }
        }
    }

    public static void strike(Vec3 ground, boolean blinding) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BOLTS.add(new Bolt(ground));
        mc.level.setSkyFlashTime(2);
        kick = 1.0F;
        DreadSoundPlayer.at(DreadSounds.BOLT_CRACK, ground, 0.9F + RANDOM.nextFloat() * 0.2F, 3.0F);
        DreadSoundPlayer.at(SoundEvents.LIGHTNING_BOLT_IMPACT, ground, 0.6F + RANDOM.nextFloat() * 0.2F, 1.5F);
        DreadSoundPlayer.head(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7F + RANDOM.nextFloat() * 0.2F, 0.5F);
        for (int i = 0; i < 24; i++) {
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, ground.x, ground.y + 0.1, ground.z,
                    (RANDOM.nextDouble() - 0.5) * 1.2, RANDOM.nextDouble() * 0.8, (RANDOM.nextDouble() - 0.5) * 1.2);
        }
        for (int i = 0; i < 10; i++) {
            Embers.smoke(ground.add(RANDOM.nextDouble() - 0.5, 0.2, RANDOM.nextDouble() - 0.5), 0.0, 0.05 + RANDOM.nextDouble() * 0.05, 0.0);
        }
        Embers.burst(ground, 22, 1.2);
        Cracks.star(ground, 2.0F);
        Debris.burst(ground, 9, 1.0);
        if (blinding) Stare.flash();
    }

    public static float kick() {
        return kick;
    }

    public static void reset() {
        BOLTS.clear();
        kick = 0.0F;
    }

    public static void tick() {
        kick *= 0.8F;
        for (Iterator<Bolt> it = BOLTS.iterator(); it.hasNext(); ) {
            Bolt b = it.next();
            b.age++;
            // Return strokes: the channel re-forms a little differently a few times.
            if (b.age < 6 && b.age % 2 == 0 && !DreadConfig.reduceFlashing) {
                b.seed = b.seed * 31 + 7;
                b.build();
            }
            if (b.age >= LIFE) it.remove();
        }
    }

    /** Called from the level render: queue every bolt's ribbons. */
    public static void submit(LevelRenderContext context) {
        if (BOLTS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Bolt b : BOLTS) {
            float life = b.age / (float) LIFE;
            // Bright while striking; flickers on the restrokes; then the afterimage fades and cools to violet.
            float flicker = b.age < 6 && b.age % 2 == 1 && !DreadConfig.reduceFlashing ? 0.55F : 1.0F;
            float bright = (b.age < 4 ? 1.0F : (float) Math.pow(1.0F - life, 1.6)) * flicker;
            if (DreadConfig.reduceFlashing) bright *= 0.7F;
            final float glow = bright;
            pose.pushPose();
            pose.translate(b.ground.x - cam.x, b.ground.y - cam.y, b.ground.z - cam.z);
            Vector3f eye = new Vector3f((float) (cam.x - b.ground.x), (float) (cam.y - b.ground.y), (float) (cam.z - b.ground.z));
            float cool = Math.min(1.0F, life * 1.4F);
            Light.draw(context.submitNodeCollector(), pose, (p, buffer) -> {
                Matrix4fc m = p.pose();
                for (float[] s : b.segments) {
                    ribbon(m, buffer, s, eye, 1.5F * s[6], 0.55F, 0.6F, 1.0F, 0.11F * glow, true);
                    ribbon(m, buffer, s, eye, 0.42F * s[6], 0.75F - cool * 0.2F, 0.8F - cool * 0.35F, 1.0F, 0.5F * glow, true);
                    ribbon(m, buffer, s, eye, 0.075F * s[6], 1.0F, 1.0F, 1.0F, 0.95F * glow, false);
                }
            });
            pose.popPose();
        }
    }

    /** @param soft as bright as it gets along its middle, and nothing at its edges */
    private static void ribbon(Matrix4fc m, VertexConsumer buffer, float[] s, Vector3f eye, float width, float r, float g, float bl, float a, boolean soft) {
        if (a <= 0.003F) return;
        float dx = s[3] - s[0], dy = s[4] - s[1], dz = s[5] - s[2];
        float mx = (s[0] + s[3]) * 0.5F - eye.x, my = (s[1] + s[4]) * 0.5F - eye.y, mz = (s[2] + s[5]) * 0.5F - eye.z;
        // Side vector: across the segment and across the line of sight, so the ribbon always faces the camera.
        float sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        // One that lands on your head stays a line, instead of becoming a wall right in front of your eyes.
        width *= Math.clamp((float) Math.sqrt(mx * mx + my * my + mz * mz) / 11.0F, 0.05F, 1.0F);
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1.0E-5F) return;
        float k = width / len;
        sx *= k;
        sy *= k;
        sz *= k;
        if (!soft) {
            strip(m, buffer, s, -sx, -sy, -sz, a, sx, sy, sz, a, r, g, bl);
            return;
        }
        strip(m, buffer, s, -sx, -sy, -sz, 0.0F, 0.0F, 0.0F, 0.0F, a, r, g, bl);
        strip(m, buffer, s, 0.0F, 0.0F, 0.0F, a, sx, sy, sz, 0.0F, r, g, bl);
    }

    /** From one side of the segment to the other, seen from both. */
    private static void strip(Matrix4fc m, VertexConsumer buffer, float[] s, float x0, float y0, float z0, float a0, float x1, float y1, float z1, float a1, float r, float g, float bl) {
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                int k = face == 0 ? i : 3 - i;
                int end = k < 2 ? 0 : 3;
                boolean second = k == 1 || k == 2;
                buffer.addVertex(m, s[end] + (second ? x1 : x0), s[end + 1] + (second ? y1 : y0), s[end + 2] + (second ? z1 : z0)).setColor(r, g, bl, second ? a1 : a0);
            }
        }
    }
}
