package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.dread.DreadSounds;
import dev.dread.api.Form;
import dev.dread.client.api.DreadEyes;
import dev.dread.client.api.DreadLook;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The command block he always has with him once he is out. It isn't in his hand: it hangs beside it and follows a moment
 * late, turning slowly. When he starts to write it comes forward and opens into eight pieces around a light, and when the
 * command runs it shuts. It is the game's own command block, so a resource pack's looks like the resource pack's.
 */
public final class CommandBlocks {
    private static final float SIZE = 0.36F;
    private static final Map<Integer, Block> BLOCKS = new HashMap<>();
    private static final RenderType TYPE = RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS);

    private static final class Block {
        Vec3 pos;
        Vec3 posO;
        Vec3 speed = Vec3.ZERO;
        float turn, turnO;
        float open, openO;
        float there, thereO;
        float flash, flashO;
        /** Ticks since it broke, or -1. */
        int broken = -1;
        DreadSoundPlayer.@Nullable Loop hum;

        Block(Vec3 pos) {
            this.pos = pos;
            this.posO = pos;
        }
    }

    private CommandBlocks() {}

    static @Nullable Vec3 where(int who) {
        Block b = BLOCKS.get(who);
        return b == null ? null : b.pos;
    }

    static void ran(int who) {
        Block b = BLOCKS.get(who);
        if (b != null) b.flash = 1.0F;
    }

    static void shatter(int who) {
        Block b = BLOCKS.get(who);
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(who);
        if (b == null && e != null) {
            b = new Block(hand(e, false));
            BLOCKS.put(who, b);
        }
        if (b == null || b.broken >= 0) return;
        b.broken = 0;
        b.there = 1.0F;
        b.flash = 1.0F;
        DreadSoundPlayer.at(DreadSounds.COMMAND_SHATTER, b.pos, 1.0F, 4.0F);
        Frames.impact(3);
        DreadShake.jolt(2.0F);
        Debris.burst(b.pos, 14, 1.2);
        if (e != null) Cracks.star(e.position(), 3.2F);
    }

    static void reset() {
        for (Block b : BLOCKS.values()) if (b.hum != null) b.hum.end();
        BLOCKS.clear();
    }

    private static Vec3 hand(Entity e, boolean writing) {
        float yaw = (e instanceof LivingEntity living ? living.yBodyRot : e.getYRot()) * Mth.DEG_TO_RAD;
        Vec3 ahead = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        double bob = Math.sin(e.tickCount * 0.07) * 0.04, k = Giants.size(e.getId(), 1.0F);
        return writing ? e.position().add(right.scale(0.62 * k)).add(ahead.scale(0.72 * k)).add(0, (1.42 + bob) * k, 0)
                : e.position().add(right.scale(0.72 * k)).add(ahead.scale(0.18 * k)).add(0, (1.02 + bob) * k, 0);
    }

    static void tick(Minecraft mc) {
        DreadLook.forms().forEach((id, form) -> {
            if (form == Form.REAL) {
                Entity e = mc.level.getEntity(id);
                if (e != null) BLOCKS.computeIfAbsent(id, k -> new Block(hand(e, false)));
            }
        });
        for (Iterator<Map.Entry<Integer, Block>> it = BLOCKS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Block> entry = it.next();
            Block b = entry.getValue();
            int id = entry.getKey();
            Entity e = mc.level.getEntity(id);
            b.posO = b.pos;
            b.turnO = b.turn;
            b.openO = b.open;
            b.thereO = b.there;
            b.flashO = b.flash;
            b.flash *= 0.8F;
            if (b.broken >= 0) {
                if (b.hum != null) b.hum.end();
                if (++b.broken > 50) it.remove();
                continue;
            }
            boolean his = e != null && DreadLook.forms().get(id) == Form.REAL && DreadLook.unravel(id, e.tickCount) < 0.35F;
            b.there = Mth.clamp(b.there + (his ? 0.09F : -0.11F), 0.0F, 1.0F);
            if (e == null && b.there <= 0.0F) {
                if (b.hum != null) b.hum.end();
                it.remove();
                continue;
            }
            Casts.Cast cast = Casts.of(id);
            boolean writing = cast != null && cast.endAge < 0;
            if (e != null) {
                Vec3 want = hand(e, writing);
                if (b.pos.distanceToSqr(want) > 36.0 * Giants.size(id, 1.0F) || b.there <= 0.1F || Still.frozen()) {
                    b.pos = want;
                    b.posO = want;
                    b.speed = Vec3.ZERO;
                }
                b.speed = b.speed.scale(0.68).add(want.subtract(b.pos).scale(0.14));
                b.pos = b.pos.add(b.speed);
            }
            b.open += ((writing ? 1.0F : 0.0F) - b.open) * (writing ? 0.16F : 0.45F);
            b.turn += 1.6F + b.open * 1.8F;
            if (his) {
                if (b.hum == null || b.hum.isStopped()) {
                    b.hum = new DreadSoundPlayer.Loop(DreadSounds.COMMAND_HUM, b.pos);
                    DreadSoundPlayer.play(b.hum);
                }
                b.hum.set(0.35F + 0.65F * b.open, b.pos);
            } else if (b.hum != null) {
                b.hum.end();
                b.hum = null;
            }
        }
    }

    static void submit(LevelRenderContext context) {
        if (BLOCKS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        TextureAtlasSprite front = atlas.getSprite(Identifier.withDefaultNamespace("block/command_block_front"));
        TextureAtlasSprite back = atlas.getSprite(Identifier.withDefaultNamespace("block/command_block_back"));
        TextureAtlasSprite side = atlas.getSprite(Identifier.withDefaultNamespace("block/command_block_side"));
        PoseStack pose = context.poseStack();
        for (Map.Entry<Integer, Block> of : BLOCKS.entrySet()) {
            Block b = of.getValue();
            float size = Giants.size(of.getKey(), partial);
            float there = Mth.lerp(partial, b.thereO, b.there);
            if (there <= 0.01F) continue;
            Vec3 at = b.posO.lerp(b.pos, partial);
            Vec3 rel = at.subtract(cam);
            float open = Mth.lerp(partial, b.openO, b.open);
            float flash = Mth.lerp(partial, b.flashO, b.flash);
            float broken = b.broken < 0 ? -1.0F : b.broken + partial;
            float turn = Mth.lerp(partial, b.turnO, b.turn);
            BlockPos cell = BlockPos.containing(at);
            int light = LightCoordsUtil.max(mc.level == null ? 0 : LightCoordsUtil.getLightCoords(mc.level, cell), LightCoordsUtil.pack(9 + Math.round(6 * Math.max(open, flash)), 0));
            float grow = there * there * (3.0F - 2.0F * there);
            pose.pushPose();
            pose.translate(rel.x, rel.y, rel.z);
            pose.rotate(Axis.YP, turn * Mth.DEG_TO_RAD);
            pose.rotate(Axis.XP, (18.0F + 8.0F * Mth.sin(turn * 0.03F)) * Mth.DEG_TO_RAD);
            pose.scale(size, size, size);
            context.submitNodeCollector().submitCustomGeometry(pose, TYPE, (p, buffer) -> {
                for (int i = 0; i < 8; i++) piece(p, buffer, i, open, flash, broken, grow, light, front, back, side);
            });
            pose.popPose();
            // The light inside: a small sun when it is open, a seam when it is shut.
            float glow = (0.12F + 0.55F * open + 1.1F * flash) * grow * (broken < 0 ? 1.0F : Math.max(0.0F, 1.0F - broken / 12.0F));
            pose.pushPose();
            pose.translate(rel.x, rel.y, rel.z);
            Vector3f right = new Vector3f(mc.gameRenderer.mainCamera().leftVector()).negate();
            Vector3f up = new Vector3f(mc.gameRenderer.mainCamera().upVector());
            Light.draw(context.submitNodeCollector(), pose, (p, buffer) -> {
                for (int k = 6; k >= 1; k--) {
                    float g = k / 6.0F;
                    disc(p, buffer, right, up, size * SIZE * (0.16F + (0.9F + 1.6F * flash) * g * (0.5F + open * 0.5F)), 1.0F, 0.68F + 0.25F * flash, 0.42F + 0.5F * flash, 0.2F * glow);
                }
            });
            pose.popPose();
        }
    }

    private static void piece(PoseStack.Pose p, VertexConsumer buffer, int i, float open, float flash, float broken, float grow, int light,
                              TextureAtlasSprite front, TextureAtlasSprite back, TextureAtlasSprite side) {
        float sx = (i & 1) == 0 ? -1 : 1, sy = (i & 2) == 0 ? -1 : 1, sz = (i & 4) == 0 ? -1 : 1;
        float half = SIZE * 0.25F * grow;
        float apart = half + (open * 0.075F + flash * 0.03F) * grow;
        float cx = sx * apart, cy = sy * apart, cz = sz * apart;
        float shrink = 1.0F;
        if (broken >= 0.0F) {
            float t = broken / 20.0F;
            float wild = 0.8F + 0.5F * ((i * 37 % 8) / 8.0F);
            cx += sx * 1.5F * t * wild;
            cz += sz * 1.5F * t * wild;
            cy += (sy * 0.6F + 1.4F) * t * wild - 2.6F * t * t;
            shrink = Mth.clamp(1.0F - (broken - 26.0F) / 24.0F, 0.0F, 1.0F);
            if (shrink <= 0.0F) return;
        }
        float r = half * shrink;
        for (int axis = 0; axis < 3; axis++) {
            for (int dir = -1; dir <= 1; dir += 2) {
                float nx = axis == 0 ? dir : 0, ny = axis == 1 ? dir : 0, nz = axis == 2 ? dir : 0;
                boolean outside = axis == 0 ? dir == sx : axis == 1 ? dir == sy : dir == sz;
                TextureAtlasSprite sprite = axis == 2 ? (dir > 0 ? front : back) : side;
                // Inside faces catch the light of the core.
                float shade = outside ? 1.0F : 0.55F + 0.45F * Math.max(open, flash);
                float rr = shade, gg = outside ? 1.0F : shade * 0.86F, bb = outside ? 1.0F : shade * 0.7F;
                for (int k = 0; k < 4; k++) {
                    float a = k == 0 || k == 3 ? -1 : 1, b = k < 2 ? -1 : 1;
                    if (dir < 0) a = -a;
                    float x, y, z, tu, tv;
                    if (axis == 0) {
                        x = dir; y = b; z = -a;
                        tu = sz * 0.5F + z * 0.5F; tv = sy * 0.5F + y * 0.5F;
                    } else if (axis == 1) {
                        x = a; y = dir; z = -b;
                        tu = sx * 0.5F + x * 0.5F; tv = sz * 0.5F + z * 0.5F;
                    } else {
                        x = a; y = b; z = dir;
                        tu = sx * 0.5F + x * 0.5F; tv = sy * 0.5F + y * 0.5F;
                    }
                    float u = sprite.getU(Mth.clamp(tu * 0.5F + 0.5F, 0.0F, 1.0F)), v = sprite.getV(Mth.clamp(0.5F - tv * 0.5F, 0.0F, 1.0F));
                    buffer.addVertex(p, cx + x * r, cy + y * r, cz + z * r).setColor(rr, gg, bb, 1.0F).setUv(u, v)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
                }
            }
        }
    }

    /** Soft: brightest in the middle, nothing at the edge (a shader pack would show any edge there is). */
    private static void disc(PoseStack.Pose p, VertexConsumer b, Vector3f right, Vector3f up, float s, float r, float g, float bl, float a) {
        int n = 16;
        for (int i = 0; i < n; i++) {
            for (int face = 0; face < 2; face++) {
                float from = Mth.TWO_PI * (i + face) / n, to = Mth.TWO_PI * (i + 1 - face) / n;
                float x0 = Mth.cos(from) * s, y0 = Mth.sin(from) * s, x1 = Mth.cos(to) * s, y1 = Mth.sin(to) * s;
                corner(p, b, right, up, 0, 0, r, g, bl, a);
                corner(p, b, right, up, 0, 0, r, g, bl, a);
                corner(p, b, right, up, x0 * 0.45F, y0 * 0.45F, r, g, bl, a * 0.42F);
                corner(p, b, right, up, x1 * 0.45F, y1 * 0.45F, r, g, bl, a * 0.42F);
                corner(p, b, right, up, x1 * 0.45F, y1 * 0.45F, r, g, bl, a * 0.42F);
                corner(p, b, right, up, x0 * 0.45F, y0 * 0.45F, r, g, bl, a * 0.42F);
                corner(p, b, right, up, x0, y0, r, g, bl, 0.0F);
                corner(p, b, right, up, x1, y1, r, g, bl, 0.0F);
            }
        }
    }

    private static void corner(PoseStack.Pose p, VertexConsumer b, Vector3f right, Vector3f up, float x, float y, float r, float g, float bl, float a) {
        b.addVertex(p, right.x * x + up.x * y, right.y * x + up.y * y, right.z * x + up.z * y).setColor(r, g, bl, a);
    }

    /** The thread of light from the block to the letter he is on. */
    static void thread(LevelRenderContext context, Vec3 from, Vec3 to, float strength) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        Light.draw(context.submitNodeCollector(), context.poseStack(),
                (p, buffer) -> DreadEyes.ribbon(buffer, from.subtract(cam), to.subtract(cam), 0.012F, 0.004F, 0.35F * strength, 0.12F * strength));
    }
}
