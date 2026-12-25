package dev.leftbehind.dream;

import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.talk.VoiceIndex;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Everything said at the end: the middle, the choice, and the six endings. Written down here, never made up by the
 * optional AI. Each line is said in its speaker's own recorded voice (see tools/make_voice.py, which reads this
 * file the way it reads Testimony.java).
 */
public final class Script {
    public enum Voice {
        STEVE, HEROBRINE, ALEX, RANA, BLACK_STEVE, BEAST_BOY, CARTOGRAPHER;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public String speakerName() {
            return switch (this) {
                case STEVE -> "Steve";
                case HEROBRINE -> "???";
                case ALEX -> "Alex";
                case RANA -> "Rana";
                case BLACK_STEVE -> "Black Steve";
                case BEAST_BOY -> "Beast Boy";
                case CARTOGRAPHER -> "The Cartographer";
            };
        }

        public int color() {
            return switch (this) {
                case STEVE -> SteveVoice.STEVE_COLOR;
                case HEROBRINE -> SteveVoice.HEROBRINE_COLOR;
                case ALEX -> 0xF2A65A;
                case RANA -> Witnesses.Who.RANA.color;
                case BLACK_STEVE -> Witnesses.Who.BLACK_STEVE.color;
                case BEAST_BOY -> Witnesses.Who.BEAST_BOY.color;
                case CARTOGRAPHER -> Witnesses.Who.CARTOGRAPHER.color;
            };
        }
    }

    /** A line (voice and text), or a cue (voice null) for something that happens between lines. Pause: ticks after it. */
    public record Line(@Nullable Voice voice, String text, int pause) {
        public boolean isCue() {
            return voice == null;
        }
    }

    private static Line line(Voice voice, String text) {
        return new Line(voice, text, 14);
    }

    private static Line line(Voice voice, String text, int pause) {
        return new Line(voice, text, pause);
    }

    private static Line cue(String what, int pause) {
        return new Line(null, what, pause);
    }

    private Script() {}

    // ---- the middle -------------------------------------------------------------------------------------

    /** Steve and the players arrive where the walls cross. He is already there, and so are they. */
    public static final List<Line> MIDDLE = List.of(
            cue("arrive", 60),
            line(Voice.HEROBRINE, "Look at them.", 30),
            line(Voice.STEVE, "Let them go."),
            line(Voice.HEROBRINE, "You said that before."),
            line(Voice.STEVE, "I don't remember."),
            line(Voice.HEROBRINE, "Of course you don't.", 20),
            cue("fragments", 100),
            line(Voice.HEROBRINE, "You build. You lose. You remember. And then you do it all again."),
            line(Voice.STEVE, "What do you want?"),
            line(Voice.HEROBRINE, "For there to be no next time.", 40),
            line(Voice.HEROBRINE, "Every world he ever lived in ended. Every friend he made was taken out, or walked away. I kept them. Somebody had to."),
            line(Voice.HEROBRINE, "He forgets, and builds again, and it happens again. I am the only one who remembers all of it.", 20),
            cue("offer", 20),
            line(Voice.HEROBRINE, "You've seen it now. Help me end it, and he never has to lose anything again.", 30),
            cue("look", 30));

    /** What Steve says when he turns to you, from the strongest thing between you. */
    public static final Line LOOK_ROSE = line(Voice.STEVE, "You brought one of her roses. ...she used to do that. So nobody would get lost.");
    public static final Line LOOK_PROMISE = line(Voice.STEVE, "You said you'd still be there when I woke up. You were. Every time.");
    public static final Line LOOK_LAKE = line(Voice.STEVE, "You sat with me by the water. You didn't have to. You just did.");
    public static final Line LOOK_NAME = line(Voice.STEVE, "I know your name. I learned it out there, not in here. He didn't give me that one.");
    public static final Line LOOK_NONE = line(Voice.STEVE, "I don't know what you are to me yet. ...I'd like to find out.");

    // ---- the endings, at the middle -------------------------------------------------------------------

    /** You stand with him, and he chooses tomorrow. The other one won't have it (see {@link LastFight}). */
    public static final List<Line> STANDS = List.of(
            line(Voice.STEVE, "I think... I want to see what happens tomorrow.", 40),
            line(Voice.HEROBRINE, "There is no tomorrow. There is only next time."),
            line(Voice.STEVE, "Then I want to see what next time is like. With them.", 30),
            line(Voice.HEROBRINE, "No. I'll write this one myself.", 20),
            cue("fight", 10));

    /** True ending, once he's beaten. */
    public static final List<Line> TOMORROW = List.of(
            line(Voice.STEVE, "I can't bring the others back. I know that now. But I'm not leaving anyone else behind.", 30),
            cue("farewells", 20),
            line(Voice.RANA, "Go on, Steve. We'll look after the roses."),
            line(Voice.BLACK_STEVE, "Go. The bridge will hold."),
            line(Voice.BEAST_BOY, "Run. You were always slow. Run anyway.", 30),
            line(Voice.HEROBRINE, "You'll forget this."),
            line(Voice.STEVE, "Then they'll remind me.", 30),
            cue("release", 120));

    /** The secret ending adds one question, asked in the word a player taught him. */
    public static final List<Line> BEFORE_THE_SEED = List.of(
            cue("farewells", 20),
            line(Voice.RANA, "Go on, Steve. We'll look after the roses."),
            line(Voice.BLACK_STEVE, "Go. The bridge will hold."),
            line(Voice.BEAST_BOY, "Run. You were always slow. Run anyway.", 30),
            line(Voice.STEVE, "Wait. One more thing. Someone taught me how to ask it."),
            line(Voice.STEVE, "What was here before the seed?", 60),
            line(Voice.HEROBRINE, "...", 40),
            line(Voice.HEROBRINE, "Who taught you that word?"),
            line(Voice.HEROBRINE, "Don't go looking for it. It isn't a place. It was counting long before I had a face.", 30),
            cue("withdraw", 120));

    // ---- the last fight -----------------------------------------------------------------------------------

    /** He has all of his commands, and nothing hurts him. Steve used to have something like that. */
    public static final List<Line> FIGHT_BEGINS = List.of(
            line(Voice.STEVE, "He writes it and it happens. You can't fight that. I could do it once. I just have to remember how.", 10),
            line(Voice.STEVE, "The house. The tree. The bridge. The roses. There's a piece of it in each one. Go! I'll keep him looking at me."));

    /** One for each piece of the old world you reach: whoever it belonged to tells him what he used to be. */
    public static final Line WORD_ROSES = line(Voice.RANA, "You wrote these, Steve. I asked for something red, and you typed one word, and there they were.");
    public static final Line WORD_BRIDGE = line(Voice.BLACK_STEVE, "The bridge fell and it didn't. You said a word and it stayed up. I was standing on it.");
    public static final Line WORD_TREE = line(Voice.BEAST_BOY, "You said it was cheating. You made me promise not to tell anybody you could do it.");
    public static final Line WORD_HOUSE = line(Voice.CARTOGRAPHER, "It is on the first map. Two people drew this world. Only one of them kept the pen.");
    public static final Line GOT_ONE = line(Voice.STEVE, "I remember that. Keep going!");
    public static final Line GOT_TWO = line(Voice.STEVE, "That's two. My hands feel strange.");
    public static final Line GOT_THREE = line(Voice.STEVE, "One more. He knows. Hurry!");

    /** Steve gets it back, and uses it once. */
    public static final List<Line> POWER = List.of(
            line(Voice.STEVE, "I remember. It was never his. It was ours.", 20),
            line(Voice.HEROBRINE, "Put it down."),
            line(Voice.STEVE, "One word. That's all I want. Then nobody gets to do this any more.", 10),
            cue("deop", 120),
            line(Voice.HEROBRINE, "What did you do?", 20),
            line(Voice.STEVE, "You're just a player now. Like us."),
            cue("arm", 10),
            line(Voice.HEROBRINE, "I was better than both of you before I ever had it.", 10),
            cue("duel", 10));

    /** On his knees. */
    public static final List<Line> BEATEN = List.of(
            line(Voice.HEROBRINE, "Go on, then. Finish it. That's how it always goes.", 20),
            line(Voice.STEVE, "No. That's how it starts again.", 30));

    /** In the duel, when they happen. */
    public static final List<Line> HIM_HITS = List.of(line(Voice.HEROBRINE, "Too slow."), line(Voice.HEROBRINE, "Again."), line(Voice.HEROBRINE, "You swing too early."),
            line(Voice.HEROBRINE, "I have done this more times than you have slept."));
    public static final List<Line> HIM_HURT = List.of(line(Voice.HEROBRINE, "Good. That one was good."), line(Voice.HEROBRINE, "I had forgotten what that feels like."),
            line(Voice.HEROBRINE, "Is that all of it?"));
    public static final List<Line> STEVE_CALLS = List.of(line(Voice.STEVE, "He goes left after he jumps!"), line(Voice.STEVE, "Keep your shield up!"),
            line(Voice.STEVE, "I've got him, go!"), line(Voice.STEVE, "He's getting tired. I can see it!"));
    public static final Line HE_EATS = line(Voice.STEVE, "He's eating! Don't let him!");
    public static final Line HE_BLOCKS = line(Voice.STEVE, "He's hiding behind the shield. Use an axe!");
    /** You came without a sword, and he can still write one more thing. */
    public static final Line TAKE_THESE = line(Voice.STEVE, "Here. I wrote you something to hit him with.");
    /** While Herobrine still has his commands: Steve gets in his way. */
    public static final List<Line> STEVE_SHOVES = List.of(line(Voice.STEVE, "Not them. Look at me!"), line(Voice.STEVE, "Get away from them!"),
            line(Voice.STEVE, "I'm the one you want. I'm right here!"));
    public static final Line YOU_FELL = line(Voice.STEVE, "Get up. Get up! I'm not doing this without you.");

    /** It's All a Dream: he can't get there. Not this time. */
    public static final List<Line> DREAM = List.of(
            line(Voice.STEVE, "I... I don't know what I want. I can't remember what I'm supposed to want.", 40),
            line(Voice.HEROBRINE, "No. You never can."),
            line(Voice.HEROBRINE, "Then we begin again. Like always.", 30),
            cue("white", 100));

    /** One With Him: you take some of it. */
    public static final List<Line> ONE_WITH_HIM = List.of(
            line(Voice.STEVE, "You want to carry some of it? It's heavy. ...are you sure?", 30),
            line(Voice.STEVE, "Then don't let go. Whatever you see, don't let go.", 20),
            cue("memories", 260),
            line(Voice.HEROBRINE, "Then you'll carry it with him. Every time you close your eyes."),
            line(Voice.STEVE, "It's quieter with two.", 30),
            cue("release", 120));

    /** Left Behind: you walk away. */
    public static final List<Line> LEFT_BEHIND = List.of(
            line(Voice.STEVE, "...oh.", 40),
            line(Voice.STEVE, "You're going. It's okay. Everyone does. I'm used to it.", 30),
            line(Voice.HEROBRINE, "They always leave.", 30),
            cue("leave", 80));

    /** Nothing Left: you help him. */
    public static final List<Line> NOTHING_LEFT = List.of(
            line(Voice.HEROBRINE, "Good.", 30),
            line(Voice.STEVE, "...you too?", 30),
            line(Voice.STEVE, "I thought you were different. I thought this time..."),
            line(Voice.HEROBRINE, "There is no this time. There is no next time. There is nothing.", 30),
            cue("taken", 140));

    // ---- after: back in the overworld ------------------------------------------------------------------

    /** True ending, the next morning: someone walks up from the hill. */
    public static final List<Line> MORNING = List.of(
            line(Voice.STEVE, "It's morning. ...it's actually morning.", 40),
            cue("alex", 40));

    public static final List<Line> ALEX = List.of(
            line(Voice.ALEX, "Hello? Sorry, I didn't mean to scare you. I saw the smoke from your fire.", 20),
            line(Voice.STEVE, "...hi."),
            line(Voice.ALEX, "I've been walking for days. I don't even remember where I started. Is it okay if I sit here a while?", 20),
            line(Voice.STEVE, "Yes. Stay. ...stay as long as you want. I'm Steve."),
            line(Voice.ALEX, "Alex.", 40),
            line(Voice.STEVE, "Did you hear that? Tomorrow's already here.", 40),
            cue("end", 20));

    /** Alex, now and then, once she has stayed. She never asks him about before. */
    public static final List<Line> ALEX_IDLE = List.of(
            line(Voice.ALEX, "You can see for miles from up here."),
            line(Voice.ALEX, "I found some wheat growing wild down by the river. I'll show you tomorrow."),
            line(Voice.ALEX, "Do you always talk to the sheep? ...no, it's nice."),
            line(Voice.ALEX, "I don't really remember where I came from. I think that's all right."),
            line(Voice.ALEX, "Morning again. I could get used to this."),
            line(Voice.ALEX, "Who planted the roses? They're lovely."),
            line(Voice.ALEX, "If you build a bigger table, I'll make something to put on it."));

    /** The first thing he says in the new world. */
    public static final Line GOOD_MORNING = line(Voice.STEVE, "Good morning! ...why are you looking at me like that?");
    /** The one thing that got through the reset. */
    public static final Line KNOWS_NAME = line(Voice.STEVE, "I know your name. Nobody told me. ...that's strange, isn't it?");
    public static final Line KNOWS_TOMORROW = line(Voice.STEVE, "Tomorrow. I like that word. Did you teach me that? I feel like you taught me that.");

    public static final Line ONE_AFTER = line(Voice.STEVE, "When you remember something that isn't yours, tell me. It's probably mine.");
    public static final Line LEFT_WAITS = line(Voice.STEVE, "I'll wait. Somebody should.");

    /** What comes back to a player who carries part of him (One With Him). */
    public static final List<Line> ECHOES = List.of(
            line(Voice.RANA, "Steve? Is that you? Your hands are cold."),
            line(Voice.BLACK_STEVE, "Hold the door! Somebody hold the door!"),
            line(Voice.BEAST_BOY, "He's on the hill again. Don't look at him. Just keep drawing."),
            line(Voice.STEVE, "I'll come back for you. All of you. I promise."),
            line(Voice.RANA, "The roses are open today. Come and see."),
            line(Voice.STEVE, "Wheat first. It's the only seed we have."));

    // ---- saying it ----------------------------------------------------------------------------------------

    /** Who is in a scene: who says each voice's lines (null: they're heard, not seen), and what each cue does. */
    public interface Cast {
        @Nullable Entity speaker(Voice voice);

        List<ServerPlayer> audience();

        void cue(String what);
    }

    /** Plays a list of lines in order, each when the last one has been said. */
    public static final class Runner {
        private final List<Line> lines;
        private int index;
        private long nextAt;

        public Runner(List<Line> lines, long now) {
            this.lines = new ArrayList<>(lines);
            this.nextAt = now + 10;
        }

        public boolean done() {
            return index >= lines.size();
        }

        /** Returns true once everything has been said. */
        public boolean tick(long now, Cast cast) {
            if (now < nextAt) return false;
            for (Voice v : Voice.values()) {
                Entity e = cast.speaker(v);
                if (e != null && SteveVoice.isSpeaking(e)) return false;
            }
            // Done only once the last thing said has finished being said.
            if (done()) return true;
            Line line = lines.get(index++);
            if (line.isCue()) {
                cast.cue(line.text());
                nextAt = now + line.pause();
                return false;
            }
            say(line, cast);
            int heard = cast.speaker(line.voice()) == null ? VoiceIndex.ticks(VoiceIndex.sound(line.voice().key(), line.text())) : 0;
            nextAt = now + Math.max(heard, cast.speaker(line.voice()) == null ? SteveVoice.speakingTicks(line.text()) : 0) + line.pause();
            return false;
        }
    }

    public static void say(Line line, Cast cast) {
        Voice v = line.voice();
        if (v == null) return;
        Entity e = cast.speaker(v);
        speaking = true;
        if (e != null) {
            if (v == Voice.STEVE) SteveVoice.steve(e, line.text());
            else SteveVoice.sayAs(e, v.speakerName(), v.color(), line.text(), v.key());
        } else {
            for (ServerPlayer p : cast.audience()) SteveVoice.whisperAs(p, null, v.speakerName(), v.color(), line.text(), v.key());
        }
        speaking = false;
    }

    private static boolean speaking;

    /** What's being said right now is from the script. */
    public static boolean speaking() {
        return speaking;
    }
}
