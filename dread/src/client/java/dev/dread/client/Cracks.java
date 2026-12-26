package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.dread.DreadSounds;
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

/**
 * The ground splits, and you can look down into it: rock walls that get darker, and then red, the further down you see, and
 * something burning at the bottom. Its edges are ragged and scorched, and the crust along them is pushed up. A star of it is
 * left where lightning hits; and when he opens the ground, one long crack runs from his feet to where you were standing, a
 * hairline at first, and a moment later all of it opens and throws up earth and fire. Nothing in the world is touched.
 *
 * <p>There is no real hole. For every point of the opening it is worked out which part of which wall you would see through
 * it from where you are, and that is what is drawn there.
 */
public final class Cracks {
    private static final List<Crack> CRACKS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Blocks between one rib and the next. Edges are only as ragged as these are close. */
    private static final float STEP = 0.09F;
    /** How many blocks of the wall one picture of it covers. */
    private static final float WALL = 1.7F;
    private static final int ACROSS = 6;

    /** Across the crack at one place: the middle, the way to its left side, and how far away each side is when it is open. */
    private record Rib(Vec3 at, float nx, float nz, float left, float right, float along, boolean joined) {}

    /** A piece of the crust along the edge. */
    private record Slab(Vec3 at, Rocks.Shape shape, Rocks.Skin skin, float size, float yaw, float tilt, float along) {}

    private static final class Crack {
        final List<Rib> ribs = new ArrayList<>();
        final List<Slab> slabs = new ArrayList<>();
        /** Blocks a tick. */
        final float speed;
        final int life;
        /** When the long one opens, or -1. */
        final int opens;
        int age;

        Crack(float speed, int life, int opens) {
            this.speed = speed;
            this.life = life;
            this.opens = opens;
        }

        /** How far open it is where the front has been this long ago, from 0 to a little over 1. */
        float open(float along, float age) {
            float in = Mth.clamp((age * speed - along) / 0.8F, 0.0F, 1.0F);
            float end = Mth.clamp((life - age) / 34.0F, 0.0F, 1.0F);
            float wide = opens < 0 ? 1.0F : age < opens ? 0.24F : 0.24F + 0.8F * (1.0F - (float) Math.exp(-(age - opens) / 2.2F));
            return in * in * (3.0F - 2.0F * in) * end * end * (3.0F - 2.0F * end) * wide;
        }

        /** How hard it burns down there. */
        float heat(float along, float age) {
            float since = opens < 0 ? age - along / speed : age - opens;
            if (since < 0.0F) return 0.45F;
            return opens < 0 ? 1.15F * (float) Math.exp(-since / 40.0F) : 0.75F * (float) Math.exp(-since / 9.0F) + 0.95F * (float) Math.exp(-since / 110.0F);
        }
    }

    private Cracks() {}

    /** A star of cracks, where something has hit. */
    static void star(Vec3 at, float radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || CRACKS.size() > 24) return;
        Crack c = new Crack(0.9F, 170, -1);
        int arms = 5 + RANDOM.nextInt(3);
        for (int i = 0; i < arms; i++) {
            double a = Math.PI * 2 * (i + RANDOM.nextDouble() * 0.6) / arms;
            grow(mc, c, at, a, radius * (0.6F + RANDOM.nextFloat() * 0.7F), 0.11F, 0.0F, 1);
            if (RANDOM.nextInt(3) > 0) {
                double b = a + Math.PI / arms;
                slab(mc, c, at.add(Math.cos(b) * 0.42, 0, Math.sin(b) * 0.42), b, 0.4F + RANDOM.nextFloat() * 0.25F, 0.3F);
            }
        }
        if (!c.ribs.isEmpty()) CRACKS.add(c);
    }

    /** The long one, from here to there. It gets there after this many ticks, and then it opens. */
    static void run(Vec3 from, Vec3 to, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 d = to.subtract(from).multiply(1, 0, 1);
        float length = (float) d.length();
        if (length < 1.0F) return;
        Crack c = new Crack(length / Math.max(1, ticks - 6), ticks + 190, ticks);
        double heading = Math.atan2(d.z, d.x);
        Vec3 side = new Vec3(-d.z, 0, d.x).normalize();
        int count = Math.max(4, Math.round(length / STEP)), fork = 8;
        // It wanders on the way, but it ends at your feet.
        float[] off = jagged(count + 1, 0.42F, 0.62F), left = jagged(count + 1, 0.5F, 0.75F), right = jagged(count + 1, 0.5F, 0.75F);
        double y = from.y;
        boolean joined = false;
        for (int i = 0; i <= count; i++) {
            float along = length * i / count;
            float held = Math.min(1.0F, Math.min(along, length - along) / 1.6F);
            Vec3 at = onGround(mc, from.add(d.scale((double) i / count)).add(side.scale(off[i] * held)), y);
            if (at == null) {
                joined = false;
                continue;
            }
            float w = 0.36F * (float) Math.sqrt(Math.min(1.0F, Math.min(along / 1.3F, (length - along) / 0.9F) + 0.02F));
            c.ribs.add(new Rib(at, (float) side.x, (float) side.z, w * Math.max(0.3F, 0.85F + left[i]), w * Math.max(0.3F, 0.85F + right[i]), along, joined && Math.abs(at.y - y) < 0.3));
            joined = true;
            y = at.y;
            if (--fork <= 0 && along > 0.8F && along < length - 0.8F) {
                fork = 7 + RANDOM.nextInt(12);
                int way = RANDOM.nextBoolean() ? 1 : -1;
                grow(mc, c, at, heading + way * (0.45 + RANDOM.nextDouble() * 0.7), 0.7F + RANDOM.nextFloat() * 1.9F, 0.10F + RANDOM.nextFloat() * 0.05F, along, 1);
            }
            if (i % 5 == 1 && held > 0.4F) {
                int way = i % 2 == 0 ? 1 : -1;
                float out = w * 1.25F + 0.12F + RANDOM.nextFloat() * 0.15F;
                slab(mc, c, at.add(side.scale(way * out)), Math.atan2(side.z * way, side.x * way) + (RANDOM.nextDouble() - 0.5) * 0.9, 0.26F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.5F, along);
            }
        }
        CRACKS.add(c);
        DreadSoundPlayer.at(DreadSounds.CRACK_RUN, from.add(d.scale(0.4)), 0.95F + RANDOM.nextFloat() * 0.1F, 2.6F);
    }

    /** One arm: narrower and narrower, now and then a smaller one off it. */
    private static void grow(Minecraft mc, Crack c, Vec3 from, double heading, float length, float width, float along, int forks) {
        int count = Math.max(4, Math.round(length / STEP));
        float[] bend = jagged(count + 1, 0.8F, 0.6F), left = jagged(count + 1, 0.55F, 0.8F), right = jagged(count + 1, 0.55F, 0.8F);
        Vec3 at = onGround(mc, from, from.y);
        boolean joined = false;
        for (int i = 0; i <= count && at != null; i++) {
            float w = width * (float) Math.pow(1.0F - (float) i / count, 0.7);
            double way = heading + bend[i];
            c.ribs.add(new Rib(at, (float) -Math.sin(way), (float) Math.cos(way), w * Math.max(0.25F, 0.85F + left[i]), w * Math.max(0.25F, 0.85F + right[i]), along + i * STEP, joined));
            if (forks > 0 && i > 2 && i < count - 3 && RANDOM.nextFloat() < 0.09F) {
                grow(mc, c, at, way + (RANDOM.nextBoolean() ? 0.8 : -0.8), length * (0.25F + RANDOM.nextFloat() * 0.3F), w * 0.75F, along + i * STEP, forks - 1);
            }
            Vec3 next = onGround(mc, at.add(Math.cos(way) * STEP, 0, Math.sin(way) * STEP), at.y);
            joined = next != null && Math.abs(next.y - at.y) < 0.3;
            at = next;
        }
    }

    private static void slab(Minecraft mc, Crack c, Vec3 at, double out, float size, float along) {
        BlockPos ground = Ground.block(mc, at, 2);
        if (ground == null) return;
        Rocks.Skin skin = Rocks.skin(mc, mc.level.getBlockState(ground), ground);
        if (skin == null) return;
        c.slabs.add(new Slab(new Vec3(at.x, Ground.top(mc, ground), at.z), Rocks.shape(RANDOM, true), skin, size, (float) out, (RANDOM.nextInt(3) == 0 ? 0.5F : -0.7F) * (0.3F + RANDOM.nextFloat() * 0.5F), along));
    }

    /** A line that wanders at every scale at once, the way things break. Its ends are at 0. */
    private static float[] jagged(int count, float much, float rough) {
        int n = Integer.highestOneBit(Math.max(1, count - 1));
        if (n < count) n *= 2;
        float[] a = new float[n + 1];
        for (int step = n; step > 1; step /= 2, much *= rough) {
            for (int i = step / 2; i < n; i += step) a[i] = (a[i - step / 2] + a[i + step / 2]) * 0.5F + (RANDOM.nextFloat() - 0.5F) * much * 2.0F;
        }
        float[] out = new float[count];
        for (int i = 0; i < count; i++) out[i] = a[i * n / Math.max(1, count - 1)];
        return out;
    }

    private static Vec3 onGround(Minecraft mc, Vec3 at, double near) {
        double y = Ground.height(mc, new Vec3(at.x, near, at.z), 2);
        return Double.isNaN(y) ? null : new Vec3(at.x, y, at.z);
    }

    public static int count() {
        return CRACKS.size();
    }

    static void reset() {
        CRACKS.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Crack> it = CRACKS.iterator(); it.hasNext(); ) {
            Crack c = it.next();
            c.age++;
            float front = c.age * c.speed;
            if (c.opens > 0 && c.age < c.opens) {
                for (Rib r : c.ribs) {
                    if (r.along > front || r.along < front - c.speed || r.left < 0.12F) continue;
                    if (RANDOM.nextInt(5) == 0) Fumes.puff(r.at, 0.35F + RANDOM.nextFloat() * 0.4F);
                    if (RANDOM.nextInt(6) == 0) Embers.burst(r.at, 1, 0.5);
                    if (RANDOM.nextInt(5) == 0) Debris.burst(r.at, 1, 0.5);
                }
                if (c.age % 3 == 0) DreadShake.jolt(0.35F);
            }
            if (c.age == c.opens) open(c);
            if (c.age > c.life) it.remove();
        }
    }

    private static void open(Crack c) {
        Vec3 middle = Vec3.ZERO;
        int n = 0;
        for (Rib r : c.ribs) {
            if (r.left + r.right < 0.3F) continue;
            middle = middle.add(r.at);
            n++;
            if (n % 11 == 3) Fumes.burst(r.at, 0.75F + RANDOM.nextFloat() * 0.55F);
            if (n % 23 == 9) Fumes.fire(r.at.add(0, -0.1, 0), 0.65F + RANDOM.nextFloat() * 0.5F, RANDOM.nextInt(4));
            if (n % 13 == 1) Fumes.wisp(r.at.add(0, -0.12, 0), 0.8F + RANDOM.nextFloat() * 0.6F, 90 + RANDOM.nextInt(70), 0.42F, 0.55F, 8 + RANDOM.nextInt(16));
            if (n % 7 == 0) Debris.burst(r.at, 3, 1.35);
            if (n % 2 == 0) Embers.burst(r.at, 2, 1.0);
        }
        if (n > 0) DreadSoundPlayer.at(DreadSounds.CRACK_OPEN, middle.scale(1.0 / n), 0.95F + RANDOM.nextFloat() * 0.1F, 4.0F);
        DreadShake.jolt(2.2F);
        Frames.impact(2);
    }

    static void submit(LevelRenderContext context) {
        if (CRACKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Crack c : CRACKS) {
            float age = c.age + partial;
            for (Slab s : c.slabs) slab(mc, context, pose, c, s, age, cam);
            Fx.draw(context.submitNodeCollector(), pose, Fx.matter("scorch"), (p, b) -> each(c, age, cam, (r, q, a, z) -> scorch(mc, b, r, q, a, z, cam)));
            Fx.draw(context.submitNodeCollector().order(1), pose, Fx.solid("crack_wall"), (p, b) -> each(c, age, cam, (r, q, a, z) -> hole(mc, b, r, q, a, z, cam, -c.heat(r.along, age))));
            Fx.fire(context.submitNodeCollector().order(2), pose, "crack_heat", (p, b) -> each(c, age, cam, (r, q, a, z) -> {
                float heat = c.heat(r.along, age) * (0.93F + 0.07F * Mth.sin(age * 0.23F + r.along * 2.1F));
                if (heat > 0.02F) hole(mc, b, r, q, a, z, cam, heat);
            }));
            Fx.fire(context.submitNodeCollector().order(2), pose, "beam", (p, b) -> each(c, age, cam, (r, q, a, z) -> spill(b, r, q, a, z, cam, c.heat(r.along, age))));
        }
    }

    private interface Stretch {
        void draw(Rib a, Rib b, float openA, float openB);
    }

    private static void each(Crack c, float age, Vec3 cam, Stretch stretch) {
        Rib last = null;
        float was = 0.0F;
        for (Rib r : c.ribs) {
            float open = c.open(r.along, age);
            if (last != null && r.joined && (open > 0.004F || was > 0.004F) && cam.y - r.at.y > 0.15) stretch.draw(last, r, was, open);
            last = r;
            was = open;
        }
    }

    private static int light(Minecraft mc, Rib r) {
        return LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(r.at.x, r.at.y + 0.5, r.at.z));
    }

    /** @param heat how brightly it glows; or less than 0 for the rock itself, and how much that glow lights it */
    private static void hole(Minecraft mc, VertexConsumer to, Rib a, Rib b, float openA, float openB, Vec3 cam, float heat) {
        int light = heat >= 0.0F ? LightCoordsUtil.FULL_BRIGHT : ShaderPacks.on() ? Fx.burning(light(mc, a), -0.75F * heat) : light(mc, a);
        for (int i = 0; i < ACROSS; i++) {
            float s = (float) i / ACROSS, t = (float) (i + 1) / ACROSS;
            inside(to, a, openA, s, cam, heat, light);
            inside(to, a, openA, t, cam, heat, light);
            inside(to, b, openB, t, cam, heat, light);
            inside(to, b, openB, s, cam, heat, light);
        }
    }

    /** One point of the opening, and which point of the wall is seen through it. */
    private static void inside(VertexConsumer to, Rib r, float open, float across, Vec3 cam, float heat, int light) {
        float left = r.left * open, right = r.right * open, off = Mth.lerp(across, left, -right);
        double x = r.at.x + r.nx * off - cam.x, z = r.at.z + r.nz * off - cam.z, high = cam.y - r.at.y;
        double far = Math.max(0.03, Math.sqrt(x * x + z * z));
        // Going on the way you look, how far is it to the wall, and how far down do you look on the way there?
        double sideways = (x * r.nx + z * r.nz) / far, forward = (-x * r.nz + z * r.nx) / far;
        double gap = (sideways > 0 ? left - off : off + right) / Math.max(0.14, Math.abs(sideways));
        double deep = 0.28 + 2.1 * (left + right), down = Math.min(0.985, high * gap / far / deep);
        float u = (float) ((r.along - forward * gap) / WALL), v = (float) Math.max(0.004, down);
        double y = r.at.y - cam.y + (heat < 0.0F ? 0.020 : 0.024);
        if (heat < 0.0F) Fx.point(to, x, y, z, u, v, 1.0F, 1.0F, 1.0F, 1.0F, light);
        else Fx.glow(to, new Vec3(x, y, z), u, v, 1.0F, 1.0F, 1.0F, heat);
    }

    /** Burnt earth on both sides, further out where it is wider. */
    private static void scorch(Minecraft mc, VertexConsumer to, Rib a, Rib b, float openA, float openB, Vec3 cam) {
        int light = light(mc, a);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 4; i++) {
                Rib r = i < 2 ? a : b;
                float open = i < 2 ? openA : openB, edge = (side > 0 ? r.left : r.right) * open;
                boolean out = i == 1 || i == 2;
                float off = side * (out ? edge + 0.14F * Math.min(1.0F, open * 3.0F) + 1.7F * edge : edge * 0.8F);
                Fx.point(to, r.at.x + r.nx * off - cam.x, r.at.y - cam.y + 0.012, r.at.z + r.nz * off - cam.z, r.along / 2.0F + side * 0.31F, out ? 0.98F : 0.02F,
                        1.0F, 1.0F, 1.0F, Math.min(1.0F, open * 3.0F), light);
            }
        }
    }

    /** Its light on the ground beside it. */
    private static void spill(VertexConsumer to, Rib a, Rib b, float openA, float openB, Vec3 cam, float heat) {
        if (heat < 0.03F) return;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 4; i++) {
                Rib r = i < 2 ? a : b;
                float open = i < 2 ? openA : openB, edge = (side > 0 ? r.left : r.right) * open;
                boolean out = i == 1 || i == 2;
                float off = side * (out ? edge + 5.0F * edge + 0.1F * open : edge);
                Fx.glow(to, new Vec3(r.at.x + r.nx * off - cam.x, r.at.y - cam.y + 0.016, r.at.z + r.nz * off - cam.z), out ? 0.99F : 0.56F, 0.5F, 1.0F, 0.36F, 0.10F, 0.6F * heat * Math.min(1.0F, open * 2.0F));
            }
        }
    }

    private static void slab(Minecraft mc, LevelRenderContext context, PoseStack pose, Crack c, Slab s, float age, Vec3 cam) {
        float open = c.open(s.along, age);
        if (open <= 0.01F) return;
        // Some of it is pushed up along the crack; most of it has lost its hold and hangs in.
        float up = Math.min(1.15F, open);
        pose.pushPose();
        pose.translate(s.at.x - cam.x, s.at.y - cam.y, s.at.z - cam.z);
        pose.rotate(Axis.YP, -s.yaw);
        pose.translate((s.tilt > 0 ? 0.5F : 0.1F) * s.size, 0.0F, 0.0F);
        pose.rotate(Axis.ZP, -s.tilt * up);
        pose.translate((s.tilt > 0 ? -0.42F : 0.0F) * s.size, (0.03F - 0.16F * (1.0F - Math.min(1.0F, up * 1.6F))) * s.size - 0.12F * s.size, 0.0F);
        pose.scale(s.size, s.size, s.size);
        Rocks.submit(context.submitNodeCollector(), pose, s.shape, s.skin, LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(s.at.x, s.at.y + 0.5, s.at.z)), 0.94F);
        pose.popPose();
    }
}
