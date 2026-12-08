package dev.leftbehind.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.leftbehind.LeftBehind;
import dev.leftbehind.client.talk.SpeechBubble;
import dev.leftbehind.entity.Alex;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

/** Alex, who walked up from the hill one morning. Nobody's memory: just someone, lit like anyone. */
public class AlexRenderer extends HumanoidMobRenderer<Alex, PersonRenderState, PersonModel> {
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "textures/entity/alex.png");

    public AlexRenderer(EntityRendererProvider.Context context) {
        super(context, new PersonModel(context.bakeLayer(ModModels.ALEX)), 0.5F);
    }

    @Override
    public PersonRenderState createRenderState() {
        return new PersonRenderState();
    }

    @Override
    public void extractRenderState(Alex entity, PersonRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        SpeechBubble.extract(entity, state, partialTicks);
    }

    @Override
    public Identifier getTextureLocation(PersonRenderState state) {
        return SKIN;
    }

    @Override
    protected void submitNameDisplay(PersonRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submitNameDisplay(state, poseStack, collector, camera);
        SpeechBubble.submit(state, poseStack, collector, camera);
    }
}
