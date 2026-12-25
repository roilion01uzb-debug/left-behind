package dev.dread.client;

import dev.dread.client.api.DreadLook;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Draws the staring entity alone, on top of the blinding white or the dark. His eyes stay exactly where they are on your
 * screen, but every strike leaves him standing closer ({@link Stare#nearness}) without having taken a step.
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
        Vec3 e = entity.getEyePosition(partial).add(0, height * 0.042 + DreadLook.lift(entityId), 0).subtract(cam);
        double ez = e.x * fwd.x() + e.y * fwd.y() + e.z * fwd.z();
        if (ez < 0.3) return;
        double gx = w / 2.0 - (e.x * left.x() + e.y * left.y() + e.z * left.z()) / ez * focal;
        double gy = h / 2.0 - (e.x * up.x() + e.y * up.y() + e.z * up.z()) / ez * focal;
        // How much nearer than he really is: grown around his eyes, so the one out there stays hidden behind this one.
        double closest = Math.min(ez, 1.7);
        double grown = Math.pow(ez / closest, Stare.nearness(partial));
        sx = gx + (sx - gx) * grown;
        sy = gy + (sy - gy) * grown;
        float pixelsPerBlock = (float) (focal / z * grown);
        // Only the part of him that is on the screen: up close the whole of him would be a huge picture.
        int half = (int) Math.ceil(height * pixelsPerBlock * 0.75F) + 2;
        if (half < 2) return;
        int x0 = Math.max(-2, (int) Math.round(sx) - half), x1 = Math.min(w + 2, (int) Math.round(sx) + half);
        int y0 = Math.max(-2, (int) Math.round(sy) - half), y1 = Math.min(h + 2, (int) Math.round(sy) + half);
        if (x1 - x0 < 4 || y1 - y0 < 4) return;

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
        // The picture hangs from the middle of its box.
        Vector3f translation = new Vector3f((float) (sx - (x0 + x1) / 2.0) / pixelsPerBlock, height / 2.0F + (float) (sy - (y0 + y1) / 2.0) / pixelsPerBlock, 0.0F);
        graphics.entity(state, pixelsPerBlock, translation, rotation, view, x0, y0, x1, y1);

        // A haze of light around the eyes, so they burn even when he is small on the screen.
        graphics.nextStratum();
        if (!(entity instanceof LivingEntity)) return;
        float ppb = (float) (focal / ez * grown);
        float pulse = 0.75F + 0.25F * (float) Math.sin(System.nanoTime() / 1.0E9 * 9.0);
        glow(graphics, gx, gy, Math.max(10.0F, ppb * 1.1F), Math.max(4.0F, ppb * 0.4F), 0.5F * pulse);
        // And a tight hot core on each eye.
        for (int side = -1; side <= 1; side += 2) {
            glow(graphics, gx + side * ppb * 0.12F, gy, Math.max(3.0F, ppb * 0.22F), Math.max(2.0F, ppb * 0.12F), 0.9F);
        }
    }

    private static void glow(GuiGraphicsExtractor graphics, double x, double y, float width, float height, float alpha) {
        int gw = Math.round(width), gh = Math.round(height);
        graphics.blit(RenderPipelines.GUI_TEXTURED, GLOW, (int) Math.round(x - gw / 2.0), (int) Math.round(y - gh / 2.0), 0.0F, 0.0F, gw, gh, gw, gh, ARGB.white(alpha));
    }

    private static final Identifier GLOW = Identifier.fromNamespaceAndPath("dread", "textures/gui/glow.png");
}
