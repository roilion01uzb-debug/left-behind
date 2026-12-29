package dev.dread.client;

import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Eyes open in the dark, one pair and then another, until there are some whichever way you turn. Round each of them the dark
 * is a little thicker than it should be. They don't come nearer. They shut when you look straight at them, and others open
 * somewhere you aren't looking; and then all of them shut at once, and for a moment nothing happens.
 */
public final class Watchers {
    private static final List<Pair> PAIRS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static int left, most, age, last;

    private static final class Pair {
        final Vec3 at;
        final float size, tilt;
        final int first = RANDOM.nextInt(400);
        float open, openO;
        int age, looked;
        boolean shut, face;

        Pair(Vec3 at, float size, float tilt) {
            this.at = at;
            this.size = size;
            this.tilt = tilt;
        }
    }

    private Watchers() {}

    static void begin(int ticks, int pairs) {
        left = ticks;
        most = pairs;
        age = 0;
        last = -1;
    }

    public static int count() {
        return PAIRS.size();
    }

    static void reset() {
        PAIRS.clear();
        left = 0;
        last = -1;
    }

    static void tick(Minecraft mc) {
        if (left <= 0 && PAIRS.isEmpty() && last < 0 || mc.player == null) return;
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        for (Iterator<Pair> it = PAIRS.iterator(); it.hasNext(); ) {
            Pair p = it.next();
            p.age++;
            p.openO = p.open;
            Vec3 to = p.at.subtract(eye);
            boolean seen = look.dot(to.normalize()) > Math.cos(Math.atan2(0.8, to.length()));
            p.looked = seen ? p.looked + 1 : Math.max(0, p.looked - 1);
            if (p.looked > 14 || to.length() < 2.0) p.shut = true;
            boolean blink = (p.age + p.first) % 113 < 4;
            p.open = Mth.clamp(p.open + (p.shut ? -0.24F : blink ? -0.3F : 0.09F), 0.0F, 1.0F);
            if (p.shut && p.open <= 0.0F && p.openO <= 0.0F) it.remove();
        }
        if (left > 0) {
            age++;
            // The first one takes its time. After that they come faster and faster.
            int every = Math.max(3, 26 - age / 6);
            if (PAIRS.size() < most && age % every == 1) {
                Pair p = somewhere(mc, eye, look);
                if (p != null) {
                    PAIRS.add(p);
                    if (PAIRS.size() == 1 || RANDOM.nextInt(3) == 0) DreadSoundPlayer.at(DreadSounds.PRESENCE_FAR, p.at, 0.9F + RANDOM.nextFloat() * 0.15F, 0.8F);
                }
            }
            if (--left <= 0) {
                for (Pair p : PAIRS) p.shut = true;
                DreadSoundPlayer.head(DreadSounds.STARE_CUT, 0.9F, 0.6F);
                last = 44 + RANDOM.nextInt(20);
            }
            return;
        }
        // Then one more, and that one is close.
        if (last > 0 && --last == 0) {
            last = -1;
            Vec3 flat = look.multiply(1, 0, 1).normalize();
            for (double far : new double[] {3.6, 2.8, 2.1}) {
                Vec3 at = eye.add(flat.scale(far)).add(0, 0.02, 0);
                if (!free(mc, eye, at)) continue;
                Pair p = new Pair(at, 2.7F, 0.1F);
                p.open = 0.5F;
                p.openO = 0.3F;
                p.looked = 0;
                p.face = true;
                PAIRS.add(p);
                Frames.kick(5, true);
                DreadShake.jolt(1.0F);
                DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 0.95F, 1.0F);
                break;
            }
        }
    }

    private static Pair somewhere(Minecraft mc, Vec3 eye, Vec3 look) {
        double yaw = Math.atan2(look.z, look.x);
        for (int tries = 0; tries < 14; tries++) {
            // Most of them at the edge of what you see; the rest behind you, for when you turn round.
            double off = PAIRS.isEmpty() ? (RANDOM.nextBoolean() ? 0.4 : -0.4) : RANDOM.nextFloat() < 0.66F ? (RANDOM.nextDouble() - 0.5) * 2.1 : Math.PI + (RANDOM.nextDouble() - 0.5) * 3.0;
            double a = yaw + off, r = 4.5 + RANDOM.nextDouble() * RANDOM.nextDouble() * 10.0;
            Vec3 at = eye.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            double top = Ground.height(mc, at, 7);
            if (Double.isNaN(top)) continue;
            at = new Vec3(at.x, top + 1.35 + RANDOM.nextDouble() * 0.45 + (RANDOM.nextInt(6) == 0 ? 1.6 : 0.0), at.z);
            Vec3 place = at;
            if (PAIRS.stream().anyMatch(p -> p.at.distanceToSqr(place) < 4.0) || !free(mc, eye, at)) continue;
            return new Pair(at, 1.15F + RANDOM.nextFloat() * 0.35F + (float) r * 0.05F, (RANDOM.nextFloat() - 0.5F) * 0.36F);
        }
        return null;
    }

    private static boolean free(Minecraft mc, Vec3 eye, Vec3 at) {
        return mc.level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    /** The last ones come at you. */
    private static Vec3 nearer(Pair p, float partial) {
        if (!p.face) return p.at;
        Vec3 eye = Minecraft.getInstance().gameRenderer.mainCamera().position();
        return eye.lerp(p.at, 1.0 - 0.42 * Mth.square(Math.min(1.0F, (p.age + partial) / 15.0F)));
    }

    static void submit(LevelRenderContext context) {
        if (PAIRS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        // The dark they are in. Under a shader pack the evening sky shines through one layer of it, so there it's laid on twice.
        int layers = ShaderPacks.on() ? 2 : 1;
        Fx.draw(context.submitNodeCollector().order(3), context.poseStack(), Fx.matter("puff"), (pose, buffer) -> {
            for (int i = 0; i < layers; i++) for (Pair p : PAIRS) {
                Vec3 at = nearer(p, partial).subtract(cam), side = new Vec3(-at.z, 0, at.x).normalize();
                float open = Mth.lerp(partial, p.openO, p.open), t = p.age + p.first + partial;
                Fx.frame(buffer, at.add(at.normalize().scale(0.35)).add(0, -0.05, 0), side.scale(1.25 * p.size), new Vec3(0, 1.3 * p.size, 0), 10.0F + 6.0F * (1.0F + Mth.sin(t * 0.02F)), p.first % 2 == 0,
                        0.0F, 0.0F, 0.0F, 0.66F * Math.min(1.0F, open * 1.5F), LightCoordsUtil.pack(0, 15), false, 1.0F);
            }
        });
        for (Pair p : PAIRS) {
            if (!p.face) continue;
            // The last ones aren't alone. There is a face to them, as far as smoke can make one.
            Vec3 at = nearer(p, partial).subtract(cam), side = new Vec3(-at.z, 0, at.x).normalize().scale(0.53 * p.size), up = new Vec3(0, 0.53 * p.size, 0);
            float open = Mth.lerp(partial, p.openO, p.open), frame = (p.age + partial) * 0.5F % 36.0F;
            Fx.draw(context.submitNodeCollector().order(4), context.poseStack(), Fx.matter("sky_face"), (pose, buffer) -> {
                for (int i = ShaderPacks.on() ? 3 : 0; i > 0; i--)
                    Fx.frame(buffer, at.scale(1.02 + 0.02 * i), side, up, frame, false, 0.0F, 0.0F, 0.0F, 0.97F * open, LightCoordsUtil.pack(0, 15), false, 1.0F);
                Fx.frame(buffer, at.scale(1.02), side, up, frame, false, 1.0F, 1.0F, 1.0F, 0.97F * open, LightCoordsUtil.pack(3, 15), false, 1.0F);
            });
            // There the smoke itself is too dark to be made out in the evening, so it gets a little cold light of its own.
            if (ShaderPacks.on()) Fx.draw(context.submitNodeCollector().order(4), context.poseStack(), Fx.light("sky_face"), (pose, buffer) ->
                    Fx.frame(buffer, at, side, up, frame, false, 0.80F, 0.88F, 1.0F, 0.85F * open, LightCoordsUtil.FULL_BRIGHT, false, 1.0F));
        }
        for (Pair p : PAIRS) EyesInDark.draw(context, nearer(p, partial), cam, p.size, Mth.lerp(partial, p.openO, p.open) * (p.face ? 0.72F : 1.0F), p.tilt, p.age + p.first + partial, p.face ? 0.7F : 1.0F);
    }
}
