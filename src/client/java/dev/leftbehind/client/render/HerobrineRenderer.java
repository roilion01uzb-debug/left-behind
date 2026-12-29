package dev.leftbehind.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.dread.api.Dread;
import dev.dread.api.Form;
import dev.dread.client.api.DreadBody;
import dev.dread.client.api.DreadEyes;
import dev.dread.client.api.DreadLook;
import dev.dread.client.api.DreadSkin;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.talk.SpeechBubble;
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
import net.minecraft.client.renderer.state.level.CameraRenderState;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The original Herobrine: Steve's own skin, with nothing behind the eyes.
 * He wears whatever the game's Steve skin is, so a resource pack that changes Steve changes him too.
 * A second, tiny model covers the two eyes with plain white at full brightness, then again with the
 * game's glowing-eyes effect (like an enderman's), so they stay white by day and glow at night under any shader pack.
 *
 * <p>While he is shut in his box, what walks around is only a ghost of him: pale, see-through, nothing at all below the
 * knees, hanging a little above the ground and drifting, with echoes of where he was a moment ago. Once he is out he is
 * as solid as you are and moves like a person who has all the time in the world, and Dread puts the command block beside
 * him. Either way he doesn't blink out like a light: his skin lets go of him piece by piece, and his eyes go last.
 */
public class HerobrineRenderer extends HumanoidMobRenderer<Herobrine, PersonRenderState, PersonModel> {
    private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/herobrine_eyes.png");
    private static final RenderType BLANK = RenderTypes.entityCutout(WHITE);
    private static final RenderType GLOW = RenderTypes.eyes(WHITE);
    private static final RenderType PIECES = RenderTypes.entityTranslucent(SKIN);
    private static final RenderType THIN = RenderTypes.entityTranslucentCull(SKIN);

    public HerobrineRenderer(EntityRendererProvider.Context context) {
        super(context, new PersonModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new Body(this));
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
        int id = entity.getId();
        state.masked = entity.isMasked();
        state.dreadId = id;
        state.dreadForm = entity.form();
        state.dreadCopy = DreadLook.copying();
        state.dreadSilhouette = DreadLook.silhouette();
        state.dreadShadow = DreadLook.shadow(id);
        state.dreadUnravel = DreadLook.unravel(id, state.ageInTicks);
        // Bigger than he is, when he has told the game so.
        state.scale *= DreadLook.size(id, partialTicks);
        if (state.dreadCopy) state.speech = null;
        else SpeechBubble.extract(entity, state, partialTicks);
        // Wearing Steve's face he passes for Steve, command block and all left out.
        if (!state.dreadCopy) DreadLook.form(id, state.masked ? Form.MORTAL : state.dreadForm);
        boolean moving = state.walkAnimationSpeed > 0.08F;
        if (state.masked) {
            state.dreadBase = moving ? Dread.WALK : Dread.IDLE;
            state.dreadArms = 1.0F;
        } else if (state.dreadForm == Form.GHOST) {
            state.dreadBase = Dread.DRIFT;
            state.dreadArms = 0.0F;
            state.walkAnimationSpeed = 0.0F;
            state.dreadLift = 0.16F + 0.05F * Mth.sin(state.ageInTicks * 0.06F);
            Vec3 now = entity.getPosition(partialTicks);
            state.dreadBehind = DreadLook.behind(id, now, 5);
            state.dreadFurtherBehind = DreadLook.behind(id, now, 10);
            // As much of the sky's light as there is moon in it: by day, in a cave, he'd shine like a lamp.
            state.dreadMoon = Mth.clamp(entity.level().getSkyDarken() + 2, 5, 13);
        } else {
            state.dreadBase = moving ? (entity.isHunting() ? Dread.STALK : Dread.WALK) : Dread.STARE;
            state.dreadLift = 0.0F;
            state.dreadArms = moving ? 0.3F : 0.15F;
            state.walkAnimationSpeed *= 0.8F;
        }
        if (!state.dreadCopy) DreadLook.lift(id, state.dreadLift);
        // In the last fight he's a player: his arms belong to what he's holding, not to the clips.
        state.kneeling = entity.hasPose(Pose.SITTING);
        if (state.kneeling || entity.getOffhandItem().is(Items.SHIELD)) {
            state.dreadBase = null;
            state.dreadArms = 1.0F;
        }
    }

    @Override
    protected AABB getBoundingBoxForCulling(Herobrine entity, float partialTicks) {
        float size = DreadLook.size(entity.getId(), partialTicks);
        AABB box = super.getBoundingBoxForCulling(entity, partialTicks);
        return size <= 1.01F ? box : box.inflate(size, 0, size).expandTowards(0, 2 * size, 0);
    }

    @Override
    protected float getShadowRadius(PersonRenderState state) {
        // A ghost throws no shadow.
        return state.dreadForm == Form.GHOST && !state.masked ? 0.0F : super.getShadowRadius(state) * (1.0F - state.dreadUnravel);
    }

    @Override
    protected void scale(PersonRenderState state, PoseStack poseStack) {
        super.scale(state, poseStack);
        if (state.dreadLift != 0.0F) poseStack.translate(0.0F, -state.dreadLift, 0.0F);
    }

    /** Is he drawn by Dread, in pieces or half there, and not simply as a model? */
    private static boolean apart(PersonRenderState state) {
        return state.dreadUnravel > 0.0F || state.dreadForm == Form.GHOST && !state.masked;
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
        return ARGB.color(255, shade, shade, shade);
    }

    @Override
    protected @Nullable RenderType getRenderType(PersonRenderState state, boolean isBodyVisible, boolean forceTransparent, boolean appearGlowing) {
        return apart(state) ? null : super.getRenderType(state, isBodyVisible, forceTransparent, appearGlowing);
    }

    @Override
    protected void submitNameDisplay(PersonRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submitNameDisplay(state, poseStack, collector, camera);
        SpeechBubble.submit(state, poseStack, collector, camera);
    }

    /** Everything about him that a plain model can't do: the ghost, the pieces, and the smoke-dark echoes of his shadow form. */
    static class Body extends RenderLayer<PersonRenderState, PersonModel> {
        Body(RenderLayerParent<PersonRenderState, PersonModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, PersonRenderState state, float yRot, float xRot) {
            PersonModel model = this.getParentModel();
            float t = state.ageInTicks;
            boolean ghost = state.dreadForm == Form.GHOST && !state.masked;
            float dark = state.dreadShadow;
            if (state.dreadSilhouette) {
                if (ghost) {
                    new DreadBody().color(0, 0, 0, 0.94F).fade(0.75F, 0.05F).waver(0.1F, t).light(LightCoordsUtil.FULL_BRIGHT).submit(model, state, poseStack, collector.order(1), RenderTypes.entityTranslucentCull(SKIN));
                }
                return;
            }
            if (ghost) {
                if (DreadLook.shadows()) return;
                // Cold and pale, lit by a moon that isn't always there. A shader pack would light him warm like a torch and
                // round like a body, so there he isn't lit at all: he is as bright as he is.
                boolean pack = DreadLook.shaderPack();
                RenderType thin = pack ? RenderTypes.eyes(DreadSkin.ghost(SKIN, true)) : RenderTypes.entityTranslucentCull(DreadSkin.ghost(SKIN, true));
                int light = LightCoordsUtil.max(lightCoords, LightCoordsUtil.pack(9, state.dreadMoon));
                float shade = Mth.lerp(dark, 1.0F, 0.06F);
                float breathe = 0.05F * Mth.sin(t * 0.045F);
                float pale = 0.12F * (1.0F - dark);
                float r = 0.60F * shade, g = 0.79F * shade, b = 1.0F * shade;
                if (pack) {
                    float dim = Mth.lerp((state.dreadMoon - 5) / 8.0F, 1.0F, 0.52F);
                    r = 0.54F * shade * dim;
                    g = 0.70F * shade * dim;
                    b = 0.92F * shade * dim;
                }
                float a = Mth.lerp(dark, pack ? 0.7F : 0.6F, 0.88F) + breathe;
                // Light alone can't be seen in front of a bright sky, and then his eyes would hang there by themselves.
                // So he takes some of what is behind him away first, most of all behind his head.
                new DreadBody().color(0.0F, 0.0F, 0.0F, pack ? 0.82F : 0.5F * (1.0F - dark)).fade(1.5F, 0.3F).waver(0.09F, t).unravel(state.dreadUnravel).light(LightCoordsUtil.pack(0, 15))
                        .submit(model, state, poseStack, collector.order(1), THIN);
                Vec3 far = state.dreadFurtherBehind.add(Mth.sin(t * 0.031F) * 0.05, 0.02, Mth.cos(t * 0.027F) * 0.05);
                Vec3 near = state.dreadBehind.add(Mth.sin(t * 0.043F + 2.0F) * 0.035, 0.01, Mth.cos(t * 0.037F + 1.0F) * 0.035);
                echo(model, state, poseStack, collector, thin, light, t, pale, r, g, b, 0.15F, far, 1.05F);
                echo(model, state, poseStack, collector, thin, light, t, pale, r, g, b, 0.24F, near, 1.025F);
                new DreadBody().color(r, g, b, a).pale(pale).even().fade(0.95F, 0.12F).waver(0.09F, t).unravel(state.dreadUnravel).light(light)
                        .submit(model, state, poseStack, collector.order(2), thin);
                return;
            }
            float shade = Mth.lerp(dark, 1.0F, 0.055F);
            if (state.dreadUnravel > 0.0F) {
                new DreadBody().color(shade, shade, shade, 1.0F).unravel(state.dreadUnravel).light(lightCoords).submit(model, state, poseStack, collector.order(1), PIECES);
            }
            if (dark > 0.05F) {
                // His shadow doesn't quite fit him: it leans out of him, slowly, and settles back.
                for (int i = 0; i < 3; i++) {
                    float k = dark * (0.34F - 0.08F * i);
                    Vec3 lean = new Vec3(Mth.sin(t * 0.05F + i * 2.1F) * 0.07, 0.03 + 0.05 * i, Mth.cos(t * 0.043F + i * 1.7F) * 0.07).scale(dark);
                    new DreadBody().color(0.0F, 0.0F, 0.0F, k).fade(0.5F, 0.0F).waver(0.05F, t + i * 40.0F).unravel(state.dreadUnravel).light(LightCoordsUtil.pack(0, 15))
                            .at(lean, 1.03F + 0.035F * i).submit(model, state, poseStack, collector.order(2), PIECES);
                }
            }
        }

        private static void echo(PersonModel model, PersonRenderState state, PoseStack poseStack, SubmitNodeCollector collector, RenderType thin, int light, float t, float pale,
                                 float r, float g, float b, float a, Vec3 at, float grow) {
            // After him, not before: they are a little larger, and what is drawn first hides what is inside it.
            new DreadBody().color(r, g, b, a).pale(pale).even().fade(1.2F, 0.3F).waver(0.14F, t - 9.0F).unravel(state.dreadUnravel).light(light).at(at, grow)
                    .submit(model, state, poseStack, collector.order(3), thin);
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
            if (state.masked || DreadLook.shadows()) return;
            // The eyes are the last of him to go and the first to come.
            float left = Mth.clamp((1.0F - state.dreadUnravel) * 5.0F, 0.0F, 1.0F);
            if (left <= 0.02F) return;
            if (state.dreadForm == Form.GHOST && !state.dreadSilhouette) {
                // Two lamps on a face you can see through belong to nobody. His are as thin as he is.
                DreadEyes.ghost(this.eyes, state, poseStack, collector, state.dreadCopy || state.dreadUnravel > 0.0F ? -1 : state.dreadId, 2.0F, 3.5F, state.ageInTicks, left);
                return;
            }
            // White, and cold. A shader pack's night turns a plain white into lamplight, so there it leaves here colder than it will be.
            boolean pack = DreadLook.shaderPack();
            float r = pack ? 0.62F : 0.94F, g = pack ? 0.80F : 0.98F;
            if (left > 0.5F) collector.order(4).submitModel(this.eyes, state, poseStack, BLANK, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1.0F, r, g, 1.0F), null, state.outlineColor);
            collector.order(5).submitModel(this.eyes, state, poseStack, GLOW, lightCoords, OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1.0F, r * left, g * left, left), null, state.outlineColor);
            if (!state.dreadSilhouette) {
                DreadEyes.submit(this.eyes, state, poseStack, collector.order(5), state.dreadCopy || state.dreadUnravel > 0.0F ? -1 : state.dreadId, 2.0F, 3.5F, left);
            }
        }
    }
}
