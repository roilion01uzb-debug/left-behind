package dev.dread.client.api;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;

/**
 * Dread's animation clips for humanoid models (head, body, right_arm, left_arm, right_leg, left_leg), in the
 * game's own keyframe format, the one Blockbench exports for the Warden and the Breeze. Values add to whatever the
 * model's normal walk already does. Degrees; positions in model pixels (y points down, -z is in front).
 * A mod can add its own with {@link #register}.
 */
public final class DreadClips {
    private static final Map<String, AnimationDefinition> CLIPS = new HashMap<>();
    private static final AnimationChannel.Interpolation SMOOTH = AnimationChannel.Interpolations.CATMULLROM;
    private static final AnimationChannel.Interpolation SHARP = AnimationChannel.Interpolations.LINEAR;

    private DreadClips() {}

    public static void register(String name, AnimationDefinition clip) {
        CLIPS.put(name, clip);
    }

    public static AnimationDefinition get(String name) {
        return CLIPS.get(name);
    }

    public static Map<String, AnimationDefinition> all() {
        return CLIPS;
    }

    private static Keyframe r(float t, float x, float y, float z, AnimationChannel.Interpolation i) {
        return new Keyframe(t, KeyframeAnimations.degreeVec(x, y, z), i);
    }

    private static Keyframe p(float t, float x, float y, float z, AnimationChannel.Interpolation i) {
        return new Keyframe(t, KeyframeAnimations.posVec(x, y, z), i);
    }

    private static Keyframe s(float t, float x, float y, float z, AnimationChannel.Interpolation i) {
        return new Keyframe(t, KeyframeAnimations.scaleVec(x, y, z), i);
    }

    private static AnimationChannel rot(Keyframe... k) {
        return new AnimationChannel(AnimationChannel.Targets.ROTATION, k);
    }

    private static AnimationChannel pos(Keyframe... k) {
        return new AnimationChannel(AnimationChannel.Targets.POSITION, k);
    }

    private static AnimationChannel scale(Keyframe... k) {
        return new AnimationChannel(AnimationChannel.Targets.SCALE, k);
    }

    static {
        // Standing, alive in the wrong way: the head scans very slowly, the chest barely moves.
        register("idle", AnimationDefinition.Builder.withLength(6.0F).looping()
                .addAnimation("head", rot(r(0, 0, -6, 0, SMOOTH), r(2.2F, 3, 9, 2, SMOOTH), r(4.0F, 1, -3, -1, SMOOTH), r(6.0F, 0, -6, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(1.5F, 1.5F, 0, 0, SMOOTH), r(3.0F, 0, 0, 0, SMOOTH), r(4.5F, 1.5F, 0, 0, SMOOTH), r(6.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 2, SMOOTH), r(3.0F, 0, 0, 4, SMOOTH), r(6.0F, 0, 0, 2, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 0, 0, -2, SMOOTH), r(3.0F, 0, 0, -4, SMOOTH), r(6.0F, 0, 0, -2, SMOOTH)))
                .build());
        // Watching you: dead still, the head tilts a little too far and holds, and every few seconds it twitches.
        register("stare", AnimationDefinition.Builder.withLength(4.0F).looping()
                .addAnimation("head", rot(r(0, 4, 0, 9, SMOOTH), r(1.2F, 4, 1, 11, SMOOTH), r(2.5F, 4, 0, 10, SHARP),
                        r(2.56F, 0, 6, 19, SHARP), r(2.62F, 4, 0, 10, SHARP), r(4.0F, 4, 0, 9, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 1, SMOOTH), r(4.0F, 0, 0, 1, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 0, 0, -1, SMOOTH), r(4.0F, 0, 0, -1, SMOOTH)))
                .build());
        // Hunting: bent forward from the waist like something that has learned to walk, the head kept level on you,
        // the arms hanging and swaying a beat behind the body.
        register("stalk", AnimationDefinition.Builder.withLength(2.4F).looping()
                .addAnimation("body", rot(r(0, 26, 0, -3, SMOOTH), r(1.2F, 28, 0, 3, SMOOTH), r(2.4F, 26, 0, -3, SMOOTH)))
                .addAnimation("head", rot(r(0, -24, 0, 4, SMOOTH), r(1.2F, -26, 0, -4, SMOOTH), r(2.4F, -24, 0, 4, SMOOTH)))
                .addAnimation("head", pos(p(0, 0, 4.2F, -1.5F, SMOOTH), p(2.4F, 0, 4.2F, -1.5F, SMOOTH)))
                .addAnimation("right_arm", pos(p(0, 0, 3.2F, -1.0F, SMOOTH), p(2.4F, 0, 3.2F, -1.0F, SMOOTH)))
                .addAnimation("left_arm", pos(p(0, 0, 3.2F, -1.0F, SMOOTH), p(2.4F, 0, 3.2F, -1.0F, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, -18, 0, 4, SMOOTH), r(0.9F, -6, 0, 6, SMOOTH), r(2.1F, -22, 0, 3, SMOOTH), r(2.4F, -18, 0, 4, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, -8, 0, -5, SMOOTH), r(1.0F, -22, 0, -3, SMOOTH), r(2.0F, -6, 0, -6, SMOOTH), r(2.4F, -8, 0, -5, SMOOTH)))
                .addAnimation("right_leg", pos(p(0, 0, 0.2F, 4.0F, SMOOTH), p(2.4F, 0, 0.2F, 4.0F, SMOOTH)))
                .addAnimation("left_leg", pos(p(0, 0, 0.2F, 4.0F, SMOOTH), p(2.4F, 0, 0.2F, 4.0F, SMOOTH)))
                .build());
        // Walking toward you without hurry: the head stays still while the body moves under it.
        register("walk", AnimationDefinition.Builder.withLength(1.6F).looping()
                .addAnimation("head", rot(r(0, 6, 0, 2, SMOOTH), r(0.8F, 7, 0, -2, SMOOTH), r(1.6F, 6, 0, 2, SMOOTH)))
                .build());
        // Leaning out from behind a corner or a tunnel's edge, only the head and a shoulder showing.
        register("peek", AnimationDefinition.Builder.withLength(3.0F).looping()
                .addAnimation("body", rot(r(0, 0, 0, 20, SMOOTH), r(1.5F, 0, 0, 23, SMOOTH), r(3.0F, 0, 0, 20, SMOOTH)))
                .addAnimation("head", rot(r(0, 0, -8, 24, SMOOTH), r(1.5F, 2, -10, 28, SMOOTH), r(3.0F, 0, -8, 24, SMOOTH)))
                .addAnimation("head", pos(p(0, -3.5F, 0.8F, 0, SMOOTH), p(3.0F, -3.5F, 0.8F, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 18, SMOOTH), r(3.0F, 0, 0, 18, SMOOTH)))
                .addAnimation("right_arm", pos(p(0, -1.5F, 1.2F, 0, SMOOTH), p(3.0F, -1.5F, 1.2F, 0, SMOOTH)))
                .addAnimation("left_arm", pos(p(0, -2.5F, -0.8F, 0, SMOOTH), p(3.0F, -2.5F, -0.8F, 0, SMOOTH)))
                .build());
        // Backing away into the dark without turning round: leaning back, arms dead, the head still on you, tilting.
        register("recede", AnimationDefinition.Builder.withLength(3.2F).looping()
                .addAnimation("body", rot(r(0, -7, 0, 0, SMOOTH), r(1.6F, -9, 0, 2, SMOOTH), r(3.2F, -7, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 10, 0, 8, SMOOTH), r(1.6F, 12, 3, 14, SMOOTH), r(3.2F, 10, 0, 8, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 6, 0, 3, SMOOTH), r(3.2F, 6, 0, 3, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 6, 0, -3, SMOOTH), r(3.2F, 6, 0, -3, SMOOTH)))
                .build());
        // The attack: he rears back for a breath, then throws himself forward with both arms out.
        register("lunge", AnimationDefinition.Builder.withLength(0.8F)
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.18F, -12, 0, 0, SMOOTH), r(0.32F, 30, 0, 0, SHARP), r(0.6F, 26, 0, 0, SMOOTH), r(0.8F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.18F, 12, 0, 0, SMOOTH), r(0.32F, -28, 0, 0, SHARP), r(0.6F, -24, 0, 0, SMOOTH), r(0.8F, 0, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.18F, 35, 0, 10, SMOOTH), r(0.32F, -105, -8, 0, SHARP), r(0.6F, -95, -8, 0, SMOOTH), r(0.8F, 0, 0, 0, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.18F, 35, 0, -10, SMOOTH), r(0.32F, -105, 8, 0, SHARP), r(0.6F, -95, 8, 0, SMOOTH), r(0.8F, 0, 0, 0, SMOOTH)))
                .build());
        // Gone: the neck snaps sideways, the body jerks, the head stretches, and he is not there any more.
        register("vanish", AnimationDefinition.Builder.withLength(0.9F)
                .addAnimation("head", rot(r(0, 0, 0, 0, SHARP), r(0.08F, 0, 25, 58, SHARP), r(0.5F, 10, 30, 62, SMOOTH), r(0.9F, 12, 30, 64, SMOOTH)))
                .addAnimation("head", scale(s(0, 1, 1, 1, SHARP), s(0.3F, 1, 1, 1, SMOOTH), s(0.9F, 0.8F, 1.6F, 0.8F, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SHARP), r(0.05F, 0, 0, 7, SHARP), r(0.1F, 0, 0, -6, SHARP), r(0.15F, 0, 0, 5, SHARP),
                        r(0.2F, 0, 0, -4, SHARP), r(0.25F, 0, 0, 0, SHARP), r(0.9F, 8, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SHARP), r(0.1F, -30, 0, 25, SHARP), r(0.9F, 10, 0, 6, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 0, 0, 0, SHARP), r(0.12F, 20, 0, -30, SHARP), r(0.9F, 8, 0, -6, SMOOTH)))
                .build());
        // A violent, wrong twitch of the head, as if something inside pulled it.
        register("twitch", AnimationDefinition.Builder.withLength(0.55F)
                .addAnimation("head", rot(r(0, 0, 0, 0, SHARP), r(0.05F, -15, 10, 26, SHARP), r(0.11F, 10, -6, -12, SHARP), r(0.18F, -6, 14, 32, SHARP), r(0.55F, 0, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SHARP), r(0.08F, 0, 0, 16, SHARP), r(0.55F, 0, 0, 0, SMOOTH)))
                .build());
        // The head turns to you on its own, too fast, long before the body follows.
        register("head_snap", AnimationDefinition.Builder.withLength(1.4F)
                .addAnimation("head", rot(r(0, 0, 0, 0, SHARP), r(0.07F, 0, 80, 6, SHARP), r(1.0F, 0, 82, 8, SMOOTH), r(1.4F, 0, 0, 0, SMOOTH)))
                .build());
        // Both arms rise toward you, slowly, while the head lowers.
        register("reach", AnimationDefinition.Builder.withLength(3.0F)
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SMOOTH), r(2.2F, -82, -6, 4, SMOOTH), r(2.7F, -86, -6, 4, SMOOTH), r(3.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 0, 0, 0, SMOOTH), r(2.3F, -80, 6, -4, SMOOTH), r(2.7F, -84, 6, -4, SMOOTH), r(3.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(2.2F, 14, 0, 6, SMOOTH), r(3.0F, 0, 0, 0, SMOOTH)))
                .build());
    }

    /** True for clips that repeat until something else replaces them. */
    public static boolean loops(String name) {
        AnimationDefinition d = CLIPS.get(name);
        return d != null && d.looping();
    }
}
