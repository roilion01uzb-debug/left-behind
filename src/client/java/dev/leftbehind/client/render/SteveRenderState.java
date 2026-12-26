package dev.leftbehind.client.render;

import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Gesture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Steve's frame: everything in a person's, plus his face and what his body is doing. */
public class SteveRenderState extends PersonRenderState {
    /** His skin with the painted face, or null to wear the skin as it is. */
    public @Nullable Identifier faceTexture;
    /** How much of each feeling is in how he stands, 0 to 1. They run into each other when his mood changes. */
    public final float[] feelings = new float[Emotion.values().length];
    /** A gesture playing and how far into it (ticks), or null. */
    public @Nullable Gesture gesture;
    public float gestureTime;
    /** The gesture that one interrupted, still on its way out: how far into it, and how much of it is left. */
    public @Nullable Gesture lastGesture;
    public float lastGestureTime;
    public float lastGestureLeft;
    /** How much he is talking, 0 to 1, without the ups and downs of single words. */
    public float talking;
    /** Beatboxing, 0 to 1: his head goes with it and one hand is at his mouth. */
    public float beatboxing;
    /** How far he is from one beat (0) to the next (1), or -1. */
    public float beat = -1.0F;
    /** Ticks into his last flinch (being hit), large when long ago. */
    public float sinceHurt = 1000.0F;
}
