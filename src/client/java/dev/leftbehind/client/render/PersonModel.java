package dev.leftbehind.client.render;

import dev.dread.client.api.DreadAnimations;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/**
 * The player's shape (head, body, arms, legs and their outer layers) for characters that are not players.
 * When the renderer names a Dread loop in the state, Dread's keyframe clips play on top of the normal walk.
 */
public class PersonModel extends HumanoidModel<PersonRenderState> {
    public PersonModel(ModelPart root) {
        super(root, RenderTypes::entityTranslucent);
    }

    @Override
    public void setupAnim(PersonRenderState state) {
        super.setupAnim(state);
        if (state.dreadBase == null) return;
        this.rightArm.xRot *= state.dreadArms;
        this.leftArm.xRot *= state.dreadArms;
        this.rightArm.zRot *= state.dreadArms;
        this.leftArm.zRot *= state.dreadArms;
        DreadAnimations.apply(this, state.dreadId, state.ageInTicks, state.dreadBase);
    }
}
