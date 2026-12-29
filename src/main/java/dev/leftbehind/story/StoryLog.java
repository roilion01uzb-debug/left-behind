package dev.leftbehind.story;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.memory.SteveMemory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Makes the story readable. Every time something happens (a glimpse, the pillars, a ghost, the lights going out, Steve
 * losing a night), it is written down with the day it happened, and Steve, the next time he is near you and calm,
 * tells you what it was. The journal's first page ("Where things stand") reads it back: the act you are in and what it
 * means, how Steve is, what has happened lately, and what moves the story on.
 */
public final class StoryLog {
    private StoryLog() {}

    /** Steve's explanation, waiting for him to be near the player it happened to: player to beat id and when. */
    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private record Pending(String id, long from, long until) {}

    /** What Steve says afterwards, so you know what you saw. All recorded. */
    private static final Map<String, String> EXPLAIN = Map.ofEntries(
            Map.entry("glimpse", "Did you see him? Out there, watching. That was him. He always watches first."),
            Map.entry("waiting", "He was waiting for you. He knew which way you'd come. He's learning where you go."),
            Map.entry("pillars", "Those stones. I didn't put them there. He counts things. He wants you to count them too."),
            Map.entry("hallway", "That hallway goes down to a room I lived in. I don't know how it got here. He moved it here."),
            Map.entry("box", "The black box. Something's kept in there. Don't let it out. Please."),
            Map.entry("box_open", "You opened it. Whatever was in there is out now. I'm sorry. I should have told you."),
            Map.entry("free", "He's out. What you saw before was only a ghost of him, half of what he is. This one is all of him. Don't let him look at you for long."),
            Map.entry("torch_out", "Your torch went out. He takes the light first. Then he takes the rest."),
            Map.entry("cave", "Someone's been down here. The torches, the writing. That's him. He gets there first."),
            Map.entry("ghost", "Did you see them? The others. The ones who stayed before you. They don't stay long."),
            Map.entry("breach", "I looked at him. I'm sorry. When I look at him I lose the night. If I do things... it isn't me."),
            Map.entry("morning_after", "Something happened last night. I don't remember it. The world does. Look around."),
            Map.entry("hunt", "He came for you. Not me. You. That's new. That means it's ending soon."),
            Map.entry("footsteps", "Those were your footsteps. Then they weren't. Next time, turn around. He hates it when you turn around."),
            Map.entry("reset", "Did everything flicker? That's the world forgetting. Put something down when it does that. A block. Anything. Make it remember you."),
            Map.entry("echo", "That was my voice out there. But I'm right here. Don't ever follow it. If I'm not in front of you, it isn't me."),
            Map.entry("other_steve", "That wasn't me. ...was it? No. If you see me far away and I don't wave, don't come over."),
            Map.entry("animals", "The animals all looked the same way. When they do that, look where they're looking. He doesn't like being found."),
            Map.entry("sign_words", "Those are your words. You said that to me, and he was listening. Break the sign. Don't leave it up."),
            Map.entry("lost_time", "You stopped. For a moment you just stopped. Where did you go?"),
            Map.entry("door", "Your door was open. You closed it, I saw you. If it opens again, go and shut it yourself. Don't wait for it to shut."),
            Map.entry("warned", "He stood right in front of you and he let you go. He won't always. Stay close to me at night. Please."),
            Map.entry("tunnel", "Down there he walks when you walk. If you turn around and walk at him, he goes. He doesn't like being looked for."));

    // not spoken (tools/make_voice.py skips everything from here to "spoken again")
    /** One line for the journal, per kind of event. */
    private static final Map<String, String> SUMMARY = Map.ofEntries(
            Map.entry("glimpse", "Someone watched you from far away, then was gone."),
            Map.entry("waiting", "He was waiting on a path you always take."),
            Map.entry("pillars", "Stone pillars stood where there were none. Seven. Then eight."),
            Map.entry("hallway", "A hallway went down into the ground, to Steve's old room."),
            Map.entry("box", "A box of black stone. Something knocks inside."),
            Map.entry("box_open", "You opened the box."),
            Map.entry("pillars_counted", "You counted the pillars, and the ground opened."),
            Map.entry("pillars_alone", "Nobody counted the pillars. An eighth one stands there now."),
            Map.entry("hallway_said", "You said the words on the wall, and the door at the end of the hallway opened."),
            Map.entry("hallway_alone", "The lights in the hallway went out, and nobody was there to see it."),
            Map.entry("lamps", "A ruined house with a line of redstone on the floor. The light doesn't reach."),
            Map.entry("lamps_lit", "You got the current to the lamp. Somebody came to look at the light."),
            Map.entry("lamps_alone", "The lamp in the ruined house went on by itself."),
            Map.entry("box_alone", "The knocking in the black box stopped. It's open, from the inside."),
            Map.entry("box_empty", "A box of black stone, broken open. Whatever was in it had gone long ago."),
            Map.entry("relic_tree", "A tree without a single leaf, and a sign that said stop."),
            Map.entry("relic_house", "A small house of planks and green stone. The torches went out while you were in it."),
            Map.entry("relic_pyramid", "A pyramid of brick, solid all through. Something knocked inside."),
            Map.entry("relic_zero", "The middle of the world. Every compass means this place."),
            Map.entry("relic_pillar", "A pillar of glass. The sky above it wasn't right."),
            Map.entry("omen_pillars", "Seven pebbles lay in a ring. There was room for one more."),
            Map.entry("omen_hallway", "A single stone step in the grass, going down to nothing."),
            Map.entry("omen_lamps", "A line of red dust on the ground that started nowhere and led nowhere."),
            Map.entry("omen_tree", "Dead leaves on the ground, and no tree."),
            Map.entry("omen_box", "One block of black stone, sunk into the grass."),
            Map.entry("omen_night_1", "A red torch stood in the open. Nobody had put it there."),
            Map.entry("omen_night_2", "Another red torch, burning in the open."),
            Map.entry("omen_night_3", "Another red torch. Closer this time."),
            Map.entry("omen_sleepwalk", "The grass was worn down in a straight line, as if someone had walked there all night."),
            Map.entry("omen_house", "One mossy stone and one plank, side by side. The start of something."),
            Map.entry("omen_pyramid", "A single patch of brick in the ground."),
            Map.entry("omen_pillar", "One block of glass, standing on its own."),
            Map.entry("free", "Herobrine got out of his prison. What you had met until then was only his ghost, half as strong."),
            Map.entry("torch_out", "Torches went out behind you."),
            Map.entry("cave", "Someone had been in the cave before you."),
            Map.entry("tunnel", "He walked behind you in the tunnels, and put out your lights."),
            Map.entry("ghost", "One of the others who stayed appeared, and faded."),
            Map.entry("breach", "Steve met Herobrine's eyes and lost the night."),
            Map.entry("morning_after", "Steve woke up and didn't remember what he did."),
            Map.entry("hunt", "Herobrine hunted you."),
            Map.entry("footsteps", "Footsteps followed yours, one step behind."),
            Map.entry("reset", "The world flickered, as if it was resetting."),
            Map.entry("echo", "Steve's voice spoke from the dark, saying old things."),
            Map.entry("other_steve", "Another Steve stood far away, watching."),
            Map.entry("animals", "Every animal stared at the same empty spot."),
            Map.entry("sign_words", "A sign appeared with your own words on it."),
            Map.entry("lost_time", "You lost a few seconds, and found yourself back where you had been."),
            Map.entry("door", "Your door opened by itself."),
            Map.entry("warned", "Herobrine stepped in front of you, let you see him, and let you go."),
            Map.entry("behind", "You looked at Herobrine, and he wasn't there any more. He was behind you."),
            Map.entry("built", "Steve built a house."),
            Map.entry("steve_home", "Steve built a house of his own, near yours."),
            Map.entry("shown_house", "Steve walked you over to show you his house."),
            Map.entry("shown_ore", "Steve found ore in a wall and saved it for you."),
            Map.entry("shown_baby", "Steve showed you a little animal and its mother."),
            Map.entry("shown_view", "Steve took you up a hill to look at everything."),
            Map.entry("hide_and_seek", "You played hide and seek with Steve."),
            Map.entry("sunset", "You sat with Steve and watched the sun go down."),
            Map.entry("night_fire", "It got dark and there was no house to go to, so Steve made a fire and sat up with you."),
            Map.entry("presence", "Something kept pace with you in the trees. You never saw it."),
            Map.entry("escaped", "Herobrine hunted you, and you hid until he lost you."),
            Map.entry("tune", "Steve played the tune he half remembers."),
            Map.entry("crossing", "You fell asleep next to Steve and woke up in the World That Left Behind."),
            Map.entry("crossing_back", "You found the way out of the dream together, and woke up."),
            Map.entry("crossing_alone", "Everyone woke up before Steve did. He was alone in the dream."),
            Map.entry("crossing_failed", "Steve died in the dream. The crossing failed, and it cost him."),
            Map.entry("told_rana", "Rana told her part in the garden. Then he took her."),
            Map.entry("told_black_steve", "Black Steve told his part on the bridge. Then he took him."),
            Map.entry("told_beast_boy", "Beast Boy told what he saw from the Lookout. Then he took him."),
            Map.entry("told_cartographer", "The Cartographer explained the maps. Then he took him."),
            Map.entry("freed_rana", "Rana remembered herself."),
            Map.entry("held_rana", "You held Rana until he let her go."),
            Map.entry("killed_rana", "Rana was killed while he had her."),
            Map.entry("freed_black_steve", "The bridge held, and Black Steve remembered himself."),
            Map.entry("held_black_steve", "You held Black Steve until he let him go."),
            Map.entry("killed_black_steve", "Black Steve was killed while he had him."),
            Map.entry("freed_beast_boy", "You kept looking at Beast Boy until he was himself."),
            Map.entry("held_beast_boy", "You held Beast Boy until he let him go."),
            Map.entry("killed_beast_boy", "Beast Boy was killed while he had him."),
            Map.entry("freed_cartographer", "The maps went back in order, and the Cartographer remembered himself."),
            Map.entry("held_cartographer", "You held the Cartographer until he let him go."),
            Map.entry("killed_cartographer", "The Cartographer was killed while he had him."),
            Map.entry("steve_gone", "Steve died in the dream and did not wake up."),
            Map.entry("aftermath", "Steve came back from the crossing shaken, and kept to himself."),
            Map.entry("aftermath_end", "Steve came out of the quiet after the crossing."),
            Map.entry("lake_stayed", "Steve asked you to stay with him by the water, and you did."),
            Map.entry("lake_left", "Steve asked you to stay with him by the water, and you left."),
            Map.entry("promise_kept", "You were there when Steve woke up, like you promised."),
            Map.entry("promise_broken", "You promised to be there when Steve woke up, and you weren't."),
            Map.entry("last_house", "You found the Last House in the dream. It is your house."),
            Map.entry("false_home_woke", "You woke up at home on a beautiful morning. It wasn't home."),
            Map.entry("false_home_seen", "Steve saw that the morning was false, and looked for the way out."),
            Map.entry("false_home_escaped", "You got out of the false home together."),
            Map.entry("false_home_let_go", "He let you go from the false home. This time."),
            Map.entry("middle", "You reached the middle, where the walls cross. He was waiting."),
            Map.entry("last_fight", "You stood with Steve, and Herobrine wouldn't have it. It came to a fight."),
            Map.entry("deop", "Steve remembered what he used to be, and took Herobrine's commands away from him."),
            Map.entry("beaten", "You and Steve beat him. Steve didn't finish it. That's how it starts again."),
            Map.entry("ending_tomorrow", "Steve chose tomorrow. The next morning, someone walked up from the hill."),
            Map.entry("ending_before_the_seed", "Steve chose tomorrow, and asked what was here before the seed."),
            Map.entry("ending_dream", "Steve couldn't remember what he wanted. It all began again."),
            Map.entry("ending_one_with_him", "You took some of what Steve carries. It's quieter with two."),
            Map.entry("ending_left_behind", "You walked away. Steve stayed behind to wait."),
            Map.entry("ending_nothing_left", "You helped him end it. There was nothing left."));

    /** What you did about it, and what came of it: "+" for the thing that helps, "-" for the thing that doesn't. */
    private static final Map<String, String> OUTCOME = Map.ofEntries(
            Map.entry("footsteps+", "You turned around, and they stopped."),
            Map.entry("footsteps-", "You kept walking, and they got closer."),
            Map.entry("reset+", "You put a block down, and it held."),
            Map.entry("reset-", "It came back by itself."),
            Map.entry("echo+", "You didn't follow it."),
            Map.entry("echo-", "You followed it. It wasn't him."),
            Map.entry("other_steve+", "You kept your distance, and it was gone."),
            Map.entry("other_steve-", "You walked up to it."),
            Map.entry("animals+", "You looked where they looked, and he left."),
            Map.entry("animals-", "You didn't look."),
            Map.entry("sign_words+", "You broke the sign."),
            Map.entry("door+", "You went and shut it."),
            Map.entry("door-", "It shut by itself, and something knocked from the inside."),
            Map.entry("tunnel+", "You walked at him, and he went."),
            Map.entry("tunnel-", "You kept going, and he kept up."));

    /** What to do about each kind of thing, for the journal, once you've met it. */
    private static final Map<String, String> RULE = Map.ofEntries(
            Map.entry("footsteps", "Footsteps behind you: turn around and face them."),
            Map.entry("tunnel", "Footsteps in a tunnel: turn around and walk at him."),
            Map.entry("echo", "Steve's voice when Steve isn't there: don't follow it."),
            Map.entry("other_steve", "A Steve who stands far off and doesn't move: don't walk up to him."),
            Map.entry("animals", "Animals staring at one spot: look there too."),
            Map.entry("reset", "The world flickers: put a block down."),
            Map.entry("sign_words", "A sign with your words on it: break it."),
            Map.entry("door", "A door that opens by itself: shut it yourself."),
            Map.entry("hunt", "He's hunting you: break his line of sight, crouch, keep still. Or get to Steve."),
            Map.entry("glimpse", "Someone far away, watching: don't stare."));

    // spoken again

    /** Something happened. Write it down, and let Steve explain it when he can. */
    public static void beat(MinecraftServer server, @Nullable ServerPlayer player, String id) {
        SteveMemory memory = SteveMemory.get(server);
        long day = server.overworld().getOverworldClockTime() / 24000L + 1;
        // With why it happened, for the things that happen because of something you did.
        boolean answered = id.endsWith("+") || id.endsWith("-");
        Notice.Why why = player != null && (answered || BECAUSE.contains(id)) ? Notice.why(player) : null;
        String entry = day + "|" + id + (why == null ? "" : "@" + why);
        if (answered) id = id.substring(0, id.length() - 1);
        // The answer to something already written down (a sign you broke) replaces it.
        if (answered && !memory.storyLog.isEmpty() && base(memory.storyLog.getLast()).equals(day + "|" + id)) memory.storyLog.removeLast();
        // The same thing twice on the same day is one line.
        if (memory.storyLog.isEmpty() || !memory.storyLog.getLast().equals(entry)) memory.storyLog.add(entry);
        while (memory.storyLog.size() > 60) memory.storyLog.removeFirst();
        memory.setDirty();
        if (EXPLAIN.containsKey(id) && memory.setFlag("explained_" + id)) {
            // He says it a little later, once things are quiet, not over the top of whatever just happened.
            long from = server.overworld().getGameTime() + 20 * 25;
            Pending pending = new Pending(id, from, from + 20 * 180);
            if (player != null) PENDING.put(player.getUUID(), pending);
            else for (ServerPlayer p : server.getPlayerList().getPlayers()) PENDING.put(p.getUUID(), pending);
        }
    }

    private static final java.util.Set<String> BECAUSE = java.util.Set.of("hunt", "warned", "sign_words", "lost_time", "waiting");

    /** A log entry without how it ended or why. */
    private static String base(String entry) {
        int at = entry.indexOf('@');
        if (at >= 0) entry = entry.substring(0, at);
        return entry.endsWith("+") || entry.endsWith("-") ? entry.substring(0, entry.length() - 1) : entry;
    }

    /** Once a second: Steve tells you what you saw, the first time each kind of thing happens, once he's with you. */
    static void second(ServerLevel level, SteveMemory memory, @Nullable OriginalSteve steve) {
        if (PENDING.isEmpty() || steve == null || steve.inEpisode() || Scenes.busy() || dev.leftbehind.story.SteveVoice.isSpeaking(steve)) return;
        long now = level.getGameTime();
        PENDING.values().removeIf(p -> now > p.until());
        for (ServerPlayer player : level.players()) {
            Pending p = PENDING.get(player.getUUID());
            if (p == null || now < p.from() || player.distanceToSqr(steve) > 20 * 20 || StoryDirector.activeHerobrine() != null) continue;
            PENDING.remove(player.getUUID());
            Manners.speak(steve, Manners.Why.STORY, "explain_" + p.id(), 5, EXPLAIN.get(p.id()));
            return;
        }
    }

    static void resetTransient() {
        PENDING.clear();
    }

    // ---- the journal's first page --------------------------------------------------------------
    // not spoken: everything below is read in the journal (tools/make_voice.py stops here)

    private static final String[] ACT_MEANING = {"",
            "Steve has found you. He watches what you do and learns from it. Something else is out there too, and it watches him.",
            "Steve is starting to remember the world before you. The others who stayed are coming back as ghosts, and Herobrine has noticed you.",
            "Steve has looked Herobrine in the eye. Now he loses nights to him. What he does then isn't him.",
            "What is left. Whatever you do now decides how this ends."};

    /** The first page: the one thing to do next, how Steve is, and how much Herobrine has noticed you and why. */
    public static List<Component> now(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        SteveMemory memory = SteveMemory.get(server);
        List<Component> out = new ArrayList<>();
        out.add(Component.literal("What to do next").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (String line : Progress.next(server, memory)) out.add(Component.literal(line));
        // Something stands out there and it isn't over: which way.
        String lead = Order.lead(player);
        if (lead != null) out.add(Component.literal(lead).withStyle(ChatFormatting.DARK_RED));
        out.add(Component.literal(" "));
        String how = memory.flag("steve_gone") ? "" : " " + switch (memory.sanityStage()) {
            case STEADY -> "He's all right.";
            case UNEASY -> "He's uneasy. Keep him in the light.";
            case FRAYING -> "He's seeing things. Stay close at night.";
            case BREAKING -> "He's breaking. It isn't always him talking.";
            case TAKEN -> "He isn't himself right now. Keep away.";
        };
        out.add(Component.literal(Whereabouts.of(player).text() + how).withStyle(ChatFormatting.AQUA));
        return out;
    }

    /** What has happened, newest first: what it was, what drew it, what you did and what came of it. */
    public static List<Component> happened(ServerPlayer player) {
        SteveMemory memory = SteveMemory.get(player.level().getServer());
        List<Component> out = new ArrayList<>();
        String day = "";
        String because = "";
        int shown = 0;
        for (int i = memory.storyLog.size() - 1; i >= 0 && shown < 20; i--) {
            String[] parts = memory.storyLog.get(i).split("\\|", 2);
            if (parts.length < 2) continue;
            String what = describe(parts[1], false);
            if (what == null) continue;
            if (!parts[0].equals(day)) {
                because = "";
                if (!day.isEmpty()) out.add(Component.literal(" "));
                day = parts[0];
                out.add(Component.literal("Day " + day).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            } else {
                out.add(Component.literal(" "));
            }
            out.add(Component.literal(what));
            // Why, once: the same reason for five things in a row is said under the first.
            String why = reason(parts[1]);
            if (!why.isEmpty() && !why.equals(because)) out.add(Component.literal("Why: " + why).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            if (!why.isEmpty()) because = why;
            shown++;
        }
        return out;
    }

    /** What you have learned to do about the things that have happened to you. */
    public static List<Component> rules(MinecraftServer server) {
        SteveMemory memory = SteveMemory.get(server);
        List<Component> out = new ArrayList<>();
        for (String id : List.of("glimpse", "footsteps", "tunnel", "animals", "echo", "other_steve", "sign_words", "door", "reset", "hunt")) {
            if (memory.flag("explained_" + id)) out.add(Component.literal(RULE.get(id)));
        }
        return out;
    }

    /** The last few things that happened, newest last, as journal lines. For Steve's AI brain. */
    public static List<String> recent(MinecraftServer server, int n) {
        SteveMemory memory = SteveMemory.get(server);
        List<String> out = new ArrayList<>();
        for (int i = memory.storyLog.size() - 1; i >= 0 && out.size() < n; i--) {
            String[] parts = memory.storyLog.get(i).split("\\|", 2);
            if (parts.length < 2) continue;
            String what = describe(parts[1], true);
            if (what != null) out.add(0, "Day " + parts[0] + ": " + what);
        }
        return out;
    }

    public static String actMeaning(int act) {
        return ACT_MEANING[Math.max(1, Math.min(4, act))];
    }

    /** One entry in plain words: what happened and what you did about it, and why if asked. */
    private static @Nullable String describe(String id, boolean withReason) {
        int at = id.indexOf('@');
        String bare = at < 0 ? id : id.substring(0, at);
        String what = plain(base(bare));
        if (what == null) return null;
        String why = withReason ? reason(id) : "";
        return what + (OUTCOME.containsKey(bare) ? " " + OUTCOME.get(bare) : "") + (why.isEmpty() ? "" : " Why: " + why);
    }

    /** What drew it, or "". */
    private static String reason(String id) {
        int at = id.indexOf('@');
        if (at < 0) return "";
        try {
            return Notice.Why.valueOf(id.substring(at + 1)).says;
        } catch (IllegalArgumentException e) {
            return ""; // a reason from another version
        }
    }

    private static @Nullable String plain(String id) {
        if (SUMMARY.containsKey(id)) return SUMMARY.get(id);
        if (id.startsWith("act_")) {
            try {
                return Progress.actName(Integer.parseInt(id.substring(4))) + " began.";
            } catch (NumberFormatException e) {
                return null;
            }
        }
        if (id.startsWith("mem_")) {
            Journal.Entry e = Journal.entry(id);
            return e == null ? null : "Steve remembered: " + e.title() + ".";
        }
        if (id.startsWith("page_")) {
            Journal.Entry e = Journal.entry(id);
            return e == null ? null : "You found a torn page: " + e.title() + ".";
        }
        return null;
    }
    // spoken again
}
