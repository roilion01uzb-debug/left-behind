package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.dread.Casting;
import dev.dread.Script;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The command, standing in the air above him in the game's own letters, one letter at a time, by a hand you can't see. It
 * keeps the same size on your screen however far away he is, because you are meant to be able to read it.
 */
public final class AirText {
    static final int CHALK = 0xF6F2E6;
    static final int EMBER = 0xFFB264;
    static final int RED = 0xFF5555;

    private AirText() {}

    static void submit(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        for (Casts.Cast c : Casts.all()) {
            Entity who = mc.level.getEntity(c.who);
            if (who == null) continue;
            float t = c.age + partial;
            float since = c.since(partial);
            Script.Line line = c.script.line(since >= 0.0F ? c.endAge : t);
            if (line == null) continue;
            draw(context, mc, c, line, who.getPosition(partial).add(0, who.getBbHeight() * Giants.size(c.who, partial) + 0.95, 0), t, since);
        }
    }

    private static void draw(LevelRenderContext context, Minecraft mc, Casts.Cast c, Script.Line line, Vec3 at, float t, float since) {
        var camera = mc.gameRenderer.mainCamera();
        Vec3 cam = camera.position();
        float dist = (float) at.distanceTo(cam);
        if (dist > 72.0F) return;
        Font font = mc.font;
        String text = line.text();
        float scale = 0.026F * Math.max(1.0F, dist / 4.0F);
        float width = font.width(text);
        PoseStack pose = context.poseStack();
        pose.pushPose();
        pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        pose.rotate(new Quaternionf(camera.rotation()));
        pose.scale(scale, -scale, scale);
        float x = -width / 2.0F;
        int shown = line.letters(since >= 0.0F ? c.endAge : t);
        float full = line.typed();
        // The last moments before it runs: every letter heats up.
        float heat = c.script.runs > 0 && line.wiped() < 0 ? Mth.clamp(1.0F - (c.script.runs - t) / 12.0F, 0.0F, 1.0F) : 0.0F;
        for (int i = 0; i < shown; i++) {
            String letter = text.substring(i, i + 1);
            float w = font.width(letter);
            if (!letter.isBlank()) letter(context, font, pose, letter, x, w, i, text.length(), line, c, t, since, heat);
            x += w;
        }
        if (since >= 0.0F && c.end == Casting.End.MISSED) {
            String no = "No entity was found";
            float a = Math.min(1.0F, since / 4.0F) * Mth.clamp((Casts.AFTER - since) / 10.0F, 0.0F, 1.0F);
            if (a > 0.05F) text(context, pose, no, -font.width(no) / 2.0F, 11.0F, RED, a);
        }
        pose.popPose();
        // While he writes, a thread of light runs from the block to the letter he is on.
        Vec3 block = CommandBlocks.where(c.who);
        if (block != null && since < 0.0F && shown > 0 && t < full + 3.0F && t >= line.start()) {
            Vector3f right = new Vector3f(camera.leftVector()).negate();
            float px = (-width / 2.0F + font.width(text.substring(0, shown)) - 3.0F) * scale;
            Vec3 tip = at.add(right.x * px, right.y * px - 4.0F * scale, right.z * px);
            CommandBlocks.thread(context, block, tip, 1.0F - Mth.clamp((t - full) / 3.0F, 0.0F, 1.0F));
        }
    }

    private static void letter(LevelRenderContext context, Font font, PoseStack pose, String letter, float x, float w, int i, int n, Script.Line line, Casts.Cast c, float t, float since, float heat) {
        float age = t - line.when(i);
        float in = Mth.clamp(age / 3.0F, 0.0F, 1.0F);
        float alpha = in;
        float size = 1.0F + 0.5F * (1.0F - in);
        int hash = i * 7919 + line.start() * 131;
        float lean = ((hash % 7) - 3) * 0.7F;
        float dx = 0.0F, dy = ((hash / 7 % 5) - 2) * 0.22F - 2.0F * (1.0F - in);
        // Fresh chalk glows and cools.
        int color = ARGB.srgbLerp(Mth.clamp(1.0F - age / 14.0F, 0.0F, 1.0F), 0xFF000000 | CHALK, 0xFF000000 | EMBER);
        if (heat > 0.0F) {
            color = ARGB.srgbLerp(heat, color, 0xFFFFFFFF);
            dx += Mth.sin(t * 3.1F + i * 1.7F) * 0.45F * heat;
            dy += Mth.cos(t * 2.7F + i * 2.3F) * 0.45F * heat;
        }
        if (line.wiped() >= 0 && t > line.wiped() && since < 0.0F) {
            // A palm goes across from the right: each letter smears away as it passes.
            float gone = Mth.clamp((t - line.wiped()) / 5.0F - (n - 1 - i) / (float) n * 0.8F, 0.0F, 1.0F);
            alpha *= 1.0F - gone;
            dx -= 14.0F * gone * gone;
            dy += 2.0F * gone;
            lean -= 25.0F * gone;
        }
        if (since >= 0.0F) {
            switch (c.end) {
                case RAN -> {
                    // It has been said, and it is done: the letters burn upward.
                    float go = Mth.clamp((since - 3.0F - (hash % 5)) / 14.0F, 0.0F, 1.0F);
                    color = since < 3.0F ? 0xFFFFFFFF : ARGB.srgbLerp(go, 0xFFFFFFFF, 0xFF000000 | EMBER);
                    alpha = 1.0F - go;
                    dy -= 16.0F * go * go;
                    dx += Mth.sin(i * 2.1F + since * 0.3F) * 4.0F * go;
                    size = 1.0F + 0.25F * Math.max(0.0F, 1.0F - since / 4.0F);
                }
                case MISSED -> {
                    color = 0xFF000000 | RED;
                    alpha = Mth.clamp((Casts.AFTER - since) / 10.0F, 0.0F, 1.0F);
                }
                default -> {
                    // Dropped: they fall.
                    float go = Mth.clamp(since / 16.0F, 0.0F, 1.0F);
                    alpha = 1.0F - go;
                    dy += 22.0F * go * go;
                    lean += ((hash % 9) - 4) * 12.0F * go;
                }
            }
        }
        if (alpha < 0.05F) return;
        pose.pushPose();
        pose.translate(x + w / 2.0F + dx, dy, 0.0F);
        pose.rotate(Axis.ZP, lean * Mth.DEG_TO_RAD);
        pose.scale(size, size, 1.0F);
        text(context, pose, letter, -w / 2.0F, -4.0F, color & 0xFFFFFF, alpha);
        pose.popPose();
    }

    private static void text(LevelRenderContext context, PoseStack pose, String text, float x, float y, int rgb, float alpha) {
        context.submitNodeCollector().order(4).submitText(pose, x, y, FormattedCharSequence.forward(text, Style.EMPTY), false, Font.DisplayMode.NORMAL,
                LightCoordsUtil.FULL_BRIGHT, ARGB.color(alpha, rgb), 0, ARGB.color(alpha * 0.85F, 0x120C08));
    }
}
