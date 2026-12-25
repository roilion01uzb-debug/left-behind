package dev.leftbehind.client.fx;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.fx.FxPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * What the screen does when he is near: a vignette that closes in as he becomes aware of you,
 * static, a pair of eyes, and the cut to black.
 */
public final class ScreenFx {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "screen_fx");
    private static final Identifier VIGNETTE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/vignette.png");
    private static final Identifier EYES = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/eyes.png");
    private static final Identifier EDGE_SHAPE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/edge_shape.png");
    private static final Identifier[] STATIC = {
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/static_0.png"),
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/static_1.png"),
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/static_2.png"),
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/gui/static_3.png"),
    };

    private static float dreadTarget;
    private static float dread;
    private static int staticTicks;
    private static int eyesTicks;
    private static int blackoutTicks;
    private static int blackoutTotal;
    private static int shakeTicks;
    private static int cinemaTicks;
    private static float cinema;
    private static float cinemaBefore;
    private static int age;
    private static float presenceTarget;
    private static float presence;
    private static int edgeTicks;
    private static boolean edgeRight;
    private static final int EDGE_TICKS = 12;

    private ScreenFx() {}

    public static void receive(FxPayload payload) {
        int ticks = Math.round(payload.value());
        switch (payload.kind()) {
            case FxPayload.DREAD -> dreadTarget = Mth.clamp(payload.value(), 0.0F, 1.0F);
            case FxPayload.STATIC -> staticTicks = Math.max(staticTicks, ticks);
            case FxPayload.EYES -> eyesTicks = Math.max(eyesTicks, ticks);
            case FxPayload.BLACKOUT -> {
                blackoutTicks = Math.max(blackoutTicks, ticks);
                blackoutTotal = blackoutTicks;
            }
            case FxPayload.SHAKE -> shakeTicks = Math.max(shakeTicks, ticks);
            case FxPayload.MUSIC -> ScoreClient.play(ticks);
            case FxPayload.CINEMA -> cinemaTicks = ticks;
            case FxPayload.WHITE -> EndScreens.white(ticks);
            case FxPayload.UNMAKE -> Unmaking.start(ticks);
            case FxPayload.VOID -> EndScreens.setVoid(ticks > 0);
            case FxPayload.CREDITS -> EndScreens.credits(ticks);
            case FxPayload.PRESENCE -> presenceTarget = Mth.clamp(payload.value(), 0.0F, 1.0F);
            case FxPayload.EDGE -> {
                edgeTicks = EDGE_TICKS;
                edgeRight = payload.value() > 0;
            }
            case FxPayload.HUSH -> Quiet.start(ticks);
            default -> { }
        }
    }

    public static void reset() {
        Quiet.stop();
        dreadTarget = 0.0F;
        dread = 0.0F;
        staticTicks = 0;
        eyesTicks = 0;
        blackoutTicks = 0;
        shakeTicks = 0;
        cinemaTicks = 0;
        cinema = 0.0F;
        cinemaBefore = 0.0F;
        presenceTarget = 0.0F;
        presence = 0.0F;
        edgeTicks = 0;
        PresenceSound.halt();
    }

    /** How strongly the unseen thing is near, 0 to 1, as the screen shows it. */
    public static float presence() {
        return presence;
    }

    /** For the game test: how far the cutscene bars are in, 0 to 1. */
    public static float cinema() {
        return cinema;
    }

    public static void tick(Minecraft client) {
        if (client.level == null) {
            reset();
            return;
        }
        if (client.isPaused()) return;
        age++;
        dread += (dreadTarget - dread) * 0.12F;
        presence += (presenceTarget - presence) * 0.03F;
        if (presence < 0.005F && presenceTarget == 0.0F) presence = 0.0F;
        if (edgeTicks > 0) edgeTicks--;
        PresenceSound.tick(client, presence);
        Quiet.tick(client);
        if (dread < 0.005F && dreadTarget == 0.0F) dread = 0.0F;
        if (staticTicks > 0) staticTicks--;
        if (eyesTicks > 0) eyesTicks--;
        if (blackoutTicks > 0) blackoutTicks--;
        if (shakeTicks > 0) shakeTicks--;
        if (cinemaTicks > 0) cinemaTicks--;
        cinemaBefore = cinema;
        cinema = Mth.clamp(cinema + (cinemaTicks > 0 ? 0.05F : -0.07F), 0.0F, 1.0F);
    }

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        float time = age + delta.getGameTimeDeltaPartialTick(true);
        if (dread > 0.01F || shakeTicks > 0) {
            // The edges of the screen close in, and pulse like a heartbeat as it gets worse.
            float beat = dread > 0.35F ? (float) Math.pow(Math.max(0.0, Math.sin(time * (0.18F + dread * 0.22F))), 6.0) * 0.18F : 0.0F;
            float alpha = Mth.clamp(dread * 0.82F + beat + (shakeTicks > 0 ? 0.25F : 0.0F), 0.0F, 0.97F);
            int jitterX = shakeTicks > 0 ? (int) (Math.sin(time * 7.3) * 3.0) : 0;
            int jitterY = shakeTicks > 0 ? (int) (Math.cos(time * 9.1) * 3.0) : 0;
            graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, jitterX - 4, jitterY - 4, 0.0F, 0.0F, w + 8, h + 8, w + 8, h + 8, ARGB.white(alpha));
            if (dread > 0.75F) graphics.fill(0, 0, w, h, ARGB.color((dread - 0.75F) * 0.5F, 0x000000));
        }
        if (presence > 0.02F && dread < 0.3F) {
            // Something unseen is near: the edges of the screen darken, and breathe very slowly.
            float slow = (float) (0.5 + 0.5 * Math.sin(time * 0.035F));
            float alpha = Mth.clamp(presence * 0.42F + slow * presence * 0.1F, 0.0F, 0.55F);
            graphics.blit(RenderPipelines.GUI_TEXTURED, VIGNETTE, -6, -6, 0.0F, 0.0F, w + 12, h + 12, w + 12, h + 12, ARGB.white(alpha));
        }
        if (edgeTicks > 0) {
            // Something passes the corner of your eye: a dark shape slides in at the edge and is gone.
            float k = Mth.clamp(1.0F - (edgeTicks - delta.getGameTimeDeltaPartialTick(true)) / EDGE_TICKS, 0.0F, 1.0F);
            int sw = h * 2 / 5;
            int sh = h;
            int in = Math.round((float) Math.sin(Math.PI * k) * sw * 0.7F);
            int x = edgeRight ? w - in : in - sw;
            float a = (float) Math.sqrt(Math.sin(Math.PI * k)) * 0.9F;
            graphics.blit(RenderPipelines.GUI_TEXTURED, EDGE_SHAPE, x, h - sh + h / 10, 0.0F, 0.0F, sw, sh, sw, sh, ARGB.white(a));
        }
        float bars = Mth.lerp(delta.getGameTimeDeltaPartialTick(true), cinemaBefore, cinema);
        if (bars > 0.0F) {
            // A cutscene: the picture narrows. Eased, so the bars slide in instead of snapping.
            float eased = bars * bars * (3.0F - 2.0F * bars);
            int bar = Math.round(h * 0.12F * eased);
            graphics.fill(0, 0, w, bar, 0xFF000000);
            graphics.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (staticTicks > 0) {
            Identifier frame = STATIC[Math.floorMod((int) (time * 1.7F), STATIC.length)];
            float alpha = Mth.clamp(0.1F + staticTicks * 0.02F, 0.0F, 0.38F);
            graphics.blit(RenderPipelines.GUI_TEXTURED, frame, 0, 0, 0.0F, 0.0F, w, h, w, h, ARGB.white(alpha));
        }
        if (blackoutTicks > 0) {
            // Holds black, then lets the world back in over the last second.
            float alpha = Mth.clamp(blackoutTicks / 20.0F, 0.0F, 1.0F);
            graphics.fill(0, 0, w, h, ARGB.color(alpha, 0x000000));
        }
        if (eyesTicks > 0) {
            graphics.fill(0, 0, w, h, ARGB.color(0.82F, 0x000000));
            int size = Math.min(w, h * 2) * 3 / 5;
            int eh = size / 2;
            graphics.blit(RenderPipelines.GUI_TEXTURED, EYES, (w - size) / 2, (h - eh) / 2 - h / 12, 0.0F, 0.0F, size, eh, size, eh, ARGB.white(1.0F));
        }
    }
}
