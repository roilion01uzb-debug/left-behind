package dev.leftbehind.client.face;

import dev.leftbehind.client.face.FaceFrame.Brow;
import dev.leftbehind.client.face.FaceFrame.Mouth;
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
 * and wander when you are not, his mouth follows his voice, and his brows lift on the loud parts of what he says.
 */
public final class SteveFace {
    private final RandomSource random = RandomSource.create();

    // From the server.
    Emotion mood = Emotion.NEUTRAL;
    float moodStrength;
    Emotion feel = Emotion.NEUTRAL;
    float feelStrength;
    int feelUntil;
    @Nullable Gesture gesture;
    int gestureStart;

    // By itself.
    private int nextBlink = 40;
    private int blinkStart = -100;
    private boolean doubleBlink;
    private int nextSaccade;
    private int wanderX, wanderY;
    private float mouth;
    private int browFlashUntil;
    private int lookedAt;
    private float lastLevel;
    int lastSeen;
    int humUntil;

    public boolean humming(int age) {
        return age < humUntil;
    }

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
        gesture = g;
        gestureStart = age;
    }

    /** The gesture playing, or null once it is over. */
    public @Nullable Gesture gesture(int age) {
        if (gesture != null && age - gestureStart > gesture.ticks) gesture = null;
        return gesture;
    }

    /** Ticks into the gesture. */
    public float gestureTime(int age, float partial) {
        return age - gestureStart + partial;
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
            float r = random.nextFloat();
            if (jumpy) {
                wanderX = random.nextInt(5) - 2;
                wanderY = random.nextInt(3) - 1;
            } else if (r < 0.55F) {
                wanderX = 0;
                wanderY = 0;
            } else {
                wanderX = random.nextInt(5) - 2;
                wanderY = random.nextFloat() < 0.25F ? random.nextInt(3) - 1 : 0;
            }
            nextSaccade = age + (jumpy ? 6 + random.nextInt(14) : 25 + random.nextInt(70));
            // A big look away often comes with a blink.
            if (Math.abs(wanderX) == 2 && random.nextFloat() < 0.3F && blinks(e) && age - blinkStart > 20) blinkStart = age;
        }
        // You stand in front of him and look at him: after a moment, the little lift of the brows that says "hm?"
        if (youLookAtHim(entity) && e == Emotion.NEUTRAL) {
            if (++lookedAt == 40) browFlashUntil = age + 7;
        } else {
            lookedAt = 0;
        }
        float level = LipSync.level(entity.getId(), 0.0F);
        // A loud word after a quiet one lifts the brows for a moment.
        if (level > 0.85F && lastLevel < 0.5F && random.nextFloat() < 0.35F) browFlashUntil = age + 5;
        lastLevel = level;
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
    public FaceFrame frame(LivingEntity entity, int age, float partial, float headYaw, float headPitch, boolean sleeping, boolean hurt) {
        Emotion e = emotion(age);
        float s = strength(age);
        if (hurt) {
            e = Emotion.PAIN;
            s = 1.0F;
        }
        Base b = base(e, s);
        if (humming(age) && e == Emotion.NEUTRAL) b = new Base(2, 0, 0, false, 2, Brow.NONE, Brow.NONE, Mouth.SMILE, true);
        int eyes = b.eyes;
        // Blink: half, shut, (shut), half.
        float bt = age - blinkStart + partial;
        int blinkLen = e == Emotion.TIRED ? 6 : 4;
        if (doubleBlink && bt >= blinkLen + 2 && bt < blinkLen * 2 + 2) bt -= blinkLen + 2;
        if (bt >= 0 && bt < blinkLen) {
            int shut = bt < 1 || bt >= blinkLen - 1 ? 2 : 0;
            eyes = Math.min(eyes, shut);
        }
        if (sleeping) eyes = 0;

        // Where he looks.
        int lookX = b.lookX, lookY = b.lookY;
        if (!b.fixedLook) {
            int[] you = towardsYou(entity, headYaw, headPitch);
            boolean talkingToYou = LipSync.speaking(entity.getId()) || lookedAt > 0;
            if (you != null && (talkingToYou || age % 160 < 110)) {
                lookX = you[0];
                lookY = you[1];
            } else {
                lookX = Mth.clamp(lookX + wanderX, -2, 2);
                lookY = Mth.clamp(lookY + wanderY, -1, 1);
            }
            if (e == Emotion.AFRAID && s > 0.6F && random.nextFloat() < 0.25F) lookX = Mth.clamp(lookX + random.nextInt(3) - 1, -2, 2);
        }

        // The mouth: closes fast, opens a little slower, so it doesn't flicker.
        float level = LipSync.level(entity.getId(), partial);
        mouth = level > mouth ? mouth + (level - mouth) * 0.7F : mouth + (level - mouth) * 0.5F;
        int open = mouth > 0.62F ? 3 : mouth > 0.36F ? 2 : mouth > 0.12F ? 1 : 0;
        if (e == Emotion.SURPRISED && open == 0 && s > 0.5F) open = 0;

        Brow bl = b.browL, br = b.browR;
        if (age < browFlashUntil && bl == Brow.NONE && br == Brow.NONE) bl = br = Brow.UP;
        return new FaceFrame(eyes, lookX, lookY, b.pupil, bl, br, b.mouth, open, b.squint);
    }

    /** Where you are from his eyes, in pupil steps, or null if you're not in front of him. */
    private static int @Nullable [] towardsYou(LivingEntity entity, float headYaw, float headPitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null || mc.gameRenderer.mainCamera() == null) return null;
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        Vec3 eye = entity.getEyePosition();
        Vec3 d = cam.subtract(eye);
        if (d.lengthSqr() > 20 * 20 || d.lengthSqr() < 0.01) return null;
        float yawTo = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90.0F;
        float pitchTo = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
        float dy = Mth.wrapDegrees(yawTo - headYaw);
        float dp = pitchTo - headPitch;
        if (Math.abs(dy) > 55) return null;
        // You to his right (your left, looking at him): his pupils go to your left.
        int x = Mth.clamp(Math.round(-dy / 18.0F), -2, 2);
        int y = dp < -14 ? 1 : dp > 16 ? -1 : 0;
        return new int[] {x, y};
    }

    private record Base(int eyes, int lookX, int lookY, boolean fixedLook, int pupil, Brow browL, Brow browR, Mouth mouth, boolean squint) {}

    private static Base base(Emotion e, float s) {
        boolean strong = s >= 0.6F;
        return switch (e) {
            case HAPPY -> new Base(3, 0, 0, false, 2, Brow.NONE, Brow.NONE, strong ? Mouth.GRIN : Mouth.SMILE, s >= 0.8F);
            case AMUSED -> new Base(2, 0, 0, false, 2, Brow.NONE, Brow.NONE, Mouth.GRIN, true);
            case SMUG -> new Base(2, 0, 0, false, 2, Brow.LOW, Brow.UP, Mouth.SMIRK, false);
            case DEADPAN -> new Base(2, 0, 0, false, 2, Brow.LOW, Brow.LOW, strong ? Mouth.SMIRK : Mouth.FLAT, false);
            case CURIOUS -> new Base(3, 0, 0, false, 2, strong ? Brow.UP : Brow.NONE, Brow.UP, Mouth.NEUTRAL, false);
            case SURPRISED -> new Base(4, 0, 0, false, 2, Brow.UP, Brow.UP, strong ? Mouth.O : Mouth.NEUTRAL, false);
            case AFRAID -> new Base(strong ? 4 : 3, 0, 0, false, s > 0.9F ? 1 : 2, Brow.SAD, Brow.SAD, strong ? Mouth.GRIMACE : Mouth.FLAT, false);
            case WORRIED -> new Base(3, 0, 0, false, 2, Brow.SAD, Brow.SAD, Mouth.FLAT, false);
            case SAD -> new Base(2, 0, -1, false, 2, Brow.SAD, Brow.SAD, Mouth.FROWN, false);
            case ANGRY -> new Base(strong ? 2 : 3, 0, 0, false, 2, Brow.ANGRY, Brow.ANGRY, strong ? Mouth.TIGHT : Mouth.FLAT, false);
            case TIRED -> new Base(2, 0, 0, false, 2, Brow.NONE, Brow.NONE, Mouth.NEUTRAL, false);
            case THINKING -> new Base(3, 2, 1, true, 2, Brow.LOW, Brow.UP, Mouth.SIDEWAYS, false);
            case PAIN -> new Base(strong ? 0 : 1, 0, 0, true, 2, Brow.SAD, Brow.SAD, Mouth.GRIMACE, true);
            case BLANK -> new Base(3, 0, 0, true, 2, Brow.NONE, Brow.NONE, Mouth.NEUTRAL, false);
            case POSSESSED -> new Base(4, 0, 0, true, 1, Brow.NONE, Brow.NONE, Mouth.WRONG_SMILE, false);
            case DISGUSTED -> new Base(2, 0, 0, false, 2, Brow.ANGRY, Brow.LOW, Mouth.SNEER, false);
            default -> new Base(3, 0, 0, false, 2, Brow.NONE, Brow.NONE, Mouth.NEUTRAL, false);
        };
    }
}
