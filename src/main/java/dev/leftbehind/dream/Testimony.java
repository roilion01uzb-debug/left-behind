package dev.leftbehind.dream;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Everything the witnesses say, word for word. This is canon: it is written here and recorded, and the optional AI
 * never adds to it or changes it. tools/make_voice.py reads the line(...) calls in this file to record them, each
 * in the voice of whoever says it.
 *
 * <p>A cue(...) is not said: it is something that happens at that point in the scene (a gift, a figure at the edge
 * of the trees).
 */
public final class Testimony {
    public enum Voice {
        STEVE, RANA, BLACK_STEVE, BEAST_BOY, CARTOGRAPHER,
        /** The same people with him behind their eyes: their voice, with his under it. */
        RANA_P, BLACK_STEVE_P, BEAST_BOY_P, CARTOGRAPHER_P
    }

    public record Line(@Nullable Voice voice, String text) {
        public boolean isCue() {
            return voice == null;
        }
    }

    private static Line line(Voice voice, String text) {
        return new Line(voice, text);
    }

    private static Line cue(String what) {
        return new Line(null, what);
    }

    private Testimony() {}

    // ---- Rana: the one who waited -----------------------------------------------------------------------

    public static final List<Line> RANA_TELLS = List.of(
            line(Voice.RANA, "Steve?"),
            line(Voice.STEVE, "...Rana."),
            line(Voice.RANA, "You look the same. I don't think I do. There's no water here to look in."),
            line(Voice.STEVE, "I'm sorry. I left you. I left all of you."),
            line(Voice.RANA, "Is that what you've been carrying, all this time?"),
            line(Voice.RANA, "Sit with me. The roses can hear us. They always could."),
            line(Voice.RANA, "The day the ground went quiet, you said you'd come back with food. Wheat, and the seeds from the farm."),
            line(Voice.STEVE, "And I didn't. I never came back."),
            line(Voice.RANA, "You did. Three times. I watched you from the well. You kept walking into the same place and coming out somewhere else."),
            line(Voice.RANA, "The path didn't lead home any more. It wasn't you. It was the path."),
            line(Voice.STEVE, "...I don't remember that."),
            line(Voice.RANA, "I know. Something took that part, and left you the rest."),
            line(Voice.RANA, "You always thought you left us behind, Steve. But you went looking for a way to bring us home."),
            line(Voice.RANA, "I never blamed you. Not once. Not even at the end."),
            line(Voice.STEVE, "Rana..."),
            cue("gift"),
            line(Voice.RANA, "Here. I kept this for when you came back."),
            line(Voice.STEVE, "It still opens.")
    );

    public static final List<Line> RANA_TURNS = List.of(
            line(Voice.RANA_P, "You promised you would come back."),
            line(Voice.RANA_P, "You promised."),
            line(Voice.STEVE, "Rana? What's wrong with your eyes?"),
            line(Voice.RANA_P, "You left the door open, Steve. He came in through it."),
            line(Voice.RANA_P, "I waited by the well until there was no well."),
            line(Voice.STEVE, "That's not her. That isn't how she talks. Rana, look at me!")
    );

    public static final List<Line> RANA_HINTS = List.of(
            line(Voice.STEVE, "I can't. I can't hit her. Don't make me."),
            line(Voice.STEVE, "The roses. She always knew the roses. Give her one."),
            line(Voice.STEVE, "She'd know the locket. Show her the locket.")
    );

    public static final List<Line> RANA_FREED = List.of(
            line(Voice.RANA, "...Steve? I was saying things. They weren't mine."),
            line(Voice.RANA, "He was in the house before any of us. Under the floor, in the dark between the boards. He listened to us every night."),
            line(Voice.RANA, "Don't let him tell you what happened. He'll tell it so it's your fault. It never was."),
            line(Voice.STEVE, "I won't. I promise. ...I mean it, this time.")
    );

    public static final List<Line> RANA_HELD = List.of(
            line(Voice.RANA, "Let go... no. Don't let go. Not yet. Not until he's gone."),
            line(Voice.RANA, "...He's gone. I'm tired, Steve. I'm going to sit with the roses for a while.")
    );

    public static final List<Line> RANA_IDLE = List.of(
            line(Voice.RANA, "The roses are opening again. Did you see?"),
            line(Voice.RANA, "Tell the others I'm here. If you find them.")
    );

    public static final List<Line> RANA_ALONE = List.of(
            line(Voice.RANA, "Where is he? Bring him here. I want to say it to him, not to you.")
    );

    // ---- Black Steve: the one who held the door -----------------------------------------------------------

    public static final List<Line> BLACK_STEVE_TELLS = List.of(
            line(Voice.BLACK_STEVE, "Mind the edge. It doesn't stop where it looks like it stops."),
            line(Voice.STEVE, "You nearly finished it."),
            line(Voice.BLACK_STEVE, "Nearly is what this place is made of."),
            line(Voice.BLACK_STEVE, "When the world started coming apart, we made a plan. You don't remember the plan, do you."),
            line(Voice.STEVE, "I remember running."),
            line(Voice.BLACK_STEVE, "You remember the end of it. The plan was, we split up. Four ways. Whoever found a way out came back for the others."),
            line(Voice.BLACK_STEVE, "Rana took the well. Beast Boy took the trees. I took the islands, because I could build across them. You took the long road."),
            line(Voice.STEVE, "We decided that? Together?"),
            line(Voice.BLACK_STEVE, "We told you to go. All three of us. Somebody had to make it through."),
            line(Voice.BLACK_STEVE, "You weren't running away from us. You were the one we sent."),
            line(Voice.STEVE, "Then why didn't I come back for you?"),
            line(Voice.BLACK_STEVE, "Because your road kept going after the rest of it stopped. I held the door as long as I could. Then there was no door to hold."),
            cue("gift"),
            line(Voice.BLACK_STEVE, "Take this. It still knows how to fix things. Better than I do, now.")
    );

    public static final List<Line> BLACK_STEVE_TURNS = List.of(
            line(Voice.BLACK_STEVE_P, "Get off my bridge."),
            line(Voice.BLACK_STEVE_P, "You took the long road and you never looked back. I watched you not look back."),
            line(Voice.STEVE, "Black Steve? Put it down. It's me!"),
            line(Voice.BLACK_STEVE_P, "Let it fall. Let all of it fall."),
            line(Voice.STEVE, "He's going for the supports! Don't let the bridge go!")
    );

    public static final List<Line> BLACK_STEVE_HINTS = List.of(
            line(Voice.STEVE, "Fix the supports! His hammer, use his hammer!"),
            line(Voice.STEVE, "Keep them standing. He built them to stand. Part of him still wants them to."),
            line(Voice.STEVE, "Don't fight him at the edge!")
    );

    public static final List<Line> BLACK_STEVE_FREED = List.of(
            line(Voice.BLACK_STEVE, "...It's still standing. You kept it standing."),
            line(Voice.BLACK_STEVE, "There's a road on the old maps none of us built. The Cartographer will know. Ask him who drew it."),
            line(Voice.BLACK_STEVE, "Go on. I'll keep this end.")
    );

    public static final List<Line> BLACK_STEVE_HELD = List.of(
            line(Voice.BLACK_STEVE, "Hold on to me. Don't let me near the edge again."),
            line(Voice.BLACK_STEVE, "...All right. He's out. My hands are my own.")
    );

    public static final List<Line> BLACK_STEVE_IDLE = List.of(
            line(Voice.BLACK_STEVE, "The far side is closer than it was. I'm working on it."),
            line(Voice.BLACK_STEVE, "Plank, rope, plank. That's all a bridge is. And not looking down.")
    );

    public static final List<Line> BLACK_STEVE_ALONE = List.of(
            line(Voice.BLACK_STEVE, "Is he with you? Don't come out here without him. Go and get him.")
    );

    // ---- Beast Boy: the one who saw him first -------------------------------------------------------------

    public static final List<Line> BEAST_BOY_TELLS = List.of(
            line(Voice.BEAST_BOY, "Shh. Don't come up loud. It hears loud."),
            line(Voice.STEVE, "Beast Boy. You're still up here."),
            line(Voice.BEAST_BOY, "Where else? You can see everything from up here and nothing can see you. That's what I thought."),
            line(Voice.BEAST_BOY, "I saw him first, you know. Before any of you. Before the walls."),
            line(Voice.STEVE, "Saw who?"),
            line(Voice.BEAST_BOY, "A man at the edge of the trees. Your shape, your clothes. But his eyes were empty. Like windows with no house behind them."),
            line(Voice.BEAST_BOY, "He came every evening. I drew him. Look. Every sketch, the same spot."),
            line(Voice.STEVE, "Why didn't you tell us?"),
            line(Voice.BEAST_BOY, "I did! I told Rana. She said it was you, coming home late. It wasn't you. You were asleep in your bed. I checked."),
            cue("watcher"),
            line(Voice.BEAST_BOY, "He wasn't watching our house. He was watching you."),
            line(Voice.BEAST_BOY, "...Don't look over there. Don't. He's standing where I drew him."),
            cue("gift"),
            line(Voice.BEAST_BOY, "Take my map. I marked everywhere he's been. And everywhere he hasn't, yet.")
    );

    public static final List<Line> BEAST_BOY_TURNS = List.of(
            line(Voice.BEAST_BOY_P, "I know every way through these trees."),
            line(Voice.BEAST_BOY_P, "He showed me the ones I didn't know."),
            line(Voice.STEVE, "Beast Boy, come down from there!"),
            line(Voice.BEAST_BOY_P, "You never came to find me. I waited up here for years."),
            line(Voice.STEVE, "He's fast! Keep him where you can see him!")
    );

    public static final List<Line> BEAST_BOY_HINTS = List.of(
            line(Voice.STEVE, "Don't take your eyes off him. He hates being looked at."),
            line(Voice.STEVE, "That wasn't me calling you! It wasn't me!"),
            line(Voice.STEVE, "Look at him. Just look at him. Let him know we see him.")
    );

    /** What he calls from the trees, in voices you know. */
    public static final List<Line> BEAST_BOY_MIMIC = List.of(
            line(Voice.BEAST_BOY_P, "Over here! Over here!"),
            line(Voice.BEAST_BOY_P, "Steve? Is that you?"),
            line(Voice.BEAST_BOY_P, "Help. I'm stuck. Please.")
    );

    public static final List<Line> BEAST_BOY_FREED = List.of(
            line(Voice.BEAST_BOY, "...You kept looking at me. He hates that. He hates being looked at."),
            line(Voice.BEAST_BOY, "Before the walls, he didn't come from outside. He came from under. From the middle, where the roads cross."),
            line(Voice.BEAST_BOY, "If you ever go there, take everyone. Nobody who goes alone comes back the same.")
    );

    public static final List<Line> BEAST_BOY_HELD = List.of(
            line(Voice.BEAST_BOY, "Ow. Okay. Okay, I'm here. I'm me. Don't let go yet."),
            line(Voice.BEAST_BOY, "...He's gone. He always leaves when you hold on.")
    );

    public static final List<Line> BEAST_BOY_IDLE = List.of(
            line(Voice.BEAST_BOY, "I'm still watching. Not him. You. So he can't."),
            line(Voice.BEAST_BOY, "The moths came back to the hollows. That's a good sign. Probably.")
    );

    public static final List<Line> BEAST_BOY_ALONE = List.of(
            line(Voice.BEAST_BOY, "Go and get Steve. I'm only telling it once, and I'm telling it to him.")
    );

    // ---- The Cartographer: the one who kept the maps ------------------------------------------------------

    public static final List<Line> CARTOGRAPHER_TELLS = List.of(
            line(Voice.CARTOGRAPHER, "Visitors. Wipe your boots. Some of this floor is only drawn."),
            line(Voice.CARTOGRAPHER, "You are the one from the long road. I have you on three maps. You were never on the fourth."),
            line(Voice.STEVE, "I don't know you."),
            line(Voice.CARTOGRAPHER, "No. That makes this easier. I don't have to be kind to you. Only correct."),
            line(Voice.CARTOGRAPHER, "I have mapped this land every week since it stopped growing. Look at the wall, left to right. The same land. Smaller every time."),
            line(Voice.CARTOGRAPHER, "The roads between places don't break. They thin. One day a road is a road, the next it is a habit, then it is nothing at all."),
            line(Voice.STEVE, "And the house? Rana's garden?"),
            line(Voice.CARTOGRAPHER, "Still here. Because someone keeps walking to them. You, mostly. Your friends, while they could."),
            line(Voice.CARTOGRAPHER, "A forgotten place is still a place. Until there is nobody left who can find it."),
            line(Voice.CARTOGRAPHER, "Every road out of here is thinning. Except one. The middle, where the walls cross. I could never make it stay on paper."),
            cue("gift"),
            line(Voice.CARTOGRAPHER, "Your portrait was missing a piece. It was in a drawer of things that were never filed. Here.")
    );

    public static final List<Line> CARTOGRAPHER_TURNS = List.of(
            line(Voice.CARTOGRAPHER_P, "Wrong. All of it, wrong. Let me correct it."),
            line(Voice.CARTOGRAPHER_P, "There. The door was never there. There is no way out of this room. There never was."),
            line(Voice.STEVE, "What are you doing to the maps?"),
            line(Voice.CARTOGRAPHER_P, "I have redrawn the way out. You'll like where it goes."),
            line(Voice.STEVE, "He's changing the maps. Put them back the way they were!")
    );

    public static final List<Line> CARTOGRAPHER_HINTS = List.of(
            line(Voice.STEVE, "Left to right, he said. The same land, smaller every time."),
            line(Voice.STEVE, "The biggest one first. Then smaller. Like the world did."),
            line(Voice.STEVE, "He's moving them again! Keep putting them back!")
    );

    public static final List<Line> CARTOGRAPHER_FREED = List.of(
            line(Voice.CARTOGRAPHER, "...Ah. Left to right. Largest to smallest. Thank you. I had forgotten my own rule."),
            line(Voice.CARTOGRAPHER, "While he held my hand I saw his map. He has one too. It has one place on it, drawn over and over. The middle."),
            line(Voice.CARTOGRAPHER, "Go on. The way you came is still on the paper. I checked.")
    );

    public static final List<Line> CARTOGRAPHER_HELD = List.of(
            line(Voice.CARTOGRAPHER, "Unhand me. ...No. Keep hold. My hands are still drawing on their own."),
            line(Voice.CARTOGRAPHER, "...There. Still. Thank you. Mind the fourth map. It is the true one, for now.")
    );

    public static final List<Line> CARTOGRAPHER_IDLE = List.of(
            line(Voice.CARTOGRAPHER, "Mind the fourth map. It is the true one, for now."),
            line(Voice.CARTOGRAPHER, "If you find a road I haven't drawn, tell me. Then don't walk it.")
    );

    public static final List<Line> CARTOGRAPHER_ALONE = List.of(
            line(Voice.CARTOGRAPHER, "Where is the one from the long road? I will explain this once, and to him.")
    );

    // ---- Steve, afterwards ---------------------------------------------------------------------------------

    public static final List<Line> RANA_KILLED = List.of(
            line(Voice.STEVE, "No. No, no, no. Rana!"),
            line(Voice.STEVE, "She was still in there. She was still in there.")
    );

    public static final List<Line> BLACK_STEVE_KILLED = List.of(
            line(Voice.STEVE, "He built everything we had. Everything."),
            line(Voice.STEVE, "...And now there's nobody to finish it.")
    );

    public static final List<Line> BEAST_BOY_KILLED = List.of(
            line(Voice.STEVE, "He was a kid. He was just a kid with a notebook."),
            line(Voice.STEVE, "...Don't talk to me for a while.")
    );

    public static final List<Line> CARTOGRAPHER_KILLED = List.of(
            line(Voice.STEVE, "He knew where everything was."),
            line(Voice.STEVE, "Who's going to know, now?")
    );

    /** What Steve says when someone falters: you can still choose. */
    public static final List<Line> FALTER = List.of(
            line(Voice.STEVE, "Stop! Don't! They're down, they're still in there!"),
            line(Voice.STEVE, "Hold them. Something to hold them with. A lead!"),
            line(Voice.STEVE, "Please. There has to be another way.")
    );

    /** Hallucinations: what Steve says when you see someone who isn't there. */
    public static final List<Line> PHANTOM = List.of(
            line(Voice.STEVE, "What are you looking at? There's nobody there."),
            line(Voice.STEVE, "Get away from there. He's standing right where you're looking."),
            line(Voice.STEVE, "Don't. Whoever it is, it isn't them.")
    );

    /** Voices from the trees, imitated. Only one player hears each. */
    public static final List<Line> CALLS = List.of(
            line(Voice.RANA, "Steve? Is that you?"),
            line(Voice.RANA, "I'm by the well. Come and find me."),
            line(Voice.BLACK_STEVE, "Don't touch that. It's holding everything up."),
            line(Voice.BEAST_BOY, "Over here! I found something!"),
            line(Voice.CARTOGRAPHER, "Wrong way. The other way. Always the other way.")
    );
}
