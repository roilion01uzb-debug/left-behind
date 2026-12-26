package dev.leftbehind.talk;

import dev.leftbehind.entity.OriginalSteve;
import dev.leftbehind.entity.SteveGear;
import dev.leftbehind.entity.SteveMining;
import dev.leftbehind.entity.SteveWork;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.today.Ages;
import dev.leftbehind.today.Mods;
import dev.leftbehind.today.Shaders;
import dev.leftbehind.today.TodayBook;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Talking about Minecraft as it is now. He is the first Steve, from the beta days, so most of it came after him, but he has
 * looked at all of it since: he knows which version this is, what each update brought, what came from a mod and which one, and
 * what the light looks like today. "What is this?" is about what you're looking at or holding.
 */
public final class Today {
    private Today() {}

    /** One thing you can ask about: a creature, a block or an item. */
    private record Found(Identifier id, String name, boolean creature, @Nullable EntityType<?> type, @Nullable BlockState block, ItemStack stack) {
        Ages.Age age() {
            return Ages.age(id, creature);
        }

        @Nullable String since() {
            return creature ? Ages.creature(id) : Ages.thing(id);
        }
    }

    private static final String THIS = "(?:this|that|these|those|it|one of (?:these|those)|(?:this|that) (?:thing|block|item|animal|mob|creature|monster|ore|tree|plant|flower|tool|weapon|food|stuff|one))";
    private static final String THERE = "(?: is| are| here| there| over there| right here| in my hands?| before| do| called| for| i am holding| i have| i found| guy| behind (?:you|me|us))*(?: steve)? $";
    private static final Pattern POINT = Pattern.compile("(?: what is| what are| what kind of thing is| do you know what| have you (?:ever )?seen| ever seen| what does| what do) " + THIS + THERE);
    /** These can be about anything you two were talking about: only about the thing in front of you when it's worth a question. */
    private static final Pattern MAYBE_POINT = Pattern.compile("(?: do you know| you know| tell me about| what about| what do you think (?:of|about)| do you like| like) " + THIS.replace("|it|", "|") + THERE);
    private static final Pattern HOLDING = Pattern.compile(" (?:what am i|what i am|do you see what i am|you see what i am) (holding|wearing|looking at|carrying|pointing at) ");
    private static final Pattern WHICH_MOD = Pattern.compile(" (?:(?:what|which) mod (?:is|are|does|do|added|adds|brought|made)|(?:is|are|was) " + THIS + " (?:from |part of )?(?:a |an |some |one of (?:my|the|our) )?(?:mods?|modded|vanilla)|where (?:is|are|does|do|did) "
            + THIS + " (?:from|come from)) ");
    private static final Pattern WHERE_FROM = Pattern.compile("^ where ");
    private static final Pattern WHEN = Pattern.compile(" (?:when (?:was|were|did)|(?:what|which) (?:version|update) (?:was|were|did|is|are|added|adds|has|had|brought)|how old (?:is|are)|since when (?:is|are|do we have|have we had)) "
            + "(?:they |you |mojang |we )?(?:add |get |have |put in )?(?:a |an |the )*([a-z ]+?)(?: added| get| come| came| from| in| out| introduced| here| new| made| exist| to| the| game| minecraft)* $");
    private static final Pattern IS_NEW = Pattern.compile(" (?:is|are) (?:a |an |the )*([a-z ]+?) new (?:to you |steve )?$");

    private static final Pattern SHADERS = Pattern.compile(" (shaders?|shaderpacks?|hollow ?lights?|lighting|ray ?tracing|rtx)\\b| (the|this) light (look|now|today|like)| like (the|this) light ");
    /** Shadows are about the light only when there are any; otherwise they're about him. */
    private static final Pattern SHADOWS = Pattern.compile(" (your|my|these|the|real) shadows? ");
    private static final Pattern HOLLOW = Pattern.compile(" hollow ?lights? ");

    private static final Pattern MOD_WORD = Pattern.compile(" (mods?|modded|modpacks?|modding|add ?ons?|mod list) ");
    private static final Pattern MOD_LIST = Pattern.compile(" (which|what|how many|list|name|count|all) (?:of |are |is |the |my |our |your |these |those |other |do |does |kind |sort |this |installed )*(mods?|add ?ons?|modpack) ");
    private static final Pattern NOT_HERE = Pattern.compile(" (?:do (?:we|you|i) have|is there|have you (?:seen|tried|heard of)|what about|do you know|what does|is|did i (?:install|add)) (?:the |a |an |that )*([a-z ]{3,30}?) (?:mod|add ?on) ");
    private static final Pattern ABOUT_IT = Pattern.compile(" (what is|what are|what does|what do|do you (like|know|see|remember|notice)|did you (see|notice)|think (of|about)|tell me about|have you (seen|heard|noticed|tried)|i (installed|added|have|got|put in|downloaded)|is|how is) ");

    private static final Pattern THIS_VERSION = Pattern.compile("^ (?:do you know |tell me |guess )?(?:what|which) (?:(?:minecraft|game|mc) )?(?:version|update) (?:(?:of )?(?:minecraft |the game |mc )?(?:is|are|am) (?:this|it|we|you|i|minecraft|the game)|this is|we are|you are|it is|i am)(?: on| in| at| running| playing| using| now| right now| currently| minecraft)* $");
    private static final Pattern FIRST_STEVE = Pattern.compile(" (?:are you|you are|you (?:really )?the|is it true you are) (?:the |really |actually |that )*(?:original|og|first|old|oldest|real|classic) (?:steve|one|player) ");
    private static final Pattern WHICH_VERSION = Pattern.compile(" (?:what|which|current|this|your|our|the|latest|newest) (?:(?:minecraft|game|mc|current|latest|newest|new|of|the|is|are) )*(?:version|versions|update) | version (?:is|are|of|number) | (?:latest|newest|current) (?:minecraft|mc) ");
    private static final Pattern LATEST = Pattern.compile(" (latest|newest|up to date|newer|out of date|outdated) ");
    private static final Pattern NEWS = Pattern.compile(" (?:what is|what else is|what was|anything|something|what are the|the|tell me the|all the|any|these|those|like the|about the|know the|seen the|see the|some) new (?!to |friend|house|home|base|world|journal|name|with )| new (?:things|stuff|features?|blocks?|mobs?|items?|updates?|content) | (?:latest|newest|new|recent|last) updates? | what (?:did they|have they|has mojang|did mojang) (?:add|added|change|changed|do) | what (?:changed|has changed) (?:in|since) ");
    private static final Pattern NOT_NEWS = Pattern.compile(" new with you | what is new steve | (build|make|craft|get|need|want|bring|give) ");
    private static final Pattern OLD_DAYS = Pattern.compile(" (?:old|early|first|beta|alpha|classic) (?:days?|minecraft|times?|versions?|game|world) | (?:in|from|since|about|of|remember|played?|play) (?:the )?(?:beta|alpha) | back (?:in|on) (?:the |your )(?:day|days|time) | (?:has|have|how|did) (?:minecraft|the game|the world|things|everything|it all) (?:has |have )?changed? | how much has .{2,20} changed ");
    private static final Pattern MISS = Pattern.compile(" (?:do|did|would|dont) you (?:ever |still |not )?miss (?:it|the (?:old|beta|early)|beta|those|how it|old|that time|the way) | want (?:it|the old days) back ");
    private static final Pattern PREFER = Pattern.compile(" (?:do you (?:like|prefer|hate)|which (?:is|one is|was) better|is it better|was it better|what do you think (?:of|about)) .*(?:new (?:minecraft|version|versions|updates?|things|stuff|blocks|mobs|one)|now|today|then|before|old one|minecraft now|modern) | (?:is|was) (?:minecraft|the game|it) better (?:now|then|back|before|today|in|when)| (?:minecraft|the game|it) (?:is|was) better (?:now|then|back|before|today|in|when)");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])(1\\.\\d{1,2}(?:\\.\\d{1,2})?|2[5-9]\\.\\d(?:\\.\\d{1,2})?|3\\d\\.\\d)(?![\\d.]*\\d)");
    private static final Pattern VERSIONISH = Pattern.compile(" (beta|alpha|minecraft|mc|version|versions|update|updates|added|came|out|played|play|since|remember|new|about|think|like|know|better|what|when|from|heard|see|seen) ");

    // ---- questions --------------------------------------------------------------------------------

    /** Before he works out requests: what's this, which mod, the version, the updates, the light. */
    static boolean answer(Talk.Ctx c, String text, String raw) {
        // The question itself, without "steve," and "hey" in front.
        String t = text.replaceFirst("^ (?:hey |hi |yo |so |okay |and |but |wait |oh )*(?:steve )?(?:hey |so |okay )?", " ");
        if (THIS_VERSION.matcher(t).find()) {
            version(c, false);
            return true;
        }
        if (FIRST_STEVE.matcher(t).find()) {
            say(c, "", "og");
            return true;
        }
        Matcher when = WHEN.matcher(t);
        boolean aboutIt = POINT.matcher(t).find();
        boolean from = WHICH_MOD.matcher(t).find() && (Pattern.compile(" " + THIS + " ").matcher(t).find());
        Matcher holding = HOLDING.matcher(t);
        if (holding.find()) {
            Found f = holding.group(1).startsWith("look") || holding.group(1).startsWith("point") ? lookedAt(c) : holding.group(1).equals("wearing") ? worn(c) : held(c);
            if (f == null) f = pointed(c);
            return tell(c, f, false);
        }
        if (from) {
            Found f = pointed(c);
            // "Where did that come from?" is a fair question about anything around here; only a mod is an answer to it.
            if (!WHERE_FROM.matcher(t).find() || f != null && f.age() == Ages.Age.MOD) return tell(c, f, true);
        }
        if (aboutIt) {
            Found f = pointed(c);
            if (f != null || Pattern.compile(" what (is|are) ").matcher(t).find()) return tell(c, f, false);
        } else if (MAYBE_POINT.matcher(t).find()) {
            Found f = pointed(c);
            if (f != null && worth(f) >= 2) return tell(c, f, false);
        }
        if (when.find() && since(c, when.group(1))) return true;
        Matcher isNew = IS_NEW.matcher(t);
        if (isNew.find() && since(c, isNew.group(1))) return true;

        if (SHADERS.matcher(t).find() || Shaders.on(c.player) && SHADOWS.matcher(t).find()) {
            say(c, "", Shaders.answer(c.player, c.memory, HOLLOW.matcher(t).find()));
            return true;
        }
        if (mods(c, t)) return true;
        return versions(c, t, raw);
    }

    private static boolean mods(Talk.Ctx c, String text) {
        boolean word = MOD_WORD.matcher(text).find();
        Mods.Mod named = word || ABOUT_IT.matcher(text).find() ? Mods.named(text) : null;
        // "Do you like dynamic lights" names a mod; "do you like the trees" doesn't, even if there's a mod called Trees.
        if (named != null) {
            List<String> lines = Mods.say(named);
            pick(c, named.name() + ". ", "mod_" + named.id(), lines);
            c.memory.setFlag("met:mod:" + named.id());
            return true;
        }
        if (!word) return false;
        List<Mods.Mod> all = Mods.list();
        if (all.isEmpty()) {
            say(c, "", "no_mods");
            return true;
        }
        if (MOD_LIST.matcher(text).find()) {
            List<String> names = new ArrayList<>();
            for (Mods.Mod m : all) if (names.size() < 6) names.add(m.name());
            if (all.size() <= 6) pick(c, (all.size() == 1 ? "One that I can tell. " : "The ones I can tell: ") + join(names) + ". ", "mods_like", TodayBook.get().pool("mods_like"));
            else {
                String line = choose(c, "mods_count", TodayBook.get().pool("mods_count"));
                SteveVoice.steve(c.steve, line + " " + all.size() + ", if I counted right. " + join(names) + ", to start with.", line);
            }
            return true;
        }
        Matcher other = NOT_HERE.matcher(text);
        if (other.find() && !Pattern.compile("(any|which|what|this|new|other|good|better|my|favorite)").matcher(other.group(1)).matches()) {
            say(c, "", "not_installed");
            return true;
        }
        if (Pattern.compile(" (like|love|hate|think|mind|good|bad|better|enjoy|feel) ").matcher(text).find()) say(c, "", "mods_like");
        else say(c, "", "mods_first");
        c.memory.setFlag("mods_said");
        return true;
    }

    private static boolean versions(Talk.Ctx c, String text, String raw) {
        TodayBook book = TodayBook.get();
        // One update, by its number or by its name.
        Matcher number = NUMBER.matcher(raw);
        if (number.find() && (VERSIONISH.matcher(text).find() || Words.count(text) <= 4)) {
            String v = number.group(1);
            // Beta 1.7.3 isn't 1.7: that's his own.
            TodayBook.Update u = Pattern.compile(" (beta|alpha|infdev|indev) ").matcher(text).find() ? book.update("old") : Ages.of(v);
            if (u != null && u.version().equals("old")) {
                update(c, u);
                return true;
            }
            boolean ahead = Ages.compare(v, Ages.game()) > 0 && (u == null || Ages.compare(u.version(), Ages.game()) > 0 || Ages.compare(v, u.version()) > 0);
            if (ahead) say(c, "", u == null ? "unknown_version" : "not_yet");
            else if (u == null) say(c, "", "unknown_version");
            else update(c, u);
            return true;
        }
        for (TodayBook.Update u : book.updates) {
            if (u.version().equals("old")) continue;
            for (String w : u.words()) {
                if (!text.contains(" " + w.replace("&", "and").replaceAll(" +", " ") + " ")) continue;
                if (Ages.compare(u.version(), Ages.game()) > 0) say(c, "", "not_yet");
                else update(c, u);
                return true;
            }
        }
        if (MISS.matcher(text).find()) {
            say(c, "", "miss_it");
            return true;
        }
        if (NOT_NEWS.matcher(text).find()) return false;
        if (PREFER.matcher(text).find() && Pattern.compile(" (new|old|modern|minecraft|better|game) ").matcher(text).find()) {
            say(c, "", "like_new");
            return true;
        }
        if (OLD_DAYS.matcher(text).find()) {
            TodayBook.Update old = book.update("old");
            List<String> lines = new ArrayList<>(book.pool("old_days"));
            if (old != null) lines.addAll(old.say());
            pick(c, "", "old_days", lines);
            return true;
        }
        if (NEWS.matcher(text).find()) {
            news(c);
            return true;
        }
        if (WHICH_VERSION.matcher(text).find()) {
            version(c, LATEST.matcher(text).find());
            return true;
        }
        return false;
    }

    /** "Twenty-six point three. Wilderness Bound, they call it." */
    private static void version(Talk.Ctx c, boolean latest) {
        TodayBook book = TodayBook.get();
        TodayBook.Update now = Ages.current();
        List<String> known = now == null ? List.of() : book.pool("version_" + now.version());
        if (!known.isEmpty() && Ages.game().equals(now.version())) {
            speak(c, known.getFirst());
            if (latest && Ages.compare(book.updates.getLast().version(), Ages.game()) > 0) say(c, "", "newer");
            else say(c, "", c.random.nextInt(3) == 0 ? "version_then" : "version");
        } else {
            pick(c, Ages.game() + (now == null ? ". " : ". " + Talk.capitalize(now.name()) + ", they call it. "), "version", book.pool("version"));
        }
    }

    /** What the newest updates brought, the newest first, another one each time you ask. */
    private static void news(Talk.Ctx c) {
        List<TodayBook.Update> latest = new ArrayList<>();
        for (TodayBook.Update u : TodayBook.get().updates) {
            if (!u.version().equals("old") && Ages.compare(u.version(), Ages.game()) <= 0) latest.addFirst(u);
        }
        List<String> lines = new ArrayList<>();
        List<String> leads = new ArrayList<>();
        for (TodayBook.Update u : latest.subList(0, Math.min(5, latest.size()))) for (String line : u.say()) {
            lines.add(line);
            leads.add(u.version() + ", " + u.name() + ". ");
        }
        if (lines.isEmpty()) return;
        int i = c.session.lastVariant.merge("news", 1, Integer::sum) % lines.size();
        // The first time you ask, he begins with the newest.
        i = Math.floorMod(i - 1, lines.size());
        SteveVoice.steve(c.steve, leads.get(i) + lines.get(i), lines.get(i));
    }

    private static void update(Talk.Ctx c, TodayBook.Update u) {
        pick(c, u.version().equals("old") ? "" : u.version() + ", " + u.name() + ". ", "update_" + u.version(), u.say());
    }

    // ---- "what is that?" ----------------------------------------------------------------------------

    /** What you mean by "this": the creature you look at, the block, or what's in your hand, whichever is the most worth asking about. */
    private static @Nullable Found pointed(Talk.Ctx c) {
        Found held = held(c);
        Found looked = lookedAt(c);
        if (looked == null) return held;
        if (held == null || looked.creature) return looked;
        int a = worth(looked);
        int b = worth(held);
        // A tool in your hand is there because you're working with it; a plain block is there because everything is.
        if (held.stack.isDamageableItem() && held.age() != Ages.Age.MOD) b--;
        return b >= a ? held : looked;
    }

    private static int worth(Found f) {
        return switch (f.age()) {
            case MOD -> 4;
            case NEW -> 3;
            case LATER, UNKNOWN -> TodayBook.get().thing(f.id.toString()) != null ? 2 : 1;
            case OLD -> f.block != null ? 0 : 1;
        };
    }

    private static @Nullable Found held(Talk.Ctx c) {
        ItemStack stack = c.player.getMainHandItem();
        if (stack.isEmpty()) stack = c.player.getOffhandItem();
        return stack.isEmpty() ? null : of(stack);
    }

    private static @Nullable Found worn(Talk.Ctx c) {
        Found best = null;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack s = c.player.getItemBySlot(slot);
            if (s.isEmpty()) continue;
            Found f = of(s);
            if (best == null || worth(f) > worth(best)) best = f;
        }
        return best;
    }

    private static @Nullable Found lookedAt(Talk.Ctx c) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 look = c.player.getViewVector(1f);
        double far = 14;
        HitResult hit = c.player.pick(far, 1f, false);
        // A creature behind tall grass or a window is still what you mean, not the grass.
        HitResult wall = c.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(look.scale(far)), net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, c.player));
        if (wall.getType() == HitResult.Type.BLOCK) far = wall.getLocation().distanceTo(eye);
        LivingEntity seen = null;
        double nearest = far;
        for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye.add(look.scale(far))).inflate(1.5),
                e -> e != c.player && !(e instanceof OriginalSteve) && e.isAlive() && !e.isInvisible())) {
            AABB box = e.getBoundingBox().inflate(0.3);
            Vec3 at = box.contains(eye) ? eye : box.clip(eye, eye.add(look.scale(far))).orElse(null);
            if (at == null || at.distanceTo(eye) > nearest) continue;
            nearest = at.distanceTo(eye);
            seen = e;
        }
        if (seen != null && !(seen instanceof net.minecraft.world.entity.player.Player)) return of(seen);
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = c.level.getBlockState(block.getBlockPos());
            Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            return new Found(id, state.getBlock().getName().getString(), false, null, state, new ItemStack(state.getBlock()));
        }
        return null;
    }

    private static Found of(ItemStack stack) {
        return new Found(BuiltInRegistries.ITEM.getKey(stack.getItem()), new ItemStack(stack.getItem()).getHoverName().getString(), false, null,
                stack.getItem() instanceof BlockItem b ? b.getBlock().defaultBlockState() : null, stack);
    }

    private static Found of(Entity e) {
        return new Found(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()), e.getType().getDescription().getString(), true, e.getType(), null, ItemStack.EMPTY);
    }

    private static boolean tell(Talk.Ctx c, @Nullable Found f, boolean whichMod) {
        if (f == null) {
            say(c, "", "look_nothing");
            return true;
        }
        // Ours: he has his own words for those, elsewhere.
        if (f.id.getNamespace().equals("leftbehind") || f.id.getNamespace().equals("dread")) return false;
        TodayBook book = TodayBook.get();
        String name = sentence(f.name);
        c.memory.setFlag("met:" + f.id);
        if (f.age() == Ages.Age.MOD) {
            modded(c, f, whichMod);
            return true;
        }
        if (whichMod) {
            pick(c, name + ". ", "not_mod", book.pool("not_mod"));
            return true;
        }
        TodayBook.Thing thing = book.thing(f.id.toString());
        if (thing != null && !thing.say().isEmpty()) {
            pick(c, "", "thing_" + f.id, thing.say());
            return true;
        }
        aged(c, f);
        // A line about what it's for, when it's something he can make.
        if (!f.creature && f.block == null) madeFrom(c, f.stack.getItem());
        return true;
    }

    /** Where you get it or what it's made of. False when he can't tell. */
    private static boolean madeFrom(Talk.Ctx c, Item item) {
        String get = Mind.howToGet(item);
        if (get != null) {
            speak(c, get);
            return true;
        }
        String recipe = SteveWork.describeRecipe(c.level, item);
        // "Nine of them out of a block of it" isn't where a thing comes from.
        if (recipe == null || recipe.contains("you get 9")) return false;
        speak(c, "You make it from " + recipe + ".", "I know how that goes together. Listen.");
        return true;
    }

    /** "Bamboo mosaic. That came with 1.20. After my time. I've had a good look at it since, though." */
    private static void aged(Talk.Ctx c, Found f) {
        String since = f.since();
        String lead = sentence(f.name) + ". " + (since == null || since.equals("old") ? "" : "That came with " + since + ". ");
        say(c, lead, switch (f.age()) {
            case OLD -> "age_old";
            case NEW -> "age_new";
            default -> "age_later";
        });
    }

    /** Something from a mod: where it's from, and what he can tell about it by looking. */
    private static void modded(Talk.Ctx c, Found f, boolean whichMod) {
        TodayBook book = TodayBook.get();
        String mod = Mods.name(f.id.getNamespace());
        String lead = sentence(f.name) + (whichMod ? ". That's from " : ", from ") + mod + ". ";
        List<String> known = book.mod(f.id.getNamespace());
        if (!known.isEmpty() && c.memory.setFlag("met:mod:" + f.id.getNamespace())) pick(c, lead, "mod_" + f.id.getNamespace(), known);
        else say(c, lead, whichMod ? "from_mod" : "mod_item");
        if (f.creature || whichMod) return;
        String fact = fact(c, f);
        if (fact != null) {
            say(c, "", fact);
            return;
        }
        Item item = f.stack.getItem();
        if (!madeFrom(c, item)) {
            String station = SteveWork.stationFor(c.level, item);
            if (station != null) {
                String line = choose(c, "station", book.pool("station"));
                speak(c, line + " A " + station + ".", line);
            }
        }
    }

    /** One thing he can tell by looking at it: it makes you sick, it hits harder than diamond, it gives off light. */
    private static @Nullable String fact(Talk.Ctx c, Found f) {
        ItemStack s = f.stack;
        if (s.has(DataComponents.FOOD)) return SteveGear.sickening(s) ? "food_bad" : "food_good";
        for (String kind : new String[]{"pickaxe", "axe", "shovel"}) {
            int tier = SteveGear.tierOf(s, kind);
            if (tier > 0) return tier >= 5 ? "dig_better" : tier == 4 ? "like_diamond" : tier == 3 ? "dig_same" : "dig_worse";
        }
        int sword = SteveGear.tierOf(s, "sword");
        if (sword > 0) return sword >= 5 ? "hit_better" : sword == 4 ? "like_diamond" : sword == 3 ? "hit_same" : "hit_worse";
        if (SteveGear.wearable(s)) {
            int tier = SteveGear.armorTier(s);
            return tier >= 5 ? "wear_better" : tier == 4 ? "like_diamond" : tier == 3 ? "wear_same" : "wear_worse";
        }
        if (f.block != null) {
            if (SteveMining.isOre(f.block)) return c.steve.work().canMine(f.block) ? "mod_ore" : "mod_ore_hard";
            if (f.block.is(net.minecraft.tags.BlockTags.LOGS)) return "mod_wood";
            if (f.block.getLightEmission() >= 7) return "glows";
        }
        return null;
    }

    /** "When was the creaking added?" */
    private static boolean since(Talk.Ctx c, String asked) {
        Found f = asked.matches("(?:the )?" + THIS) ? pointed(c) : named(asked);
        if (f == null) return false;
        if (f.age() == Ages.Age.MOD) {
            modded(c, f, true);
            return true;
        }
        String since = f.since();
        TodayBook.Update u = since == null || since.equals("old") ? null : TodayBook.get().update(since);
        if (u != null) pick(c, sentence(f.name) + ": " + u.version() + ", " + u.name() + ". ", "update_" + u.version(), u.say());
        else aged(c, f);
        return true;
    }

    // ---- things by their name ------------------------------------------------------------------------

    private static @Nullable Map<String, TodayBook.Thing> words;
    private static final Pattern ASKED = Pattern.compile(
            " (?:what is|what are|what was|do you know what|do you know about|do you know|know about|tell me about|what about|have you heard of|heard about|what do you think of|what do you think about|do you like|"
            + "what does|what do|how does|how do|ever seen|have you ever seen|have you seen|did you see|seen|are you scared of|do you remember) (?:a |an |the |some |any |how )*([a-z ]+?) (?:is |are |do |does |mean |for |work |yet |before )*$");

    /** The things that have their own words: "what's a creaking?", "tell me about the pale garden". */
    static boolean known(Talk.Ctx c, String text) {
        Matcher m = ASKED.matcher(text);
        if (!m.find()) return false;
        TodayBook.Thing thing = thingIn(m.group(1));
        if (thing == null || thing.say().isEmpty()) {
            // "A diamond knife" is from a mod, and not a question about diamonds.
            Found f = named(m.group(1));
            if (f == null || f.age() != Ages.Age.MOD) return false;
            modded(c, f, false);
            return true;
        }
        for (String id : thing.ids()) c.memory.setFlag("met:" + id);
        pick(c, "", "thing_" + (thing.ids().isEmpty() ? thing.words().getFirst() : thing.ids().getFirst()), thing.say());
        return true;
    }

    private static TodayBook.@Nullable Thing thingIn(String asked) {
        TodayBook book = TodayBook.get();
        if (words == null) {
            Map<String, TodayBook.Thing> all = new HashMap<>();
            for (TodayBook.Thing t : book.things) for (String w : t.words()) all.putIfAbsent(w.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", ""), t);
            words = all;
        }
        String s = asked.strip();
        TodayBook.Thing exact = words.get(s);
        if (exact != null) return exact;
        int cut = s.lastIndexOf(' ');
        exact = words.get(s.substring(0, cut + 1) + Words.singular(s.substring(cut + 1)));
        if (exact != null) return exact;
        Found f = named(s);
        return f == null ? null : book.thing(f.id.toString());
    }

    private static @Nullable Found named(String asked) {
        String s = asked.strip();
        if (s.isEmpty()) return null;
        EntityType<?> type = Answers.creature(s);
        if (type != null) return new Found(BuiltInRegistries.ENTITY_TYPE.getKey(type), type.getDescription().getString(), true, type, null, ItemStack.EMPTY);
        Mind.Thing thing = Mind.thing(" " + s + " ");
        // "iron" in "iron man" isn't what they asked about: the name has to be most of it.
        if (thing == null || Words.count(" " + s + " ") > Words.count(" " + thing.name() + " ") + 1) return null;
        return of(new ItemStack(thing.item()));
    }

    /** What he adds about a thing you name, when it came after his time or from a mod. False when it's an old one, or he has nothing to add. */
    static boolean about(Talk.Ctx c, @Nullable EntityType<?> type, @Nullable Item item) {
        Found f = type != null ? new Found(BuiltInRegistries.ENTITY_TYPE.getKey(type), type.getDescription().getString(), true, type, null, ItemStack.EMPTY)
                : item != null ? of(new ItemStack(item)) : null;
        if (f == null) return false;
        if (f.age() == Ages.Age.MOD) {
            modded(c, f, false);
            return true;
        }
        if (f.since() == null || f.age() == Ages.Age.OLD) return false;
        return tell(c, f, false);
    }

    /** A recipe that a mod or a data pack changed: he learned the old one, so he says so first. */
    static boolean recipeChanged(Talk.Ctx c, Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        if (!id.getNamespace().equals("minecraft")) return false;
        return c.level.getServer().getResourceManager().getResource(Identifier.withDefaultNamespace("recipe/" + id.getPath() + ".json"))
                .map(r -> !r.sourcePackId().equals("vanilla")).orElse(false);
    }

    /** For the AI: the world he's in, in one line. */
    public static String facts(Talk.Ctx c) {
        StringBuilder b = new StringBuilder();
        TodayBook.Update now = Ages.current();
        b.append("Minecraft ").append(Ages.game());
        if (now != null) b.append(" (").append(now.name()).append(")");
        List<Mods.Mod> mods = Mods.list();
        if (mods.isEmpty()) b.append("; no other mods");
        else {
            List<String> names = new ArrayList<>();
            for (Mods.Mod m : mods) if (names.size() < 25) names.add(m.name() + (m.adds() ? " (" + m.items() + " items, " + m.creatures() + " creatures)" : ""));
            b.append("; ").append(mods.size()).append(" mods installed, among them ").append(String.join(", ", names));
        }
        b.append("; shaders ").append(Shaders.on(c.player) ? "on: " + Shaders.pack(c.player) : Shaders.possible(c.player) ? "off" : "not installed");
        Found f = pointed(c);
        if (f != null) {
            b.append("; the player is looking at or holding ").append(f.name.toLowerCase(Locale.ROOT));
            String since = f.since();
            if (f.age() == Ages.Age.MOD) b.append(" (from the mod ").append(Mods.name(f.id.getNamespace())).append(")");
            else if (since != null) b.append(since.equals("old") ? " (already there in beta)" : " (came with " + since + ")");
        }
        return b.toString();
    }

    // ---- saying it --------------------------------------------------------------------------------------

    private static void say(Talk.Ctx c, String lead, String pool) {
        pick(c, lead, pool, TodayBook.get().pool(pool));
    }

    /** Typed with what he adds (a name, a number), spoken as it was recorded. */
    private static void pick(Talk.Ctx c, String lead, String key, List<String> lines) {
        if (lines.isEmpty()) return;
        String line = choose(c, key, lines);
        SteveVoice.steve(c.steve, lead + line, line);
    }

    private static String choose(Talk.Ctx c, String key, List<String> lines) {
        if (lines.isEmpty()) return "";
        int i = c.random.nextInt(lines.size());
        Integer last = c.session.lastVariant.get("today_" + key);
        if (last != null && last == i) i = (i + 1) % lines.size();
        c.session.lastVariant.put("today_" + key, i);
        return lines.get(i);
    }

    private static void speak(Talk.Ctx c, String line) {
        SteveVoice.steve(c.steve, line, line);
    }

    private static void speak(Talk.Ctx c, String text, String voiced) {
        SteveVoice.steve(c.steve, text, voiced);
    }

    private static String join(List<String> names) {
        if (names.size() < 2) return String.join("", names);
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.getLast();
    }

    /** "Bamboo Mosaic" as it stands in a sentence: "Bamboo mosaic". */
    public static String sentence(String name) {
        // Some mods colour their names.
        name = name.replaceAll("\u00a7.", "").strip();
        return name.isEmpty() ? name : name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
