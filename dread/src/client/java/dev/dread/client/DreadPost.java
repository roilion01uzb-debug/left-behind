package dev.dread.client;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

/**
 * The picture itself: one post effect (assets/dread/post_effect/screen.json) that shows you double, drains the colour,
 * closes in, darkens toward the presence, breaks like a pane, freezes over from the edges, and for an impact frame leaves only black and white. It is only switched on while something is
 * happening, and its numbers are refreshed every frame (see PostPassMixin).
 */
public final class DreadPost {
    public static final Identifier EFFECT = Identifier.fromNamespaceAndPath("dread", "screen");
    public static final String BLOCK = "DreadFx";
    private static final int FLOATS = 20;

    private DreadPost() {}

    public static boolean active() {
        if (!DreadConfig.distortion) return false;
        return Stare.active() || Stare.grade(0.0F) > 0.0F || Frames.active() || Presence.level() > 0.02F
                || Still.grey(0.0F) > 0.0F || Still.active() || Passing.dark(0.0F) > 0.0F || Glass.broken(0.0F) > 0.0F || Cold.frost(1.0F) > 0.01F;
    }

    /** A fresh uniform buffer with this frame's numbers. */
    public static GpuBuffer buffer(String label) {
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float[] dir = Presence.direction(mc);
        float pinch = Stare.active() ? Stare.progress(partial) * Stare.held(partial) : 0.0F;
        float twice = Math.max(Frames.slip(partial), Stare.active() ? 0.35F * pinch : 0.0F);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder b = Std140Builder.onStack(stack, FLOATS * 4);
            b.putFloat(Stare.grade(partial));
            b.putFloat(twice);
            b.putFloat(Frames.blind(partial));
            b.putFloat(Frames.seed());
            b.putFloat(Presence.level());
            b.putFloat(dir[0]);
            b.putFloat(dir[1]);
            b.putFloat(pinch);
            b.putFloat((float) ((System.nanoTime() / 1.0E9) % 1000.0));
            b.putFloat(Glass.broken(partial));
            b.putFloat(Glass.reach(partial));
            b.putFloat(Glass.x());
            b.putFloat(Glass.y());
            b.putFloat(Glass.seed());
            b.putFloat(Cold.frost(partial));
            b.putFloat(Still.grey(partial));
            b.putFloat(Passing.dark(partial));
            for (int i = 17; i < FLOATS; i++) b.putFloat(0.0F);
            return RenderSystem.getDevice().createBuffer(() -> label, GpuBuffer.USAGE_UNIFORM, b.get());
        }
    }
}
