package dev.leftbehind.face;

import dev.leftbehind.entity.Herobrine;
import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.AngerStage;
import dev.leftbehind.memory.Mood;
import dev.leftbehind.memory.SteveMemory;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Steve's face and body language, decided on the server so everyone sees the same thing.
 *
 * <ul>
 *   <li>{@link #tick} works out how he looks while nothing in particular is happening (his mood: scared, sad, angry
 *       with you, empty during the lost night) from what is going on around him.</li>
 *   <li>{@link #spoke} reads each line he says and gives his face (and sometimes his hands) what goes with it.</li>
 *   <li>{@link #gesture} and {@link #feel} are for anything else that wants him to react without words.</li>
 * </ul>
 * The client does the rest by itself: blinking, where his eyes go, his mouth moving with his voice, flinching when hit.
 */
public final class Expression {
    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    private static final class Track {
        Emotion mood = Emotion.NEUTRAL;
        int moodStrength;
        long lastGesture = -1000;
        /** Crouch-back: when the nearest player last went down, and how many times in a row. */
        long lastCrouch = -1000;
        int crouches;
        boolean wasCrouching;
        long lastCrouchBack = -1000;
    }

    private Expression() {}

    // ---- for everyone else ------------------------------------------------------------

    /** He does something with his body: a nod, a shrug, a wave. Ignored if he just did one. */
    public static void gesture(Entity who, Gesture gesture) {
        gesture(who, gesture, false);
    }

    /** As above; force plays it even right after another one. */
    public static void gesture(Entity who, @Nullable Gesture gesture, boolean force) {
        if (gesture == null || !(who.level() instanceof ServerLevel level)) return;
        Track t = TRACKS.computeIfAbsent(who.getId(), k -> new Track());
        long now = level.getGameTime();
        if (!force && now - t.lastGesture < 50) return;
        t.lastGesture = now;
        send(who, new FacePayload(who.getId(), FacePayload.GESTURE, gesture.ordinal(), 100, gesture.ticks));
    }

    /** By name, for code that doesn't want to depend on the enum ("nod", "shrug", "shake_head"). */
    public static void gesture(Entity who, String name) {
        gesture(who, Gesture.byName(name));
    }

    /** His face shows this for a while (ticks), then goes back to his mood. strength 0 to 1. */
    public static void feel(Entity who, Emotion emotion, float strength, int ticks) {
        if (!(who.level() instanceof ServerLevel)) return;
        send(who, new FacePayload(who.getId(), FacePayload.FEEL, emotion.ordinal(), Math.round(clamp(strength) * 100), Math.max(1, ticks)));
    }

    // ---- what he says -----------------------------------------------------------------

    private static final Pattern LAUGH = Pattern.compile("\\b(ha(ha)+|heh+|hah)\\b");
    private static final Pattern SARCASM = Pattern.compile("\\b(oh,? great|wonderful|brilliant|of course|sure you (did|do|are)|yeah,? right|obviously|congratulations|how nice|lovely|perfect\\.|genius|what a surprise|no rush|take your time|i'?m thrilled|fantastic)\\b");
    private static final Pattern DARK = Pattern.compile("\\b(die|died|dead|grave|bury|buried|corpse|bones|funeral|last words|won'?t miss)\\b");
    private static final Pattern FEAR = Pattern.compile("\\b(run|hide|he'?s here|behind you|don'?t look|help|herobrine|something'?s (here|there|wrong)|i saw him|watching|no,? no|get away|it'?s him)\\b");
    private static final Pattern SAD = Pattern.compile("\\b(sorry|miss (you|him|her|them)|alone|gone|forgot|lost|can'?t remember|don'?t remember|used to|nobody|left behind|goodbye|i'?m tired)\\b");
    private static final Pattern ANGER = Pattern.compile("\\b(stop( it)?|why did you|don'?t touch|leave( me)?( alone)?|enough|get out|that'?s mine|you broke|i told you|hate)\\b");
    private static final Pattern WARM = Pattern.compile("\\b(thank(s| you)|glad|nice|good (job|one|idea)|love|friend|well done|you came back|welcome|happy|beautiful|i like)\\b");
    private static final Pattern THINK = Pattern.compile("\\b(hmm+|let me think|maybe|i wonder|i think|perhaps|not sure|wait\\.{0,3}|probably)\\b");
    private static final Pattern WONDER = Pattern.compile("\\b(wow|whoa|woah|oh!|what\\?!|really\\?|no way|look at that)\\b");
    private static final Pattern SHRUG = Pattern.compile("\\b(i don'?t know|dunno|no idea|whatever|who knows|beats me|doesn'?t matter|if you say so)\\b");
    private static final Pattern YES = Pattern.compile("^(yes|yeah|yep|okay|ok|sure|alright|all right|fine|got it|right)\\b");
    private static final Pattern NO = Pattern.compile("^(no|nope|nah|not now|i won'?t|i can'?t)\\b");
    private static final Pattern HELLO = Pattern.compile("^(hello|hi|hey|morning|good morning|evening|bye|see you|goodbye|there you are)\\b");
    private static final Pattern POINT = Pattern.compile("\\b(over there|that way|look,|look!|see that|up there|down there|right there)\\b");
    private static final Pattern COME = Pattern.compile("\\b(come (on|here|with me|see)|follow me|this way)\\b");
    private static final Pattern FACEPALM = Pattern.compile("\\b(seriously|ugh|again\\?|really\\.|why would you)\\b");
    private static final Pattern DISGUST = Pattern.compile("\\b(gross|disgusting|rotten|smells|yuck|eww?)\\b");

    /** Every line Steve says comes through here (from SteveVoice). tone is the line's tone if it has one (PLAIN, WARM, DRY, DARK, AFRAID, URGENT). */
    public static void spoke(Entity who, String line, @Nullable String tone) {
        if (!(who.level() instanceof ServerLevel level) || line.isBlank()) return;
        Reading r = read(line, tone);
        int ticks = dev.leftbehind.story.SteveVoice.speakingTicks(line) + 30;
        if (r.emotion != Emotion.NEUTRAL) feel(who, r.emotion, r.strength, ticks);
        if (r.gesture == null) return;
        // Not every line gets hands: that's what makes him look like a puppet.
        RandomSource random = level.getRandom();
        if (random.nextFloat() < r.gestureChance) gesture(who, r.gesture);
    }

    public static void spoke(Entity who, String line) {
        spoke(who, line, null);
    }

    /** What a line looks like on his face. Public for the tests. */
    public record Reading(Emotion emotion, float strength, @Nullable Gesture gesture, float gestureChance) {}

    public static Reading read(String line, @Nullable String tone) {
        String s = line.toLowerCase(Locale.ROOT).trim();
        boolean shout = line.endsWith("!") || line.equals(line.toUpperCase(Locale.ROOT)) && line.length() > 3 && line.chars().anyMatch(Character::isLetter);
        boolean question = s.endsWith("?");
        Emotion e = Emotion.NEUTRAL;
        float strength = 0.6F;
        Gesture g = null;
        float chance = 0.4F;

        if (tone != null) {
            switch (tone.toUpperCase(Locale.ROOT)) {
                case "WARM" -> e = Emotion.HAPPY;
                case "DRY" -> e = Emotion.SMUG;
                case "DARK" -> e = Emotion.DEADPAN;
                case "AFRAID" -> e = Emotion.AFRAID;
                default -> { }
            }
        }
        // URGENT and AFRAID can also be a guess from punctuation, so the words come first and they only fill in.
        boolean urgent = tone != null && tone.equalsIgnoreCase("URGENT");
        boolean afraid = tone != null && tone.equalsIgnoreCase("AFRAID");
        if (e == Emotion.NEUTRAL) {
            if (LAUGH.matcher(s).find()) e = Emotion.AMUSED;
            else if (FEAR.matcher(s).find()) e = Emotion.AFRAID;
            else if (SARCASM.matcher(s).find()) e = Emotion.SMUG;
            else if (ANGER.matcher(s).find()) e = Emotion.ANGRY;
            else if (DISGUST.matcher(s).find()) e = Emotion.DISGUSTED;
            else if (DARK.matcher(s).find()) e = Emotion.DEADPAN;
            else if (SAD.matcher(s).find()) e = Emotion.SAD;
            else if (WONDER.matcher(s).find()) e = Emotion.SURPRISED;
            else if (WARM.matcher(s).find()) e = Emotion.HAPPY;
            else if (THINK.matcher(s).find()) e = Emotion.THINKING;
            else if (question) e = Emotion.CURIOUS;
            else if (afraid) e = Emotion.WORRIED;
            else if (urgent) {
                e = Emotion.SURPRISED;
                strength = 0.8F;
            }
        }
        if (shout) strength = Math.min(1.0F, strength + 0.3F);
        else if (e == Emotion.CURIOUS || e == Emotion.HAPPY) strength = 0.5F;

        // Hands.
        if (HELLO.matcher(s).find()) {
            g = Gesture.WAVE;
            chance = 0.75F;
        } else if (e == Emotion.AMUSED) {
            g = s.matches(".*\\b(ha){3,}.*") || shout ? Gesture.LAUGH : Gesture.CHUCKLE;
            chance = 0.7F;
        } else if (SHRUG.matcher(s).find()) {
            g = Gesture.SHRUG;
            chance = 0.65F;
        } else if (COME.matcher(s).find()) {
            g = Gesture.BECKON;
            chance = 0.7F;
        } else if (POINT.matcher(s).find()) {
            g = Gesture.POINT;
            chance = 0.7F;
        } else if (FACEPALM.matcher(s).find() && e != Emotion.AFRAID) {
            g = Gesture.FACEPALM;
            chance = 0.45F;
        } else if (YES.matcher(s).find()) {
            g = s.startsWith("yeah, yeah") || s.startsWith("yes, yes") ? Gesture.NOD_TWICE : Gesture.NOD;
            chance = 0.7F;
        } else if (NO.matcher(s).find()) {
            g = Gesture.SHAKE_HEAD;
            chance = 0.65F;
        } else if (e == Emotion.THINKING) {
            g = Gesture.THINK;
            chance = 0.5F;
        } else if (e == Emotion.SMUG) {
            g = Gesture.SHRUG;
            chance = 0.2F;
        } else if (e == Emotion.SAD) {
            g = Gesture.SIGH;
            chance = 0.35F;
        } else if (e == Emotion.ANGRY) {
            g = shout ? Gesture.HANDS_ON_HIPS : Gesture.CROSS_ARMS;
            chance = 0.35F;
        } else if (e == Emotion.HAPPY && shout) {
            g = Gesture.CHEER;
            chance = 0.25F;
        }
        return new Reading(e, strength, g, chance);
    }

    // ---- his mood ---------------------------------------------------------------------

    /** Connects the wordless answers the rest of the mod asks for (Manners.gesture) to his body. */
    public static void register() {
        dev.leftbehind.story.Manners.gestures = (steve, what) -> gesture(steve, switch (what) {
            case "nod" -> Gesture.NOD;
            case "look" -> Gesture.LEAN_IN;
            case "shrug" -> Gesture.SHRUG;
            case "point" -> Gesture.POINT;
            case "laugh" -> Gesture.CHUCKLE;
            case "shake" -> Gesture.SHAKE_HEAD;
            case "think" -> Gesture.THINK;
            default -> Gesture.byName(what);
        });
    }

    /** From OriginalSteve.tick, on the server. */
    public static void tick(OriginalSteve steve, SteveMemory memory) {
        if (!(steve.level() instanceof ServerLevel level)) return;
        Track t = TRACKS.computeIfAbsent(steve.getId(), k -> new Track());
        crouchBack(steve, level, t);
        if (steve.tickCount % 10 != 0) return;
        // Beatboxing: his head goes with the tune, a little smile, eyes half closed.
        if (dev.leftbehind.story.Beatbox.active(steve)) send(steve, new FacePayload(steve.getId(), FacePayload.BEATBOX, 0, 100, 14));
        Emotion mood = Emotion.NEUTRAL;
        float strength = 0.0F;
        Mood m = memory.mood();
        int state = steve.getState();
        Player near = level.getNearestPlayer(steve, 16.0);
        if (state == OriginalSteve.STATE_RAMPAGE || m == Mood.RAMPAGE) {
            mood = Emotion.POSSESSED;
            strength = 1.0F;
        } else if (state == OriginalSteve.STATE_STARE) {
            mood = Emotion.BLANK;
            strength = 1.0F;
        } else if (state == OriginalSteve.STATE_COWER || state == OriginalSteve.STATE_PANIC || m == Mood.FLEEING) {
            mood = Emotion.AFRAID;
            strength = 1.0F;
        } else if (state == OriginalSteve.STATE_HURT) {
            mood = Emotion.PAIN;
            strength = 0.9F;
        } else if (m == Mood.TRAUMA) {
            mood = Emotion.SAD;
            strength = 0.9F;
        } else if (m == Mood.RETURNING) {
            mood = Emotion.BLANK;
            strength = 0.45F;
        } else if (state == OriginalSteve.STATE_SIT) {
            mood = Emotion.SAD;
            strength = 0.55F;
        } else if (herobrineNear(steve, level)) {
            mood = Emotion.AFRAID;
            strength = 0.7F;
        } else if (steve.getHealth() < steve.getMaxHealth() * 0.35F) {
            mood = Emotion.PAIN;
            strength = 0.45F;
        } else if (near != null) {
            AngerStage anger = memory.anger(near.getUUID());
            if (anger.ordinal() >= AngerStage.RESENTMENT.ordinal()) {
                mood = Emotion.ANGRY;
                strength = 0.25F + 0.15F * anger.ordinal();
            }
        }
        if (mood == Emotion.NEUTRAL && isNight(level) && steve.level().getMaxLocalRawBrightness(steve.blockPosition()) < 5) {
            mood = Emotion.WORRIED;
            strength = 0.35F;
        }
        if (mood == Emotion.NEUTRAL && isLate(level)) {
            mood = Emotion.TIRED;
            strength = 0.3F;
        }
        int s = Math.round(clamp(strength) * 100);
        // Send the mood when it changes, and now and then anyway for anyone who just came close.
        if (mood != t.mood || Math.abs(s - t.moodStrength) > 10 || steve.tickCount % 200 == 0) {
            t.mood = mood;
            t.moodStrength = s;
            send(steve, new FacePayload(steve.getId(), FacePayload.MOOD, mood.ordinal(), s, 0));
        }
    }

    /** A player crouches at him two or three times: he crouches back. Everyone who played with friends knows this one. */
    private static void crouchBack(OriginalSteve steve, ServerLevel level, Track t) {
        Player near = level.getNearestPlayer(steve, 6.0);
        if (near == null || steve.getState() != OriginalSteve.STATE_NORMAL) {
            t.crouches = 0;
            return;
        }
        long now = level.getGameTime();
        boolean crouching = near.isShiftKeyDown();
        if (crouching && !t.wasCrouching) {
            t.crouches = now - t.lastCrouch < 16 ? t.crouches + 1 : 1;
            t.lastCrouch = now;
        }
        t.wasCrouching = crouching;
        if (t.crouches >= 2 && now - t.lastCrouchBack > 60 && looksAt(near, steve)) {
            t.crouches = 0;
            t.lastCrouchBack = now;
            gesture(steve, Gesture.CROUCH_BACK, true);
        }
    }

    private static boolean looksAt(Player player, Entity at) {
        var to = at.getEyePosition().subtract(player.getEyePosition()).normalize();
        return player.getViewVector(1.0F).dot(to) > 0.9;
    }

    private static boolean herobrineNear(OriginalSteve steve, ServerLevel level) {
        for (Herobrine h : level.getEntitiesOfClass(Herobrine.class, steve.getBoundingBox().inflate(24.0))) {
            if (!h.isInvisible() && steve.hasLineOfSight(h)) return true;
        }
        return false;
    }

    private static boolean isNight(ServerLevel level) {
        long time = level.getOverworldClockTime() % 24000L;
        return time > 13000 && time < 23000;
    }

    private static boolean isLate(ServerLevel level) {
        long time = level.getOverworldClockTime() % 24000L;
        return time > 17500 && time < 22500;
    }

    private static float clamp(float f) {
        return f < 0 ? 0 : f > 1 ? 1 : f;
    }

    private static void send(Entity who, FacePayload payload) {
        for (ServerPlayer player : PlayerLookup.tracking(who)) {
            if (ServerPlayNetworking.canSend(player, FacePayload.TYPE)) ServerPlayNetworking.send(player, payload);
        }
    }

    public static void forget(Entity who) {
        TRACKS.remove(who.getId());
    }

    public static void reset() {
        TRACKS.clear();
    }
}
