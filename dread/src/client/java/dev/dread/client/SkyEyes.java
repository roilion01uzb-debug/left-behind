package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dread.DreadSounds;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * He is looking for you, and he isn't doing it from the ground. Low in the sky, behind the trees, the clouds draw together
 * into a head as wide as a hill, and its eyes light it from inside. They find you, they blink once, and it comes apart.
 * Anything solid hides it, and you.
 */
public final class SkyEyes {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float heading;
    private static float drift;
    private static int age = -1;
    private static int length;
    /** Lightning inside the cloud, dying down. */
    private static float flash;

    private SkyEyes() {}

    /** @param from where he is, or null: they open on that side of the sky */
    static void open(int ticks, Vec3 from) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 d = from == null ? mc.player.getLookAngle() : from.subtract(mc.player.position());
        if (d.multiply(1, 0, 1).lengthSqr() < 1.0) d = mc.player.getLookAngle();
        heading = (float) Math.atan2(d.z, d.x);
        // They start a little to one side: you see them find you.
        drift = (RANDOM.nextBoolean() ? 1 : -1) * 0.22F;
        age = 0;
        length = Math.max(40, ticks);
        DreadSoundPlayer.head(DreadSounds.SKY_OPEN, 0.96F + RANDOM.nextFloat() * 0.06F, 1.0F);
        mc.level.setSkyFlashTime(3);
    }

    public static boolean active() {
        return age >= 0;
    }

    static void reset() {
        age = -1;
    }

    static void tick(Minecraft mc) {
        if (age < 0) return;
        if (++age > length) age = -1;
        flash *= 0.72F;
        if (age > 4 && age < length - 10 && RANDOM.nextFloat() < 0.07F && !DreadConfig.reduceFlashing) {
            mc.level.setSkyFlashTime(2);
            flash = 1.0F;
        }
    }

    private static float smooth(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    static void submit(LevelRenderContext context) {
        if (age < 0) return;
        Minecraft mc = Minecraft.getInstance();
        float t = age + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float lids = smooth(0.0F, 16.0F, t) * (1.0F - smooth(length - 9.0F, length - 1.0F, t));
        // One blink, once they have found you.
        float blinkAt = length * 0.58F;
        lids *= 1.0F - 0.96F * smooth(blinkAt - 3.0F, blinkAt, t) * (1.0F - smooth(blinkAt + 2.0F, blinkAt + 7.0F, t));
        // The cloud is there before the eyes are, and still there after them.
        float cloud = smooth(0.0F, 20.0F, t) * (1.0F - smooth(length - 14.0F, length, t));
        if (cloud < 0.01F) return;
        float look = heading + drift * (1.0F - smooth(18.0F, 34.0F, t));
        // As far as the picture goes, so hills and trees are in front of it.
        float far = Math.min(150.0F, mc.options.getEffectiveRenderDistance() * 16 * 0.62F), size = far * 0.43F, up = 0.40F;
        Vec3 dir = new Vec3(Math.cos(look) * Math.cos(up), Math.sin(up), Math.sin(look) * Math.cos(up)), at = dir.scale(far);
        Vec3 right = new Vec3(-Math.sin(look), 0, Math.cos(look)).scale(size), high = dir.scale(-1).cross(right.normalize()).normalize().scale(size);
        Vec3 top = high.y < 0 ? high.scale(-1) : high;
        PoseStack pose = context.poseStack();
        float frame = (t * 0.16F) % 36.0F, flicker = DreadConfig.reduceFlashing ? 1.0F : 0.94F + 0.06F * Mth.sin(t * 0.9F) * Mth.sin(t * 0.37F), shine = lids * flicker;
        // As bright as the clouds are at this time of day, but never quite lost in the night.
        float day = Mth.clamp(mc.level.getSkyDarken() > 7 ? 0.48F : 1.0F - 0.07F * mc.level.getSkyDarken(), 0.48F, 1.0F) + 0.45F * flash;
        Fx.draw(context.submitNodeCollector(), pose, Fx.matter("sky_face"), (p, b) -> Fx.frame(b, at, right, top, frame, false, day, day, day, 0.97F * cloud, LightCoordsUtil.FULL_BRIGHT, false, 1.0F));
        Fx.draw(context.submitNodeCollector().order(1), pose, Fx.light("sky_eyes"), (p, b) -> Fx.frame(b, at.scale(0.999), right, top, frame, false, 1.0F, 1.0F, 1.0F, shine, LightCoordsUtil.FULL_BRIGHT, true, 1.0F));
    }
}
