package dev.dread.client;

import dev.dread.client.api.DreadLook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Draws the staring entity alone, on top of the blinding white or the dark, at the place and size he has on screen.
 * He goes through his own renderer (real model, real animation) while {@link DreadLook#silhouette()} is true, so a
 * renderer that supports Dread draws his body pure black and leaves only his eyes burning.
 */
public final class Silhouette {
    private Silhouette() {}

    public static void draw(GuiGraphicsExtractor graphics, int entityId, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(entityId);
        if (entity == null) return;
        Camera camera = mc.gameRenderer.mainCamera();
        Vec3 cam = camera.position();
        Vec3 feet = entity.getPosition(partial);
        float height = entity.getBbHeight();
        Vec3 mid = feet.add(0, height / 2.0, 0);
        Vector3fc fwd = camera.forwardVector();
        Vector3fc up = camera.upVector();
        Vector3fc left = camera.leftVector();
        Vec3 d = mid.subtract(cam);
        double z = d.x * fwd.x() + d.y * fwd.y() + d.z * fwd.z();
        if (z < 0.3) return;
        double x = -(d.x * left.x() + d.y * left.y() + d.z * left.z());
        double y = d.x * up.x() + d.y * up.y() + d.z * up.z();
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        double focal = (h / 2.0) / Math.tan(Math.toRadians(camera.getFov()) / 2.0);
        double sx = w / 2.0 + x / z * focal;
        double sy = h / 2.0 - y / z * focal;
        float pixelsPerBlock = (float) (focal / z);
        int box = (int) Math.ceil(height * pixelsPerBlock * 1.5F) + 4;
        if (box < 4 || box > h * 8) return;

        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity, ?> renderer = (EntityRenderer<Entity, ?>) dispatcher.getRenderer(entity);
        DreadLook.silhouettePass(true);
        EntityRenderState state;
        try {
            state = renderer.createRenderState(entity, partial);
        } finally {
            DreadLook.silhouettePass(false);
        }
        state.shadowPieces.clear();
        state.outlineColor = 0;
        // Seen from where the camera is: turn him by how far his facing is from facing us.
        float camYaw = camera.yRot();
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = living.bodyRot - camYaw;
            living.boundingBoxWidth = living.boundingBoxWidth / living.scale;
            living.boundingBoxHeight = living.boundingBoxHeight / living.scale;
            living.scale = 1.0F;
        }
        Quaternionf view = new Quaternionf().rotateX((float) Math.toRadians(camera.xRot()));
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(view);
        Vector3f translation = new Vector3f(0.0F, height / 2.0F, 0.0F);
        int x0 = (int) Math.round(sx - box / 2.0);
        int y0 = (int) Math.round(sy - box / 2.0);
        graphics.entity(state, pixelsPerBlock, translation, rotation, view, x0, y0, x0 + box, y0 + box);

        // A haze of light around the eyes, so they burn even when he is small on the screen.
        graphics.nextStratum();
        if (entity instanceof net.minecraft.world.entity.LivingEntity) {
            Vec3 e = entity.getEyePosition(partial).add(0, entity.getBbHeight() * 0.06, 0).subtract(cam);
            double ez = e.x * fwd.x() + e.y * fwd.y() + e.z * fwd.z();
            if (ez > 0.3) {
                double ex = -(e.x * left.x() + e.y * left.y() + e.z * left.z());
                double ey = e.x * up.x() + e.y * up.y() + e.z * up.z();
                float gx = (float) (w / 2.0 + ex / ez * focal);
                float gy = (float) (h / 2.0 - ey / ez * focal);
                float ppb = (float) (focal / ez);
                float pulse = 0.75F + 0.25F * (float) Math.sin(System.nanoTime() / 1.0E9 * 9.0);
                int gw = Math.max(10, Math.round(ppb * 1.1F));
                int gh = Math.max(4, Math.round(ppb * 0.4F));
                graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, GLOW, Math.round(gx - gw / 2.0F), Math.round(gy - gh / 2.0F),
                        0.0F, 0.0F, gw, gh, gw, gh, net.minecraft.util.ARGB.white(0.5F * pulse));
                // And a tight hot core on each eye.
                for (int side = -1; side <= 1; side += 2) {
                    float off = side * ppb * 0.12F;
                    int cw = Math.max(3, Math.round(ppb * 0.22F));
                    int ch = Math.max(2, Math.round(ppb * 0.12F));
                    graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, GLOW, Math.round(gx + off - cw / 2.0F), Math.round(gy - ch / 2.0F),
                            0.0F, 0.0F, cw, ch, cw, ch, net.minecraft.util.ARGB.white(0.9F));
                }
            }
        }
    }

    private static final net.minecraft.resources.Identifier GLOW = net.minecraft.resources.Identifier.fromNamespaceAndPath("dread", "textures/gui/glow.png");
}
