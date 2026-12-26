package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Lightning as a camera sees it: one hair-thin channel, far too bright, that bends at every scale at once, with side branches
 * that never reach the ground and are fainter the further they get. It lights up two or three more times along the same way,
 * and is gone in half a second. Where it hits, the ground is thrown up and burns.
 */
public final class Bolts {
    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final int LIFE = 13;
    /** How bright it is, tick by tick: the strike, and then two more down the same channel. */
    private static final float[] BRIGHT = {1.0F, 0.72F, 0.2F, 0.85F, 0.42F, 0.13F, 0.55F, 0.3F, 0.18F, 0.11F, 0.06F, 0.03F, 0.01F};
    /** How long the sky and screen kick lasts after a strike, for the camera shake. */
    private static float kick;

    private Bolts() {}

    /** One line of it, from above to below: where it goes, and how much light goes through each point. */
    private record Channel(Vec3[] points, float[] strength, boolean main) {}

    private static final class Bolt {
        final Vec3 ground;
        int age;
        final List<Channel> channels = new ArrayList<>();

        Bolt(Vec3 ground) {
            this.ground = ground;
            RandomSource r = RandomSource.create(RANDOM.nextLong());
            double height = 75 + r.nextInt(40), a = r.nextDouble() * Math.PI * 2, lean = 6 + r.nextDouble() * 16;
            Vec3[] main = bent(r, new Vec3(Math.cos(a) * lean, height, Math.sin(a) * lean), Vec3.ZERO, 9, 0.105);
            channels.add(new Channel(main, fading(r, main.length, 1.0F, 1.0F), true));
            // Branches leave it on the way down, more of them high up, and always go down and away.
            for (int i = 12; i < main.length - 40; i += 9 + r.nextInt(26)) branch(r, main[i], main[i].subtract(main[Math.max(0, i - 12)]), height * (0.08 + 0.3 * r.nextDouble() * r.nextDouble()), 0.42F, 2);
        }

        private void branch(RandomSource r, Vec3 from, Vec3 way, double length, float strength, int more) {
            double turn = r.nextDouble() * Math.PI * 2, out = 0.5 + r.nextDouble() * 0.9;
            Vec3 d = way.normalize().add(Math.cos(turn) * out, -0.15, Math.sin(turn) * out).normalize();
            if (d.y > -0.1) d = new Vec3(d.x, -0.1 - r.nextDouble() * 0.3, d.z).normalize();
            Vec3 to = from.add(d.scale(length));
            if (to.y < 5.0) return;
            int deep = Mth.clamp((int) Math.round(Math.log(length / 0.28) / Math.log(2)), 3, 7);
            Vec3[] points = bent(r, from, to, deep, 0.13);
            channels.add(new Channel(points, fading(r, points.length, strength, 0.0F), false));
            for (int i = points.length / 6; more > 0 && i < points.length - 3; i += 6 + r.nextInt(22)) {
                branch(r, points[i], points[i].subtract(points[Math.max(0, i - 5)]), length * (0.15 + 0.4 * r.nextDouble()), strength * (1.0F - (float) i / points.length) * 0.7F, more - 1);
            }
        }

        /** The middle of every stretch is pushed aside, and then the middle of every half, and so on. */
        private static Vec3[] bent(RandomSource r, Vec3 a, Vec3 b, int deep, double much) {
            int n = 1 << deep;
            Vec3[] p = new Vec3[n + 1];
            p[0] = a;
            p[n] = b;
            for (int step = n; step > 1; step /= 2) {
                for (int i = step / 2; i < n; i += step) {
                    Vec3 u = p[i - step / 2], v = p[i + step / 2];
                    double by = u.distanceTo(v) * much;
                    p[i] = u.add(v).scale(0.5).add((r.nextDouble() - 0.5) * 2 * by, (r.nextDouble() - 0.5) * by * 0.7, (r.nextDouble() - 0.5) * 2 * by);
                }
            }
            return p;
        }

        private static float[] fading(RandomSource r, int count, float from, float to) {
            float[] s = new float[count];
            float uneven = 0.0F;
            for (int i = 0; i < count; i++) {
                uneven = uneven * 0.8F + (r.nextFloat() - 0.5F) * 0.22F;
                s[i] = Mth.lerp((float) Math.pow((float) i / (count - 1), 0.8), from, to) * (1.0F + uneven);
            }
            return s;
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
        Fumes.fire(ground.add(0, -0.1, 0), 1.0F, 0);
        Fumes.burst(ground, 1.15F);
        for (int i = 0; i < 3; i++) Fumes.wisp(ground.add((RANDOM.nextDouble() - 0.5) * 1.2, -0.05, (RANDOM.nextDouble() - 0.5) * 1.2), 0.7F + RANDOM.nextFloat() * 0.5F, 70 + RANDOM.nextInt(60), 0.4F, 0.3F, 10 + i * 6);
        Embers.burst(ground, 26, 1.35);
        Embers.sparks(ground, 22, 1.6);
        Cracks.star(ground, 2.0F);
        Debris.burst(ground, 11, 1.1);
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
            if (b.age >= LIFE) it.remove();
        }
    }

    public static void submit(LevelRenderContext context) {
        if (BOLTS.isEmpty() || ShaderPacks.drawingShadows()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        var camera = mc.gameRenderer.mainCamera();
        Vec3 cam = camera.position(), left = new Vec3(camera.leftVector()), up = new Vec3(camera.upVector());
        PoseStack pose = context.poseStack();
        for (Bolt b : BOLTS) {
            float bright = DreadConfig.reduceFlashing ? 0.7F * (1.0F - (b.age + partial) / LIFE) : BRIGHT[Math.min(b.age, BRIGHT.length - 1)];
            Vec3 at = b.ground.subtract(cam);
            // First the air around it, then the channel itself, which cools from white to violet as it dies.
            Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("beam"), (p, buffer) -> {
                for (Channel c : b.channels) {
                    line(buffer, c, at, c.main ? 7.0F : 3.0F, 0.42F, 0.46F, 1.0F, 0.2F * bright, 8);
                    line(buffer, c, at, c.main ? 1.9F : 1.1F, 0.62F + 0.3F * bright, 0.62F + 0.33F * bright, 1.0F, 1.0F * bright, 1);
                    if (c.main) line(buffer, c, at, 0.75F, 1.0F, 1.0F, 1.0F, 1.2F * bright, 1);
                }
            });
            Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("flare"), (p, buffer) -> {
                Vec3 foot = at.add(0, 0.35, 0);
                float size = 5.5F * (0.5F + 0.5F * bright) * Mth.clamp((float) foot.length() / 7.0F, 0.1F, 1.0F);
                Vec3 r = left.scale(-size), t = up.scale(size);
                Fx.glow(buffer, foot.subtract(r).subtract(t), 0, 1, 0.8F, 0.85F, 1.0F, bright);
                Fx.glow(buffer, foot.add(r).subtract(t), 1, 1, 0.8F, 0.85F, 1.0F, bright);
                Fx.glow(buffer, foot.add(r).add(t), 1, 0, 0.8F, 0.85F, 1.0F, bright);
                Fx.glow(buffer, foot.subtract(r).add(t), 0, 0, 0.8F, 0.85F, 1.0F, bright);
            });
        }
    }

    /** One unbroken band along the channel that always shows you its flat side. every: only every so many points, for the soft parts. */
    private static void line(VertexConsumer to, Channel c, Vec3 at, float width, float r, float g, float b, float much, int every) {
        if (much <= 0.004F) return;
        Vec3 last = null, lastSide = null;
        float lastStrength = 0.0F;
        int end = c.points.length - 1;
        for (int i = 0; i <= end; i = i == end ? end + 1 : Math.min(end, i + every)) {
            // The wider it is, the less it follows every little bend, or it would fold over itself.
            int soft = every * 2 + (width > 1.0F ? 3 : 1);
            Vec3 p = c.points[i].add(at), along = c.points[Math.min(end, i + soft)].subtract(c.points[Math.max(0, i - soft)]), side = along.cross(p);
            // One that comes down on your head stays a line, instead of becoming a wall right in front of your eyes.
            double thin = Math.clamp(p.length() / 11.0, 0.05, 1.0);
            side = side.lengthSqr() < 1.0E-8 ? new Vec3(1, 0, 0) : side.normalize().scale(width * thin * (c.main ? 1.0 : 0.4 + 0.6 * Math.min(1.0F, c.strength[i] * 2.4F)));
            if (lastSide != null && side.dot(lastSide) < 0) side = side.scale(-1);
            // Up there it comes out of the cloud.
            float strength = c.strength[i] * (c.main ? Math.min(1.0F, i / 60.0F) : 1.0F);
            if (last != null) {
                Fx.glow(to, last.subtract(lastSide), 0.0F, 0.5F, r, g, b, much * lastStrength);
                Fx.glow(to, last.add(lastSide), 1.0F, 0.5F, r, g, b, much * lastStrength);
                Fx.glow(to, p.add(side), 1.0F, 0.5F, r, g, b, much * strength);
                Fx.glow(to, p.subtract(side), 0.0F, 0.5F, r, g, b, much * strength);
            }
            last = p;
            lastSide = side;
            lastStrength = strength;
        }
    }
}
