package dev.leftbehind.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.talk.SpeechBubble;
import dev.leftbehind.entity.dream.Witness;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/**
 * The witnesses, solid and lit like anyone. While he has them, their eyes go white from the inside, the way his are:
 * plain white by day, glowing at night.
 */
public class WitnessRenderer extends HumanoidMobRenderer<Witness, PersonRenderState, PersonModel> {
    private static final Identifier[] SKINS = {
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/rana.png"),
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/black_steve.png"),
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/beast_boy.png"),
            Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/cartographer.png"),
    };
    /** Only the eye pixels of the 64 by 80 layout are white; everything else is clear. */
    private static final Identifier EYES = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/witness_eyes.png");

    public WitnessRenderer(EntityRendererProvider.Context context) {
        super(context, new WitnessModel(context.bakeLayer(ModModels.WITNESS)), 0.5F);
        this.addLayer(new Eyes(this));
    }

    @Override
    public PersonRenderState createRenderState() {
        return new PersonRenderState();
    }

    @Override
    public void extractRenderState(Witness entity, PersonRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.variant = entity.who().ordinal();
        state.witnessState = entity.witnessState();
        state.action = entity.action();
        state.actionAge = entity.actionTicks() + partialTicks;
        state.eyes = Mth.clamp(entity.eyes() / 20.0F, 0.0F, 1.0F);
        state.phantom = entity.isPhantom();
        int s = state.witnessState;
        if (s == Witness.FALTERING || s == Witness.RESTRAINED || state.action == Witness.ACT_SEEN || state.phantom) {
            state.walkAnimationSpeed = 0.0F;
        }
        if (!state.phantom) SpeechBubble.extract(entity, state, partialTicks);
    }

    @Override
    public Identifier getTextureLocation(PersonRenderState state) {
        return SKINS[Math.floorMod(state.variant, SKINS.length)];
    }

    @Override
    protected boolean isShaking(PersonRenderState state) {
        return super.isShaking(state) || state.witnessState == Witness.TURNING || state.witnessState == Witness.FALTERING;
    }

    @Override
    protected int getModelTint(PersonRenderState state) {
        if (!state.phantom) return super.getModelTint(state);
        return ARGB.white(0.88F + Mth.sin(state.ageInTicks * 0.9F) * 0.06F);
    }

    @Override
    protected void scale(PersonRenderState state, PoseStack poseStack) {
        super.scale(state, poseStack);
        if (state.witnessState == Witness.FALTERING || state.witnessState == Witness.RESTRAINED) poseStack.translate(0.0F, 0.55F, 0.0F);
    }

    @Override
    protected void submitNameDisplay(PersonRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submitNameDisplay(state, poseStack, collector, camera);
        SpeechBubble.submit(state, poseStack, collector, camera);
    }

    /** His eyes in their face. */
    static class Eyes extends RenderLayer<PersonRenderState, PersonModel> {
        private static final RenderType BLANK = RenderTypes.entityTranslucent(EYES);
        private static final RenderType GLOW = RenderTypes.eyes(EYES);

        Eyes(RenderLayerParent<PersonRenderState, PersonModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, PersonRenderState state, float yRot, float xRot) {
            if (state.eyes <= 0.02F) return;
            int blank = ARGB.white(state.eyes);
            int glow = ARGB.colorFromFloat(1.0F, state.eyes, state.eyes, state.eyes);
            // The whole body again, with a texture that is clear everywhere but the eyes: they move exactly with the head.
            collector.order(1).submitModel(this.getParentModel(), state, poseStack, BLANK, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, blank, null, state.outlineColor);
            collector.order(2).submitModel(this.getParentModel(), state, poseStack, GLOW, lightCoords, OverlayTexture.NO_OVERLAY, glow, null, state.outlineColor);
        }
    }
}
