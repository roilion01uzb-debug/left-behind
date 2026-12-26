package dev.leftbehind.client.face;

import dev.leftbehind.client.render.SteveRenderState;
import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Gesture;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * Steve's body, on top of the walk the game gives him: how he stands when he feels something, the small movements of
 * someone alive (breathing, shifting his weight, his head moving a little while he talks) and the gestures.
 * Everything here comes from the frame's state alone, so the armour he wears moves exactly with him.
 */
public final class BodyLanguage {
    private BodyLanguage() {}

    public static void apply(HumanoidModel<?> m, SteveRenderState s) {
        float age = s.ageInTicks;
        boolean walking = s.walkAnimationSpeed > 0.15F;
        float still = walking ? 0.0F : 1.0F - Mth.clamp(s.walkAnimationSpeed / 0.15F, 0.0F, 1.0F);

        // Alive: he breathes, and his weight moves now and then.
        float breath = Mth.sin(age * 0.075F);
        m.body.xRot += breath * 0.012F * still;
        m.head.xRot += breath * 0.02F * still;
        m.rightArm.zRot += (0.03F + breath * 0.02F) * still;
        m.leftArm.zRot -= (0.03F + breath * 0.02F) * still;
        float shift = Mth.sin(age * 0.021F) * Mth.sin(age * 0.0137F);
        m.body.zRot += shift * 0.03F * still;
        m.head.zRot += shift * 0.035F * still;

        // Talking: the head goes with the words, the hands a little.
        if (s.talking > 0.0F && s.beat < 0.0F) {
            float t = s.talking;
            m.head.xRot += (t * 0.07F - 0.02F) + Mth.sin(age * 0.55F) * 0.025F * t;
            m.head.zRot += Mth.sin(age * 0.23F) * 0.03F;
            if (!walking && s.gesture == null) {
                m.rightArm.xRot += -0.18F * t + Mth.sin(age * 0.37F) * 0.06F * t;
                m.leftArm.xRot += -0.08F * t;
            }
        }

        if (s.beat >= 0.0F) {
            // Beatboxing: his head comes down on every beat, his shoulders go along, and one hand is at his mouth.
            float down = (1.0F - s.beat) * (1.0F - s.beat);
            m.head.xRot += down * 0.24F - 0.04F;
            m.head.zRot += Mth.sin(age * 0.11F) * 0.06F;
            m.body.zRot += Mth.sin(age * 0.11F) * 0.02F * still;
            if (still > 0.5F && s.gesture == null) {
                m.rightArm.xRot = m.head.xRot - 1.95F + down * 0.08F;
                m.rightArm.yRot = m.head.yRot * 0.6F - 0.62F;
                m.rightArm.zRot = 0.0F;
                m.leftArm.xRot -= down * 0.12F;
            }
        }
        posture(m, s, still);
        flinch(m, s);
        if (s.gesture != null) gesture(m, s, s.gesture, s.gestureTime, walking);
    }

    /** How he stands with a feeling in him. */
    private static void posture(HumanoidModel<?> m, SteveRenderState s, float still) {
        float k = s.emotionStrength;
        float age = s.ageInTicks;
        switch (s.emotion) {
            case SAD -> {
                m.head.xRot += 0.32F * k;
                m.body.xRot += 0.06F * k;
                m.rightArm.zRot -= 0.04F * k;
                m.leftArm.zRot += 0.04F * k;
                m.rightArm.xRot += 0.05F * k;
                m.leftArm.xRot += 0.05F * k;
            }
            case TIRED -> {
                m.head.xRot += 0.16F * k + Mth.sin(age * 0.04F) * 0.03F;
                m.body.xRot += 0.04F * k;
            }
            case AFRAID, WORRIED -> {
                // Smaller: shoulders up, arms in, head down a little, looking around.
                m.head.xRot += 0.12F * k;
                m.head.yRot += Mth.sin(age * 0.19F) * Mth.sin(age * 0.07F) * 0.25F * k;
                m.rightArm.zRot -= 0.06F * k;
                m.leftArm.zRot += 0.06F * k;
                m.rightArm.xRot -= 0.25F * k * still;
                m.leftArm.xRot -= 0.25F * k * still;
                m.body.xRot += 0.08F * k;
            }
            case ANGRY -> {
                // Chin down, eyes up at you, arms a little out from his sides.
                m.head.xRot += 0.14F * k;
                m.body.xRot += 0.05F * k;
                m.rightArm.zRot += 0.1F * k;
                m.leftArm.zRot -= 0.1F * k;
            }
            case CURIOUS -> m.head.zRot += 0.2F * k;
            case THINKING -> {
                m.head.zRot -= 0.12F * k;
                m.head.xRot -= 0.1F * k;
            }
            case SMUG, DEADPAN -> m.head.zRot += 0.08F * k;
            case HAPPY, AMUSED -> {
                m.head.xRot -= 0.05F * k;
                m.body.xRot -= 0.02F * k;
            }
            case SURPRISED -> {
                m.head.xRot -= 0.12F * k;
                m.body.xRot -= 0.05F * k;
            }
            case PAIN -> {
                m.body.xRot += 0.1F * k;
                m.head.xRot += 0.2F * k;
                m.leftArm.xRot -= 0.4F * k * still;
                m.leftArm.yRot += 0.5F * k * still;
            }
            default -> { }
        }
    }

    /** Hit: a jolt back that settles in half a second. */
    private static void flinch(HumanoidModel<?> m, SteveRenderState s) {
        float t = s.sinceHurt;
        if (t > 10.0F) return;
        float w = (float) Math.exp(-t * 0.35F) * Mth.clamp(t * 2.0F, 0.0F, 1.0F);
        m.body.xRot -= 0.18F * w;
        m.head.xRot -= 0.28F * w;
        m.rightArm.xRot -= 0.5F * w;
        m.leftArm.xRot -= 0.5F * w;
        m.rightArm.zRot += 0.2F * w;
        m.leftArm.zRot -= 0.2F * w;
    }

    // ---- gestures ---------------------------------------------------------------------

    private static void gesture(HumanoidModel<?> m, SteveRenderState s, Gesture g, float time, boolean walking) {
        float len = g.ticks;
        float t = Mth.clamp(time / len, 0.0F, 1.0F);
        // In and out over a few ticks, so nothing snaps.
        float in = Mth.clamp(time / 5.0F, 0.0F, 1.0F), out = Mth.clamp((len - time) / 6.0F, 0.0F, 1.0F);
        float w = smooth(Math.min(in, out));
        float age = s.ageInTicks;
        // While walking, only the arms that aren't swinging can do it fully.
        float arms = walking ? 0.8F : 1.0F;
        switch (g) {
            case WAVE -> {
                to(m.rightArm, -2.75F, -0.15F, -0.3F + Mth.sin(time * 0.75F) * 0.38F, w * arms);
                m.head.zRot += 0.08F * w;
            }
            case NOD -> m.head.xRot += 0.34F * Mth.sin(t * Mth.PI) * w;
            case NOD_TWICE -> m.head.xRot += 0.22F * Math.abs(Mth.sin(t * Mth.TWO_PI)) * w;
            case SHAKE_HEAD -> m.head.yRot += 0.42F * Mth.sin(t * Mth.TWO_PI * 2.0F) * (1.0F - t * 0.6F) * w;
            case SHRUG -> {
                float up = Mth.sin(Mth.clamp(t * 1.6F, 0.0F, 1.0F) * Mth.PI) * w + 0.0F;
                to(m.rightArm, -0.55F, 0.35F, 0.45F, w * arms);
                to(m.leftArm, -0.55F, -0.35F, -0.45F, w * arms);
                m.rightArm.y -= 1.3F * up;
                m.leftArm.y -= 1.3F * up;
                m.head.zRot += 0.16F * w;
                m.head.xRot -= 0.05F * w;
            }
            case POINT -> to(m.rightArm, -Mth.HALF_PI + m.head.xRot, m.head.yRot, 0.0F, w);
            case BECKON -> {
                to(m.rightArm, -1.35F + 0.4F * Mth.sin(time * 0.6F), -0.15F, 0.0F, w * arms);
                m.head.xRot -= 0.06F * w;
            }
            case LAUGH -> {
                float shake = Mth.sin(age * 2.4F);
                m.head.xRot += (-0.32F + 0.07F * shake) * w;
                m.body.xRot += (-0.08F + 0.03F * shake) * w;
                to(m.leftArm, -0.7F, 0.65F, 0.0F, w * 0.8F * arms);
                m.rightArm.zRot += 0.12F * w;
            }
            case CHUCKLE -> {
                m.head.xRot += (0.12F + 0.05F * Mth.sin(age * 2.6F)) * w;
                m.body.xRot += 0.02F * Mth.sin(age * 2.6F) * w;
            }
            case FACEPALM -> {
                float hand = smooth(Mth.clamp(time / 9.0F, 0.0F, 1.0F)) * out;
                to(m.rightArm, -2.15F, -0.62F, 0.05F, hand * arms);
                m.head.xRot += 0.38F * hand;
                m.head.yRot += 0.12F * Mth.sin(time * 0.5F) * hand;
            }
            case THINK -> {
                to(m.rightArm, -1.95F, -0.65F, 0.0F, w * arms);
                to(m.leftArm, -0.95F, 0.75F, 0.0F, w * arms);
                m.head.zRot += 0.13F * w;
                m.head.xRot -= 0.12F * w;
                m.head.yRot += 0.1F * Mth.sin(time * 0.06F) * w;
            }
            case SCRATCH_HEAD -> {
                to(m.rightArm, -2.75F, -0.35F, -0.25F + Mth.sin(time * 1.6F) * 0.08F, w * arms);
                m.head.zRot -= 0.12F * w;
                m.head.xRot += 0.15F * w;
            }
            case CROSS_ARMS -> {
                to(m.rightArm, -0.95F, -0.78F, 0.0F, w * arms);
                to(m.leftArm, -0.95F, 0.78F, 0.0F, w * arms);
                m.head.xRot += 0.08F * w;
                m.body.xRot -= 0.03F * w;
            }
            case HANDS_ON_HIPS -> {
                to(m.rightArm, -0.25F, -0.55F, 0.55F, w * arms);
                to(m.leftArm, -0.25F, 0.55F, -0.55F, w * arms);
                m.body.xRot -= 0.04F * w;
            }
            case CHEER -> {
                float bounce = Math.abs(Mth.sin(time * 0.45F));
                to(m.rightArm, -2.85F, 0.0F, 0.32F, w * arms);
                to(m.leftArm, -2.85F, 0.0F, -0.32F, w * arms);
                m.head.xRot -= 0.25F * w;
                m.body.y -= 0.6F * bounce * w;
                m.head.y -= 0.6F * bounce * w;
            }
            case FLINCH -> {
                float jolt = (float) Math.exp(-time * 0.25F) * Mth.clamp(time * 1.5F, 0.0F, 1.0F);
                to(m.rightArm, -1.35F, -0.35F, 0.0F, jolt);
                to(m.leftArm, -1.35F, 0.35F, 0.0F, jolt);
                m.body.xRot -= 0.15F * jolt;
                m.head.xRot += 0.2F * jolt;
            }
            case SIGH -> {
                float rise = Mth.sin(Mth.clamp(t * 1.8F, 0.0F, 1.0F) * Mth.PI);
                float drop = smooth(Mth.clamp((t - 0.45F) * 3.0F, 0.0F, 1.0F)) * out;
                m.rightArm.y -= 0.9F * rise * w;
                m.leftArm.y -= 0.9F * rise * w;
                m.head.xRot += 0.28F * drop - 0.08F * rise * w;
                m.body.xRot += 0.05F * drop;
            }
            case LOOK_AT_HAND -> {
                to(m.rightArm, -0.95F, -0.25F, Mth.sin(time * 0.2F) * 0.25F, w * arms);
                m.head.xRot += 0.55F * w;
                m.head.yRot -= 0.25F * w;
            }
            case LEAN_IN -> {
                m.body.xRot += 0.28F * w;
                m.head.xRot += 0.35F * w;
                m.head.z -= 1.0F * w;
                m.rightArm.xRot += 0.25F * w;
                m.leftArm.xRot += 0.25F * w;
            }
            case CROUCH_BACK -> { }
            case CLAP -> {
                float c = Math.abs(Mth.sin(time * 0.55F));
                to(m.rightArm, -1.25F, -0.25F - 0.25F * c, 0.0F, w * arms);
                to(m.leftArm, -1.25F, 0.25F + 0.25F * c, 0.0F, w * arms);
            }
            case STRETCH -> {
                float up = smooth(Mth.clamp(t * 2.5F, 0.0F, 1.0F)) * out;
                to(m.rightArm, -3.05F, 0.0F, 0.18F, up * arms);
                to(m.leftArm, -3.05F, 0.0F, -0.18F, up * arms);
                m.head.xRot -= 0.35F * up;
                m.body.xRot -= 0.12F * up;
            }
            case GLANCE_BACK -> {
                float turn = Mth.sin(t * Mth.PI);
                m.head.yRot += 1.15F * smooth(Math.min(1.0F, turn * 1.6F));
                m.body.yRot += 0.25F * turn;
            }
            case HANDS_UP -> {
                to(m.rightArm, -2.1F, 0.0F, 0.32F, w * arms);
                to(m.leftArm, -2.1F, 0.0F, -0.32F, w * arms);
                m.body.xRot -= 0.07F * w;
                m.head.xRot -= 0.06F * w;
            }
        }
    }

    /** Moves a part towards a pose, by weight w. */
    private static void to(ModelPart p, float x, float y, float z, float w) {
        p.xRot = Mth.lerp(w, p.xRot, x);
        p.yRot = Mth.lerp(w, p.yRot, y);
        p.zRot = Mth.lerp(w, p.zRot, z);
    }

    private static float smooth(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    /** Whether the crouch-back gesture has him down at this moment. */
    public static boolean crouchedBack(SteveRenderState s) {
        if (s.gesture != Gesture.CROUCH_BACK) return false;
        float t = s.gestureTime;
        return t < 5 || (t >= 10 && t < 15);
    }

    /** Used by the emotion check in the test: an emotion that changes how he stands. */
    public static boolean changesPosture(Emotion e) {
        return e != Emotion.NEUTRAL && e != Emotion.BLANK && e != Emotion.POSSESSED && e != Emotion.DISGUSTED;
    }
}
