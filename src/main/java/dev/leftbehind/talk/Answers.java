package dev.leftbehind.talk;

import dev.leftbehind.entity.SteveWork;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What Steve says when nothing else in the talk system had an answer. He never says he doesn't know a word: he knows
 * the game's things (from the game's own recipes and creatures), and to everything else he answers the kind of thing it
 * was (a why, a who, a can-you, good news, bad news) the way somebody would who is listening to you.
 */
final class Answers {
    private Answers() {}

    private static final Pattern ABOUT = Pattern.compile(
            " (?:what is|what are|whats|what was|do you know what|do you know about|do you know|tell me about|what about|have you heard of|what do you think of|what do you think about|"
            + "what does|what do|ever seen|have you ever seen|have you seen) (?:a |an |the |some |any )*([a-z ]+?) (?:is |are |do |does |mean |for )?$");
    private static final Pattern MEANS = Pattern.compile(" (?:a |an |the )?([a-z]{3,20}) means (.+) $");

    /** "A castle means a big house": he keeps it. */
    static boolean taught(Talk.Ctx c, String text) {
        Matcher m = MEANS.matcher(text);
        if (!m.find()) return false;
        String word = m.group(1);
        if (word.equals("that") || word.equals("this") || word.equals("what") || word.equals("which")) return false;
        String def = m.group(2).trim();
        if (def.length() > 60) def = def.substring(0, 60);
        if (c.memory.learned.size() < 80) c.memory.learned.put(Words.singular(word), def + "|" + Talk.displayName(c));
        c.memory.setDirty();
        c.word = word;
        c.def = def;
        Talk.say(c, "learned", TalkBook.get().unknownWords.get("learned"));
        return true;
    }

    /** "What's a blast furnace?" "Tell me about zombie villagers." From what the game itself knows about it. */
    static boolean about(Talk.Ctx c, String text) {
        Matcher m = ABOUT.matcher(text);
        if (!m.find()) return false;
        String asked = m.group(1);
        EntityType<?> mob = creature(asked);
        if (mob != null) {
            if (Today.about(c, mob, null)) return true;
            String name = cap(mob.getDescription().getString().toLowerCase(Locale.ROOT));
            boolean bad = mob.getCategory() == MobCategory.MONSTER;
            if (bad) say(c, "about_bad", name, "Bad news. Hit it, step back, hit it again.", "It comes for you. Keep something solid between you and it.",
                    "If you see one, tell me. Don't be brave on your own.");
            else say(c, "about_good", name, "It won't hurt you. I like those.", "Harmless. Mostly. Don't stare at it too long, it gets shy.");
            return true;
        }
        Mind.Thing thing = Mind.thing(" " + asked + " ");
        if (thing == null) return false;
        Item item = thing.item();
        if (Today.about(c, null, item)) return true;
        ItemStack stack = new ItemStack(item);
        String name = cap(thing.name());
        String recipe = SteveWork.describeRecipe(c.level, item);
        if (recipe != null) {
            say(c, "about_recipe", name + "? You make it from " + recipe, "I know how that goes together. Listen.", "I can make that. It isn't hard.");
        } else if (stack.has(DataComponents.FOOD)) {
            say(c, "about_food", name, "You eat it. I'd eat it right now, actually.", "Food. The best kind of thing to find.");
        } else if (item instanceof BlockItem) {
            say(c, "about_block", name, "It stays where you put it. I like that in a block.", "You can build with that. I would.");
        } else {
            say(c, "about_item", name, "I've carried one of those. Keep it. You never know.", "Good to have. Put it somewhere you'll remember.");
        }
        return true;
    }

    private static void say(Talk.Ctx c, String key, String lead, String... lines) {
        int i = c.random.nextInt(lines.length);
        Integer last = c.session.lastVariant.get(key);
        if (last != null && last == i) i = (i + 1) % lines.length;
        c.session.lastVariant.put(key, i);
        dev.leftbehind.story.SteveVoice.steve(c.steve, lead + ". " + lines[i], lines[i]);
    }

    private static @Nullable Map<String, EntityType<?>> creatures;

    static @Nullable EntityType<?> creature(String asked) {
        if (creatures == null) {
            Map<String, EntityType<?>> all = new HashMap<>();
            for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                if (type.getCategory() == MobCategory.MISC) continue;
                net.minecraft.resources.Identifier id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
                String name = id.getPath().replace('_', ' ');
                // The game's own creature keeps its name when a mod has one that's called the same.
                if (id.getNamespace().equals("minecraft")) all.put(name, type);
                else all.putIfAbsent(name, type);
            }
            creatures = all;
        }
        String s = asked.trim();
        EntityType<?> type = creatures.get(s);
        if (type != null) return type;
        int cut = s.lastIndexOf(' ');
        String last = Words.singular(cut < 0 ? s : s.substring(cut + 1));
        return creatures.get(cut < 0 ? last : s.substring(0, cut + 1) + last);
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---- the kind of thing it was -------------------------------------------------------------

    private static final Pattern CAN_YOU = Pattern.compile("^ (steve )?(can|could|will|would) (you|we) ");
    private static final Pattern SHOULD = Pattern.compile("^ (steve )?(should|shall) (i|we) | (is it safe|is it a good idea|do you think (i|we) should) ");
    private static final Pattern YOU = Pattern.compile("^ (steve )?(do|did|are|were|have|has|is|was) (you|your) ");
    private static final Pattern GOOD = Pattern.compile(
            " (yay|wow|awesome|amazing|great|cool|nice|sweet|perfect|finally|yes+|beautiful|love|happy|excited|lets go+|won|win|epic|insane|poggers|pog) ");
    private static final Pattern BAD = Pattern.compile(
            " (ugh|damn|dang|sad|bad|hate|terrible|awful|lost everything|died|hurts|annoying|annoyed|stupid|worst|broke|broken|tired|sick|cry|crying|fail|failed|unfair|noo+) ");
    private static final Pattern ME = Pattern.compile("^ (steve )?(i|im|my|we|our) ");

    /** Always finds something to say. */
    static void toAnything(Talk.Ctx c, String text, String raw) {
        List<String> tokens = Words.tokens(text);
        String first = tokens.isEmpty() ? "" : tokens.get(0).equals("steve") && tokens.size() > 1 ? tokens.get(1) : tokens.get(0);
        boolean question = raw.contains("?") || Words.startsLikeQuestion(text) || Words.startsLikeQuestion(" " + first + " ");
        boolean dark = c.level.isDarkOutside();
        if (question) {
            if (text.contains(" why ") || text.contains(" how come ")) pick(c, "why", WHY);
            else if (SHOULD.matcher(text).find()) pick(c, dark ? "should_dark" : "should_day", dark ? SHOULD_DARK : SHOULD_DAY);
            else if (CAN_YOU.matcher(text).find()) pick(c, "can", CAN);
            else if (first.equals("who") || first.equals("whose")) pick(c, "who", WHO);
            else if (first.equals("when")) pick(c, "when", WHEN);
            else if (first.equals("where")) pick(c, "where", WHERE);
            else if (first.equals("how")) pick(c, "how", HOW);
            else if (YOU.matcher(text).find()) pick(c, "you", ABOUT_ME);
            else pick(c, "what", WHAT);
            return;
        }
        if (BAD.matcher(text).find()) pick(c, "bad", BAD_NEWS);
        else if (GOOD.matcher(text).find()) pick(c, "good", GOOD_NEWS);
        else if (ME.matcher(text).find()) pick(c, "me", ABOUT_YOU);
        else pick(c, "any", ANYTHING);
    }

    private static void pick(Talk.Ctx c, String key, String[] lines) {
        int i = c.random.nextInt(lines.length);
        Integer last = c.session.lastVariant.get("any_" + key);
        if (last != null && last == i) i = (i + 1) % lines.length;
        c.session.lastVariant.put("any_" + key, i);
        dev.leftbehind.story.SteveVoice.steve(c.steve, lines[i]);
    }

    static final String[] WHY = {
            "I ask myself that a lot. I never get very far.",
            "Because somebody wanted it like that. That's usually the reason.",
            "Ask me again tonight. I think better when it's quiet.",
            "I stopped asking why. Then you showed up, and now I'm asking again.",
            "Honestly? I think it just happened, and everybody got used to it."};
    static final String[] SHOULD_DAY = {
            "It's still light. If we're doing it, now's good.",
            "Yes. Bring torches. Whatever it is, bring torches.",
            "I'd say yes. I usually say yes to you."};
    static final String[] SHOULD_DARK = {
            "Not in the dark. Wait for morning. Please.",
            "Tomorrow. Things go wrong at night. You've seen it.",
            "Can it wait until the sun's up? I'd feel better."};
    static final String[] CAN = {
            "I can dig, chop, build, cook, and carry a lot. Pick one and I'm on it.",
            "Show me once and I'll do it with you.",
            "Probably. Tell me where to start.",
            "I'll try. I've gotten pretty good at trying."};
    static final String[] WHO = {
            "There were four of us, once. Nobody else I'd swear to.",
            "Somebody who was here before me, maybe. There's always somebody before.",
            "I'd tell you if I knew. I'm not hiding anyone from you."};
    static final String[] WHEN = {
            "I'm bad with when. It's light, and then it's dark, and then you're here.",
            "Soon, I think. Or a very long time ago. Those feel about the same to me.",
            "Give it a day. Most things show up in a day."};
    static final String[] WHERE = {
            "Not close by. I've walked around here enough to know.",
            "I haven't seen it yet. If I do, I'll come and get you.",
            "Let's look. You take that side, I'll take this one."};
    static final String[] HOW = {
            "Slowly, with your hands. That's how I do everything.",
            "I'd just start, and see what falls over.",
            "Let me watch you do it once. Then I'll tell you what you did."};
    static final String[] ABOUT_ME = {
            "Sometimes. Depends on the day. Today, a little.",
            "Yeah. I think so. More since you got here.",
            "Not the way you do. But yes, sort of.",
            "I'd have to think about that one. Walk with me while I do."};
    static final String[] WHAT = {
            "Tell me about it while we walk. I like how you explain things.",
            "You'd know better than me. What do you think it is?",
            "Something from after my time, I bet. Is it any good?",
            "I'm not sure. Is it something we can eat, or something we run from?"};
    static final String[] GOOD_NEWS = {
            "Ha. I like it when you're like this.",
            "Good. We were due some good news.",
            "See? I told you. Well, I thought it. But I thought it loudly.",
            "That's the best thing I've heard all day. I've mostly heard sheep."};
    static final String[] BAD_NEWS = {
            "That's rough. Sit down a minute. I'll keep watch.",
            "Hey. It's okay. We've had worse nights than this.",
            "I'm sorry. Want to go hit a tree? It helps. It really does.",
            "Okay. Then we fix it. You and me, one block at a time."};
    static final String[] ABOUT_YOU = {
            "I'm listening. Go on.",
            "You did, huh? Tell me the rest.",
            "I believe you. You don't lie to me. I'd notice.",
            "Okay. I'm with you. What happens next?"};
    static final String[] ANYTHING = {
            "Okay. I'm with you.",
            "Mm. Yeah. I was thinking something like that.",
            "Alright. Where to next?",
            "I'll remember you said that. I remember most of what you say.",
            "Fair enough. You lead, I'll carry things."};
}
