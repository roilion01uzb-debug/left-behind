package dev.dread.client;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryStack;

/**
 * The picture itself: one post effect (assets/dread/post_effect/screen.json) that tears, splits the colours, grades
 * toward a sick red-black, closes in, and darkens toward the presence. It is only switched on while something is
 * happening, and its numbers are refreshed every frame (see PostPassMixin).
 */
public final class DreadPost {
    public static final Identifier EFFECT = Identifier.fromNamespaceAndPath("dread", "screen");
    public static final String BLOCK = "DreadFx";
    private static final int FLOATS = 9;

    private DreadPost() {}

    public static boolean active() {
        if (!DreadConfig.distortion) return false;
        return Stare.active() || Stare.grade(0.0F) > 0.0F || Frames.active() || Frames.tear() > 0.01F || Presence.level() > 0.02F;
    }

    /** A fresh uniform buffer with this frame's numbers. */
    public static GpuBuffer buffer(String label) {
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float[] dir = Presence.direction(mc);
        float split = Math.max(Frames.split() * (Frames.active() ? 1.0F : 0.0F), Stare.active() ? 0.25F + 0.5F * Stare.progress(partial) : 0.0F);
        float pinch = Stare.active() ? Stare.progress(partial) : 0.0F;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder b = Std140Builder.onStack(stack, FLOATS * 4);
            b.putFloat(Stare.grade(partial));
            b.putFloat(split);
            b.putFloat(Frames.tear());
            b.putFloat(Frames.seed());
            b.putFloat(Presence.level());
            b.putFloat(dir[0]);
            b.putFloat(dir[1]);
            b.putFloat(pinch);
            b.putFloat((float) ((System.nanoTime() / 1.0E9) % 1000.0));
            return RenderSystem.getDevice().createBuffer(() -> label, GpuBuffer.USAGE_UNIFORM, b.get());
        }
    }
}
