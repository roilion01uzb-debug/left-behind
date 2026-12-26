package dev.leftbehind.client.render;

import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import dev.leftbehind.client.talk.SpeechBubble;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.leftbehind.entity.OriginalSteve;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;

/** Original Steve wears the classic Steve skin. That's the point. */
public class OriginalSteveRenderer extends HumanoidMobRenderer<OriginalSteve, PersonRenderState, PersonModel> {
    private static final Identifier STEVE = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");

    public OriginalSteveRenderer(EntityRendererProvider.Context context) {
        super(context, new SteveModel(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        // The armour he makes, worn the way you wear yours.
        this.addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                net.minecraft.client.renderer.entity.ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), SteveModel::new),
                context.getEquipmentRenderer()));
        // His face, alive: drawn over the skin's own.
        this.addLayer(new dev.leftbehind.client.face.FaceLayer(this));
    }

    @Override
    public PersonRenderState createRenderState() {
        return new SteveRenderState();
    }

    @Override
    public void extractRenderState(OriginalSteve entity, PersonRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.pose = entity.getState();
        if (state instanceof SteveRenderState s) face(entity, s, partialTicks);
        SpeechBubble.extract(entity, state, partialTicks);
        // Sitting on the ground, his words come from lower down too.
        if ((state.pose == OriginalSteve.STATE_SIT || state.pose == OriginalSteve.STATE_COWER || state.pose == OriginalSteve.STATE_HURT) && state.speechAttachment != null) {
            state.speechAttachment = state.speechAttachment.add(0.0, -0.6, 0.0);
        }
        if (state.pose == OriginalSteve.STATE_COWER || state.pose == OriginalSteve.STATE_STARE || state.pose == OriginalSteve.STATE_SIT
                || state.pose == OriginalSteve.STATE_HURT) {
            state.walkAnimationSpeed = 0.0F;
        }
    }

    /** His face and body language for this frame. */
    private static void face(OriginalSteve entity, SteveRenderState s, float partial) {
        int age = dev.leftbehind.client.face.FaceClient.age();
        dev.leftbehind.client.face.SteveFace face = dev.leftbehind.client.face.FaceClient.face(entity.getId());
        boolean hurt = entity.hurtTime > 0 && entity.isAlive();
        s.sinceHurt = hurt ? 10 - entity.hurtTime + partial : 1000.0F;
        s.emotion = face.emotion(age);
        s.emotionStrength = face.strength(age);
        s.gesture = face.gesture(age);
        s.gestureTime = face.gestureTime(age, partial);
        s.beat = dev.leftbehind.client.beatbox.Beats.beat(entity.getId(), partial);
        s.talking = dev.leftbehind.client.face.LipSync.level(entity.getId(), partial);
        float headYaw = net.minecraft.util.Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot);
        dev.leftbehind.client.face.FaceFrame frame = face.frame(entity, age, partial, headYaw, entity.getViewXRot(partial),
                entity.isSleeping() || !entity.isAlive(), hurt);
        s.faceTexture = dev.leftbehind.client.face.FaceClient.texture(entity.getId(), frame);
        if (dev.leftbehind.client.face.BodyLanguage.crouchedBack(s)) s.isCrouching = true;
    }

    @Override
    public Identifier getTextureLocation(PersonRenderState state) {
        return STEVE;
    }

    @Override
    protected boolean isShaking(PersonRenderState state) {
        return super.isShaking(state) || state.pose == OriginalSteve.STATE_COWER;
    }

    @Override
    protected void scale(PersonRenderState state, PoseStack poseStack) {
        super.scale(state, poseStack);
        // Sitting: the whole body drops so his legs rest on the ground.
        if (state.pose == OriginalSteve.STATE_COWER || state.pose == OriginalSteve.STATE_HURT) {
            poseStack.translate(0.0F, 0.55F, 0.0F);
        } else if (state.pose == OriginalSteve.STATE_SIT) {
            poseStack.translate(0.0F, 0.62F, 0.0F);
        }
    }

    @Override
    protected void submitNameDisplay(PersonRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submitNameDisplay(state, poseStack, collector, camera);
        SpeechBubble.submit(state, poseStack, collector, camera);
    }
}
