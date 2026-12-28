package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Real lightning: photographs of it (tools/fx/photos.py), stood up where it hits, as tall as it has to be from where you are.
 * It lights up two or three more times along the same way, and is gone in half a second. Where it hits, the ground is thrown
 * up and burns.
 */
public final class Bolts {
    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final int LIFE = 13;
    /** How bright it is, tick by tick: the strike, and then two more down the same channel. */
    private static final float[] BRIGHT = {1.0F, 0.8F, 0.25F, 0.95F, 0.5F, 0.16F, 0.65F, 0.36F, 0.2F, 0.12F, 0.07F, 0.03F, 0.01F};
    /** How long the sky and screen kick lasts after a strike, for the camera shake. */
    private static float kick;

    private Bolts() {}

    /** One photograph of a bolt. foot: how far from its left side it meets the ground. wide: for its height. */
    private record Photo(String name, float foot, float wide) {}

    private static final Photo[] PHOTOS = {new Photo("bolt_a", 0.4392F, 1.0728F), new Photo("bolt_b", 0.7858F, 0.8758F), new Photo("bolt_c", 0.57F, 0.7238F),
            new Photo("bolt_d", 0.7255F, 0.5208F), new Photo("bolt_e", 0.3728F, 0.7701F)};

    /** A bolt that has its place and its way down, whether it has struck yet or not. */
    static final class Shape {
        final Vec3 ground;
        private final Photo photo;
        private final Vec3 right, up;
        private final boolean mirrored;

        Shape(Vec3 ground) {
            this.ground = ground;
            mirrored = RANDOM.nextBoolean();
            Vec3 away = ground.subtract(Minecraft.getInstance().gameRenderer.mainCamera().position());
            double flat = Math.sqrt(away.x * away.x + away.z * away.z);
            // The first is a very thick one, and only good from far away. Close by it has to be a thin one, or it is a pipe.
            photo = PHOTOS[flat < 11 ? 2 + RANDOM.nextInt(2) : flat < 20 ? 1 + RANDOM.nextInt(PHOTOS.length - 1) : RANDOM.nextInt(PHOTOS.length)];
            // Near ones are smaller, or all you would see of them is a white wall.
            double tall = Math.clamp(4 + flat * 2.7, 10, 90), lean = (RANDOM.nextDouble() - 0.5) * 0.16;
            Vec3 side = flat < 0.1 ? new Vec3(1, 0, 0) : new Vec3(-away.z / flat, 0, away.x / flat);
            right = side.scale(Math.cos(lean)).add(0, Math.sin(lean), 0).scale(tall * photo.wide);
            up = side.scale(-Math.sin(lean)).add(0, Math.cos(lean), 0).scale(tall);
        }

        /** One that crawls over the ground instead, from the edge of a circle in to its middle, along this heading. */
        Shape(Vec3 middle, double heading, float radius, RandomSource random) {
            ground = middle;
            mirrored = random.nextBoolean();
            photo = PHOTOS[1 + random.nextInt(PHOTOS.length - 1)];
            up = new Vec3(Math.cos(heading), 0, Math.sin(heading)).scale(radius);
            right = new Vec3(-Math.sin(heading), 0, Math.cos(heading)).scale(radius * photo.wide);
        }

        /** Its light, from the clouds down to this far (0 to 1), given how much of it there is up there and at its lower end. */
        void draw(OrderedSubmitNodeCollector to, PoseStack pose, Vec3 cam, float down, float above, float below, float r, float g, float b) {
            if (down <= 0.0F || Math.max(above, below) <= 0.003F) return;
            Vec3 left = ground.subtract(cam).add(0, -0.04, 0).subtract(right.scale(mirrored ? 1.0F - photo.foot : photo.foot));
            Fx.draw(to, pose, Fx.light(photo.name), (p, buffer) -> {
                float mid = Math.max(0.0F, down - 0.2F), end = down >= 1.0F ? 1.0F : Math.max(0.0F, down - 0.06F);
                band(buffer, left, 0.0F, mid, above, above, r, g, b);
                band(buffer, left, mid, end, above, below, r, g, b);
                // While it is still on its way, its end isn't cut off.
                band(buffer, left, end, down, below, 0.0F, r, g, b);
            });
        }

        private void band(VertexConsumer to, Vec3 left, float from, float till, float light, float lower, float r, float g, float b) {
            if (till <= from) return;
            Vec3 high = left.add(up.scale(1.0 - from)), low = left.add(up.scale(1.0 - till));
            float u0 = mirrored ? 1.0F : 0.0F, u1 = 1.0F - u0;
            Fx.glow(to, low, u0, till, r, g, b, lower);
            Fx.glow(to, low.add(right), u1, till, r, g, b, lower);
            Fx.glow(to, high.add(right), u1, from, r, g, b, light);
            Fx.glow(to, high, u0, from, r, g, b, light);
        }
    }

    private static final class Bolt {
        final Shape shape;
        int age;

        Bolt(Shape shape) {
            this.shape = shape;
        }
    }

    public static void strike(Vec3 ground, boolean blinding) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        // If its way down could be seen before, it takes that one.
        BOLTS.add(new Bolt(Marks.takeShape(ground)));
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
            // It cools from white to violet as it dies. At its brightest it is more than the picture can hold, unless you stand next to it.
            float near = Mth.clamp((float) b.shape.ground.distanceTo(cam) / 14.0F, 0.3F, 1.0F);
            // One that hits right where you are is only light: you are in it, and you don't see a shape.
            float shape = bright * Mth.clamp(((float) b.shape.ground.subtract(cam).horizontalDistance() - 2.2F) / 3.0F, 0.0F, 1.0F);
            b.shape.draw(context.submitNodeCollector().order(2), pose, cam, 1.0F, shape, shape, 0.5F + 0.5F * bright, 0.47F + 0.53F * bright, 1.0F);
            float more = (shape - 0.35F) * near;
            if (more > 0.0F) b.shape.draw(context.submitNodeCollector().order(2), pose, cam, 1.0F, more, more, 1.0F, 1.0F, 1.0F);
            Vec3 at = b.shape.ground.subtract(cam);
            Fx.draw(context.submitNodeCollector().order(2), pose, Fx.light("flare"), (p, buffer) -> {
                // The ground around it is lit up, and the place itself is too bright to look at.
                Fx.flat(buffer, at.add(0, 0.06, 0), 10.0F, 0.62F, 0.68F, 1.0F, 0.75F * bright);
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
}
