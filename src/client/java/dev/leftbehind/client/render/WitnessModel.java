package dev.leftbehind.client.render;

import dev.leftbehind.entity.dream.Witness;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * The witnesses: Rana's frog eyes, Black Steve's hair, Beast Boy's tuft, the Cartographer's nose and hat, each shown
 * only on its owner. They walk like anyone; it's what he does with them that looks wrong.
 */
public class WitnessModel extends PersonModel {
    private final ModelPart frogEyeRight;
    private final ModelPart frogEyeLeft;
    private final ModelPart hairPuff;
    private final ModelPart hairTuft;
    private final ModelPart nose;
    private final ModelPart hatBrim;

    public WitnessModel(ModelPart root) {
        super(root);
        this.frogEyeRight = this.head.getChild("frog_eye_right");
        this.frogEyeLeft = this.head.getChild("frog_eye_left");
        this.hairPuff = this.head.getChild("hair_puff");
        this.hairTuft = this.head.getChild("hair_tuft");
        this.nose = this.head.getChild("nose");
        this.hatBrim = this.head.getChild("hat_brim");
    }

    @Override
    public void setupAnim(PersonRenderState state) {
        super.setupAnim(state);
        this.frogEyeRight.visible = state.variant == 0;
        this.frogEyeLeft.visible = state.variant == 0;
        this.hairPuff.visible = state.variant == 1;
        this.hairTuft.visible = state.variant == 2;
        this.nose.visible = state.variant == 3;
        this.hatBrim.visible = state.variant == 3;
        float age = state.ageInTicks;
        float t = state.actionAge;
        switch (state.witnessState) {
            case Witness.TURNING -> {
                // Something taking hold: the head goes over to one side, slowly, and the arms stop belonging to them.
                float k = Math.min(1f, state.eyes * 1.2f);
                this.head.zRot = 0.45F * k + Mth.sin(age * 3.7F) * 0.04F * k;
                this.head.xRot = -0.15F * k;
                this.rightArm.xRot = 0.0F;
                this.leftArm.xRot = 0.0F;
                this.rightArm.zRot = 0.08F + 0.25F * k;
                this.leftArm.zRot = -0.08F - 0.25F * k;
            }
            case Witness.POSSESSED -> possessed(state, age, t);
            case Witness.FALTERING, Witness.RESTRAINED -> {
                // Down on the ground, folded over. Restrained, the head goes all the way down.
                boolean held = state.witnessState == Witness.RESTRAINED;
                this.body.xRot = 0.35F;
                this.head.xRot = held ? 1.0F : 0.6F + Mth.sin(age * 0.5F) * 0.08F;
                this.head.zRot = held ? 0.0F : Mth.sin(age * 2.3F) * 0.18F;
                this.head.z = -1.0F;
                this.rightArm.xRot = -0.6F;
                this.leftArm.xRot = -0.6F;
                this.rightArm.zRot = 0.2F;
                this.leftArm.zRot = -0.2F;
                float legY = 12.0F * Mth.cos(0.35F);
                float legZ = 12.0F * Mth.sin(0.35F);
                this.rightLeg.y = legY;
                this.leftLeg.y = legY;
                this.rightLeg.z = legZ;
                this.leftLeg.z = legZ;
                this.rightLeg.xRot = -1.4F;
                this.leftLeg.xRot = -1.4F;
                this.rightLeg.yRot = 0.3F;
                this.leftLeg.yRot = -0.3F;
            }
            default -> { }
        }
        if (state.phantom) {
            // Hallucinations never move. They just stand there and face you.
            this.rightArm.xRot = 0.0F;
            this.leftArm.xRot = 0.0F;
            this.rightLeg.xRot = 0.0F;
            this.leftLeg.xRot = 0.0F;
        }
    }

    private void possessed(PersonRenderState state, float age, float t) {
        // Head cocked, the way he holds Steve's.
        this.head.zRot = 0.32F + Mth.sin(age * 4.9F) * 0.03F;
        switch (state.action) {
            case Witness.ACT_WINDUP -> {
                // Both fists up over the head, shaking with it.
                float lift = Math.min(1f, t / 12f);
                this.rightArm.xRot = -2.9F * lift + Mth.sin(age * 6F) * 0.05F;
                this.leftArm.xRot = -2.9F * lift + Mth.cos(age * 6F) * 0.05F;
                this.rightArm.zRot = 0.25F;
                this.leftArm.zRot = -0.25F;
                this.body.xRot = -0.1F * lift;
            }
            case Witness.ACT_SMASH -> {
                this.rightArm.xRot = -0.4F;
                this.leftArm.xRot = -0.4F;
                this.body.xRot = 0.45F;
                this.head.xRot = 0.5F;
            }
            case Witness.ACT_PUSH -> {
                this.rightArm.xRot = -1.55F;
                this.leftArm.xRot = -1.55F;
                this.rightArm.yRot = -0.15F;
                this.leftArm.yRot = 0.15F;
            }
            case Witness.ACT_DRAW -> {
                // Up at the wall, redrawing.
                this.rightArm.xRot = -2.2F + Mth.sin(age * 1.9F) * 0.25F;
                this.rightArm.yRot = Mth.cos(age * 1.3F) * 0.3F;
                this.head.xRot = -0.35F;
                this.head.zRot = 0.1F;
            }
            case Witness.ACT_SEEN -> {
                // Caught in your eyes: arms up over the face, frozen.
                this.rightArm.xRot = -2.1F;
                this.leftArm.xRot = -2.1F;
                this.rightArm.yRot = -0.55F;
                this.leftArm.yRot = 0.55F;
                this.head.xRot = 0.25F;
                this.head.zRot = 0.0F;
                this.rightLeg.xRot = 0.0F;
                this.leftLeg.xRot = 0.0F;
            }
            default -> {
                // Arms that hang a little too long.
                this.rightArm.zRot = 0.06F;
                this.leftArm.zRot = -0.06F;
            }
        }
    }
}
