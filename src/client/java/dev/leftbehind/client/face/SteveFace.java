package dev.leftbehind.client.face;

import dev.leftbehind.client.face.FaceFrame.Brow;
import dev.leftbehind.client.face.FaceFrame.Line;
import dev.leftbehind.client.face.FaceFrame.Lips;
import dev.leftbehind.client.render.SteveRenderState;
import dev.leftbehind.face.Emotion;
import dev.leftbehind.face.Gesture;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One character's face, alive: what the server says he feels, plus everything a face does by itself. He blinks (more
 * when scared, slowly when tired, never when something else has him), his eyes go to you when you are in front of him
 * and wander when you are not, and his mouth follows his voice.
 *
 * <p>What his body needs changes a little each tick and is drawn in between, so a new mood settles into him and nothing
 * depends on how many frames a second you get.
 */
public final class SteveFace {
    /** Ticks a gesture takes to give way to the next one. */
    private static final float HAND_OVER = 5.0F;

    private final RandomSource random = RandomSource.create();

    // From the server.
    Emotion mood = Emotion.NEUTRAL;
    float moodStrength;
    Emotion feel = Emotion.NEUTRAL;
    float feelStrength;
    int feelUntil;
    private @Nullable Gesture gesture;
    private int gestureStart;
    /** The one that was still playing when this one began. */
    private @Nullable Gesture lastGesture;
    private int lastGestureStart;

    // By itself.
    private int nextBlink = 40;
    private int blinkStart = -100;
    private boolean doubleBlink;
    private int nextSaccade;
    private int wander;
    private int lookedAt;
    /** Each feeling's share of how he stands, now and a tick ago. */
    private final float[] feelings = new float[Emotion.values().length], feelingsBefore = feelings.clone();
    private float talking, talkingBefore;
    /** How much he is dancing, how many beats into it he was at danceStart, and beats in a tick. */
    private float dancing, dancingBefore, danceBeat, danceSpeed;
    private int danceStart, danceUntil;
    int lastSeen;

    /** What he shows right now, and how strongly. */
    public Emotion emotion(int age) {
        return age < feelUntil ? feel : mood;
    }

    public float strength(int age) {
        return age < feelUntil ? feelStrength : moodStrength;
    }

    public void feel(Emotion e, float strength, int ticks, int age) {
        feel = e;
        feelStrength = strength;
        feelUntil = age + ticks;
    }

    public void gesture(Gesture g, int age) {
        lastGesture = gesture(age);
        lastGestureStart = gestureStart;
        gesture = g;
        gestureStart = age;
    }

    /** In time with a disc: tempo beats a minute, beat how far into the dance he is right now. */
    void dance(float tempo, float beat, int ticks, int age) {
        float speed = tempo / 1200.0F, off = danceBeat + (age - danceStart) * danceSpeed - beat;
        // The server counts in whole ticks. A difference that small isn't worth a jerk.
        if (age >= danceUntil || speed != danceSpeed || Math.abs(off) > 0.12F) {
            danceBeat = beat;
            danceStart = age;
            danceSpeed = speed;
        }
        danceUntil = age + ticks;
    }

    /** The gesture playing, or null once it is over. */
    public @Nullable Gesture gesture(int age) {
        if (gesture != null && age - gestureStart > gesture.ticks) gesture = null;
        return gesture;
    }

    /** Hands his body what it needs for this frame. */
    public void body(SteveRenderState s, int age, float partial) {
        for (int i = 0; i < feelings.length; i++) s.feelings[i] = Mth.lerp(partial, feelingsBefore[i], feelings[i]);
        s.talking = Mth.lerp(partial, talkingBefore, talking);
        s.dancing = Mth.lerp(partial, dancingBefore, dancing);
        s.danceBeat = danceBeat + (age - danceStart + partial) * danceSpeed;
        s.gesture = gesture(age);
        s.gestureTime = age - gestureStart + partial;
        s.lastGestureLeft = 1.0F - s.gestureTime / HAND_OVER;
        s.lastGesture = s.gesture != null && s.lastGestureLeft > 0.0F ? lastGesture : null;
        s.lastGestureTime = age - lastGestureStart + partial;
    }

    /** Runs once a client tick for each face in view. */
    void tick(LivingEntity entity, int age) {
        lastSeen = age;
        Emotion e = emotion(age);
        float s = strength(age);
        // Blinking.
        if (age >= nextBlink && blinks(e)) {
            blinkStart = age;
            doubleBlink = random.nextFloat() < 0.14F;
            int min = 50, spread = 90;
            if (e == Emotion.AFRAID || e == Emotion.WORRIED) {
                min = 18;
                spread = 40;
            } else if (e == Emotion.TIRED) {
                min = 40;
                spread = 50;
            } else if (e == Emotion.ANGRY) {
                min = 90;
                spread = 80;
            }
            nextBlink = age + min + random.nextInt(spread);
        }
        // Where his eyes go when they're not on you.
        if (age >= nextSaccade) {
            boolean jumpy = e == Emotion.AFRAID || e == Emotion.WORRIED;
            wander = random.nextFloat() < (jumpy ? 0.5F : 0.8F) ? 0 : random.nextBoolean() ? 1 : -1;
            nextSaccade = age + (jumpy ? 6 + random.nextInt(14) : 25 + random.nextInt(70));
            // A big look away often comes with a blink.
            if (wander != 0 && random.nextFloat() < 0.3F && blinks(e) && age - blinkStart > 20) blinkStart = age;
        }
        lookedAt = youLookAtHim(entity) ? lookedAt + 1 : 0;

        System.arraycopy(feelings, 0, feelingsBefore, 0, feelings.length);
        for (int i = 0; i < feelings.length; i++) feelings[i] += ((i == e.ordinal() ? s : 0.0F) - feelings[i]) * 0.22F;
        talkingBefore = talking;
        dancingBefore = dancing;
        dancing += ((age < danceUntil ? 1.0F : 0.0F) - dancing) * 0.12F;
        talking += (LipSync.level(entity.getId(), 0.0F) - talking) * 0.15F;
    }

    private static boolean blinks(Emotion e) {
        return e != Emotion.BLANK && e != Emotion.POSSESSED;
    }

    private static boolean youLookAtHim(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.distanceToSqr(entity) > 64) return false;
        Vec3 to = entity.getEyePosition().subtract(mc.player.getEyePosition()).normalize();
        return mc.player.getViewVector(1.0F).dot(to) > 0.97;
    }

    /** The face to draw this frame. */
    public FaceFrame frame(LivingEntity entity, int age, float partial, float headYaw, boolean sleeping, boolean hurt) {
        Emotion e = emotion(age);
        float s = strength(age);
        if (hurt) {
            e = Emotion.PAIN;
            s = 1.0F;
        }
        Base b = base(e, s);

        // Blink: shut for two ticks, three when he is tired.
        float bt = age - blinkStart + partial;
        int shutFor = e == Emotion.TIRED ? 3 : 2;
        if (doubleBlink && bt >= shutFor + 3) bt -= shutFor + 3;
        Gesture g = gesture(age);
        float gt = age - gestureStart + partial;
        boolean withGesture = (g == Gesture.FACEPALM || g == Gesture.STRETCH) && gt > 6 && gt < g.ticks - 6;
        boolean shut = sleeping || withGesture || e == Emotion.PAIN && s >= 0.6F || bt >= 0 && bt < shutFor;

        // Where he looks: at you when he talks to you or you look at him, otherwise about.
        int look = 0;
        if (e == Emotion.THINKING) {
            look = 1;
        } else if (e != Emotion.BLANK && e != Emotion.POSSESSED) {
            Integer you = towardsYou(entity, partial, headYaw);
            boolean withYou = LipSync.time(entity.getId(), partial) >= 0 || lookedAt > 5 || age % 160 < 110;
            look = you != null && withYou ? you : wander;
        }

        Lips lips = LipSync.lips(entity.getId(), partial);
        // Startled: his mouth stays a little open.
        if (e == Emotion.SURPRISED && s > 0.5F && lips == Lips.SHUT) lips = Lips.SMALL;
        return new FaceFrame(shut, look, b.browL, b.browR, b.line, lips);
    }

    /** Which way his eyes go to look at you, or null if you're not in front of him. */
    private static @Nullable Integer towardsYou(LivingEntity entity, float partial, float headYaw) {
        Vec3 d = Minecraft.getInstance().gameRenderer.mainCamera().position().subtract(entity.getEyePosition(partial));
        if (d.lengthSqr() > 20 * 20 || d.lengthSqr() < 0.01) return null;
        float yawTo = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
        float off = Mth.wrapDegrees(yawTo - headYaw);
        if (Math.abs(off) > 60) return null;
        // You to his right are to the left of his face as you look at it.
        return off > 27 ? -1 : off < -27 ? 1 : 0;
    }

    private record Base(Brow browL, Brow browR, Line line) {}

    private static Base base(Emotion e, float s) {
        boolean strong = s >= 0.6F;
        return switch (e) {
            case HAPPY, AMUSED -> new Base(Brow.NONE, Brow.NONE, Line.SMILE);
            case SMUG -> new Base(Brow.LOW, Brow.NONE, Line.SMIRK);
            case DEADPAN -> new Base(Brow.LOW, Brow.LOW, strong ? Line.SMIRK : Line.NONE);
            case AFRAID -> new Base(Brow.SAD, Brow.SAD, strong ? Line.TIGHT : Line.NONE);
            case WORRIED -> new Base(Brow.SAD, Brow.SAD, Line.NONE);
            case SAD -> new Base(Brow.SAD, Brow.SAD, Line.FROWN);
            case ANGRY -> new Base(Brow.ANGRY, Brow.ANGRY, strong ? Line.TIGHT : Line.NONE);
            case THINKING -> new Base(Brow.LOW, Brow.NONE, Line.NONE);
            case PAIN -> new Base(Brow.SAD, Brow.SAD, Line.TIGHT);
            case DISGUSTED -> new Base(Brow.ANGRY, Brow.LOW, Line.NONE);
            default -> new Base(Brow.NONE, Brow.NONE, Line.NONE);
        };
    }
}
