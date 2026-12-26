package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dread.DreadSounds;
import dev.dread.api.Form;
import dev.dread.client.api.DreadLook;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * What he does to the air. Where the ghost of him goes it is cold: a mist lies round his feet and trails after him, and as
 * he comes close, frost grows in from the edges of what you see. Where all of him is, it isn't cold; the ash of
 * something burnt hangs in the air and falls upward.
 */
public final class Cold {
    private static final List<Puff> MIST = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static float frost, frostO;
    private static int crackleIn;

    private static final class Puff {
        Vec3 pos;
        Vec3 posO;
        final Vec3 speed;
        final float size;
        final int life;
        int age;

        Puff(Vec3 pos, Vec3 speed, float size, int life) {
            this.pos = pos;
            this.posO = pos;
            this.speed = speed;
            this.size = size;
            this.life = life;
        }
    }

    private Cold() {}

    /** How far the frost has come in, 0 to 1. */
    public static float frost(float partial) {
        return Mth.lerp(partial, frostO, frost);
    }

    static void reset() {
        MIST.clear();
        frost = 0.0F;
        frostO = 0.0F;
    }

    static void tick(Minecraft mc) {
        frostO = frost;
        float want = 0.0F;
        boolean out = false;
        if (mc.player != null) {
            for (var entry : DreadLook.forms().entrySet()) {
                Entity e = mc.level.getEntity(entry.getKey());
                if (e == null) continue;
                double far = e.distanceTo(mc.player);
                if (entry.getValue() == Form.GHOST) {
                    want = Math.max(want, Mth.clamp((float) (15.0 - far) / 11.0F, 0.0F, 1.0F));
                    if (far < 64 && MIST.size() < 90) breathe(e);
                } else if (entry.getValue() == Form.REAL && far < 34) {
                    out = true;
                }
            }
        }
        // It comes slowly, and it goes more slowly.
        frost += Mth.clamp(want - frost, -0.008F, 0.022F);
        if (frost > 0.12F && want >= frost - 0.02F && --crackleIn <= 0) {
            DreadSoundPlayer.head(DreadSounds.FROST, 0.9F + RANDOM.nextFloat() * 0.2F, 0.25F + 0.45F * frost);
            crackleIn = 34 + RANDOM.nextInt(50);
        }
        if (out) ash(mc);
        for (Iterator<Puff> it = MIST.iterator(); it.hasNext(); ) {
            Puff p = it.next();
            p.posO = p.pos;
            p.pos = p.pos.add(p.speed.scale(1.0 - 0.6 * p.age / p.life));
            if (++p.age > p.life) it.remove();
        }
    }

    private static void breathe(Entity e) {
        double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * 1.3;
        Vec3 at = e.position().add(Math.cos(a) * r, 0.05 + RANDOM.nextDouble() * 0.22, Math.sin(a) * r);
        MIST.add(new Puff(at, new Vec3(Math.cos(a) * 0.022, 0.001, Math.sin(a) * 0.022), 0.7F + RANDOM.nextFloat() * 0.9F, 50 + RANDOM.nextInt(40)));
    }

    private static void ash(Minecraft mc) {
        for (int i = 0; i < 3; i++) {
            Vec3 at = mc.player.position().add((RANDOM.nextDouble() - 0.5) * 22, RANDOM.nextDouble() * 5 - 0.5, (RANDOM.nextDouble() - 0.5) * 22);
            if (at.distanceToSqr(mc.player.getEyePosition()) > 9.0 && mc.level.getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir()) {
                mc.level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, (RANDOM.nextDouble() - 0.5) * 0.02, 0.01 + RANDOM.nextDouble() * 0.02, (RANDOM.nextDouble() - 0.5) * 0.02);
            }
        }
    }

    static void submit(LevelRenderContext context) {
        if (MIST.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        Vector3f right = new Vector3f(mc.gameRenderer.mainCamera().leftVector()).negate();
        PoseStack pose = context.poseStack();
        boolean pack = ShaderPacks.on();
        Light.draw(context.submitNodeCollector(), pose, (p, b) -> {
            for (Puff m : MIST) {
                float t = (m.age + partial) / m.life;
                float a = 0.034F * (float) Math.sin(Math.PI * Math.min(1.0F, t)) * (pack ? 0.24F : 1.2F);
                if (a <= 0.0002F) continue;
                float wide = pack ? 1.8F : 1.3F, high = m.size * (0.2F + 0.14F * t) * wide;
                puff(b, m.posO.lerp(m.pos, partial).subtract(cam).add(0, high * 0.4, 0), right, m.size * (0.7F + t) * wide, high, a, pack ? 5 : 2);
            }
        });
    }

    /**
     * A low soft cloud: brightest in the middle, nothing at its edge. A pack brightens what is almost dark, and then a cloud
     * that thins out evenly gets a rim like a plate; steeper thins it out faster.
     */
    private static void puff(VertexConsumer b, Vec3 c, Vector3f right, float w, float h, float a, int steeper) {
        int n = 12, rings = 7;
        for (int ring = 0; ring < rings; ring++) {
            float in = (float) ring / rings, out = (ring + 1.0F) / rings;
            float inner = a * (float) Math.pow(1.0F - in * in, steeper), outer = a * (float) Math.pow(1.0F - out * out, steeper);
            for (int i = 0; i < n; i++) {
                float from = Mth.TWO_PI * i / n, to = Mth.TWO_PI * (i + 1) / n;
                float x0 = Mth.cos(from) * w, y0 = Mth.sin(from) * h, x1 = Mth.cos(to) * w, y1 = Mth.sin(to) * h;
                point(b, c, right, x0 * in, y0 * in, inner);
                point(b, c, right, x0 * out, y0 * out, outer);
                point(b, c, right, x1 * out, y1 * out, outer);
                point(b, c, right, x1 * in, y1 * in, inner);
            }
        }
    }

    private static void point(VertexConsumer b, Vec3 c, Vector3f right, float x, float y, float a) {
        b.addVertex((float) c.x + right.x * x, (float) c.y + y, (float) c.z + right.z * x);
        if (ShaderPacks.on()) {
            // A pack leaves out whatever is thinner than a tenth, which cuts a rim into anything soft. So the light is laid on
            // whole and its colour darkened instead, and a pack reads colours as a screen shows them.
            float k = (float) Math.pow(a, 1.0 / 2.2);
            b.setColor(0.7F * k, 0.84F * k, k, 1.0F);
        } else {
            b.setColor(0.7F, 0.84F, 1.0F, a);
        }
    }
}
