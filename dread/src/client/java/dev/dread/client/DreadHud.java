package dev.dread.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * What goes over the picture: the dark, the blinding white with his shape alone on it and the words he writes in it,
 * the closing edges, a little grain, and what he types into your chat line while you aren't looking at him. Drawn after the world (and after any shader pack), so it always shows.
 */
public final class DreadHud {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("dread", "screen");
    private static final Identifier VIGNETTE = Identifier.fromNamespaceAndPath("dread", "textures/gui/vignette.png");
    private static final Identifier[] STORM = {
            Identifier.fromNamespaceAndPath("dread", "textures/gui/storm_0.png"),
            Identifier.fromNamespaceAndPath("dread", "textures/gui/storm_1.png"),
            Identifier.fromNamespaceAndPath("dread", "textures/gui/storm_2.png"),
            Identifier.fromNamespaceAndPath("dread", "textures/gui/storm_3.png")
    };
    private static final Identifier[] GRAIN = {
            Identifier.fromNamespaceAndPath("dread", "textures/gui/grain_0.png"),
            Identifier.fromNamespaceAndPath("dread", "textures/gui/grain_1.png"),
            Identifier.fromNamespaceAndPath("dread", "textures/gui/grain_2.png"),
            Identifier.fromNamespaceAndPath("dread", "textures/gui/grain_3.png"),
    };
    private static int age;

    private DreadHud() {}

    private static float smooth(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    public static void tick() {
        age++;
    }

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        // Presence: the edges close in from the side it is on (drawn wide and shifted, so one side is heavier).
        float presence = Presence.level();
        if (presence > 0.02F && !Stare.active()) {
            float[] dir = Presence.direction(mc);
            float breathe = (float) (0.5 + 0.5 * Math.sin((age + partial) * 0.05F));
            float a = Mth.clamp(presence * (0.45F + 0.25F * dir[1]) + breathe * presence * 0.08F, 0.0F, 0.7F);
            int shift = Math.round(dir[0] * w * 0.12F);
            graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, -w / 6 - shift, -h / 8, 0.0F, 0.0F, w + w / 3, h + h / 4, w + w / 3, h + h / 4, ARGB.white(a));
        }

        float dark = Stare.dark(partial);
        float white = Stare.active() ? Stare.white(partial) : 0.0F;
        if (dark > 0.0F) {
            // The world dims under him; at the end, black.
            float vignette = Mth.clamp(dark * 1.4F, 0.0F, 1.0F);
            graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, -8, -8, 0.0F, 0.0F, w + 16, h + 16, w + 16, h + 16, ARGB.white(vignette));
            float k = Stare.active() ? smooth(0.84F, 0.88F, Stare.progress(partial)) : 1.0F;
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(dark * (0.85F + 0.15F * k), 0.0F, 1.0F), 0x050003));
        }
        float storm = Stare.silhouette(partial) ? Stare.storm(partial) : 0.0F;
        if (storm > 0.01F) {
            // Behind him there is nothing but the storm, for as long as the strike lights it.
            float zoom = 1.04F + 0.012F * Stare.strikes() + 0.0012F * Math.min(40.0F, Stare.sinceStrike(partial));
            int sw = Math.round(Math.max(w, h * 16.0F / 9.0F) * zoom), sh = Math.round(Math.max(h, w * 9.0F / 16.0F) * zoom);
            boolean turned = Stare.strikes() % 2 == 0;
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(storm * 1.6F, 0.0F, 1.0F), 0x020205));
            graphics.nextStratum();
            graphics.blit(RenderPipelines.GUI_TEXTURED, STORM[Math.floorMod(Stare.strikes(), STORM.length)], (w - sw) / 2, (h - sh) / 2, turned ? sw : 0.0F, 0.0F, sw, sh, turned ? -sw : sw, sh, sw, sh, ARGB.white(Mth.clamp(storm, 0.0F, 1.0F)));
            graphics.nextStratum();
        }
        if (white > 0.0F) {
            // With the storm behind it, it clears sooner.
            float veil = storm > 0.01F ? (float) Math.pow(Mth.clamp(white, 0.0F, 1.0F), 2.2) : white;
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(veil, 0.0F, 1.0F), 0xF4F6FF));
        }
        if (Stare.silhouette(partial)) {
            // Each layer in its own stratum: the GUI may otherwise reorder fills and pictures within one.
            graphics.nextStratum();
            Silhouette.draw(graphics, Stare.entityId(), partial);
        }
        graphics.nextStratum();
        words(graphics, mc, w, h, partial, white, dark);
        chatLine(graphics, mc, w, h, partial);
        graphics.nextStratum();

        float grain = Math.max(Stare.grade(partial) * 0.07F, presence * 0.06F);
        if (grain > 0.01F) {
            Identifier frame = GRAIN[Math.floorMod(age * 3 + (int) (partial * 3), GRAIN.length)];
            int tile = 64;
            int ox = Math.floorMod(age * 37, tile), oy = Math.floorMod(age * 91, tile);
            int color = ARGB.white(grain);
            for (int ty = -oy; ty < h; ty += tile) {
                for (int tx = -ox; tx < w; tx += tile) {
                    graphics.blit(RenderPipelines.GUI_TEXTURED, frame, tx, ty, 0.0F, 0.0F, tile, tile, tile, tile, color);
                }
            }
        }
    }

    /** /kill and your name, one piece with every strike: black on the white, pale in the dark. */
    private static void words(GuiGraphicsExtractor graphics, Minecraft mc, int w, int h, float partial, float white, float dark) {
        String text = Stare.words();
        if (text.isEmpty()) return;
        float missed = Stare.missed(partial);
        float since = Stare.sinceStrike(partial);
        float size = Math.max(2.0F, Math.min(w * 0.6F / Math.max(1, mc.font.width(text)), h / 90.0F));
        if (missed < 0.0F && since < 5.0F) size *= 1.0F + 0.12F * (1.0F - since / 5.0F);
        int color = missed >= 0.0F ? AirText.RED : white > 0.45F ? 0x000000 : AirText.CHALK;
        float alpha = missed >= 0.0F ? Mth.clamp((46.0F - missed) / 14.0F, 0.0F, 1.0F) : 0.4F + 0.6F * Stare.held(partial);
        if (alpha < 0.05F) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(w / 2.0F, h * 0.2F);
        pose.scale(size, size);
        // Written by hand: no two letters stand quite the same.
        float x = -mc.font.width(text) / 2.0F;
        for (int i = 0; i < text.length(); i++) {
            String letter = text.substring(i, i + 1);
            float lw = mc.font.width(letter);
            pose.pushMatrix();
            pose.translate(x + lw / 2.0F, ((i * 7 % 5) - 2) * 0.25F);
            pose.rotate(((i * 13 % 7) - 3) * 0.012F);
            graphics.text(mc.font, letter, Math.round(-lw / 2.0F), -4, ARGB.color(alpha, color), false);
            pose.popMatrix();
            x += lw;
        }
        pose.popMatrix();
        if (missed >= 0.0F) {
            pose.pushMatrix();
            pose.translate(w / 2.0F, h * 0.2F + size * 8.0F);
            pose.scale(Math.max(1.0F, size * 0.5F), Math.max(1.0F, size * 0.5F));
            graphics.text(mc.font, "No entity was found", -mc.font.width("No entity was found") / 2, 0, ARGB.color(alpha, AirText.RED), false);
            pose.popMatrix();
        }
    }

    /** You aren't looking at him, so it turns up where you write yours: in your own chat line, letter by letter, and you aren't typing. */
    private static void chatLine(GuiGraphicsExtractor graphics, Minecraft mc, int w, int h, float partial) {
        if (mc.player == null || mc.gui.screen() != null) return;
        Casts.Cast c = Casts.against(mc.player.getId());
        if (c == null) return;
        net.minecraft.world.entity.Entity who = mc.level.getEntity(c.who);
        float want = 1.0F;
        if (who != null) {
            net.minecraft.world.phys.Vec3 to = who.getEyePosition(partial).add(0, 0.8, 0).subtract(mc.player.getEyePosition(partial));
            if (mc.player.getViewVector(partial).dot(to.normalize()) > Math.cos(Math.toRadians(38)) && mc.player.hasLineOfSight(who)) want = 0.0F;
        }
        chat += (want - chat) * 0.12F;
        float since = c.since(partial);
        float t = c.age + partial;
        dev.dread.Script.Line line = c.script.line(since >= 0.0F ? c.endAge : t);
        if (line == null || chat < 0.05F) return;
        String text = line.text().substring(0, line.letters(since >= 0.0F ? c.endAge : t));
        float alpha = chat * (since >= 0.0F ? Mth.clamp((30.0F - since) / 12.0F, 0.0F, 1.0F) : 1.0F);
        if (line.wiped() >= 0 && t > line.wiped() && since < 0.0F) text = text.substring(0, Math.max(0, text.length() - (int) ((t - line.wiped()) * text.length() / 7.0F)));
        if (alpha < 0.05F) return;
        boolean lost = since >= 0.0F && c.end == dev.dread.Casting.End.MISSED;
        graphics.fill(2, h - 14, w - 2, h - 2, ARGB.color(0.5F * alpha, 0x000000));
        String caret = since < 0.0F && (int) (t / 6) % 2 == 0 ? "_" : "";
        graphics.text(mc.font, lost ? "No entity was found" : text + caret, 4, h - 12, ARGB.color(alpha, lost ? AirText.RED : 0xFFFFFF), true);
    }

    private static float chat;
}
