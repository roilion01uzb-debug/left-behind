package dev.leftbehind.client.face;

import dev.leftbehind.client.render.SteveRenderState;
import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Gesture;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Steve's body, on top of the walk the game gives him: how he stands when he feels something, the small movements of
 * someone alive (breathing, shifting his weight, his head moving a little while he talks) and the gestures.
 * Everything here comes from the frame's state alone, so the armour he wears moves exactly with him.
 */
public final class BodyLanguage {
    private static final Emotion[] EMOTIONS = Emotion.values();

    private BodyLanguage() {}

    public static void apply(HumanoidModel<?> m, SteveRenderState s) {
        float age = s.ageInTicks;
        PartPose body = m.body.storePose();
        // 1 standing, 0 walking: what his arms and his weight do is left to the walk.
        float still = 1.0F - Mth.clamp(s.walkAnimationSpeed / 0.15F, 0.0F, 1.0F);

        // Alive: he breathes, and his weight moves now and then.
        float breath = Mth.sin(age * 0.075F);
        m.body.xRot += breath * 0.012F * still;
        m.head.xRot += breath * 0.02F * still;
        m.rightArm.zRot += (0.03F + breath * 0.02F) * still;
        m.leftArm.zRot -= (0.03F + breath * 0.02F) * still;
        float shift = Mth.sin(age * 0.021F) * Mth.sin(age * 0.0137F);
        m.body.zRot += shift * 0.03F * still;
        m.head.zRot += shift * 0.035F * still;

        // Talking: his head goes with what he says, one hand a little.
        float t = s.talking;
        m.head.xRot += t * (0.05F + Mth.sin(age * 0.3F) * 0.035F);
        m.head.zRot += t * Mth.sin(age * 0.17F) * 0.05F;
        m.rightArm.xRot += t * still * (-0.2F + Mth.sin(age * 0.21F) * 0.08F);
        m.leftArm.xRot += t * still * -0.08F;

        float dance = smooth(s.dancing) * still;
        if (dance > 0.0F) dance(m, s.danceBeat, dance);

        for (Emotion e : EMOTIONS) {
            float k = s.feelings[e.ordinal()];
            if (k > 0.01F) posture(m, e, k, age, still);
        }
        flinch(m, s);
        if (s.lastGesture != null) gesture(m, s.lastGesture, s.lastGestureTime, age, still, smooth(s.lastGestureLeft));
        if (s.gesture != null) gesture(m, s.gesture, s.gestureTime, age, still, 1.0F);
        fromTheHips(m, body);
    }

    /**
     * His dance, w of it: he shifts from foot to foot on the beat, a little stiff, like someone who thinks nobody is looking.
     * Eight beats with his fists going in front of him, eight with both arms swinging, and then once with a hand in the air.
     */
    private static void dance(HumanoidModel<?> m, float beat, float w) {
        float side = Mth.sin(beat * Mth.PI), on = 0.5F + 0.5F * Mth.cos(beat * Mth.TWO_PI), up = side * side;
        // Which of the three it is, and how far he has got into the next.
        float part = beat / 8.0F % 3.0F;
        int which = (int) part;
        float next = smooth(Mth.clamp((part - which) * 8.0F - 7.3F, 0.0F, 0.7F) / 0.7F);
        float[] share = new float[3];
        share[which] = 1.0F - next;
        share[(which + 1) % 3] += next;

        m.root().y -= 0.5F * up * w;
        m.rightLeg.xRot -= 0.3F * Math.max(0.0F, side) * w;
        m.leftLeg.xRot -= 0.3F * Math.max(0.0F, -side) * w;
        m.rightLeg.zRot += 0.05F * w;
        m.leftLeg.zRot -= 0.05F * w;
        m.body.zRot += 0.06F * side * w;
        m.body.yRot += 0.14F * side * w;
        m.head.xRot += (0.15F * on - 0.03F) * w;
        m.head.zRot += 0.07F * side * w;

        float fists = share[0] * w, swing = share[1] * w, hand = share[2] * w;
        to(m.rightArm, -1.05F + 0.35F * side, -0.3F, 0.0F, fists);
        to(m.leftArm, -1.05F - 0.35F * side, 0.3F, 0.0F, fists);
        to(m.rightArm, -0.35F, 0.0F, 0.32F + 0.38F * side, swing);
        to(m.leftArm, -0.35F, 0.0F, -0.32F + 0.38F * side, swing);
        handUp(m, hand);
        to(m.rightArm, -2.7F + 0.3F * on, 0.0F, -0.3F + 0.12F * side, hand);
        to(m.leftArm, -0.25F, 0.5F, -0.5F, hand);
    }

    /**
     * The model turns his body around the neck, which swings his hips away from his legs and leaves his arms and head
     * behind. He leans from the hips instead: they stay on his legs, and his shoulders and head go with his back.
     */
    private static void fromTheHips(HumanoidModel<?> m, PartPose was) {
        ModelPart b = m.body;
        float dx = b.xRot - was.xRot(), dy = b.yRot - was.yRot(), dz = b.zRot - was.zRot();
        if (dx == 0.0F && dy == 0.0F && dz == 0.0F) return;
        Quaternionf before = new Quaternionf().rotationZYX(was.zRot(), was.yRot(), was.xRot());
        Quaternionf after = new Quaternionf().rotationZYX(b.zRot, b.yRot, b.xRot);
        Vector3f hips = before.transform(new Vector3f(0.0F, 12.0F, 0.0F)).add(was.x(), was.y(), was.z());
        Quaternionf turn = new Quaternionf(after).mul(before.conjugate());
        // Down a hair, so the edge that lifts off his legs stays covered.
        float sunk = 2.0F * Mth.abs(Mth.sin(dx)) + 3.5F * Mth.abs(Mth.sin(dz));
        for (ModelPart p : new ModelPart[] {m.body, m.head, m.rightArm, m.leftArm}) {
            Vector3f at = turn.transform(new Vector3f(p.x, p.y, p.z).sub(hips)).add(hips);
            p.setPos(at.x, at.y + sunk, at.z);
        }
    }

    /** How he stands with a feeling in him, k of it. */
    private static void posture(HumanoidModel<?> m, Emotion e, float k, float age, float still) {
        switch (e) {
            case SAD -> {
                m.head.xRot += 0.32F * k;
                m.body.xRot += 0.06F * k;
                m.rightArm.zRot -= 0.04F * k;
                m.leftArm.zRot += 0.04F * k;
                m.rightArm.xRot += 0.05F * k;
                m.leftArm.xRot += 0.05F * k;
            }
            case TIRED -> {
                m.head.xRot += (0.16F + Mth.sin(age * 0.04F) * 0.03F) * k;
                m.body.xRot += 0.04F * k;
            }
            case AFRAID, WORRIED -> {
                // Smaller: arms in, head down a little, looking around.
                m.head.xRot += 0.12F * k;
                m.head.yRot += Mth.sin(age * 0.19F) * Mth.sin(age * 0.07F) * 0.25F * k;
                m.rightArm.zRot -= 0.05F * k;
                m.leftArm.zRot += 0.05F * k;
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
                m.leftArm.xRot -= 0.5F * k * still;
                m.leftArm.yRot += 0.5F * k * still;
            }
            default -> { }
        }
    }

    /** Hit: a jolt back that settles in half a second. */
    private static void flinch(HumanoidModel<?> m, SteveRenderState s) {
        float t = s.sinceHurt;
        if (t > 10.0F) return;
        float w = (float) Math.exp(-t * 0.35F) * Mth.clamp(t * 2.0F, 0.0F, 1.0F) * Mth.clamp((10.0F - t) / 3.0F, 0.0F, 1.0F);
        m.body.xRot -= 0.18F * w;
        m.head.xRot -= 0.28F * w;
        m.rightArm.xRot -= 0.5F * w;
        m.leftArm.xRot -= 0.5F * w;
        m.rightArm.zRot += 0.2F * w;
        m.leftArm.zRot -= 0.2F * w;
    }

    // ---- gestures ---------------------------------------------------------------------

    /** One gesture, time ticks into it, share of the way (less than 1 while the next one takes over). */
    private static void gesture(HumanoidModel<?> m, Gesture g, float time, float age, float still, float share) {
        float len = g.ticks;
        float t = Mth.clamp(time / len, 0.0F, 1.0F);
        // In and out over a few ticks, so nothing snaps.
        float in = Mth.clamp(time / 5.0F, 0.0F, 1.0F), out = Mth.clamp((len - time) / 6.0F, 0.0F, 1.0F) * share;
        float w = smooth(Math.min(in, out));
        // Walking, his arms keep some of their swing.
        float arms = Mth.lerp(still, 0.8F, 1.0F);
        switch (g) {
            case WAVE -> {
                handUp(m, w);
                to(m.rightArm, -2.75F, 0.0F, -0.55F + Mth.sin(time * 0.75F) * 0.28F, w * arms);
                m.head.zRot += 0.08F * w;
            }
            case NOD -> m.head.xRot += 0.34F * Mth.sin(t * Mth.PI) * w;
            case NOD_TWICE -> m.head.xRot += 0.22F * Math.abs(Mth.sin(t * Mth.TWO_PI)) * w;
            case SHAKE_HEAD -> m.head.yRot += 0.42F * Mth.sin(t * Mth.TWO_PI * 2.0F) * (1.0F - t * 0.6F) * w;
            case SHRUG -> {
                float up = Mth.sin(Mth.clamp(t * 1.6F, 0.0F, 1.0F) * Mth.PI) * w;
                to(m.rightArm, -0.55F, 0.35F, 0.45F, w * arms);
                to(m.leftArm, -0.55F, -0.35F, -0.45F, w * arms);
                m.rightArm.y -= 0.7F * up;
                m.leftArm.y -= 0.7F * up;
                m.head.zRot += 0.1F * w;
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
                to(m.rightArm, -1.92F, -0.6F, 0.0F, hand * arms);
                // His face goes to his hand, wherever he was looking.
                to(m.head, 0.36F, 0.1F * Mth.sin(time * 0.5F), 0.0F, hand);
            }
            case THINK -> {
                to(m.rightArm, -1.72F, -0.55F, 0.0F, w * arms);
                to(m.leftArm, -0.8F, 0.8F, 0.0F, w * arms);
                to(m.head, -0.08F, 0.15F + 0.1F * Mth.sin(time * 0.06F), 0.12F, w * 0.85F);
            }
            case SCRATCH_HEAD -> {
                handUp(m, w);
                to(m.rightArm, -2.9F, 0.0F, -0.12F + Mth.sin(time * 1.6F) * 0.05F, w * arms);
                m.head.zRot += 0.1F * w;
                m.head.xRot += 0.15F * w;
            }
            case CROSS_ARMS -> {
                // One over the other.
                to(m.rightArm, -1.42F, -0.98F, 0.0F, w * arms);
                to(m.leftArm, -0.68F, 0.95F, 0.0F, w * arms);
                m.head.xRot = Math.min(m.head.xRot + 0.08F * w, Mth.lerp(w, 1.0F, 0.25F));
                m.body.xRot -= 0.03F * w;
            }
            case HANDS_ON_HIPS -> {
                to(m.rightArm, -0.25F, -0.55F, 0.55F, w * arms);
                to(m.leftArm, -0.25F, 0.55F, -0.55F, w * arms);
                m.body.xRot -= 0.04F * w;
            }
            case CHEER -> {
                // Small hops, all of him.
                handUp(m, w);
                to(m.rightArm, -2.85F, 0.0F, -0.4F, w * arms);
                to(m.leftArm, -2.85F, 0.0F, 0.4F, w * arms);
                m.head.xRot -= 0.2F * w;
                m.root().y -= 1.5F * Math.abs(Mth.sin(time * 0.45F)) * w;
            }
            case FLINCH -> {
                float jolt = (float) Math.exp(-time * 0.25F) * Mth.clamp(time * 1.5F, 0.0F, 1.0F) * smooth(out);
                to(m.rightArm, -1.35F, -0.35F, 0.0F, jolt);
                to(m.leftArm, -1.35F, 0.35F, 0.0F, jolt);
                m.body.xRot -= 0.15F * jolt;
                m.head.xRot += 0.2F * jolt;
            }
            case SIGH -> {
                float rise = Mth.sin(Mth.clamp(t * 1.8F, 0.0F, 1.0F) * Mth.PI);
                float drop = smooth(Mth.clamp((t - 0.45F) * 3.0F, 0.0F, 1.0F)) * out;
                m.rightArm.y -= 0.6F * rise * w;
                m.leftArm.y -= 0.6F * rise * w;
                m.head.xRot += 0.28F * drop - 0.08F * rise * w;
                m.body.xRot += 0.05F * drop;
            }
            case LOOK_AT_HAND -> {
                to(m.rightArm, -0.95F, -0.25F, Mth.sin(time * 0.2F) * 0.25F, w * arms);
                to(m.head, 0.6F, 0.25F, 0.0F, w);
            }
            case LEAN_IN -> {
                m.body.xRot += 0.28F * w;
                m.head.xRot += 0.2F * w;
            }
            case CROUCH_BACK -> { }
            case CLAP -> {
                float c = Math.abs(Mth.sin(time * 0.55F));
                to(m.rightArm, -1.25F, -0.12F - 0.26F * c, 0.0F, w * arms);
                to(m.leftArm, -1.25F, 0.12F + 0.26F * c, 0.0F, w * arms);
            }
            case STRETCH -> {
                float up = smooth(Mth.clamp(t * 2.5F, 0.0F, 1.0F)) * out;
                handUp(m, up);
                to(m.rightArm, -3.05F, 0.0F, -0.25F, up * arms);
                to(m.leftArm, -3.05F, 0.0F, 0.25F, up * arms);
                m.head.xRot -= 0.35F * up;
                m.body.xRot -= 0.12F * up;
            }
            case GLANCE_BACK -> {
                float turn = Mth.sin(t * Mth.PI);
                m.head.yRot = Mth.lerp(smooth(Math.min(1.0F, turn * 1.6F)) * share, m.head.yRot, 1.1F);
                m.head.xRot *= 1.0F - 0.6F * turn * share;
                m.body.yRot += 0.25F * turn * share;
            }
            case HANDS_UP -> {
                handUp(m, w);
                to(m.rightArm, -2.3F, 0.0F, -0.4F, w * arms);
                to(m.leftArm, -2.3F, 0.0F, 0.4F, w * arms);
                m.body.xRot -= 0.07F * w;
                m.head.xRot -= 0.06F * w;
            }
        }
    }

    /** Room for a hand next to his head: he looks more straight ahead. */
    private static void handUp(HumanoidModel<?> m, float w) {
        m.head.yRot *= 1.0F - 0.6F * w;
        m.head.zRot *= 1.0F - 0.6F * w;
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
