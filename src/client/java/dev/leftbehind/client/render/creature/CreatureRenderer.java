package dev.leftbehind.client.render.creature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.dream.Amberwing;
import dev.leftbehind.entity.dream.DreamCreature;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HoldingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Mob;

/** Draws any of the dream creatures from its geo shape and texture. */
public class CreatureRenderer<T extends Mob & DreamCreature> extends MobRenderer<T, CreatureRenderState, CreatureModel> {
    private final Identifier texture;
    private final float size;

    public CreatureRenderer(EntityRendererProvider.Context context, CreatureModel model, String name, float shadow, float size) {
        super(context, model, shadow);
        this.texture = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/" + name + ".png");
        this.size = size;
    }

    /** Adds a layer from outside (the registration builds the renderers). */
    public CreatureRenderer<T> with(java.util.function.Function<CreatureRenderer<T>, RenderLayer<CreatureRenderState, CreatureModel>> layer) {
        addLayer(layer.apply(this));
        return this;
    }

    @Override
    public CreatureRenderState createRenderState() {
        return new CreatureRenderState();
    }

    @Override
    public Identifier getTextureLocation(CreatureRenderState state) {
        return texture;
    }

    @Override
    public void extractRenderState(T entity, CreatureRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.mode = entity.mode();
        state.lastMode = entity.lastMode();
        state.modeTime = entity.modeTicks() + partialTicks;
        state.onGround = entity.onGround();
        state.climb = (float) entity.getDeltaMovement().y;
        HoldingEntityRenderState.extractHoldingEntityRenderState(entity, state, this.itemModelResolver);
    }

    @Override
    protected void scale(CreatureRenderState state, PoseStack poseStack) {
        float s = size * (state.isBaby ? 0.55F : 1.0F);
        if (s != 1.0F) poseStack.scale(s, s, s);
    }

    /** The amber spots, lit from inside while it flies. They go out when it lands to hide. */
    public static class AmberGlow extends RenderLayer<CreatureRenderState, CreatureModel> {
        private static final RenderType GLOW = RenderTypes.eyes(Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/amberwing_glow.png"));

        public AmberGlow(RenderLayerParent<CreatureRenderState, CreatureModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, CreatureRenderState state, float yRot, float xRot) {
            if (state.mode == Amberwing.LANDED) return;
            float k = state.lastMode == Amberwing.LANDED ? Math.min(1.0F, state.modeTime / 40.0F) : 1.0F;
            float pulse = 0.8F + 0.2F * (float) Math.sin(state.ageInTicks * 0.15F);
            int c = (int) (255 * k * pulse);
            collector.order(1).submitModel(getParentModel(), state, poseStack, GLOW, lightCoords, OverlayTexture.NO_OVERLAY, ARGB.color(255, c, c, c), null, state.outlineColor);
        }
    }

    /** Whatever the bramblefox stole, carried in its mouth. */
    public static class HeldInMouth extends RenderLayer<CreatureRenderState, CreatureModel> {
        public HeldInMouth(RenderLayerParent<CreatureRenderState, CreatureModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, CreatureRenderState state, float yRot, float xRot) {
            if (state.heldItem.isEmpty()) return;
            ModelPart head = getParentModel().root().getChild("head");
            poseStack.pushPose();
            head.translateAndRotate(poseStack);
            poseStack.translate(0.0F, 0.05F, -0.36F);
            poseStack.rotateDegrees(Axis.XP, 90.0F);
            poseStack.scale(0.6F, 0.6F, 0.6F);
            state.heldItem.submit(poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            poseStack.popPose();
        }
    }
}
