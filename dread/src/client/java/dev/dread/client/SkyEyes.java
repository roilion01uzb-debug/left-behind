package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * He is looking for you, and he isn't doing it from the ground. Two eyes as wide as a hill open in the sky, low, behind the
 * trees. They find you, they blink once, and they close. Anything solid hides them, and you.
 */
public final class SkyEyes {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float heading;
    private static float drift;
    private static int age = -1;
    private static int length;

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
        // Lightning inside the clouds behind them.
        if (age > 4 && age < length - 10 && RANDOM.nextFloat() < 0.07F && !DreadConfig.reduceFlashing) mc.level.setSkyFlashTime(2);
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
        if (lids < 0.01F) return;
        float open = lids;
        float bright = 0.35F + 0.65F * smooth(4.0F, 22.0F, t);
        float look = heading + drift * (1.0F - smooth(18.0F, 34.0F, t));
        // As far as the picture goes, so hills and trees are in front of them.
        float far = Math.min(150.0F, mc.options.getEffectiveRenderDistance() * 16 * 0.72F);
        float scale = far / 100.0F;
        float up = 0.42F;
        Vec3 dir = new Vec3(Math.cos(look) * Math.cos(up), Math.sin(up), Math.sin(look) * Math.cos(up));
        Vec3 c = dir.scale(far);
        Vec3 right = new Vec3(-Math.sin(look), 0, Math.cos(look));
        Vec3 high = right.cross(dir).normalize();
        if (high.y < 0) high = high.scale(-1);
        Vec3 h = high;
        PoseStack pose = context.poseStack();
        float a = bright;
        // A pack makes its own haze.
        int haze = ShaderPacks.on() ? 2 : 4;
        Light.draw(context.submitNodeCollector(), pose, (p, b) -> {
            for (int e = -1; e <= 1; e += 2) {
                Vec3 at = c.add(right.scale(e * 11.0 * scale));
                float w = 5.6F * scale, half = 2.8F * scale * open;
                // Two flat bright shapes, as they are in his face, and what they do to the haze around them.
                soft(b, at, right, h, w, half, 0.9F * scale, 0.97F, 0.98F, 1.0F, 0.92F * a);
                for (int k = 1; k <= haze; k++) soft(b, at, right, h, w * 0.6F, half * 0.4F, (3.0F + 4.5F * k) * scale, 0.72F, 0.8F, 1.0F, 0.085F * a * (0.35F + 0.65F * open));
            }
        });
    }

    /** A rectangle with a soft edge this wide around it. */
    private static void soft(VertexConsumer b, Vec3 c, Vec3 right, Vec3 up, float w, float h, float edge, float r, float g, float bl, float a) {
        float[] xs = {-w - edge, -w, w, w + edge}, ys = {-h - edge, -h, h, h + edge};
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                for (int face = 0; face < 2; face++) {
                    for (int n = 0; n < 4; n++) {
                        int k = face == 0 ? n : 3 - n;
                        int x = i + (k == 1 || k == 2 ? 1 : 0), y = j + (k >= 2 ? 1 : 0);
                        Vec3 v = c.add(right.scale(xs[x])).add(up.scale(ys[y]));
                        boolean in = x > 0 && x < 3 && y > 0 && y < 3;
                        b.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(r, g, bl, in ? a : 0.0F);
                    }
                }
            }
        }
    }
}
