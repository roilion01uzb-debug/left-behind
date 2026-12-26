package dev.leftbehind.client.render;

import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Gesture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Steve's frame: everything in a person's, plus his face and what his body is doing. */
public class SteveRenderState extends PersonRenderState {
    /** The painted face, or null to show the skin's own. */
    public @Nullable Identifier faceTexture;
    public Emotion emotion = Emotion.NEUTRAL;
    public float emotionStrength;
    /** A gesture playing and how far into it (ticks), or null. */
    public @Nullable Gesture gesture;
    public float gestureTime;
    /** How loud he is right now, 0 to 1 (his head and hands move a little with it). */
    public float talking;
    /** Seconds he has stood still, for the things people do while waiting. */
    public float stillFor;
    /** Ticks into his last flinch (being hit), large when long ago. */
    public float sinceHurt = 1000.0F;
    /** Beatboxing: how far he is from one beat (0) to the next (1), or -1. */
    public float beat = -1.0F;
}
