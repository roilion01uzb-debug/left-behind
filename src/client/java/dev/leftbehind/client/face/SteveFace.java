package dev.leftbehind.client.face;

import dev.leftbehind.client.face.FaceFrame.Brow;
import dev.leftbehind.client.face.FaceFrame.Line;
import dev.leftbehind.client.face.FaceFrame.Lips;
import dev.leftbehind.client.render.SteveRenderState;
import dev.leftbehind.entity.OriginalSteve;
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
 * when scared, slowly when tired, never when something else has him), his eyes are on what he is looking at and get there
 * before his head does, and his mouth follows his voice.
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
    /** Where his eyes are: -1, 0 or 1 as in {@link FaceFrame}, and whether he looks down at something. */
    private int look;
    private boolean low;
    private int lookSince;
    /** A moment's look aside while he's with you, and a moment's look at you while he's busy. */
    private int asideUntil, aside, nextAside = 60;
    private int glanceUntil, nextGlance = 60;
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
        eyes(entity, age, e);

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
    public FaceFrame frame(LivingEntity entity, int age, float partial, boolean sleeping, boolean hurt) {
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

        Lips lips = LipSync.lips(entity.getId(), partial);
        // Startled: his mouth stays a little open.
        if (e == Emotion.SURPRISED && s > 0.5F && lips == Lips.SHUT) lips = Lips.SMALL;
        return new FaceFrame(shut, look, low, b.browL, b.browR, b.line, lips);
    }

    /**
     * Where his eyes go. They're on whatever he's looking at (the server knows: the block he's breaking, you, a sheep), and get
     * there before his head does: far to the side of his face they turn, and as his head comes round they settle in the
     * middle again.
     */
    private void eyes(LivingEntity entity, int age, Emotion e) {
        if (e == Emotion.BLANK || e == Emotion.POSSESSED) {
            look = 0;
            low = false;
            return;
        }
        Vec3 eye = entity.getEyePosition();
        Vec3 you = you(eye);
        boolean canSeeYou = you != null && Math.abs(side(entity, eye, you)) < 70.0F;
        boolean talks = LipSync.time(entity.getId(), 0.0F) >= 0;
        Vec3 at = entity instanceof OriginalSteve steve ? steve.eyesOn() : null;
        // Your eyes, where they are now, not where they were when the server last said so.
        boolean onYou = at != null && you != null && at.subtract(you).horizontalDistanceSqr() < 1.2 * 1.2 && Math.abs(at.y - you.y) < 0.5;
        if (at == null && canSeeYou && (talks || lookedAt > 5)) onYou = true;
        if (onYou) at = you;

        if (onYou) {
            glanceUntil = age;
            // Nobody stares the whole time, least of all while thinking of what to say.
            if (age >= nextAside) {
                boolean jumpy = e == Emotion.AFRAID || e == Emotion.WORRIED;
                boolean thinks = e == Emotion.THINKING;
                asideUntil = age + (thinks ? 24 + random.nextInt(30) : jumpy ? 5 + random.nextInt(7) : 9 + random.nextInt(12));
                aside = random.nextBoolean() ? 1 : -1;
                nextAside = asideUntil + (thinks ? 10 + random.nextInt(20) : jumpy ? 18 + random.nextInt(30) : 90 + random.nextInt(130));
            }
        } else {
            asideUntil = age;
            nextAside = Math.max(nextAside, age + 40);
            // Busy with something else: he looks up at you now and then, if you're about.
            if (at != null && canSeeYou && eye.distanceToSqr(you) < 9 * 9 && age >= nextGlance) {
                glanceUntil = age + 9 + random.nextInt(12);
                nextGlance = glanceUntil + 70 + random.nextInt(110);
            }
            if (age < glanceUntil && canSeeYou) at = you;
        }

        int want;
        boolean down = false;
        if (age < asideUntil) {
            want = aside;
        } else if (at != null) {
            float off = side(entity, eye, at);
            // To his right is to the left of his face as you look at it. Once his eyes have turned they stay until his head is nearly there.
            int way = off > 0 ? -1 : 1;
            want = Math.abs(off) > (look == way ? 9.0F : 17.0F) ? way : 0;
            Vec3 d = at.subtract(eye);
            float pitch = (float) (-Mth.atan2(d.y, d.horizontalDistance()) * Mth.RAD_TO_DEG);
            down = pitch - entity.getXRot() > (low ? 9.0F : 18.0F) || pitch > 34.0F;
        } else {
            want = e == Emotion.THINKING ? 1 : wander;
        }
        // Eyes hop, they don't flicker.
        if ((want != look || down != low) && age - lookSince >= 3) {
            if (want != look && want != 0 && random.nextFloat() < 0.3F && age - blinkStart > 20) blinkStart = age;
            look = want;
            low = down;
            lookSince = age;
        }
    }

    /** How far to the side of his face that is, in degrees: to his right is more than 0. */
    private static float side(LivingEntity entity, Vec3 eye, Vec3 at) {
        double dx = at.x - eye.x, dz = at.z - eye.z;
        if (dx * dx + dz * dz < 0.05) return 0.0F;
        return Mth.wrapDegrees((float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F - entity.yHeadRot);
    }

    /** Your eyes, or null if you're nowhere near. */
    private static @Nullable Vec3 you(Vec3 eye) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator()) return null;
        Vec3 at = mc.player.getEyePosition();
        return at.distanceToSqr(eye) > 20 * 20 ? null : at;
    }

    /** For the tests: -1, 0 or 1, as he has them now. */
    public int looks() {
        return look;
    }

    public boolean looksDown() {
        return low;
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
