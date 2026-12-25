package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/** Two eyes open in the dark where the presence stands: small, white, a faint glow around them, a slow blink. */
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
        float h = 0.05F * open * blink;
        Vec3 to = cam.subtract(at);
        Vec3 side = new Vec3(to.z, 0, -to.x).normalize();
        PoseStack pose = context.poseStack();
        pose.pushPose();
        pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        context.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (p, buffer) -> {
            Matrix4fc m = p.pose();
            for (int e = -1; e <= 1; e += 2) {
                Vec3 c = side.scale(0.13 * e);
                // A soft glow from stacked, growing, fainter layers (additive), then the hard white eye.
                for (int k = 6; k >= 1; k--) {
                    float g = k / 6.0F;
                    quad(m, buffer, c, side, 0.075F + 0.3F * g, h + h * 5.0F * g, 0.8F, 0.82F, 0.95F, 0.035F * open);
                }
                quad(m, buffer, c, side, 0.075F, h, 1.0F, 1.0F, 1.0F, 0.95F * open);
            }
        });
        pose.popPose();
    }

    private static void quad(Matrix4fc m, VertexConsumer b, Vec3 c, Vec3 side, float w, float h, float r, float g, float bl, float a) {
        float sx = (float) side.x * w, sz = (float) side.z * w;
        float x = (float) c.x, y = (float) c.y, z = (float) c.z;
        b.addVertex(m, x - sx, y - h, z - sz).setColor(r, g, bl, a);
        b.addVertex(m, x + sx, y - h, z + sz).setColor(r, g, bl, a);
        b.addVertex(m, x + sx, y + h, z + sz).setColor(r, g, bl, a);
        b.addVertex(m, x - sx, y + h, z - sz).setColor(r, g, bl, a);
        b.addVertex(m, x - sx, y + h, z - sz).setColor(r, g, bl, a);
        b.addVertex(m, x + sx, y + h, z + sz).setColor(r, g, bl, a);
        b.addVertex(m, x + sx, y - h, z + sz).setColor(r, g, bl, a);
        b.addVertex(m, x - sx, y - h, z - sz).setColor(r, g, bl, a);
    }
}
