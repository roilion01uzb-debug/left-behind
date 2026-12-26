package dev.leftbehind.story;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.util.RandomSource;
import org.jspecify.annotations.Nullable;

/**
 * When Steve opens his mouth without being asked. He is quiet company: he looks, he nods, he beatboxes, and now and then he
 * says one thing about what's in front of him. He remembers what he has already said, so he doesn't say it twice.
 * What he answers when you talk to him, and the scenes of the story, don't come through here.
 */
public final class Manners {
    /** Why he'd say something. The number is how much of his silence has to be over first: 0 doesn't wait for it. */
    public enum Why {
        /** You're about to get hurt and you may not have seen it. */
        WARNING(0f),
        /** Something you have to know, or an answer to what you just did to him. */
        NEED(0f),
        /** The story: Herobrine is near, or something of his is. */
        STORY(0.15f),
        /** A dry word about something that just happened to you. It's only funny right then. */
        QUIP(0.35f),
        /** Something he sees. */
        REMARK(1f),
        /** Something he is doing himself. Once per kind of work, in his whole life. */
        WORK(1.2f),
        /** Nothing happened. He was only thinking. */
        THOUGHT(1.8f);

        final float share;

        Why(float share) {
            this.share = share;
        }
    }

    /** How a line is meant. For his face and his hands (see SteveVoice). */
    public enum Tone { PLAIN, WARM, DRY, DARK, AFRAID, URGENT }

    /** How long he is quiet between two things nobody asked him about: four to nine minutes, drawn again every time. */
    private static final int LEAST_QUIET = 20 * 60 * 4;
    private static final int MOST_QUIET = 20 * 60 * 9;
    /** After this long he has forgotten that he said it: twenty hours of playing. */
    private static final long FORGOTTEN = 20L * 60 * 60 * 20;
    /** In the story he may repeat himself sooner, but not in the same evening. */
    private static final long STALE = 20L * 60 * 90;

    /** Even what you have to know, you have heard for a while. Only a warning is as good the second time. */
    private static final long HEARD = 20L * 60 * 40;

    /** What he does instead of talking: "nod", "look", "shrug", "point", "laugh", "shake", "think". Connected by the part that moves him. */
    public static BiConsumer<OriginalSteve, String> gestures = (steve, what) -> { };

    private Manners() {}

    // ---- may he? ---------------------------------------------------------------------------------------

    /** Says one of the lines, if this is a moment for it and there is one he hasn't said. Returns true if he spoke. */
    public static boolean speak(OriginalSteve steve, Why why, String key, int cooldownSeconds, String... lines) {
        return speak(steve, why, key, cooldownSeconds, "", "", List.of(lines));
    }

    /** The same with words of the moment (a name) around it, which are only written: the recording says the rest. */
    static boolean speak(OriginalSteve steve, Why why, String key, int cooldownSeconds, String before, String after, List<String> lines) {
        SteveMemory memory = steve.memory();
        if (memory == null || lines.isEmpty()) return false;
        long now = steve.level().getGameTime();
        if (!moment(memory, why, now)) return false;
        String line = choose(memory, why, lines, steve.getRandom(), now);
        if (line == null || !memory.cooldown("remark_" + key, now, cooldownSeconds * 20L)) return false;
        spoke(memory, why, now, steve.getRandom());
        SteveVoice.steve(steve, before + line + after, line);
        return true;
    }

    /** Is this a moment for it? Nobody is talking, and he has been quiet long enough for how much it matters. */
    static boolean moment(SteveMemory memory, Why why, long now) {
        if (why != Why.WARNING && dev.leftbehind.talk.Talk.inConversation(now)) return false;
        long since = now - memory.counter("spoke_at");
        if (memory.counter("spoke_at") > 0 && since < (why == Why.WARNING ? 30 : 20 * 8)) return false;
        if (why.share == 0f) return true;
        if (now < memory.counter("hush_until") && why != Why.STORY) return false;
        if (why != Why.STORY && memory.counter("spoke_at") > 0 && since < 20 * 25) return false;
        return memory.counter("remarked_at") == 0 || now - memory.counter("remarked_at") >= (long) (quiet(memory) * why.share);
    }

    /** True if he could make a remark now: for the things he starts with you (a game, something to show you). */
    public static boolean free(OriginalSteve steve) {
        SteveMemory memory = steve.memory();
        return memory != null && moment(memory, Why.REMARK, steve.level().getGameTime());
    }

    private static long quiet(SteveMemory memory) {
        long drawn = memory.counter("quiet_for");
        long quiet = drawn == 0 ? LEAST_QUIET : drawn;
        // "You talk too much." He remembers that too.
        long asked = memory.counter("talk_less");
        return asked > 0 ? quiet * 3 : asked < 0 ? quiet / 2 : quiet;
    }

    /** He just said something nobody asked for: the silence starts again. Warnings and what you have to know don't count. */
    public static void spoke(OriginalSteve steve, Why why) {
        SteveMemory memory = steve.memory();
        if (memory != null) spoke(memory, why, steve.level().getGameTime(), steve.getRandom());
    }

    private static void spoke(SteveMemory memory, Why why, long now, RandomSource random) {
        if (why.share == 0f) return;
        memory.setCounter("remarked_at", now);
        memory.setCounter("quiet_for", LEAST_QUIET + random.nextInt(MOST_QUIET - LEAST_QUIET));
    }

    // ---- what he has said already --------------------------------------------------------------------------

    private static String mark(String line) {
        return "said:" + Integer.toHexString(line.hashCode());
    }

    /** Called for every line of his, wherever it comes from. */
    static void remember(SteveMemory memory, String line, long now) {
        memory.setCounter(mark(line), Math.max(1, now));
        memory.setCounter("spoke_at", Math.max(1, now));
    }

    public static boolean said(SteveMemory memory, String line) {
        return memory.counter(mark(line)) > 0;
    }

    /** True if he never said it, or so long ago that nobody would notice. */
    public static boolean fresh(SteveMemory memory, String line, long now) {
        long last = memory.counter(mark(line));
        return last == 0 || now - last > FORGOTTEN;
    }

    private static @Nullable String choose(SteveMemory memory, Why why, List<String> lines, RandomSource random, long now) {
        if (why == Why.WORK) {
            for (String line : lines) if (said(memory, line)) return null;
        }
        String line = freshest(memory, random, lines);
        long last = memory.counter(mark(line));
        if (last == 0 || why == Why.WARNING) return line;
        return now - last > (why == Why.NEED ? HEARD : why == Why.STORY ? STALE : FORGOTTEN) ? line : null;
    }

    /** One he hasn't said yet, or else the one he said longest ago. */
    static String freshest(SteveMemory memory, RandomSource random, List<String> lines) {
        List<String> best = new ArrayList<>();
        long oldest = Long.MAX_VALUE;
        for (String line : lines) {
            long at = memory.counter(mark(line));
            if (at > oldest) continue;
            if (at < oldest) best.clear();
            oldest = at;
            best.add(line);
        }
        return best.get(random.nextInt(best.size()));
    }

    // ---- without words -------------------------------------------------------------------------------------

    /** He saw it, and that's all. */
    public static void gesture(OriginalSteve steve, String what) {
        gestures.accept(steve, what);
    }

    // ---- what you ask of him ---------------------------------------------------------------------------------

    /** "Be quiet": nothing he doesn't have to say, for a while. */
    public static void hush(SteveMemory memory, long now, int ticks) {
        memory.setCounter("hush_until", now + ticks);
    }

    /** "You talk too much" (1), "you can talk" (0), "you're so quiet" (-1). */
    public static void talkative(SteveMemory memory, int less) {
        memory.setCounter("talk_less", less);
        memory.setCounter("hush_until", 0);
    }

    /** For tests: as if he had been quiet for hours. */
    public static void rested(SteveMemory memory) {
        memory.setCounter("remarked_at", 0);
        memory.setCounter("spoke_at", 0);
        memory.setCounter("hush_until", 0);
    }

    /** For tests of what he says, not of how often: the silence between two remarks is always over. */
    public static void eager(SteveMemory memory) {
        memory.setCounter("remarked_at", 0);
        memory.setCounter("hush_until", 0);
    }

    /** For tests: as if he had never said a word. */
    public static void forget(SteveMemory memory) {
        memory.counters.keySet().removeIf(key -> key.startsWith("said:"));
        rested(memory);
    }
}
