package dev.dread.client;

import dev.dread.BehindYou;
import dev.dread.DreadSounds;
import dev.dread.api.Form;
import dev.dread.client.api.DreadLook;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * He is behind you. You don't see him; you see that something stands between you and what little light there is: his shadow
 * lies on the ground in front of you, longer than yours. The ground gives a little under his weight, the edges of what you
 * see draw in from his side, and what you hear is one step, there, where you can't look.
 */
public final class Behind {
    private static final RandomSource RANDOM = RandomSource.create();
    /** How long his shadow is, from his feet, and how wide where it begins. */
    private static final float LONG = 15.0F, WIDE = 1.1F;
    private static int who = -1;
    private static int stage, age, hiddenFor, trembleIn;
    private static float shade, shadeO;
    private static Vec3 from = Vec3.ZERO, way = new Vec3(0, 0, 1);

    private Behind() {}

    static void receive(int entity, int what) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Entity e = mc.level.getEntity(entity);
        switch (what) {
            case BehindYou.GONE -> {
                who = entity;
                stage = what;
                age = 0;
                if (e != null) {
                    Copies.leaveBehind(e);
                    if (DreadLook.forms().get(entity) == Form.REAL) Rifts.open(e.position(), 14);
                }
                Hush.duck(70);
            }
            case BehindYou.THERE -> {
                if (stage != what) age = 0;
                stage = what;
                hiddenFor = 3;
                trembleIn = age == 0 ? 1 : 9;
            }
            case BehindYou.TURNED, BehindYou.CLOSER -> {
                hiddenFor = what == BehindYou.TURNED ? 40 : 5;
                shade *= 0.4F;
                trembleIn = 5;
                if (what == BehindYou.CLOSER) break;
                Frames.kick(7, false);
                DreadShake.jolt(0.55F);
                DreadSoundPlayer.head(DreadSounds.HEARTBEAT, 1.0F, 0.9F);
            }
            case BehindYou.MET -> {
                stage = what;
                hiddenFor = 0;
                Frames.kick(12, true);
                DreadShake.jolt(1.3F);
                DreadSoundPlayer.head(DreadSounds.STARE_CUT, 0.95F, 0.9F);
                Presence.receive(0.0F, null);
            }
            default -> {
                if (stage == BehindYou.THERE) DreadShake.jolt(0.3F);
                stage = BehindYou.OVER;
                hiddenFor = 0;
                Presence.receive(0.0F, null);
            }
        }
    }

    /** Is he somewhere, but not to be seen? */
    public static boolean hides(int entity) {
        return entity == who && (stage == BehindYou.GONE || stage != BehindYou.OVER && hiddenFor > 0);
    }

    /** Is he at your back now? */
    public static boolean there() {
        return stage == BehindYou.THERE;
    }

    static void reset() {
        who = -1;
        stage = BehindYou.OVER;
        hiddenFor = 0;
        shade = 0.0F;
        shadeO = 0.0F;
    }

    static void tick(Minecraft mc) {
        shadeO = shade;
        Entity e = who < 0 ? null : mc.level.getEntity(who);
        if (e == null || mc.player == null) stage = BehindYou.OVER;
        boolean there = stage == BehindYou.THERE;
        shade = Mth.clamp(shade + (there && hiddenFor <= 0 ? 0.045F : -0.09F), 0.0F, 1.0F);
        if (stage == BehindYou.OVER) {
            if (shade <= 0.0F && shadeO <= 0.0F) who = -1;
            return;
        }
        if (hiddenFor > 0) hiddenFor--;
        age++;
        if (!there) return;
        if (hiddenFor <= 0) {
            from = e.position();
            Vec3 past = mc.player.position().subtract(from).multiply(1, 0, 1);
            if (past.length() > 0.4) way = past.normalize();
        }
        if (age % 10 == 1) Presence.receive(0.8F, e.position().add(0, 1.5, 0));
        if (--trembleIn <= 0) {
            // He shifts his weight. That is all he does.
            DreadShake.jolt(0.34F + RANDOM.nextFloat() * 0.14F);
            DreadSoundPlayer.at(RANDOM.nextInt(3) == 0 ? DreadSounds.PRESENCE_KNOCK : DreadSounds.PRESENCE_NEAR, e.position().add(0, 0.2, 0), 0.9F + RANDOM.nextFloat() * 0.12F, 0.9F);
            trembleIn = 34 + RANDOM.nextInt(26);
        }
        if (age == 58) Whispers.any("back", Whispers.BACK, 0.95F);
    }

    static void submit(LevelRenderContext context) {
        if (shade <= 0.0F && shadeO <= 0.0F) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true), much = Mth.lerp(partial, shadeO, shade), t = age + partial;
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        // It isn't quite still. Nothing is that lies on the ground at night.
        double lean = 0.025 * Mth.sin(t * 0.045F) + 0.01 * Mth.sin(t * 0.13F + 1.0F);
        Vec3 along = new Vec3(way.x * Math.cos(lean) - way.z * Math.sin(lean), 0, way.x * Math.sin(lean) + way.z * Math.cos(lean)), across = new Vec3(-along.z, 0, along.x);
        float a = 0.8F * much * much * (3.0F - 2.0F * much), length = LONG * (0.72F + 0.28F * much);
        Fx.draw(context.submitNodeCollector(), context.poseStack(), Fx.matter("his_shadow"), (pose, to) -> {
            Vec3 middle = from.add(along.scale(length * 0.5));
            int reach = Mth.ceil(length * 0.5F) + 1;
            for (int bx = Mth.floor(middle.x) - reach; bx <= Mth.floor(middle.x) + reach; bx++) {
                for (int bz = Mth.floor(middle.z) - reach; bz <= Mth.floor(middle.z) + reach; bz++) {
                    Vec3 d = new Vec3(bx + 0.5, 0, bz + 0.5).subtract(from);
                    double u = d.dot(along.multiply(1, 0, 1)), v = d.dot(across);
                    if (u < -0.7 || u > length + 0.7 || Math.abs(v) > WIDE * 1.6 + 0.7) continue;
                    double top = Ground.height(mc, new Vec3(bx + 0.5, from.y, bz + 0.5), 3);
                    if (Double.isNaN(top) || top > cam.y - 0.1) continue;
                    block(to, cam, bx, top, bz, along, across, length, a);
                }
            }
        });
    }

    /** The part of it that lies on this block, in sixteen pieces, so that it can end anywhere. */
    private static void block(com.mojang.blaze3d.vertex.VertexConsumer to, Vec3 cam, int bx, double top, int bz, Vec3 along, Vec3 across, float length, float a) {
        int n = 4;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                corner(to, cam, bx + (double) i / n, top, bz + (double) j / n, along, across, length, a);
                corner(to, cam, bx + (double) i / n, top, bz + (j + 1.0) / n, along, across, length, a);
                corner(to, cam, bx + (i + 1.0) / n, top, bz + (j + 1.0) / n, along, across, length, a);
                corner(to, cam, bx + (i + 1.0) / n, top, bz + (double) j / n, along, across, length, a);
            }
        }
    }

    private static void corner(com.mojang.blaze3d.vertex.VertexConsumer to, Vec3 cam, double x, double y, double z, Vec3 along, Vec3 across, float length, float a) {
        double dx = x - from.x, dz = z - from.z, u = (dx * along.x + dz * along.z) / length, v = dx * across.x + dz * across.z;
        // Further away it is wider, as the shadow of something close to the light is.
        double w = WIDE * (0.85 + 0.75 * Mth.clamp(u, 0.0, 1.0));
        Fx.point(to, x - cam.x, y - cam.y + 0.014, z - cam.z, (float) Mth.clamp(0.5 + 0.5 * v / w, 0.004, 0.996), (float) Mth.clamp(1.0 - u, 0.004, 0.996),
                0.0F, 0.0F, 0.0F, a, LightCoordsUtil.pack(0, 15));
    }
}
