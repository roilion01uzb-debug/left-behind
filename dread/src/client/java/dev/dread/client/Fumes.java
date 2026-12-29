package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Dust, smoke and fire that move the way they really do: every one of them is a short film of the real thing, played once on a
 * picture that turns to you, and many of them lie over one another. They have the light of where they are, and the colour of
 * what they were thrown out of.
 */
final class Fumes {
    private static final int MOST = 260;
    private static final List<Puff> PUFFS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    enum Kind {
        /** Thrown up from the ground: it stands on the place it came out of. */
        BURST("burst", true, false, false),
        /** A ball of it, any way up. */
        PUFF("puff", false, false, false),
        /** Rises from one place for as long as it lives. */
        WISP("wisp", true, true, false),
        /** Lies on the ground and creeps. */
        MIST("puff", true, false, false),
        /** A gout of fire. */
        FIRE("fire", true, false, true),
        /** And the smoke that it turns into. */
        SOOT("fire_smoke", true, false, false);

        final String picture;
        final boolean stands, again, shines;

        Kind(String picture, boolean stands, boolean again, boolean shines) {
            this.picture = picture;
            this.stands = stands;
            this.again = again;
            this.shines = shines;
        }
    }

    private static final class Puff {
        final Kind kind;
        Vec3 pos, posO, speed;
        final float size, grow, r, g, b, a, first, turn;
        final int life;
        /** How much of it is lit from below by something burning. */
        float under;
        /** Not before this many ticks. */
        int wait;
        int age;
        final boolean mirrored = RANDOM.nextBoolean();

        Puff(Kind kind, Vec3 pos, Vec3 speed, float size, float grow, int life, float r, float g, float b, float a) {
            this.kind = kind;
            this.pos = pos;
            this.posO = pos;
            this.speed = speed;
            this.size = size;
            this.grow = grow;
            this.life = life;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            this.first = kind.again ? RANDOM.nextFloat() * 36.0F : 0.0F;
            this.turn = kind.stands ? 0.0F : RANDOM.nextFloat() * Mth.TWO_PI;
        }
    }

    private Fumes() {}

    private static void add(Puff p) {
        if (PUFFS.size() < MOST) PUFFS.add(p);
    }

    /** What dust of this block looks like: its own colour, paler. */
    static float[] dust(Minecraft mc, BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        // Under the grass is earth, and that is what flies.
        int c = state.is(net.minecraft.tags.BlockTags.SUBSTRATE_OVERWORLD) ? 0x8A6B50 : state.getMapColor(mc.level, pos).col;
        float r = ARGB.red(c) / 255.0F, g = ARGB.green(c) / 255.0F, b = ARGB.blue(c) / 255.0F, mean = (r + g + b) / 3.0F;
        return new float[] {0.20F + 0.66F * Mth.lerp(0.15F, r, mean), 0.165F + 0.64F * Mth.lerp(0.15F, g, mean), 0.12F + 0.60F * Mth.lerp(0.15F, b, mean)};
    }

    /** The ground is hit, or breaks open: earth goes up in the air and hangs there. power 1 is about as high as you. */
    static void burst(Vec3 at, float power) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos ground = mc.level == null ? null : Ground.block(mc, at, 3);
        if (ground == null) return;
        float[] c = dust(mc, ground);
        Vec3 from = new Vec3(at.x, Ground.top(mc, ground) - 0.03, at.z);
        for (int i = 0; i < 2; i++) {
            float shade = 0.82F + RANDOM.nextFloat() * 0.3F;
            Puff p = new Puff(Kind.BURST, from.add((RANDOM.nextDouble() - 0.5) * 0.3, 0, (RANDOM.nextDouble() - 0.5) * 0.3), Vec3.ZERO, power * (1.25F + RANDOM.nextFloat() * 0.6F), 0.012F * power,
                    26 + RANDOM.nextInt(12), c[0] * shade, c[1] * shade, c[2] * shade, 0.95F);
            p.wait = i * 2;
            add(p);
        }
        // And it rolls away along the ground.
        for (int i = 0; i < 4; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, out = power * (0.05 + RANDOM.nextDouble() * 0.07);
            float shade = 0.75F + RANDOM.nextFloat() * 0.3F;
            add(new Puff(Kind.PUFF, from.add(Math.cos(a) * 0.3, 0.25 * power, Math.sin(a) * 0.3), new Vec3(Math.cos(a) * out, 0.012, Math.sin(a) * out), power * (0.7F + RANDOM.nextFloat() * 0.5F),
                    0.02F * power, 30 + RANDOM.nextInt(24), c[0] * shade, c[1] * shade, c[2] * shade, 0.62F));
        }
    }

    /** A little of it, where something small breaks or falls. */
    static void puff(Vec3 at, float size) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos ground = mc.level == null ? null : Ground.block(mc, at, 3);
        if (ground == null) return;
        float[] c = dust(mc, ground);
        add(new Puff(Kind.PUFF, at.add(0, size * 0.25, 0), new Vec3((RANDOM.nextDouble() - 0.5) * 0.03, 0.012 + RANDOM.nextDouble() * 0.012, (RANDOM.nextDouble() - 0.5) * 0.03), size, size * 0.02F,
                22 + RANDOM.nextInt(16), c[0], c[1], c[2], 0.6F));
    }

    /** Smoke that comes out of this place for a while. under: how much of it is lit by a fire below it. */
    static void wisp(Vec3 at, float size, int life, float dark, float under, int wait) {
        Puff p = new Puff(Kind.WISP, at, new Vec3(0, 0.002, 0), size, 0.004F * size, life, dark, dark * 0.97F, dark * 0.94F, 0.7F);
        p.under = under;
        p.wait = wait;
        add(p);
    }

    /** Fire bursts out here, burns out and leaves its smoke. */
    static void fire(Vec3 at, float size, int wait) {
        int life = 24 + RANDOM.nextInt(8);
        Puff smoke = new Puff(Kind.SOOT, at, new Vec3(0, 0.006, 0), size, 0.012F * size, life + 6, 0.66F, 0.6F, 0.54F, 0.85F);
        Puff fire = new Puff(Kind.FIRE, at, new Vec3(0, 0.006, 0), size, 0.012F * size, life + 6, 1.0F, 1.0F, 1.0F, 1.0F);
        smoke.wait = wait;
        fire.wait = wait;
        add(smoke);
        add(fire);
    }

    /** Cold air, so heavy that it lies on the ground. */
    static void mist(Vec3 at, Vec3 speed, float size, int life) {
        add(new Puff(Kind.MIST, at, speed, size, size * 0.012F, life, 0.70F, 0.78F, 0.86F, 0.30F));
    }

    /** What a ghost is made of, torn off him. */
    static void soul(Vec3 at, Vec3 speed, float size, int life) {
        add(new Puff(Kind.PUFF, at, speed, size, size * 0.03F, life, 0.62F, 0.74F, 0.92F, 0.5F));
    }

    static int count() {
        return PUFFS.size();
    }

    static void reset() {
        PUFFS.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Puff> it = PUFFS.iterator(); it.hasNext(); ) {
            Puff p = it.next();
            p.posO = p.pos;
            if (p.wait > 0) {
                p.wait--;
                continue;
            }
            if (++p.age > p.life) {
                it.remove();
                continue;
            }
            p.pos = p.pos.add(p.speed);
            p.speed = p.speed.multiply(0.92, 0.97, 0.92);
        }
    }

    static void submit(LevelRenderContext context) {
        if (PUFFS.isEmpty() || ShaderPacks.drawingShadows()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = Still.partial(mc);
        var camera = mc.gameRenderer.mainCamera();
        Vec3 cam = camera.position();
        Vec3 left = new Vec3(camera.leftVector()), up = new Vec3(camera.upVector());
        PoseStack pose = context.poseStack();
        PUFFS.sort(Comparator.comparingDouble(p -> -p.pos.distanceToSqr(cam)));
        Map<Kind, List<Puff>> kinds = new EnumMap<>(Kind.class);
        for (Puff p : PUFFS) if (p.wait <= 0) kinds.computeIfAbsent(p.kind, k -> new ArrayList<>()).add(p);
        kinds.forEach((kind, puffs) -> {
            SubmitNodeCollector.CustomGeometryRenderer all = (at, b) -> {
                for (Puff p : puffs) draw(mc, b, p, partial, cam, left, up, false);
            };
            if (kind.shines) Fx.fire(context.submitNodeCollector().order(4), pose, kind.picture, all);
            else Fx.draw(context.submitNodeCollector().order(3), pose, Fx.matter(kind.picture), all);
        });
        List<Puff> lit = kinds.getOrDefault(Kind.WISP, List.of()).stream().filter(p -> p.under > 0.02F).toList();
        // A shader pack would cut this off where it is faint, so there the smoke itself is drawn in that light.
        if (!lit.isEmpty() && !ShaderPacks.on()) Fx.draw(context.submitNodeCollector().order(4), pose, Fx.light("wisp_light"), (at, b) -> {
            for (Puff p : lit) draw(mc, b, p, partial, cam, left, up, true);
        });
    }

    /** @param below only the light that something burning throws on it from underneath */
    private static void draw(Minecraft mc, VertexConsumer b, Puff p, float partial, Vec3 cam, Vec3 left, Vec3 up, boolean below) {
        Vec3 at = p.posO.lerp(p.pos, partial).subtract(cam);
        float age = p.age + partial, size = p.size + p.grow * age;
        Vec3 right, top;
        if (p.kind.stands) {
            Vec3 flat = new Vec3(at.z, 0, -at.x);
            right = flat.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : flat.normalize().scale(-size);
            top = new Vec3(0, p.kind == Kind.MIST ? size * 0.34F : size, 0);
            at = at.add(p.kind == Kind.MIST ? top.scale(0.55) : top);
        } else {
            double c = Math.cos(p.turn) * size, s = Math.sin(p.turn) * size;
            right = left.scale(-c).add(up.scale(s));
            top = left.scale(s).add(up.scale(c));
        }
        // You can't be inside a picture: as it comes close it thins out, before you see that it is one.
        float near = Mth.clamp(((float) at.length() - 0.7F - size * 0.35F) / (0.8F + size * 0.6F), 0.0F, 1.0F);
        boolean slow = p.kind.again || p.kind == Kind.MIST;
        float in = slow ? Math.min(1.0F, age / 12.0F) : 1.0F, out = Mth.clamp((p.life - age) / (slow ? 26.0F : 5.0F), 0.0F, 1.0F);
        float a = p.a * near * in * out;
        if (a <= 0.004F) return;
        float frame = p.kind.again ? (p.first + age * 0.55F) % 36.0F : p.kind == Kind.MIST ? 9.0F + 20.0F * age / p.life : 35.0F * (float) Math.pow(Math.clamp(age / p.life, 0.0F, 1.0F), 0.72);
        if (below) {
            float much = p.under * a;
            Fx.frame(b, at.subtract(top.scale(0.01)), right, top, frame, p.mirrored, 1.0F, 0.34F, 0.09F, much, LightCoordsUtil.FULL_BRIGHT, true, 0.0F);
            return;
        }
        int light = p.kind.shines ? LightCoordsUtil.FULL_BRIGHT : LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(p.pos.x, p.pos.y + 0.6, p.pos.z));
        // The fire in it lights it. A shader pack also needs to know that, or at night it takes the colour out of the fire.
        if (p.kind == Kind.SOOT && ShaderPacks.on()) light = Fx.burning(light, 1.7F * (1.0F - age / p.life));
        Fx.frame(b, at, right, top, frame, p.mirrored, p.r, p.g, p.b, a, light, p.kind.shines, 1.0F, ShaderPacks.on() ? Math.min(1.0F, p.under * 1.5F) : 0.0F);
    }
}
