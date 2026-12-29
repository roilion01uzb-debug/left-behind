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

    private static AnimationChannel rot(Keyframe... k) {
        return new AnimationChannel(AnimationChannel.Targets.ROTATION, k);
    }

    private static AnimationChannel pos(Keyframe... k) {
        return new AnimationChannel(AnimationChannel.Targets.POSITION, k);
    }

    private static AnimationDefinition.Builder clip(float seconds) {
        return AnimationDefinition.Builder.withLength(seconds);
    }

    // He is a person, or was. Nothing here hangs, drags, jerks or snaps: what is wrong with him is that he never hurries,
    // never fidgets and never looks anywhere but at you.
    static {
        // Standing with nobody to look at: his weight goes from one foot to the other about as often as yours does.
        register("idle", clip(8.0F).looping()
                .addAnimation("body", rot(r(0, 0, 0, 0.8F, SMOOTH), r(4.0F, 0.8F, 0, -0.8F, SMOOTH), r(8.0F, 0, 0, 0.8F, SMOOTH)))
                .addAnimation("head", rot(r(0, 2, -4, 0, SMOOTH), r(3.0F, 3, 5, 0, SMOOTH), r(5.0F, 2, 5, 0, SMOOTH), r(8.0F, 2, -4, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 1, 0, 2, SMOOTH), r(4.0F, -1, 0, 3, SMOOTH), r(8.0F, 1, 0, 2, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, -1, 0, -3, SMOOTH), r(4.0F, 1, 0, -2, SMOOTH), r(8.0F, -1, 0, -3, SMOOTH)))
                .build());
        // Watching you: chin a little down, arms at his sides, and not one thing moves. It takes a while to notice that.
        register("stare", clip(4.0F).looping()
                .addAnimation("head", rot(r(0, 7, 0, 0, SHARP), r(4.0F, 7, 0, 0, SHARP)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 1, SHARP), r(4.0F, 0, 0, 1, SHARP)))
                .addAnimation("left_arm", rot(r(0, 0, 0, -1, SHARP), r(4.0F, 0, 0, -1, SHARP)))
                .build());
        // Walking: upright, head level, as if there was all the time in the world.
        register("walk", clip(1.6F).looping()
                .addAnimation("head", rot(r(0, 5, 0, 0, SMOOTH), r(0.8F, 5.5F, 0, 0, SMOOTH), r(1.6F, 5, 0, 0, SMOOTH)))
                .build());
        // Coming for you is the same walk. Only his chin is lower, and his arms have stopped moving.
        register("stalk", clip(2.0F).looping()
                .addAnimation("body", rot(r(0, 3, 0, 0, SMOOTH), r(1.0F, 3.6F, 0, 0, SMOOTH), r(2.0F, 3, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 10, 0, 0, SMOOTH), r(2.0F, 10, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 5, 0, 3, SMOOTH), r(2.0F, 5, 0, 3, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 5, 0, -3, SMOOTH), r(2.0F, 5, 0, -3, SMOOTH)))
                .build());
        // A ghost, hanging in the air: feet pointed down and trailing, arms lifted a little by nothing.
        register("drift", clip(6.0F).looping()
                .addAnimation("body", rot(r(0, 2, 0, 1, SMOOTH), r(3.0F, 4, 0, -1, SMOOTH), r(6.0F, 2, 0, 1, SMOOTH)))
                .addAnimation("head", rot(r(0, 5, 0, 0, SMOOTH), r(2.6F, 7, 0, 2.5F, SMOOTH), r(6.0F, 5, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 5, 0, 7, SMOOTH), r(2.0F, 8, 0, 10, SMOOTH), r(4.2F, 3, 0, 6, SMOOTH), r(6.0F, 5, 0, 7, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 7, 0, -7, SMOOTH), r(2.4F, 3, 0, -10, SMOOTH), r(4.6F, 8, 0, -6, SMOOTH), r(6.0F, 7, 0, -7, SMOOTH)))
                .addAnimation("right_leg", rot(r(0, 12, 0, 1, SMOOTH), r(3.0F, 18, 0, 0, SMOOTH), r(6.0F, 12, 0, 1, SMOOTH)))
                .addAnimation("left_leg", rot(r(0, 20, 0, -1, SMOOTH), r(3.0F, 13, 0, 0, SMOOTH), r(6.0F, 20, 0, -1, SMOOTH)))
                .addAnimation("left_leg", pos(p(0, 0, 0.6F, 0.4F, SMOOTH), p(3.0F, 0, 0.2F, 0.2F, SMOOTH), p(6.0F, 0, 0.6F, 0.4F, SMOOTH)))
                .build());
        // Writing: the right hand up in front of him, moving the way a hand moves along a line of words. The other one hangs.
        register("cast", clip(1.5F).looping()
                .addAnimation("right_arm", rot(r(0, -98, -20, 0, SMOOTH), r(0.2F, -90, -14, 0, SMOOTH), r(0.38F, -101, -9, 0, SMOOTH), r(0.6F, -91, -2, 0, SMOOTH),
                        r(0.8F, -100, 5, 0, SMOOTH), r(1.0F, -92, 11, 0, SMOOTH), r(1.2F, -99, 14, 0, SMOOTH), r(1.5F, -98, -20, 0, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 2, 0, -2, SMOOTH), r(1.5F, 2, 0, -2, SMOOTH)))
                .addAnimation("head", rot(r(0, 6, 0, 0, SMOOTH), r(1.5F, 6, 0, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 3, 0, SMOOTH), r(0.75F, 0, -2, 0, SMOOTH), r(1.5F, 0, 3, 0, SMOOTH)))
                .build());
        // Done: the hand stops, closes, and comes down once.
        register("run_command", clip(1.0F)
                .addAnimation("right_arm", rot(r(0, -96, 0, 0, SMOOTH), r(0.14F, -112, 0, 0, SMOOTH), r(0.26F, -38, 4, 0, SHARP), r(0.6F, -30, 4, 2, SMOOTH), r(1.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 6, 0, 0, SMOOTH), r(0.26F, 11, 0, 0, SMOOTH), r(1.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.26F, 4, 8, 0, SMOOTH), r(1.0F, 0, 0, 0, SMOOTH)))
                .build());
        // Never mind. The flat of the hand goes across, the way you clean a window.
        register("wipe", clip(0.75F)
                .addAnimation("right_arm", rot(r(0, -92, 26, 0, SMOOTH), r(0.12F, -96, 34, 0, SMOOTH), r(0.42F, -90, -44, 0, SMOOTH), r(0.75F, -92, 0, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.12F, 0, 8, 0, SMOOTH), r(0.42F, 0, -10, 0, SMOOTH), r(0.75F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 6, 0, 0, SMOOTH), r(0.4F, 5, 4, 3, SMOOTH), r(0.75F, 6, 0, 0, SMOOTH)))
                .build());
        // Far too big, he doesn't hurry either: the foot comes up, waits, and comes down with all of him behind it.
        for (int side = -1; side <= 1; side += 2) {
            String near = side < 0 ? "right" : "left", other = side < 0 ? "left" : "right";
            register(side < 0 ? "stomp" : "stomp_left", clip(1.9F)
                    .addAnimation(near + "_leg", rot(r(0, 0, 0, 0, SMOOTH), r(0.45F, -58, 0, 0, SMOOTH), r(0.66F, -62, 0, 0, SMOOTH), r(0.85F, -9, 0, 0, SHARP), r(1.3F, -9, 0, 0, SMOOTH), r(1.9F, 0, 0, 0, SMOOTH)))
                    .addAnimation(near + "_leg", pos(p(0, 0, 0, 0, SMOOTH), p(0.45F, 0, 3.4F, -1.5F, SMOOTH), p(0.66F, 0, 3.8F, -1.5F, SMOOTH), p(0.85F, 0, 0, -0.6F, SHARP), p(1.3F, 0, 0, -0.6F, SMOOTH), p(1.9F, 0, 0, 0, SMOOTH)))
                    .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.6F, -5, 0, side * -3, SMOOTH), r(0.85F, 9, 0, side * 2, SHARP), r(1.25F, 7, 0, 0, SMOOTH), r(1.9F, 0, 0, 0, SMOOTH)))
                    .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.6F, 10, 0, 0, SMOOTH), r(0.85F, 20, 0, 0, SHARP), r(1.4F, 18, 0, 0, SMOOTH), r(1.9F, 0, 0, 0, SMOOTH)))
                    .addAnimation(near + "_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.6F, 16, 0, side * -9, SMOOTH), r(0.85F, -10, 0, side * -14, SHARP), r(1.9F, 0, 0, 0, SMOOTH)))
                    .addAnimation(other + "_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.6F, -20, 0, side * 9, SMOOTH), r(0.85F, 12, 0, side * 14, SHARP), r(1.9F, 0, 0, 0, SMOOTH)))
                    .build());
        }
        // One arm comes up and stays: you.
        register("point", clip(2.4F)
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.7F, -86, -4, 0, SMOOTH), r(1.8F, -88, -4, 0, SMOOTH), r(2.4F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.7F, 8, 0, 0, SMOOTH), r(1.8F, 8, 0, 0, SMOOTH), r(2.4F, 0, 0, 0, SMOOTH)))
                .build());
        // The head goes slowly to one side, stays there, and comes back. He is wondering about you.
        register("tilt", clip(3.6F)
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(1.1F, 3, 2, 15, SMOOTH), r(2.6F, 3, 2, 16, SMOOTH), r(3.6F, 0, 0, 0, SMOOTH)))
                .build());
        // He knows you are there: the chin comes up, and then down.
        register("notice", clip(1.6F)
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.5F, -9, 0, 0, SMOOTH), r(1.0F, 6, 0, 0, SMOOTH), r(1.6F, 0, 0, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.5F, -2, 0, 0, SMOOTH), r(1.6F, 0, 0, 0, SMOOTH)))
                .build());
        // Half behind a corner: he leans out only as far as he has to.
        register("peek", clip(5.0F).looping()
                .addAnimation("body", rot(r(0, 0, 0, 9, SMOOTH), r(2.5F, 0, 0, 11, SMOOTH), r(5.0F, 0, 0, 9, SMOOTH)))
                .addAnimation("head", rot(r(0, 4, -4, 8, SMOOTH), r(2.5F, 5, -5, 10, SMOOTH), r(5.0F, 4, -4, 8, SMOOTH)))
                .addAnimation("head", pos(p(0, -1.8F, 0.3F, 0, SMOOTH), p(5.0F, -1.8F, 0.3F, 0, SMOOTH)))
                .addAnimation("right_arm", pos(p(0, -1.0F, 0.6F, 0, SMOOTH), p(5.0F, -1.0F, 0.6F, 0, SMOOTH)))
                .addAnimation("left_arm", pos(p(0, -1.4F, -0.5F, 0, SMOOTH), p(5.0F, -1.4F, -0.5F, 0, SMOOTH)))
                .build());
        // Going away from you without turning round.
        register("recede", clip(4.0F).looping()
                .addAnimation("body", rot(r(0, -3, 0, 0, SMOOTH), r(2.0F, -4, 0, 0, SMOOTH), r(4.0F, -3, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 9, 0, 0, SMOOTH), r(4.0F, 9, 0, 0, SMOOTH)))
                .build());
        // The stare is over and he starts: one step, one shoulder, no more than that.
        register("lunge", clip(0.9F)
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.3F, 9, 6, 0, SMOOTH), r(0.9F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.3F, 2, -6, 0, SMOOTH), r(0.9F, 0, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.3F, -24, 0, 2, SMOOTH), r(0.9F, 0, 0, 0, SMOOTH)))
                .build());
        // One hand, slowly, to your face.
        register("reach", clip(2.2F)
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.35F, -30, -4, 0, SMOOTH), r(0.85F, -92, -10, 0, SMOOTH), r(1.8F, -95, -10, 0, SMOOTH), r(2.2F, 0, 0, 0, SMOOTH)))
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.85F, 5, 0, 7, SMOOTH), r(1.8F, 5, 0, 7, SMOOTH), r(2.2F, 0, 0, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.85F, 3, 7, 0, SMOOTH), r(1.8F, 3, 7, 0, SMOOTH), r(2.2F, 0, 0, 0, SMOOTH)))
                .build());
        // Going: his head sinks, his hands open, and he lets go of being there. (DreadBody takes him apart meanwhile.)
        register("vanish", clip(1.25F)
                .addAnimation("head", rot(r(0, 0, 0, 0, SMOOTH), r(0.7F, 24, 0, 0, SMOOTH), r(1.25F, 30, 0, 0, SMOOTH)))
                .addAnimation("body", rot(r(0, 0, 0, 0, SMOOTH), r(0.8F, 5, 0, 0, SMOOTH), r(1.25F, 7, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.7F, 4, 0, 12, SMOOTH), r(1.25F, 6, 0, 18, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 0, 0, 0, SMOOTH), r(0.7F, 4, 0, -12, SMOOTH), r(1.25F, 6, 0, -18, SMOOTH)))
                .build());
        // And back: the head is the last thing to come up.
        register("arrive", clip(1.0F)
                .addAnimation("head", rot(r(0, 28, 0, 0, SMOOTH), r(0.55F, 20, 0, 0, SMOOTH), r(1.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("right_arm", rot(r(0, 4, 0, 14, SMOOTH), r(1.0F, 0, 0, 0, SMOOTH)))
                .addAnimation("left_arm", rot(r(0, 4, 0, -14, SMOOTH), r(1.0F, 0, 0, 0, SMOOTH)))
                .build());
        // Names from 0.1, for mods that still ask for them. He doesn't twitch any more.
        register("twitch", get("tilt"));
        register("head_snap", get("notice"));
    }

    /** True for clips that repeat until something else replaces them. */
    public static boolean loops(String name) {
        AnimationDefinition d = CLIPS.get(name);
        return d != null && d.looping();
    }
}
