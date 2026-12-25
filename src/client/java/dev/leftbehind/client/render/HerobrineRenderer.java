package dev.leftbehind.client.render;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import dev.dread.client.api.DreadAnimations;
import dev.dread.client.api.DreadLook;
import dev.leftbehind.client.talk.SpeechBubble;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.entity.Herobrine;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The original Herobrine: Steve's own skin, with nothing behind the eyes.
 * He wears whatever the game's Steve skin is, so a resource pack that changes Steve changes him too.
 * A second, tiny model covers the two eyes with plain white at full brightness, then again with the
 * game's glowing-eyes effect (like an enderman's), so they stay white by day and glow at night under any shader pack.
 *
 * Dread moves him (keyframe clips: a still, tilted stare with twitches; a bent-forward stalk when hunting; a
 * neck-snapping vanish) and can turn him into his shadow form: the body sinks to black, smeared echoes jitter
 * around his outline, ash peels off him, and the eyes keep burning. Over the stare's blinding white he is drawn
 * pure black, so only his shape and his eyes are left.
 */
public class HerobrineRenderer extends HumanoidMobRenderer<Herobrine, PersonRenderState, PersonModel> {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/herobrine_eyes.png");
    private static final RenderType BLANK = RenderTypes.entityCutout(WHITE);
    private static final RenderType GLOW = RenderTypes.eyes(WHITE);
    private static final RenderType ECHO = RenderTypes.entityTranslucent(SKIN);

    public HerobrineRenderer(EntityRendererProvider.Context context) {
        super(context, new PersonModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new Corruption(this));
        this.addLayer(new GlowingEyes(this, new PersonModel(context.bakeLayer(ModModels.HEROBRINE_EYES))));
    }

    @Override
    public PersonRenderState createRenderState() {
        return new PersonRenderState();
    }

    @Override
    public Identifier getTextureLocation(PersonRenderState state) {
        return SKIN;
    }

    @Override
    public void extractRenderState(Herobrine entity, PersonRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.masked = entity.isMasked();
        SpeechBubble.extract(entity, state, partialTicks);
        int id = entity.getId();
        state.dreadId = id;
        boolean moving = state.walkAnimationSpeed > 0.08F;
        state.dreadBase = entity.isHunting() ? (moving ? "stalk" : "stare") : (moving ? "walk" : "stare");
        // In the last fight he's a player: his arms belong to what he's holding, not to the clips.
        state.kneeling = entity.hasPose(Pose.SITTING);
        if (state.kneeling || entity.getOffhandItem().is(Items.SHIELD)) state.dreadBase = null;
        state.dreadShadow = DreadLook.shadow(id);
        state.dreadSilhouette = DreadLook.silhouette();
        state.dreadCorruption = DreadLook.corruption(id);
        state.dreadPresent = 1.0F;
        if ("vanish".equals(DreadAnimations.shot(id))) {
            float k = DreadAnimations.shotSeconds(id, state.ageInTicks) / 0.9F;
            state.dreadPresent = Mth.clamp(1.0F - k * k, 0.0F, 1.0F);
            state.dreadCorruption = Math.max(state.dreadCorruption, k);
        }
    }

    /** Sword, shield and bow the way a player holds them. */
    @Override
    protected HumanoidModel.ArmPose getArmPose(Herobrine entity, HumanoidArm arm) {
        InteractionHand hand = arm == entity.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack held = entity.getItemInHand(hand);
        if (held.isEmpty()) return HumanoidModel.ArmPose.EMPTY;
        if (entity.isUsingItem() && entity.getUsedItemHand() == hand) {
            if (held.is(Items.SHIELD)) return HumanoidModel.ArmPose.BLOCK;
            if (held.is(Items.BOW)) return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        return HumanoidModel.ArmPose.ITEM;
    }

    @Override
    protected int getModelTint(PersonRenderState state) {
        if (state.dreadSilhouette) return 0xFF000000;
        // The shadow form: the skin sinks almost to black, keeping just enough of its shape to read.
        int shade = Mth.floor(Mth.lerp(state.dreadShadow, 255.0F, 14.0F));
        int alpha = Mth.floor(255.0F * state.dreadPresent);
        return ARGB.color(alpha, shade, shade, Mth.floor(shade * 1.04F) > 255 ? 255 : Mth.floor(shade * 1.04F));
    }

    @Override
    protected RenderType getRenderType(PersonRenderState state, boolean isBodyVisible, boolean forceTransparent, boolean appearGlowing) {
        if (state.dreadPresent < 1.0F && isBodyVisible) return RenderTypes.entityTranslucent(SKIN);
        return super.getRenderType(state, isBodyVisible, forceTransparent, appearGlowing);
    }

    @Override
    protected void submitNameDisplay(PersonRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submitNameDisplay(state, poseStack, collector, camera);
        SpeechBubble.submit(state, poseStack, collector, camera);
    }

    /**
     * Echoes of his body, a little larger and a little off, re-placed several times a second: in the shadow form
     * his outline smears and crawls like a bad signal instead of sitting still.
     */
    static class Corruption extends RenderLayer<PersonRenderState, PersonModel> {
        Corruption(RenderLayerParent<PersonRenderState, PersonModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, PersonRenderState state, float yRot, float xRot) {
            float c = state.dreadCorruption;
            if (c < 0.05F) return;
            int step = (int) (state.ageInTicks / 2.5F);
            for (int i = 0; i < 3; i++) {
                float hx = hash(step, i, 1), hy = hash(step, i, 2), hz = hash(step, i, 3);
                float reach = 0.035F + 0.09F * c;
                poseStack.pushPose();
                poseStack.translate(hx * reach, hy * reach * 0.6F, hz * reach);
                float grow = 1.02F + 0.05F * c * (i + 1) / 3.0F;
                poseStack.translate(0.0F, 0.75F, 0.0F);
                poseStack.scale(grow, grow, grow);
                poseStack.translate(0.0F, -0.75F, 0.0F);
                int alpha = Mth.floor(255.0F * Mth.clamp(c * (0.32F - i * 0.08F), 0.0F, 1.0F) * state.dreadPresent);
                int tint = ARGB.color(alpha, 6, 4, 8);
                collector.order(1).submitModel(this.getParentModel(), state, poseStack, ECHO, LightCoordsUtil.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, tint, null, 0);
                poseStack.popPose();
            }
        }

        private static float hash(int step, int i, int axis) {
            int h = step * 73856093 ^ i * 19349663 ^ axis * 83492791;
            h = (h ^ (h >>> 13)) * 1274126177;
            return ((h >>> 8) & 0xFFFF) / 32767.5F - 1.0F;
        }
    }

    static class GlowingEyes extends RenderLayer<PersonRenderState, PersonModel> {
        private final PersonModel eyes;

        GlowingEyes(RenderLayerParent<PersonRenderState, PersonModel> parent, PersonModel eyes) {
            super(parent);
            this.eyes = eyes;
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, PersonRenderState state, float yRot, float xRot) {
            if (state.masked || state.dreadPresent <= 0.02F) return;
            collector.order(2).submitModel(this.eyes, state, poseStack, BLANK, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, state.outlineColor);
            collector.order(3).submitModel(this.eyes, state, poseStack, GLOW, lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        }
    }
}
