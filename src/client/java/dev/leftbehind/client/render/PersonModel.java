package dev.leftbehind.client.render;

import dev.dread.client.api.DreadAnimations;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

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
        if (state.kneeling) {
            kneel(state);
            return;
        }
        if (state.dreadBase == null) return;
        this.rightArm.xRot *= state.dreadArms;
        this.leftArm.xRot *= state.dreadArms;
        this.rightArm.zRot *= state.dreadArms;
        this.leftArm.zRot *= state.dreadArms;
        DreadAnimations.apply(this, state.dreadId, state.ageInTicks, state.dreadBase);
    }

    /** Down on both knees, shins flat behind him, head low, breathing hard. */
    private void kneel(PersonRenderState state) {
        float breath = Mth.sin(state.ageInTicks * 0.16F);
        float down = 9.5F;
        head.y += down + breath * 0.15F;
        body.y += down;
        leftArm.y += down;
        rightArm.y += down;
        leftLeg.y += down;
        rightLeg.y += down;
        leftLeg.xRot = rightLeg.xRot = 1.5F;
        leftLeg.zRot = -0.06F;
        rightLeg.zRot = 0.06F;
        head.xRot = 0.55F + breath * 0.04F;
        head.yRot *= 0.3F;
        leftArm.xRot = -0.25F;
        rightArm.xRot = -0.15F;
        leftArm.zRot = -0.12F;
        rightArm.zRot = 0.12F;
    }
}
