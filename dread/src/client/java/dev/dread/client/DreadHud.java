package dev.dread.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * What goes over the picture: the dark, the blinding white with his shape alone on it, the closing edges, grain,
 * dropped frames and the final cut to black. Drawn after the world (and after any shader pack), so it always shows.
 */
public final class DreadHud {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("dread", "screen");
    private static final Identifier VIGNETTE = Identifier.fromNamespaceAndPath("dread", "textures/gui/vignette.png");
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
            float k = Stare.active() ? smooth(0.84F, 0.88F, Stare.progress(partial)) : 0.0F;
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(dark * (0.85F + 0.15F * k), 0.0F, 1.0F), 0x050003));
        }
        if (white > 0.0F) {
            graphics.fill(0, 0, w, h, ARGB.color(Mth.clamp(white, 0.0F, 1.0F), 0xF4F6FF));
        }
        if (Stare.silhouette(partial)) {
            // Each layer in its own stratum: the GUI may otherwise reorder fills and pictures within one.
            graphics.nextStratum();
            Silhouette.draw(graphics, Stare.entityId(), partial);
        }
        // The very end: nothing.
        if (Stare.active() && Stare.progress(partial) >= 0.96F) {
            graphics.nextStratum();
            graphics.fill(0, 0, w, h, 0xFF000000);
        }
        graphics.nextStratum();

        float grain = Math.max(Stare.grade(partial) * 0.1F, Math.max(presence * 0.1F, Frames.active() ? 0.18F : 0.0F));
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
        if (Frames.dropped()) graphics.fill(0, 0, w, h, ARGB.color(0.88F, 0x000000));
    }
}
