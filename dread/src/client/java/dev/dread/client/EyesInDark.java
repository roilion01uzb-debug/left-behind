package dev.dread.client;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Two eyes open in the dark where the presence stands. They look at you, and now and then they blink. */
public final class EyesInDark {
    private EyesInDark() {}

    public static void submit(LevelRenderContext context) {
        Vec3 at = Presence.eyes();
        float open = Presence.eyesOpen();
        if (at == null || open <= 0.01F) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        int age = Presence.eyesAge();
        // A blink every few seconds: the eyes squeeze shut for a few ticks.
        float blink = age % 97 < 4 ? 0.12F : 1.0F;
        float ticks = age + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        draw(context, at, cam, 1.05F, open * blink, 0.0F, ticks, 1.0F);
    }

    /** The same eyes as his: two hollows with cold light in them, and nobody round them. */
    static void draw(LevelRenderContext context, Vec3 at, Vec3 cam, float size, float open, float tilt, float ticks, float strength) {
        GhostEyes.Eye[] eyes = GhostEyes.Eye.pair(at, cam, size, open, tilt);
        GhostEyes.hollows(context.submitNodeCollector().order(4), context.poseStack(), p -> eyes, 1.0F);
        GhostEyes.light(context.submitNodeCollector().order(5), context.poseStack(), p -> eyes, ticks, strength);
    }
}
