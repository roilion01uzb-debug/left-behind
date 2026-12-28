package dev.dread.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;

/**
 * Everything Dread draws out of nothing but light: bolts, marks, threads, the glow of his eyes. The game has a render type for
 * exactly that (lightning), but a shader pack may paint everything drawn with it as a lightning bolt of its own, whatever
 * colour it had. So with a pack on, the same shapes go through the type of glowing eyes instead, which packs keep as it is and let bloom.
 */
public final class Light {
    /**
     * The game's lightning, except that it isn't solid: the game lets each layer of light hide the ones behind it, and where
     * several lie in one another they flickered through each other in stripes.
     */
    private static final RenderType GLOW = RenderType.create("dread_light", RenderSetup.builder(RenderPipelines.register(
            RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET).withLocation(Identifier.fromNamespaceAndPath("dread", "pipeline/light"))
                    .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                    .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false)).build()))
            .setOitPipelines(RenderPipelines.OIT_LIGHTNING).sortOnUpload().createRenderSetup());
    /** Its middle is plain white. */
    private static final RenderType EYES = RenderTypes.eyes(Identifier.fromNamespaceAndPath("dread", "textures/gui/glow.png"));

    private Light() {}

    /** Give every point a place and a colour, nothing else. */
    public static void draw(OrderedSubmitNodeCollector collector, PoseStack pose, SubmitNodeCollector.CustomGeometryRenderer shape) {
        if (ShaderPacks.drawingShadows()) return;
        if (!ShaderPacks.on()) collector.submitCustomGeometry(pose, GLOW, shape);
        else collector.submitCustomGeometry(pose, EYES, (p, buffer) -> shape.render(p, new Glow(buffer)));
    }

    /** Fills in what a point of an entity needs besides its place and colour. */
    private record Glow(VertexConsumer to) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor(r, g, b, faint(a));
            return rest();
        }

        @Override
        public VertexConsumer setColor(int color) {
            to.setColor(ARGB.color(faint(ARGB.alpha(color)), color));
            return rest();
        }

        /** Packs mix light the way real light mixes, and there a little of it goes a long way. */
        private static int faint(int alpha) {
            float a = alpha / 255.0F;
            return Math.round(255.0F * a * (float) Math.sqrt(a));
        }

        private VertexConsumer rest() {
            to.setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }
    }
}
