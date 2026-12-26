package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The ground splits. Black and jagged, with something white-hot at the bottom that cools through orange to nothing. A star
 * of it is left where lightning hits; and when he opens the ground, one long crack runs from his feet to where you were
 * standing, and past it, and a moment later everything along it comes up. It follows the ground up and down steps.
 */
public final class Cracks {
    private static final List<Crack> CRACKS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Its middle is plain white. */
    private static final RenderType BLACK = RenderTypes.entityTranslucent(Identifier.fromNamespaceAndPath("dread", "textures/gui/glow.png"));

    /** One stretch of it: from where to where, how wide at each end, and how far along the crack it is. */
    private record Piece(Vec3 a, Vec3 b, float wa, float wb, float from, float to) {}

    private static final class Crack {
        final List<Piece> pieces = new ArrayList<>();
        /** Blocks a tick. */
        final float speed;
        final int life;
        /** When the long one opens, or -1. */
        final int opens;
        float length;
        int age;

        Crack(float speed, int life, int opens) {
            this.speed = speed;
            this.life = life;
            this.opens = opens;
        }
    }

    private Cracks() {}

    /** A star of cracks, where something has hit. */
    static void star(Vec3 at, float radius) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || CRACKS.size() > 24) return;
        Crack c = new Crack(0.9F, 130, -1);
        int arms = 5 + RANDOM.nextInt(3);
        for (int i = 0; i < arms; i++) {
            double a = Math.PI * 2 * (i + RANDOM.nextDouble() * 0.6) / arms;
            grow(mc, c, at, a, radius * (0.55F + RANDOM.nextFloat() * 0.6F), 0.13F, 0.0F, 1);
        }
        if (!c.pieces.isEmpty()) CRACKS.add(c);
    }

    /** The long one, from here to there. It gets there after this many ticks, and then it opens. */
    static void run(Vec3 from, Vec3 to, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 d = to.subtract(from).multiply(1, 0, 1);
        float length = (float) d.length();
        if (length < 1.0F) return;
        Crack c = new Crack(length / Math.max(1, ticks - 6), ticks + 170, ticks);
        double heading = Math.atan2(d.z, d.x);
        // Straight to you in the end, whatever it does on the way.
        Vec3 side = new Vec3(-d.z, 0, d.x).normalize();
        Vec3 at = from;
        float off = 0.0F, along = 0.0F;
        while (along < length) {
            float step = Math.min(0.55F, length - along);
            float next = Mth.clamp(off + (RANDOM.nextFloat() - 0.5F) * 0.7F, -0.5F, 0.5F) * (along + step >= length ? 0.3F : 1.0F);
            Vec3 b = onGround(mc, from.add(d.scale((along + step) / length)).add(side.scale(next)), at.y);
            if (b == null) break;
            float w = 0.2F * (0.7F + 0.6F * RANDOM.nextFloat());
            c.pieces.add(new Piece(at, b, w, w, along, along + step));
            if (RANDOM.nextFloat() < 0.38F) {
                grow(mc, c, b, heading + (RANDOM.nextBoolean() ? 1 : -1) * (0.5 + RANDOM.nextDouble() * 0.7), 0.9F + RANDOM.nextFloat() * 1.8F, 0.1F, along + step, 0);
            }
            at = b;
            off = next;
            along += step;
        }
        c.length = length;
        CRACKS.add(c);
        DreadSoundPlayer.at(DreadSounds.CRACK_RUN, from.add(d.scale(0.4)), 0.95F + RANDOM.nextFloat() * 0.1F, 2.6F);
    }

    /** One arm: jagged, thinner and thinner, now and then a smaller one off it. */
    private static void grow(Minecraft mc, Crack c, Vec3 from, double heading, float length, float width, float along, int forks) {
        Vec3 at = from;
        float done = 0.0F;
        while (done < length) {
            float step = 0.22F + RANDOM.nextFloat() * 0.26F;
            heading += (RANDOM.nextDouble() - 0.5) * 1.1;
            Vec3 b = onGround(mc, at.add(Math.cos(heading) * step, 0, Math.sin(heading) * step), at.y);
            if (b == null) return;
            float wa = width * (1.0F - done / length), wb = width * Math.max(0.0F, 1.0F - (done + step) / length);
            c.pieces.add(new Piece(at, b, wa, wb, along + done, along + done + step));
            if (forks > 0 && RANDOM.nextFloat() < 0.3F) grow(mc, c, b, heading + (RANDOM.nextBoolean() ? 0.9 : -0.9), length * 0.45F, wb, along + done + step, forks - 1);
            at = b;
            done += step;
        }
        c.length = Math.max(c.length, along + length);
    }

    private static Vec3 onGround(Minecraft mc, Vec3 at, double near) {
        double y = Ground.height(mc, new Vec3(at.x, near, at.z), 2);
        return Double.isNaN(y) ? null : new Vec3(at.x, y + 0.02, at.z);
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
                for (Piece p : c.pieces) {
                    if (p.from > front || p.from < front - c.speed * 1.5F || p.wa < 0.12F) continue;
                    if (RANDOM.nextInt(3) == 0) Embers.smoke(p.b.add(0, 0.05, 0), 0, 0.03, 0);
                    if (RANDOM.nextInt(2) == 0) Embers.burst(p.b, 1, 0.5);
                    if (RANDOM.nextInt(2) == 0) Debris.burst(p.b, 1, 0.5);
                }
                if (c.age % 3 == 0) DreadShake.jolt(0.35F);
            }
            if (c.age == c.opens) open(mc, c);
            if (c.age > c.life) it.remove();
        }
    }

    private static void open(Minecraft mc, Crack c) {
        Vec3 middle = Vec3.ZERO;
        int n = 0;
        for (Piece p : c.pieces) {
            if (p.wa < 0.12F) continue;
            middle = middle.add(p.b);
            n++;
            if (n % 2 == 0) Debris.burst(p.b, 3, 1.35);
            Embers.burst(p.b, 4, 1.0);
            Embers.smoke(p.b.add(0, 0.1, 0), (RANDOM.nextDouble() - 0.5) * 0.05, 0.12 + RANDOM.nextDouble() * 0.15, (RANDOM.nextDouble() - 0.5) * 0.05);
        }
        if (n > 0) DreadSoundPlayer.at(DreadSounds.CRACK_OPEN, middle.scale(1.0 / n), 0.95F + RANDOM.nextFloat() * 0.1F, 4.0F);
        DreadShake.jolt(2.2F);
        Frames.impact(2);
    }

    static void submit(LevelRenderContext context) {
        if (CRACKS.isEmpty() || ShaderPacks.drawingShadows()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        // A pack makes its own haze, and of the last faint part of this one it makes an edge.
        float haze = ShaderPacks.on() ? 1.5F : 2.6F;
        for (Crack c : CRACKS) {
            float age = c.age + partial;
            float front = age * c.speed;
            float there = Mth.clamp((c.life - age) / 50.0F, 0.0F, 1.0F);
            float sinceOpen = c.opens < 0 ? -1.0F : age - c.opens;
            float wide = sinceOpen < 0.0F ? 1.0F : 1.0F + 0.9F * (1.0F - (float) Math.exp(-sinceOpen / 2.0F));
            context.submitNodeCollector().submitCustomGeometry(pose, BLACK, (p, buffer) -> {
                for (Piece s : c.pieces) {
                    float in = Mth.clamp((front - s.from) / Math.max(0.01F, s.to - s.from), 0.0F, 1.0F);
                    if (in > 0.0F) flat(buffer, s.a.subtract(cam), s.a.lerp(s.b, in).subtract(cam), s.wa * wide, s.wb * wide, there);
                }
            });
            // What is at the bottom of it: white, then orange, then dark red, then nothing.
            Light.draw(context.submitNodeCollector().order(1), pose, (p, buffer) -> {
                for (Piece s : c.pieces) {
                    float in = Mth.clamp((front - s.from) / Math.max(0.01F, s.to - s.from), 0.0F, 1.0F);
                    if (in <= 0.0F) continue;
                    float cooled = sinceOpen >= 0.0F ? sinceOpen : age - s.from / c.speed;
                    float heat = c.opens > 0 && sinceOpen < 0.0F ? 0.75F : (float) Math.exp(-Math.max(0.0F, cooled - 6.0F) / 26.0F);
                    if (heat < 0.03F) continue;
                    float r = 1.0F, g = 0.25F + 0.65F * heat * heat, b = 0.06F + 0.8F * heat * heat * heat;
                    Vec3 a = s.a.subtract(cam).add(0, 0.012, 0), to = s.a.lerp(s.b, in).subtract(cam).add(0, 0.012, 0);
                    glow(buffer, a, to, s.wa * wide * 0.4F, s.wb * wide * 0.4F, r, g, b, 0.95F * heat);
                    glow(buffer, a, to, s.wa * wide * haze, s.wb * wide * haze, r, g * 0.8F, b * 0.7F, 0.2F * heat);
                    // As it opens, light stands up out of it.
                    if (sinceOpen >= 0.0F && sinceOpen < 9.0F && s.wa >= 0.12F) {
                        float up = (1.0F - sinceOpen / 9.0F);
                        wall(buffer, a, to, 2.8F * (float) Math.sqrt(sinceOpen / 9.0F + 0.1F), r, 0.8F, 0.62F, 0.5F * up * up);
                    }
                }
            });
        }
    }

    private static Vec3 side(Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        double len = Math.sqrt(d.x * d.x + d.z * d.z);
        return len < 1.0E-5 ? Vec3.ZERO : new Vec3(-d.z / len, 0, d.x / len);
    }

    private static void flat(VertexConsumer to, Vec3 a, Vec3 b, float wa, float wb, float alpha) {
        Vec3 s = side(a, b);
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                int k = face == 0 ? i : 3 - i;
                Vec3 v = k == 0 ? a.subtract(s.scale(wa)) : k == 1 ? a.add(s.scale(wa)) : k == 2 ? b.add(s.scale(wb)) : b.subtract(s.scale(wb));
                to.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(0.012F, 0.008F, 0.01F, 0.93F * alpha).setUv(0.5F, 0.5F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.pack(0, 0)).setNormal(0.0F, 1.0F, 0.0F);
            }
        }
    }

    /** Brightest along the middle, nothing at the sides. */
    private static void glow(VertexConsumer to, Vec3 a, Vec3 b, float wa, float wb, float r, float g, float bl, float alpha) {
        Vec3 s = side(a, b);
        for (int half = -1; half <= 1; half += 2) {
            for (int face = 0; face < 2; face++) {
                for (int i = 0; i < 4; i++) {
                    int k = face == 0 ? i : 3 - i;
                    boolean out = k == 1 || k == 2;
                    Vec3 v = (k < 2 ? a : b).add(out ? s.scale(half * (k < 2 ? wa : wb)) : Vec3.ZERO);
                    to.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(r, g, bl, out ? 0.0F : alpha);
                }
            }
        }
    }

    private static void wall(VertexConsumer to, Vec3 a, Vec3 b, float high, float r, float g, float bl, float alpha) {
        for (int face = 0; face < 2; face++) {
            for (int i = 0; i < 4; i++) {
                int k = face == 0 ? i : 3 - i;
                Vec3 v = k == 0 ? a : k == 1 ? a.add(0, high, 0) : k == 2 ? b.add(0, high, 0) : b;
                to.addVertex((float) v.x, (float) v.y, (float) v.z).setColor(r, g, bl, k == 1 || k == 2 ? 0.0F : alpha);
            }
        }
    }
}
