package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Pieces of the ground he is standing on. While he writes, they come loose around him and hang in the air, turning, as if
 * they had stopped weighing anything. When it runs they are thrown; when he changes his mind they drop. Where something
 * hits the ground, they fly out of it. They are made of whatever the ground there is made of, and nothing in the world is touched.
 */
public final class Debris {
    private static final int MOST = 320;
    private static final List<Piece> PIECES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private static final class Piece {
        final BlockState state;
        final Rocks.Skin skin;
        final Rocks.Shape shape = Rocks.shape(RANDOM, false);
        final float size;
        /** Whose it is while it hangs in the air, or -1 once it only falls. */
        int who;
        final double angle, radius, height;
        final int wait;
        Vec3 pos, posO;
        Vec3 speed = Vec3.ZERO;
        float turn, turnO, spin, pitch, pitchO;
        final float tip;
        int age;
        int landed = -1;

        Piece(BlockState state, Rocks.Skin skin, Vec3 pos, float size, int who, double angle, double radius, double height, int wait) {
            this.state = state;
            this.skin = skin;
            this.pos = pos;
            this.posO = pos;
            this.size = size;
            this.who = who;
            this.angle = angle;
            this.radius = radius;
            this.height = height;
            this.wait = wait;
            this.turn = RANDOM.nextFloat() * 360.0F;
            this.turnO = turn;
            this.spin = (RANDOM.nextFloat() - 0.5F) * 6.0F;
            this.tip = RANDOM.nextFloat() * 360.0F;
            this.pitch = who < 0 ? tip : 0.0F;
            this.pitchO = pitch;
        }
    }

    private Debris() {}

    /** The ground round his feet comes loose. */
    static void raise(Entity who, int count) {
        Minecraft mc = Minecraft.getInstance();
        drop(who.getId());
        boolean any = false;
        for (int i = 0; i < count && PIECES.size() < MOST; i++) {
            double angle = Math.PI * 2 * (i + RANDOM.nextDouble() * 0.7) / count;
            double radius = 1.3 + RANDOM.nextDouble() * 2.0;
            Vec3 at = who.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            BlockPos ground = Ground.block(mc, at, 3);
            if (ground == null) continue;
            BlockState state = mc.level.getBlockState(ground);
            Rocks.Skin skin = Rocks.skin(mc, state, ground);
            if (skin == null) continue;
            float size = 0.2F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.62F;
            Vec3 from = new Vec3(at.x, Ground.top(mc, ground) - size * 0.5, at.z);
            PIECES.add(new Piece(state, skin, from, size, who.getId(), angle, radius, 0.35 + RANDOM.nextDouble() * 1.9, RANDOM.nextInt(14)));
            any = true;
        }
        if (any) DreadSoundPlayer.at(DreadSounds.DEBRIS_RISE, who.position(), 0.92F + RANDOM.nextFloat() * 0.14F, 1.8F);
    }

    /** It ran: everything that hangs round him is thrown away from him, harder toward where he is looking. */
    static void hurl(int who, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(who);
        boolean any = false;
        for (Piece p : PIECES) {
            if (p.who != who) continue;
            p.who = -1;
            Vec3 out = e == null ? new Vec3(RANDOM.nextDouble() - 0.5, 0, RANDOM.nextDouble() - 0.5) : p.pos.subtract(e.position()).multiply(1, 0, 1);
            Vec3 toward = to.subtract(p.pos);
            out = out.normalize().scale(0.35).add(toward.lengthSqr() < 0.01 ? Vec3.ZERO : toward.normalize().scale(0.45 + RANDOM.nextDouble() * 0.4));
            p.speed = out.add(0, 0.12 + RANDOM.nextDouble() * 0.25, 0);
            p.spin *= 6.0F;
            any = true;
        }
        if (any && e != null) DreadSoundPlayer.at(DreadSounds.DEBRIS_THROW, e.position(), 0.92F + RANDOM.nextFloat() * 0.14F, 2.2F);
    }

    /** Never mind: they weigh something again. */
    static void drop(int who) {
        for (Piece p : PIECES) if (p.who == who) p.who = -1;
    }

    /** Something hit the ground here, and pieces of it fly. */
    static void burst(Vec3 at, int count, double power) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BlockPos ground = Ground.block(mc, at, 3);
        if (ground == null) return;
        BlockState state = mc.level.getBlockState(ground);
        Rocks.Skin skin = Rocks.skin(mc, state, ground);
        if (skin == null) return;
        double top = Ground.top(mc, ground);
        for (int i = 0; i < count && PIECES.size() < MOST; i++) {
            double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * 0.7;
            Piece p = new Piece(state, skin, new Vec3(at.x + Math.cos(a) * r, top, at.z + Math.sin(a) * r), 0.08F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.42F, -1, 0, 0, 0, 0);
            double out = power * (0.08 + RANDOM.nextDouble() * 0.2);
            p.speed = new Vec3(Math.cos(a) * out, power * (0.22 + RANDOM.nextDouble() * 0.36), Math.sin(a) * out);
            p.spin = (RANDOM.nextFloat() - 0.5F) * 50.0F;
            PIECES.add(p);
        }
        // And crumbs of it, which are soon gone.
        for (int i = 0; i < count * 2 && PIECES.size() < MOST; i++) crumb(state, skin, new Vec3(at.x + (RANDOM.nextDouble() - 0.5) * 1.2, top, at.z + (RANDOM.nextDouble() - 0.5) * 1.2), power);
    }

    private static void crumb(BlockState state, Rocks.Skin skin, Vec3 at, double power) {
        Piece p = new Piece(state, skin, at, 0.03F + RANDOM.nextFloat() * 0.06F, -1, 0, 0, 0, 0);
        double a = RANDOM.nextDouble() * Math.PI * 2, out = power * RANDOM.nextDouble() * 0.2;
        p.speed = new Vec3(Math.cos(a) * out, power * (0.12 + RANDOM.nextDouble() * 0.4), Math.sin(a) * out);
        p.spin = (RANDOM.nextFloat() - 0.5F) * 80.0F;
        PIECES.add(p);
    }

    /** Time stops: none of it so near your face that it is all you see. */
    static void clear(Vec3 eye) {
        for (Piece p : PIECES) {
            Vec3 out = p.pos.subtract(eye);
            double least = 1.5 + p.size * 2.2;
            if (out.length() < least) p.pos = eye.add((out.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : out.normalize()).scale(least));
            p.posO = p.pos;
        }
    }

    public static int count() {
        return PIECES.size();
    }

    static void reset() {
        PIECES.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Piece> it = PIECES.iterator(); it.hasNext(); ) {
            Piece p = it.next();
            p.posO = p.pos;
            p.turnO = p.turn;
            p.pitchO = p.pitch;
            p.age++;
            if (p.who >= 0) {
                Entity e = mc.level.getEntity(p.who);
                if (e == null || p.age > 400) {
                    p.who = -1;
                    continue;
                }
                if (p.age < p.wait) continue;
                if (p.age == p.wait) {
Fumes.puff(p.pos.add(0, p.size, 0), 0.2F + p.size);
                }
                // Up slowly at first, as if something held it by a thread; then round him, never at rest.
                float t = p.age - p.wait;
                float up = 1.0F - (float) Math.exp(-t * t / 520.0F);
                double a = p.angle + t * 0.012 + 0.05 * Math.sin(t * 0.05 + p.tip);
                double r = p.radius * (1.0 - 0.18 * up);
                Vec3 want = e.position().add(Math.cos(a) * r, p.height * up + 0.07 * Math.sin(t * 0.09 + p.tip), Math.sin(a) * r);
                p.pos = p.pos.add(want.subtract(p.pos).scale(t < 6 ? 0.12 : 0.22));
                p.turn += p.spin * up;
                p.pitch = up * 20.0F * Mth.sin(t * 0.045F + p.tip);
                continue;
            }
            if (p.landed >= 0) {
                if (++p.landed > 60) it.remove();
                continue;
            }
            p.speed = p.speed.multiply(0.98, 0.98, 0.98).add(0, -0.05, 0);
            Vec3 next = p.pos.add(p.speed);
            p.turn += p.spin;
            p.pitch += p.spin * 0.7F;
            BlockPos in = BlockPos.containing(next);
            var shape = mc.level.getBlockState(in).getCollisionShape(mc.level, in);
            if (p.speed.y < 0 && !shape.isEmpty() && next.y - in.getY() < shape.max(net.minecraft.core.Direction.Axis.Y) + p.size * 0.3) {
                p.pos = new Vec3(next.x, in.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) + p.size * 0.3, next.z);
                p.landed = 0;
                if (p.size > 0.2F) Fumes.puff(p.pos, 0.3F + p.size);
                if (p.size > 0.24F && RANDOM.nextInt(3) == 0) DreadSoundPlayer.at(p.state.getSoundType().getHitSound(), p.pos, 0.6F + RANDOM.nextFloat() * 0.2F, 0.5F);
            } else {
                p.pos = next;
            }
            if (p.age > 460 || p.pos.y < mc.level.getMinY() - 8) it.remove();
        }
    }

    static void submit(LevelRenderContext context) {
        if (PIECES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = Still.partial(mc);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        PoseStack pose = context.poseStack();
        for (Piece p : PIECES) {
            if (p.who >= 0 && p.age < p.wait) continue;
            Vec3 at = p.posO.lerp(p.pos, partial);
            float size = p.size * (p.landed < 0 ? 1.0F : Mth.clamp(1.0F - (p.landed + partial - 46.0F) / 14.0F, 0.0F, 1.0F));
            if (size <= 0.01F) continue;
            pose.pushPose();
            pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            pose.rotate(Axis.YP, Mth.lerp(partial, p.turnO, p.turn) * Mth.DEG_TO_RAD);
            // What hangs in the air keeps its surface up, more or less; what is thrown tumbles.
            pose.rotate(Axis.XP, Mth.lerp(partial, p.pitchO, p.pitch) * Mth.DEG_TO_RAD);
            pose.scale(size, size, size);
            int light = LightCoordsUtil.getLightCoords(mc.level, BlockPos.containing(at.x, at.y + 0.4, at.z));
            Rocks.submit(context.submitNodeCollector(), pose, p.shape, p.skin, light, 0.95F);
            pose.popPose();
        }
    }
}
