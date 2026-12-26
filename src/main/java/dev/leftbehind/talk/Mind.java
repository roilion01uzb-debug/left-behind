package dev.leftbehind.talk;

import dev.leftbehind.entity.SteveWork;
import dev.leftbehind.story.SteveVoice;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The part of Steve that works out what a sentence means, instead of matching it against a list.
 *
 * <p>It reads the sentence for what kind of thing it is (a request, a question about what he has, what he can make,
 * where something is, how to make something, a yes or a no to his offer, something you like), and what it's about
 * (any item or block in the game, by its name, a plural, or a common word like "wood" or "iron", with a number if you
 * gave one). Then he does it, or answers from what he actually knows: his pockets, his recipes, the blocks around you.
 * When he can't follow, he asks about the part he didn't get instead of saying he doesn't understand.
 *
 * <p>No AI service: this is all game code. Lines with a recording are spoken; lines built from your words are typed.
 */
final class Mind {
    private Mind() {}

    // ---- what kind of sentence ------------------------------------------------------------

    private static final Pattern STOP = Pattern.compile(" (stop|never ?mind|forget it|forget about it|cancel|leave it|do not bother|no need) ");
    private static final Pattern STOP_WORK = Pattern.compile(" (stop|quit|do not keep|do not) (working|mining|chopping|digging|breaking|cutting|gathering|wrecking|building)");
    private static final String PLACE_WORDS = "(base|house|home|cabin|hut|shelter|bunker|fort|place to live|place to stay|place to sleep|somewhere to sleep|somewhere to live)";
    private static final Pattern BUILD = Pattern.compile(" (build|make|put up|set up) (us |me |a |an |the |our |my |some |you )*(real |proper |little |small |nice |new |good |quick |safe )*"
            + PLACE_WORDS + " ");
    private static final Pattern NEED_PLACE = Pattern.compile(" (we|i) (really |still |first |also )?(need|want|should have|should make|should build|should get|could use) (a |an |the |our |some )*(real |proper |little |small |nice |new |good |quick |safe )*"
            + PLACE_WORDS + " ");
    private static final Pattern LETS_BUILD = Pattern.compile(" (let us|lets|we should|can we|could we|shall we) (build|make) (something|a base|a house|a home|a shelter|it here|here) ");
    private static final Pattern REMIND = Pattern.compile(" (remind you|make you remember|help you remember|jog your memory|what do you remember|do you remember anything|do you remember|you forgot|did you forget|your memory|your memories|why do you forget|you forget) ");
    private static final Pattern PLAN = Pattern.compile(" (what (should|do|can|shall) we do|what now|what next|what is next|where should we go|what should i do|what do we do now|any ideas|what is the plan for|what do you think we should do) ");
    private static final Pattern HAVE = Pattern.compile(
            " (what do you have|what have you got|whats in your|what is in your|show me your|your inventory|your pockets|what are you carrying|what you got|what do you got) ");
    private static final Pattern DO_YOU_HAVE = Pattern.compile(" (do you have|have you got|got any|you have any|do you got) ");
    private static final Pattern CAN_MAKE = Pattern.compile(" (can you (make|craft|build)|do you know how to (make|craft)|could you (make|craft)|are you able to (make|craft)) ");
    private static final Pattern HOW_MAKE = Pattern.compile(" (how (do|can|should|would) (i|you|we|one) (make|craft|get)|how is .* made|how to (make|craft)|recipe for|what is the recipe|what do i need for|what do you need for|what does it take to make) ");
    private static final Pattern WHERE = Pattern.compile(" (where (is|are|can i find|do i find|to find|do you find|can we find|could i find|would i find)|have you seen (any|some)?|seen any|is there any|are there any) ");
    private static final Pattern MAKE = Pattern.compile(" (make|craft|build|smelt|cook|forge) (me |us |a |an |some |more |another )*");
    private static final Pattern GET = Pattern.compile(
            " (get|bring|fetch|collect|gather|find|grab|mine|chop|dig|cut|give|hand|pass) (me |us |up |out |a |an |some |more |the |any |your )*");
    private static final Pattern NEED = Pattern.compile(" (i need|i want|i would like|can i have|could i have|can i get|could i get|i could use|we need|we want) ");
    private static final Pattern GEAR = Pattern.compile(" (what are you wearing|what armou?r|show me your (gear|stuff|armou?r)|how strong are you|what gear|what tools do you have|what weapons? do you have|are you (strong|ready|geared)) ");
    private static final Pattern DOING = Pattern.compile(" (what are you doing|what you doing|whatcha doing|what are you up to|what is your plan|what is the plan|what are you making|what are you working on) ");
    private static final Pattern LIKE = Pattern.compile(" i (really )?(like|love|enjoy|adore) ([a-z ]+?) ");
    private static final Pattern HATE = Pattern.compile(" i (really )?(hate|do not like|can not stand) ([a-z ]+?) ");
    private static final Pattern HELP_WITH = Pattern.compile(" help (me )?(with )?(mine|mining|chop|chopping|gather|gathering|dig|digging|wood|stone|ore|ores) ");
    private static final Pattern LIGHT = Pattern.compile(" (light (it |this |the place |the area )?up|place (some )?torches|put (some )?torches|it is (too |so |really )?dark|make it (bright|lighter)) ");
    private static final Pattern NUMBER = Pattern.compile(" (\\d{1,3}) ");
    private static final Pattern WHERE_LIVE = Pattern.compile(" (where do you live|where (is|are) your (house|home|place)|where do you sleep|where are you staying|where is it you live|which (house|one) is yours) ");
    private static final Pattern WHY_HOUSE = Pattern.compile(" (why do you (have|need|want) a (house|home)|why did you (build|make) (a|your|that|this) (house|home)|what is your (house|home) for|why (a|your) house) ");
    private static final Pattern HAVE_HOUSE = Pattern.compile(" (do you have a (house|home)|have you got a (house|home)|is (that|this) your (house|home)|did you build (that|this|a) house) ");
    private static final Pattern GO_HOME = Pattern.compile(" (go home|go back home|go to your (house|home|place)|go back to your (house|home|place)|head home) ");
    private static final Pattern WHERE_YOU = Pattern.compile(" (where are you|where r u|where did you go|where have you gone|are you there|you there|where were you) ");
    private static final Pattern NO_TRIP = Pattern.compile(" (do not go|do not|stay|not now|not today|wait|stay here|stay up here|no) ");
    private static final Pattern PLAY = Pattern.compile(" (hide and seek|hide and go seek|hide n seek|(let us|lets|wanna|want to|do you want to|can we|shall we|we should) play|play (a game|something|with me)) ");
    private static final Pattern SHOW = Pattern.compile(" (show me (something|anything|around|what you found|what you have found|your (house|home|place))|(did|have) you (find|found) anything|anything (cool|interesting|good) (around|here|nearby)) ");
    private static final Pattern SIT = Pattern.compile(" (sit (down )?(with me|here|together|for a (bit|while|minute))|watch the (sun|sunset|sky)( with me)?|let us sit|lets sit) ");
    private static final Pattern TOLD = Pattern.compile(" (i|we) (just )?(found|got|have|made|crafted|mined|picked up|dug up|smelted) ");

    private static final Map<String, Integer> NUMBER_WORDS = Map.ofEntries(
            Map.entry("one", 1), Map.entry("two", 2), Map.entry("three", 3), Map.entry("four", 4), Map.entry("five", 5),
            Map.entry("six", 6), Map.entry("seven", 7), Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10),
            Map.entry("twelve", 12), Map.entry("fifteen", 15), Map.entry("sixteen", 16), Map.entry("twenty", 20),
            Map.entry("few", 3), Map.entry("couple", 2), Map.entry("lot", 16), Map.entry("lots", 16), Map.entry("stack", 64),
            Map.entry("dozen", 12), Map.entry("bunch", 8));

    /** A yes or no to what he just said he's going to do: a mining trip, or a game. Newer than anything he asked before that. */
    static boolean answersPlan(Talk.Ctx c, String text) {
        SteveWork work = c.steve.work();
        if (!work.goals().tripProposed() && !work.chores().together().offered(c.player.getUUID(), c.now)) return false;
        return Words.yesNo(text) >= 0 || work.goals().tripProposed() && NO_TRIP.matcher(text).find();
    }

    /** Handles the sentence if it's one of the kinds above. Returns false to let the rest of the talk system try. */
    static boolean understand(Talk.Ctx c, String text, String raw) {
        SteveWork work = c.steve.work();
        ServerLevel level = c.level;

        // A yes or no to something he offered.
        SteveWork.Offer offer = work.offer(c.player.getUUID(), c.now);
        if (offer != null) {
            int yes = Words.yesNo(text);
            if (yes == 1 || text.contains(" please ") || text.contains(" go ahead ") || text.contains(" do it ")) {
                work.clearOffer();
                work.ask(new SteveWork.Request(c.player.getUUID(), offer.item(), offer.count(), offer.craft()));
                speak(c, "Alright. Give me a minute.");
                return true;
            }
            if (yes == 0) {
                work.clearOffer();
                speak(c, pick(c, "Alright. Another time.", "Okay. I'll keep them, then."));
                return true;
            }
        }
        // Right next to you, and you ask.
        if (WHERE_YOU.matcher(text).find()) {
            speak(c, pick(c, "Right here. Next to you.", "Here. I didn't go anywhere.", "Behind you. ...sorry. That sounded worse than I meant."));
            return true;
        }
        // "Want to come? Or tell me not to." He's about to go down on his own.
        if (work.goals().tripProposed()) {
            if (NO_TRIP.matcher(text).find() && Words.yesNo(text) != 1) {
                work.goals().declineTrip(level, c.player.getUUID());
                return true;
            }
            if (Words.yesNo(text) == 1 || text.contains(" come ") || text.contains(" coming ") || text.contains(" with you ")) {
                speak(c, pick(c, "Come on, then. Stay close. Bring a torch.", "Good. It's better with two. Watch your feet."));
                return true;
            }
        }
        // Things to do together: "want to play?" and its answer, "show me something", "sit with me".
        dev.leftbehind.entity.SteveTogether together = work.chores().together();
        if (together.offered(c.player.getUUID(), c.now)) {
            int yes = Words.yesNo(text);
            if (yes == 1 || text.contains(" okay ") || text.contains(" sure ") || PLAY.matcher(text).find()) {
                together.play(level, c.memory, c.player);
                return true;
            }
            if (yes == 0 || text.contains(" not now ") || text.contains(" later ")) {
                together.decline();
                return true;
            }
        }
        if (PLAY.matcher(text).find()) {
            together.play(level, c.memory, c.player);
            return true;
        }
        if (SHOW.matcher(text).find() && !text.contains(" how ")) {
            if (!together.showNow(level, c.memory, c.player)) speak(c, pick(c, "I haven't found anything worth showing you yet. I'll keep looking.", "Nothing yet. When I find something, I'll come and get you."));
            return true;
        }
        if (SIT.matcher(text).find()) {
            together.sitNow(level, c.memory, c.player);
            return true;
        }
        // His house: where it is, why he has one, and "go home".
        if (WHY_HOUSE.matcher(text).find()) {
            house(c, true);
            return true;
        }
        if (WHERE_LIVE.matcher(text).find() || HAVE_HOUSE.matcher(text).find()) {
            house(c, false);
            return true;
        }
        if (GO_HOME.matcher(text).find()) {
            if (c.steve.goHome(20 * 60 * 3)) speak(c, pick(c, "Okay. I'll be at my place. Come and knock if you need me.", "Alright. I'll go home for a bit."));
            else speak(c, "I don't have a home to go to. Not yet.");
            return true;
        }
        // A yes or no to "want me to build a shelter?".
        dev.leftbehind.entity.SteveBuild build = work.chores().build();
        if (build.offered(c.player.getUUID(), c.now)) {
            int yes = Words.yesNo(text);
            if (yes == 1 || text.contains(" please ") || text.contains(" go ahead ") || text.contains(" do it ")) {
                build.clearOffer();
                build.start(level, c.memory, c.player, "shelter");
                return true;
            }
            if (yes == 0) {
                build.clearOffer();
                speak(c, "Okay. I'll keep watch, then.");
                return true;
            }
        }
        if (STOP_WORK.matcher(text).find()) {
            if (build.building() && (text.contains(" build") || work.jobName() != null && work.jobName().equals("build"))) {
                build.cancel();
                speak(c, "Alright. I'll leave it how it is. It's half a house. That's more than most people have.");
                return true;
            }
            work.pause(c.now, 6000);
            speak(c, "Alright. I'll stop. I'll just stand here, then.");
            return true;
        }
        // "We need a real base." "Build us a house." He finds flat ground near you and builds it.
        Matcher wantsPlace = BUILD.matcher(text);
        Matcher needsPlace = NEED_PLACE.matcher(text);
        boolean build1 = wantsPlace.find();
        boolean build2 = !build1 && needsPlace.find();
        if (build1 || build2 || LETS_BUILD.matcher(text).find()) {
            String what = build1 ? wantsPlace.group(4) : build2 ? needsPlace.group(6) : "base";
            String kind = what.contains("shelter") || what.contains("hut") || what.contains("bunker") || what.contains("sleep") ? "shelter" : "base";
            if (build.building()) {
                speak(c, "I'm already building one. Look. Walls.", "One at a time. I'm still on this one.");
                return true;
            }
            build.start(level, c.memory, c.player, kind);
            return true;
        }
        if (REMIND.matcher(text).find()) {
            remind(c);
            return true;
        }
        if (PLAN.matcher(text).find()) {
            suggest(c, work);
            return true;
        }
        if (STOP.matcher(text).find() && (work.request() != null || work.busy()) && !text.contains(" follow") && Words.count(text) <= 6) {
            work.cancel();
            speak(c, "Okay. Forget it.");
            return true;
        }
        if (DOING.matcher(text).find() && doing(c, work)) return true;
        if (GEAR.matcher(text).find()) {
            String gear = work.goals().gear();
            speak(c, gear.equals("nothing yet") ? "Not much yet. I'm working on it." : "I've got " + gear + ". Not bad, right?",
                    "Look at me. I'm getting there.");
            return true;
        }
        if (HAVE.matcher(text).find()) {
            if (work.isEmpty()) speak(c, "Nothing. Empty pockets. I'll find something.");
            else speak(c, "I have " + work.describe() + ".", "Let me look. Here's what I've got.");
            return true;
        }
        Thing thing = thing(text);
        int count = number(text);

        if (thing != null && DO_YOU_HAVE.matcher(text).find()) {
            int have = work.countFor(thing.item);
            if (have > 0) {
                speak(c, cap(thing.name) + "? I have " + have + ". Do you want them?", "Yes. I have some. Do you want them?");
                work.offer(c.player.getUUID(), thing.item, have, false, c.now);
            } else {
                speak(c, "No " + thing.name + ". Do you want me to find some?", "No. Do you want me to find some?");
                work.offer(c.player.getUUID(), thing.item, Math.max(count, 4), false, c.now);
            }
            return true;
        }
        if (thing != null && HOW_MAKE.matcher(text).find()) {
            howToMake(c, thing);
            return true;
        }
        if (thing != null && CAN_MAKE.matcher(text).find()) {
            canMake(c, work, thing, count);
            return true;
        }
        if (thing != null && WHERE.matcher(text).find()) {
            where(c, thing, text);
            return true;
        }
        if (LIGHT.matcher(text).find()) {
            work.ask(new SteveWork.Request(c.player.getUUID(), Items.TORCH, 0, false));
            speak(c, work.countFor(Items.TORCH) > 0 ? "I have torches. Hold on." : "I'll make some torches. I need coal.");
            return true;
        }
        Matcher help = HELP_WITH.matcher(text);
        if (help.find()) {
            String what = help.group(3);
            Item item = what.startsWith("chop") || what.equals("wood") ? Items.OAK_LOG : what.startsWith("ore") ? Items.COAL : Items.COBBLESTONE;
            work.ask(new SteveWork.Request(c.player.getUUID(), item, 8, false));
            speak(c, "Together, then. Show me where.");
            return true;
        }
        boolean make = MAKE.matcher(text).find();
        boolean get = GET.matcher(text).find() || NEED.matcher(text).find();
        if (thing != null && (make || get)) {
            request(c, work, thing, count, make);
            return true;
        }
        // "I like diamonds." He keeps it, and brings you some when he finds them.
        Matcher hate = HATE.matcher(text);
        Thing hated = hate.find() ? thing(" " + hate.group(3) + " ") : null;
        if (hated != null) {
            c.rel.notes.put("hates_item", BuiltInRegistries.ITEM.getKey(hated.item).toString());
            c.memory.setDirty();
            speak(c, "Noted. No " + hated.name + " for you, then.", "Noted. I won't bring you that.");
            return true;
        }
        Matcher like = LIKE.matcher(text);
        Thing liked = like.find() ? thing(" " + like.group(3) + " ") : null;
        if (liked != null) {
            c.rel.notes.put("likes_item", BuiltInRegistries.ITEM.getKey(liked.item).toString());
            c.memory.setDirty();
            speak(c, cap(liked.name) + ". I'll remember. If I find any, it's yours.", "I'll remember. If I find any, it's yours.");
            return true;
        }
        return false;
    }

    /**
     * The last try before he gives up: ask about the part he did get.
     * Returns false if there was nothing to hold on to.
     */
    static boolean clarify(Talk.Ctx c, String text) {
        Thing thing = thing(text);
        Matcher told = TOLD.matcher(text);
        if (thing != null && told.find()) {
            // "I found diamonds." Not a request: he reacts to it.
            boolean rare = thing.item == Items.DIAMOND || thing.item == Items.EMERALD || thing.item == Items.GOLD_INGOT
                    || thing.item == Items.LAPIS_LAZULI || thing.item == Items.REDSTONE;
            if (rare) speak(c, cap(thing.name) + "? Keep them somewhere safe. Somewhere he doesn't go.", "Keep them somewhere safe. Somewhere he doesn't go.");
            else speak(c, cap(thing.name) + ". Good. We'll need that.", "Good. We'll need that.");
            return true;
        }
        if (thing != null && (Words.startsLikeQuestion(text) || GET.matcher(text).find() || NEED.matcher(text).find() || MAKE.matcher(text).find()
                || Words.count(text) <= 3)) {
            speak(c, cap(thing.name) + "? Do you want me to get you some, or make one?", "Do you want me to get you some, or make one?");
            c.steve.work().offer(c.player.getUUID(), thing.item, 4, false, c.now);
            return true;
        }
        if (GET.matcher(text).find() || NEED.matcher(text).find()) {
            speak(c, "Get what? Wood? Stone? Tell me what you need.");
            return true;
        }
        if (MAKE.matcher(text).find()) {
            speak(c, "Make what? Say what it's called. If I've seen it made, I can do it.");
            return true;
        }
        return false;
    }

    // ---- answers ------------------------------------------------------------------------

    /** "What are you doing?" from what he is really doing. False when he's idle, so his usual answers can have it. */
    private static boolean doing(Talk.Ctx c, SteveWork work) {
        String job = work.jobName();
        SteveWork.Request r = work.request();
        String goal = work.goals().doingLine();
        if (r != null) {
            speak(c, "Getting you " + nameOf(r.item()) + ". I haven't forgotten.", "I haven't forgotten what you asked.");
        } else if (goal != null && job != null && (job.startsWith("mine") || job.equals("hunt") || job.startsWith("gather")
                || job.equals("smelt") || job.startsWith("craft") || job.equals("build") && work.chores().build().kind() != null
                && work.chores().build().kind().equals("home"))) {
            // His own plan, from where he really is with it.
            speak(c, goal);
        } else if (job == null) {
            if (!c.player.getUUID().equals(c.steve.followingId())) return false;
            speak(c, "Following you. You walk fast, you know.");
        } else if (job.startsWith("gather")) {
            speak(c, "Getting what we need. Wood, stone. Whatever's next.");
        } else if (job.startsWith("craft")) {
            speak(c, "Making " + nameOf(job.substring(6)) + ".", "Making something. Watch, if you want.");
        } else if (job.startsWith("place")) {
            speak(c, "Putting it down where we can use it.");
        } else if (job.equals("torch")) {
            speak(c, "Lights. He doesn't like light.");
        } else if (job.equals("smelt")) {
            speak(c, "Smelting iron. It takes a while. Everything good takes a while.");
        } else if (job.equals("hand")) {
            speak(c, "Bringing you something.");
        } else if (job.equals("build")) {
            speak(c, "Building. Walls first, then the roof. Don't stand where the walls go.");
        } else if (job.equals("store")) {
            speak(c, "Putting the extra in the chest. My pockets are full of rocks.");
        } else if (job.equals("harvest")) {
            speak(c, "Picking what's ripe. The seeds go back in.");
        } else if (job.equals("read")) {
            speak(c, "Reading the sign. Somebody wanted it read.");
        } else if (job.equals("tune") || job.equals("look")) {
            speak(c, "Just looking. I haven't seen one of these before. Or I have, and I forgot.");
        } else if (job.equals("pack up")) {
            speak(c, "Picking my table back up. I'm not leaving it for him.");
        } else if (job.equals("flower")) {
            speak(c, "Nothing. Don't look. It's a surprise.");
        } else {
            speak(c, "Working. Someone has to.");
        }
        return true;
    }

    /** "What should I say to remind you?" Honest, from where his head is right now. */
    private static void remind(Talk.Ctx c) {
        int remembered = c.memory.count("mem_");
        if (c.memory.sanity < 35f) {
            speak(c, pick(c, "Say it like it's normal. Say my name, and where we are. If you sound scared, I get scared.",
                    "Don't ask me what I remember. Tell me. Tell me something true, and I'll hold on to it."));
        } else if (remembered == 0) {
            speak(c, pick(c, "I don't know. Places, maybe. If you take me somewhere I've been, something might come back.",
                    "Show me old things. Broken things. Things someone built and left. That's where I keep finding pieces."));
        } else {
            speak(c, pick(c, "Say the names. Rana. The house with the red door. Things come back when somebody else says them.",
                    "Take me back to the places. Every time we find something old, I get a little more back. You've seen it happen."));
        }
    }

    /** "What should we do?" A real suggestion, from how things stand. */
    private static void suggest(Talk.Ctx c, SteveWork work) {
        ServerLevel level = c.level;
        boolean home = dev.leftbehind.story.StoryDirector.homeOf(c.player, level) != null;
        if (level.isDarkOutside() && level.canSeeSky(c.player.blockPosition().above())) {
            speak(c, home ? "Go home. Now. We can do everything else in the morning."
                    : "Get under something. If we don't have anything, I'll build us a shelter. Just say yes.");
            if (!home) work.chores().build().offerShelter(level, c.player);
            return;
        }
        if (!home && !work.chores().build().building()) {
            speak(c, "We need a base. Somewhere with a door. Want me to build one? Say build a base.");
            return;
        }
        if (c.player.getInventory().countItem(Items.IRON_INGOT) < 3 && work.countFor(Items.IRON_INGOT) < 3) {
            speak(c, "Iron. Better tools, armour. Find a cave and I'll help you dig. Bring torches.");
            return;
        }
        if (c.player.getFoodData().getFoodLevel() < 12) {
            speak(c, "Food. You're hungry, I can tell. Animals, or a farm. A farm stays.");
            return;
        }
        if (c.memory.count("mem_") < 3) {
            speak(c, "Explore. There are old places out there. Things someone built and left. I want to see them.");
            return;
        }
        speak(c, pick(c, "Diamonds. Deep down, near the lava. Carefully.", "Build something big. Something that lasts. I like things that last."));
    }

    private static void request(Talk.Ctx c, SteveWork work, Thing thing, int count, boolean make) {
        Item item = thing.item;
        int n = count > 0 ? count : make ? 1 : (isTool(item) ? 1 : 8);
        if (work.countFor(item) >= n) {
            work.ask(new SteveWork.Request(c.player.getUUID(), item, n, false));
            speak(c, "I have some. Here.");
            return;
        }
        if (!work.canGather(item) && !SteveWork.craftable(c.level, item)) {
            speak(c, "I don't know where " + thing.name + " comes from. If I see some, I'll bring it.", "I don't know where to get that. If I see some, I'll bring it.");
            return;
        }
        if (make || !work.canGather(item)) {
            if (!SteveWork.knows(c.memory, item)) {
                speak(c, "I've never made " + thing.name + ". Make one where I can see, and I'll learn.",
                        "I've never made that. Make one where I can see, and I'll learn.");
                return;
            }
            work.ask(new SteveWork.Request(c.player.getUUID(), item, n, true));
            String missing = work.missingFor(c.level, item);
            if (missing == null) speak(c, "Alright. Give me a minute.");
            else speak(c, "I know how. I need " + missing + " first. I'll get it.", "I know how. I just need a few things first.");
            return;
        }
        work.ask(new SteveWork.Request(c.player.getUUID(), item, n, false));
        speak(c, cap(thing.name) + ". Alright. Give me a minute.", "Alright. Give me a minute.");
    }

    private static void canMake(Talk.Ctx c, SteveWork work, Thing thing, int count) {
        if (!SteveWork.knows(c.memory, thing.item)) {
            speak(c, "Not yet. Make " + thing.name + " where I can see you do it. I learn by watching.",
                    "Not yet. Make one where I can see you do it. I learn by watching.");
            return;
        }
        String missing = work.missingFor(c.level, thing.item);
        if (missing == null) {
            speak(c, "Yes. I have everything for it. Do you want one?", "Yes. I have everything for it. Do you want one?");
        } else {
            speak(c, "Yes, I know how. I'd need " + missing + ". Do you want me to?", "Yes, I know how. Do you want me to?");
        }
        work.offer(c.player.getUUID(), thing.item, Math.max(1, count), true, c.now);
    }

    /** How you get the things you don't craft. All recorded. */
    private static final Map<Item, String> HOW_TO_GET = Map.ofEntries(
            Map.entry(Items.OAK_LOG, "Wood comes from trees. Punch the trunk, or use an axe. It's faster with an axe."),
            Map.entry(Items.COBBLESTONE, "Stone. Dig it with a pickaxe, even a wooden one. With your hands you get nothing."),
            Map.entry(Items.COAL, "Coal is in the stone, black spots. Any pickaxe will do."),
            Map.entry(Items.IRON_INGOT, "Iron ore is stone with orange spots. A stone pickaxe, then smelt the raw iron in a furnace."),
            Map.entry(Items.RAW_IRON, "Iron ore is stone with orange spots. A stone pickaxe, then smelt the raw iron in a furnace."),
            Map.entry(Items.GOLD_INGOT, "Gold is deeper down. You need an iron pickaxe, then a furnace."),
            Map.entry(Items.COPPER_INGOT, "Copper is everywhere in the stone, green and orange. Stone pickaxe, then the furnace."),
            Map.entry(Items.DIAMOND, "Diamonds are deep, near the bottom. Only an iron pickaxe gets them out. Watch for lava."),
            Map.entry(Items.EMERALD, "Emeralds hide in the mountains. Or the villagers trade them. I never trusted that."),
            Map.entry(Items.LAPIS_LAZULI, "Lapis is blue, in the stone. A stone pickaxe is enough."),
            Map.entry(Items.REDSTONE, "Redstone is deep, red dust in the rock. You need iron to get it."),
            Map.entry(Items.OBSIDIAN, "Water on lava. Then a diamond pickaxe, and a lot of patience."),
            Map.entry(Items.STRING, "Spiders drop it. Or cobwebs, if you cut them."),
            Map.entry(Items.LEATHER, "Cows. I don't like that part."),
            Map.entry(Items.FLINT, "Dig gravel. Sometimes it gives you flint instead."));

    /** How you get a thing nobody crafts ("Diamonds are deep, near the bottom."), or null. */
    static @Nullable String howToGet(Item item) {
        return HOW_TO_GET.get(item);
    }

    private static void howToMake(Talk.Ctx c, Thing thing) {
        String how = HOW_TO_GET.get(thing.item);
        if (how != null) {
            speak(c, how);
            return;
        }
        String recipe = SteveWork.describeRecipe(c.level, thing.item);
        if (recipe != null && Today.recipeChanged(c, thing.item)) {
            speak(c, dev.leftbehind.today.TodayBook.get().any("recipe_changed", c.random));
        }
        String station = recipe == null ? SteveWork.stationFor(c.level, thing.item) : null;
        if (station != null && !station.equals("furnace")) {
            String line = dev.leftbehind.today.TodayBook.get().any("station", c.random);
            speak(c, cap(thing.name) + ". " + line + " A " + station + ".", line);
        } else if (station != null) {
            speak(c, cap(thing.name) + ". You make that in a furnace.", null);
        } else if (recipe == null) {
            speak(c, "I don't think you make " + thing.name + ". I think you find it.", "I don't think you make that. I think you find it.");
        } else {
            speak(c, cap(thing.name) + ": " + recipe + ".", null);
        }
    }

    /** "Where is iron?" He looks around you for real. */
    private static void where(Talk.Ctx c, Thing thing, String text) {
        BlockMatch match = matcherFor(thing.item);
        // "Where are my diamonds?" In the chest he looked into with you.
        BlockPos chest = dev.leftbehind.story.Glances.chestWith(c.level, c.memory, c.player.blockPosition(), item -> item == thing.item);
        if (chest != null && (match == null || text.contains(" my ") || text.contains(" our ") || text.contains(" the "))) {
            BlockPos you = c.player.blockPosition();
            int dx = chest.getX() - you.getX(), dz = chest.getZ() - you.getZ();
            int away = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
            c.steve.getLookControl().setLookAt(chest.getX() + 0.5, chest.getY() + 0.5, chest.getZ() + 0.5);
            speak(c, away < 4 ? "It's in that chest, right there. I saw it." : "In your chest, about " + away + " blocks " + direction(dx, dz) + ". I saw it there.",
                    "It's in your chest. I saw it there.");
            return;
        }
        if (match == null) {
            speak(c, "I don't know where " + thing.name + " comes from. Not around here.", "I don't know. Not around here.");
            return;
        }
        BlockPos center = c.player.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-24, -16, -24), center.offset(24, 12, 24))) {
            double d = pos.distSqr(center);
            if (d >= bestD) continue;
            BlockState state = c.level.getBlockState(pos);
            if (!match.test(state)) continue;
            best = pos.immutable();
            bestD = d;
        }
        if (best == null) {
            speak(c, "None near here. Deeper, maybe. Or further out.", "None near here. Deeper, maybe. Or further out.");
            return;
        }
        int dx = best.getX() - center.getX();
        int dy = best.getY() - center.getY();
        int dz = best.getZ() - center.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        String way = direction(dx, dz);
        String depth = dy < -4 ? ", down below us" : dy > 4 ? ", up above" : "";
        c.steve.getLookControl().setLookAt(best.getX() + 0.5, best.getY() + 0.5, best.getZ() + 0.5);
        speak(c, dist < 3 ? "Right here. Under your feet, nearly" + depth + "." : "There's " + thing.name + " about " + dist + " blocks " + way + depth + ".",
                null);
    }

    private static String direction(int dx, int dz) {
        String ns = dz < -Math.abs(dx) / 2 ? "north" : dz > Math.abs(dx) / 2 ? "south" : "";
        String ew = dx > Math.abs(dz) / 2 ? "east" : dx < -Math.abs(dz) / 2 ? "west" : "";
        if (!ns.isEmpty() && !ew.isEmpty()) return ns + "-" + ew;
        return ns.isEmpty() ? ew : ns;
    }

    // ---- the things in a sentence ---------------------------------------------------------

    /** An item someone talked about, and the name they used for it. */
    record Thing(Item item, String name) {}

    private static @Nullable Map<String, Item> lexicon;

    /** Plain words people use for things, before the game's own names. */
    private static final Map<String, Item> ALIASES = new LinkedHashMap<>();

    static {
        for (String w : new String[]{"wood", "log", "logs", "tree", "trees", "timber", "lumber"}) ALIASES.put(w, Items.OAK_LOG);
        for (String w : new String[]{"plank", "board", "planks", "boards"}) ALIASES.put(w, Items.OAK_PLANKS);
        for (String w : new String[]{"stone", "cobble", "cobblestone", "rock", "rocks", "stones"}) ALIASES.put(w, Items.COBBLESTONE);
        for (String w : new String[]{"iron", "iron ingot", "raw iron", "iron ore"}) ALIASES.put(w, Items.IRON_INGOT);
        for (String w : new String[]{"gold", "gold ingot", "raw gold", "gold ore"}) ALIASES.put(w, Items.GOLD_INGOT);
        for (String w : new String[]{"copper", "copper ingot", "raw copper", "copper ore"}) ALIASES.put(w, Items.COPPER_INGOT);
        for (String w : new String[]{"diamond", "diamonds", "diamond ore", "dia", "dias"}) ALIASES.put(w, Items.DIAMOND);
        for (String w : new String[]{"coal", "coal ore", "fuel"}) ALIASES.put(w, Items.COAL);
        for (String w : new String[]{"lapis", "lapis lazuli"}) ALIASES.put(w, Items.LAPIS_LAZULI);
        for (String w : new String[]{"redstone", "red stone", "redstone dust"}) ALIASES.put(w, Items.REDSTONE);
        for (String w : new String[]{"emerald", "emeralds"}) ALIASES.put(w, Items.EMERALD);
        for (String w : new String[]{"torch", "torches", "light", "lights"}) ALIASES.put(w, Items.TORCH);
        for (String w : new String[]{"table", "crafting table", "workbench", "craft table", "crafting bench"}) ALIASES.put(w, Items.CRAFTING_TABLE);
        for (String w : new String[]{"pickaxe", "pick", "pickax"}) ALIASES.put(w, Items.STONE_PICKAXE);
        ALIASES.put("axe", Items.STONE_AXE);
        ALIASES.put("sword", Items.STONE_SWORD);
        ALIASES.put("stick", Items.STICK);
        ALIASES.put("chest", Items.CHEST);
        ALIASES.put("furnace", Items.FURNACE);
    }

    private static final Set<String> NOT_THINGS = Set.of("air", "light", "barrier", "structure void", "jigsaw", "debug stick", "me", "you",
            "it", "him", "her", "them", "some", "more", "any", "a", "an", "the", "one", "please", "steve", "herobrine", "time", "name",
            "map", "book", "spawn", "bed", "home", "fire", "string", "egg", "bowl", "music", "clock");

    private static Map<String, Item> lexicon() {
        if (lexicon != null) return lexicon;
        Map<String, Item> map = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            String words = id.getPath().replace('_', ' ').replace('/', ' ');
            if (NOT_THINGS.contains(words) || id.getPath().contains("spawn_egg") || id.getPath().contains("command")) continue;
            if (!dev.leftbehind.entity.SteveGear.foreign(id)) {
                map.putIfAbsent(words, item);
                continue;
            }
            // From a mod: by its name as you read it, too. A single everyday word ("guide", "rope") stays an everyday word.
            for (String way : new String[]{words, Words.normalize(new ItemStack(item).getHoverName().getString()).strip()}) {
                if (way.length() > 2 && !NOT_THINGS.contains(way) && !(way.indexOf(' ') < 0 && Words.common(way))) map.putIfAbsent(way, item);
            }
        }
        map.putAll(ALIASES);
        lexicon = map;
        return map;
    }

    /** The item a few words name ("iron ingots", "a bed"), or null. */
    public static @Nullable Item itemNamed(String text) {
        Thing t = thing(" " + Words.normalize(text).strip() + " ");
        return t == null ? null : t.item();
    }

    /** Finds the longest run of words that names an item, plurals and all. */
    static @Nullable Thing thing(String text) {
        List<String> tokens = new ArrayList<>();
        for (String t : Words.tokens(text)) tokens.add(t);
        Map<String, Item> lex = lexicon();
        for (int len = Math.min(5, tokens.size()); len >= 1; len--) {
            for (int i = 0; i + len <= tokens.size(); i++) {
                StringBuilder sb = new StringBuilder();
                for (int k = 0; k < len; k++) {
                    if (k > 0) sb.append(' ');
                    String w = tokens.get(i + k);
                    sb.append(k == len - 1 ? Words.singular(w) : w);
                }
                String phrase = sb.toString();
                if (NOT_THINGS.contains(phrase)) continue;
                Item item = lex.get(phrase);
                if (item == null) {
                    // "planks" -> "plank" is handled; try the raw last word too ("glass" stays "glass").
                    String rawPhrase = String.join(" ", tokens.subList(i, i + len));
                    item = lex.get(rawPhrase);
                    if (item != null) phrase = rawPhrase;
                }
                if (item != null && item != Items.AIR) return new Thing(item, phrase);
            }
        }
        return null;
    }

    static int number(String text) {
        Matcher m = NUMBER.matcher(text);
        if (m.find()) return Math.min(256, Integer.parseInt(m.group(1)));
        for (String t : Words.tokens(text)) {
            Integer n = NUMBER_WORDS.get(t);
            if (n != null) return n;
        }
        return 0;
    }

    private static boolean isTool(Item item) {
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        return path.endsWith("pickaxe") || path.endsWith("_axe") || path.endsWith("sword") || path.endsWith("shovel") || path.endsWith("hoe")
                || item == Items.CRAFTING_TABLE || item == Items.FURNACE || item == Items.CHEST || path.endsWith("bucket");
    }

    interface BlockMatch {
        boolean test(BlockState state);
    }

    private static @Nullable BlockMatch matcherFor(Item item) {
        TagKey<Block> tag = item == Items.COAL ? SteveWork.COAL
                : item == Items.IRON_INGOT || item == Items.RAW_IRON ? SteveWork.IRON
                : item == Items.COPPER_INGOT || item == Items.RAW_COPPER ? SteveWork.COPPER
                : item == Items.GOLD_INGOT || item == Items.RAW_GOLD ? SteveWork.GOLD
                : item == Items.DIAMOND ? SteveWork.DIAMOND
                : item == Items.EMERALD ? SteveWork.EMERALD
                : item == Items.LAPIS_LAZULI ? SteveWork.LAPIS
                : item == Items.REDSTONE ? SteveWork.REDSTONE
                : item == Items.OAK_LOG ? BlockTags.LOGS
                : null;
        if (tag != null) return state -> state.is(tag);
        if (item == Items.COBBLESTONE) return state -> state.is(BlockTags.BASE_STONE_OVERWORLD);
        if (item instanceof BlockItem block) return state -> state.is(block.getBlock());
        return null;
    }

    // ---- speaking -----------------------------------------------------------------------

    static String nameOf(Item item) {
        return new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT);
    }

    private static String nameOf(String path) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(path));
        return item == Items.AIR ? path.replace('_', ' ') : nameOf(item);
    }

    /** Where his house is (he looks at it), or why he has one at all. */
    private static void house(Talk.Ctx c, boolean why) {
        BlockPos center = dev.leftbehind.entity.SteveHome.center(c.memory);
        boolean built = dev.leftbehind.entity.SteveHome.built(c.memory);
        if (center == null) {
            speak(c, why ? "I don't have one yet. I want one. Somewhere that's mine." : "Nowhere yet. Wherever you are, I suppose.");
            return;
        }
        c.steve.getLookControl().setLookAt(center.getX() + 0.5, center.getY() + 1.5, center.getZ() + 0.5);
        if (why) {
            if (!built) {
                speak(c, "I'm building one. I want somewhere that's mine. Everything I had before is gone.");
                return;
            }
            speak(c, "Because I wanted somewhere to come back to. Everything I had before is gone. This one I made myself.");
            speak(c, "I built it next to yours. So I'd always know where you were.");
            return;
        }
        if (!built) {
            speak(c, "Over there. It isn't finished yet. I'll finish it.");
            return;
        }
        speak(c, pick(c, "That one. I built it myself. It has a bed and everything.", "My house. Over there. I sleep there when you're home."));
        String dir = dev.leftbehind.entity.SteveHome.direction(c.player.blockPosition(), center);
        speak(c, switch (dir) {
            case "north" -> "It's north of here.";
            case "south" -> "It's south of here.";
            case "east" -> "It's east of here.";
            case "west" -> "It's west of here.";
            default -> "You're standing right by it.";
        });
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String pick(Talk.Ctx c, String... lines) {
        return lines[c.random.nextInt(lines.length)];
    }

    /** A line with a recording, spoken as written. */
    private static void speak(Talk.Ctx c, String line) {
        SteveVoice.steve(c.steve, line, line);
    }

    /**
     * A line built from your words: typed as written, and if part of it was recorded ahead of time,
     * that part is spoken.
     */
    private static void speak(Talk.Ctx c, String text, @Nullable String voiced) {
        SteveVoice.steve(c.steve, text, voiced);
    }
}
