package dev.leftbehind.entity;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Journal;
import dev.leftbehind.story.Manners;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve doing his part, like a player would. He chops trees, makes a crafting table, makes better tools, mines,
 * lights the dark, finds rare things and brings them to you. He crafts with the game's real recipes, and the ones he
 * knows grow with every new thing he watches you make.
 *
 * <p>He carries what he gathers in his own inventory (saved with him, dropped if he dies). Everything here is game code;
 * no AI service is involved.
 */
public final class SteveWork {
    /** Things worth bringing to someone. */
    static final Set<Item> RARE = Set.of(Items.DIAMOND, Items.EMERALD, Items.RAW_GOLD, Items.GOLD_INGOT, Items.GOLD_NUGGET,
            Items.LAPIS_LAZULI, Items.AMETHYST_SHARD, Items.REDSTONE, Items.QUARTZ, Items.ECHO_SHARD, Items.NAME_TAG);

    /** What he keeps for his own work, even if you said you like it. */
    static final Set<Item> WORK_MATERIALS = Set.of(Items.OAK_LOG, Items.OAK_PLANKS, Items.COBBLESTONE, Items.COAL, Items.STICK, Items.TORCH);

    /** What he knows how to make before he has watched anyone. */
    static final List<Item> STARTING_RECIPES = List.of(Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.BIRCH_PLANKS, Items.JUNGLE_PLANKS,
            Items.ACACIA_PLANKS, Items.DARK_OAK_PLANKS, Items.MANGROVE_PLANKS, Items.CHERRY_PLANKS, Items.PALE_OAK_PLANKS, Items.STICK,
            Items.CRAFTING_TABLE, Items.WOODEN_PICKAXE, Items.WOODEN_AXE, Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SWORD,
            Items.TORCH, Items.FURNACE, Items.CHEST, Items.IRON_PICKAXE,
            // Since 0.8 he remembers the whole road a player takes: it's his own progress, not only what he watched you do.
            Items.STONE_SHOVEL, Items.IRON_INGOT, Items.GOLD_INGOT, Items.IRON_SWORD, Items.IRON_AXE, Items.IRON_SHOVEL, Items.SHIELD,
            Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.DIAMOND_PICKAXE, Items.DIAMOND_SWORD,
            Items.DIAMOND_AXE, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, Items.BREAD,
            Items.BED.pick(net.minecraft.world.item.DyeColor.WHITE), Items.BUCKET, Items.SHEARS);

    public static final TagKey<Block> COAL = BlockItemTags.COAL_ORES.block();
    public static final TagKey<Block> IRON = BlockItemTags.IRON_ORES.block();
    public static final TagKey<Block> COPPER = BlockItemTags.COPPER_ORES.block();
    public static final TagKey<Block> GOLD = BlockItemTags.GOLD_ORES.block();
    public static final TagKey<Block> DIAMOND = BlockItemTags.DIAMOND_ORES.block();
    public static final TagKey<Block> EMERALD = BlockItemTags.EMERALD_ORES.block();
    public static final TagKey<Block> LAPIS = BlockItemTags.LAPIS_ORES.block();
    public static final TagKey<Block> REDSTONE = BlockItemTags.REDSTONE_ORES.block();

    private final OriginalSteve steve;
    final SimpleContainer stash = new SimpleContainer(36);
    final SteveChores chores;
    final SteveGoals goals;
    private @Nullable Job job;
    private int thinkCooldown = 100;
    private int lastTorch;
    /** Players asked him for something: what, for whom. */
    private @Nullable Request request;
    /** Blocks he gave up on (couldn't reach). */
    private final Set<Long> unreachable = new HashSet<>();
    private long unreachableSince;
    /** Ore he has seen in passing and left where it was. He knows where to go when he needs it. */
    private final java.util.LinkedHashSet<Long> noted = new java.util.LinkedHashSet<>();
    /** How often he has gone to look for the thing you asked for. */
    private int lookedFor;

    /** Something he offered a player ("Do you want them?"), waiting for a yes or a no. */
    private @Nullable Offer offer;
    /** Told to stop working until then (game time). */
    private long pausedUntil;
    /** How far his last look around for something to do got, for the log. */
    private String thought = "never thought";

    /** Why he is or isn't working, for the log. */
    public String describe(ServerLevel level) {
        return "thinks again in " + thinkCooldown + (level.getGameTime() < pausedUntil ? ", told to stop" : "") + ", last thought: " + thought;
    }
    private @Nullable String lastNote;
    /** Torches left to put down for a "light it up" request. */
    private int lightsLeft;
    /** His own crafting table and furnace, when he has put them down. He packs them up again when you move on. */
    private @Nullable BlockPos myTable;
    private @Nullable BlockPos myFurnace;

    /** A player asked for something. Count 0 with a torch means "light this place up". */
    public record Request(UUID player, Item item, int count, boolean craft) {}

    public record Offer(UUID player, Item item, int count, boolean craft, long until) {}

    SteveWork(OriginalSteve steve) {
        this.steve = steve;
        this.chores = new SteveChores(steve, this);
        this.goals = new SteveGoals(steve, this);
    }

    public SteveChores chores() {
        return chores;
    }

    public SteveGoals goals() {
        return goals;
    }

    // ---- his belongings, kept with the world too -------------------------------------------------

    /** Everything he carries and wears, copied, for {@link SteveMemory#belongings}. */
    public List<ItemStack> snapshot() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (!s.isEmpty()) out.add(s.copy());
        }
        for (EquipmentSlot slot : SteveGoals.ARMOR) {
            ItemStack worn = steve.getItemBySlot(slot);
            if (!worn.isEmpty()) out.add(worn.copy());
        }
        ItemStack off = steve.getItemBySlot(EquipmentSlot.OFFHAND);
        if (!off.isEmpty()) out.add(off.copy());
        return out;
    }

    /** A new Steve (the old one was left somewhere that went to sleep): he still has everything. */
    public void restore(List<ItemStack> belongings) {
        if (!stash.isEmpty()) return;
        for (ItemStack s : belongings) if (!s.isEmpty()) give(s.copy());
        if (steve.level() instanceof ServerLevel level && steve.memory() != null) goals.equip(level, steve.memory());
        ItemStack best = bestHeld();
        if (!best.isEmpty()) steve.setItemSlot(EquipmentSlot.MAINHAND, best);
    }

    // ---- saving -----------------------------------------------------------------------

    void save(ValueOutput output) {
        stash.storeAsItemList(output.list("stash", ItemStack.CODEC));
        if (myTable != null) output.putLong("my_table", myTable.asLong());
        if (myFurnace != null) output.putLong("my_furnace", myFurnace.asLong());
        chores.build().save(output);
    }

    void load(ValueInput input) {
        input.list("stash", ItemStack.CODEC).ifPresent(list -> stash.fromItemList((ValueInput.TypedInputList<ItemStack>) list));
        long table = input.getLongOr("my_table", Long.MIN_VALUE);
        myTable = table == Long.MIN_VALUE ? null : BlockPos.of(table);
        long furnace = input.getLongOr("my_furnace", Long.MIN_VALUE);
        myFurnace = furnace == Long.MIN_VALUE ? null : BlockPos.of(furnace);
        chores.build().load(input);
    }

    void dropAll(ServerLevel level) {
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack stack = stash.removeItemNoUpdate(i);
            if (!stack.isEmpty()) steve.spawnAtLocation(level, stack);
        }
    }

    // ---- what he has --------------------------------------------------------------------

    public int count(Item item) {
        return stash.countItem(item);
    }

    public int count(TagKey<Item> tag) {
        return count(s -> s.is(tag));
    }

    public int count(Predicate<ItemStack> test) {
        int n = 0;
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (!s.isEmpty() && test.test(s)) n += s.getCount();
        }
        return n;
    }

    /** What counts as having an item when someone asks: any logs for "wood", raw iron for "iron", and so on. */
    public static Predicate<ItemStack> matchFor(Item item) {
        if (item == Items.OAK_LOG) return s -> s.is(ItemTags.LOGS);
        if (item == Items.OAK_PLANKS) return s -> s.is(ItemTags.PLANKS);
        if (item == Items.COAL) return s -> s.is(ItemTags.COALS);
        if (item == Items.COBBLESTONE) return s -> s.is(ItemTags.STONE_TOOL_MATERIALS);
        if (item == Items.IRON_INGOT) return s -> s.is(Items.IRON_INGOT) || s.is(Items.RAW_IRON);
        if (item == Items.GOLD_INGOT) return s -> s.is(Items.GOLD_INGOT) || s.is(Items.RAW_GOLD);
        if (item == Items.COPPER_INGOT) return s -> s.is(Items.COPPER_INGOT) || s.is(Items.RAW_COPPER);
        return s -> s.is(item);
    }

    public int countFor(Item item) {
        return count(matchFor(item));
    }

    /** Takes up to n matching items out of his inventory. */
    public List<ItemStack> take(Predicate<ItemStack> test, int n) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < stash.getContainerSize() && n > 0; i++) {
            ItemStack s = stash.getItem(i);
            if (s.isEmpty() || !test.test(s)) continue;
            int k = Math.min(n, s.getCount());
            out.add(s.split(k));
            n -= k;
        }
        stash.setChanged();
        return out;
    }

    public void give(ItemStack stack) {
        ItemStack left = stash.addItem(stack);
        if (!left.isEmpty() && steve.level() instanceof ServerLevel level) steve.spawnAtLocation(level, left);
    }

    /** A short list of what he's carrying, for "what do you have?". */
    public String describe() {
        List<String> parts = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (s.isEmpty() || !seen.add(s.getItem())) continue;
            int n = count(s.getItem());
            String name = s.getHoverName().getString().toLowerCase(java.util.Locale.ROOT);
            parts.add(n + " " + (n > 1 ? plural(name) : name));
            if (parts.size() >= 6) break;
        }
        if (parts.size() == 2) return parts.getFirst() + " and " + parts.getLast();
        if (parts.size() > 2) parts.set(parts.size() - 1, "and " + parts.getLast());
        return String.join(", ", parts);
    }

    public boolean isEmpty() {
        return stash.isEmpty();
    }

    private String lastJob = "";

    /** Drops what he's doing and does this next. */
    public void now(Job next) {
        stop();
        job = next;
    }

    public boolean busy() {
        return job != null;
    }

    /** Where the current job is, for the test log. */
    public @Nullable BlockPos jobTarget() {
        return job == null ? null : job.target;
    }

    public @Nullable String jobName() {
        return job == null ? null : job.name();
    }

    // ---- knowing how to make things --------------------------------------------------------

    public static boolean knows(SteveMemory memory, Item item) {
        return STARTING_RECIPES.contains(item) || memory.habit("knows:" + BuiltInRegistries.ITEM.getKey(item)) > 0;
    }

    /** He watched someone make this. Returns true if it was new to him. */
    public static boolean learn(SteveMemory memory, Item item) {
        if (knows(memory, item)) return false;
        memory.observe("knows:" + BuiltInRegistries.ITEM.getKey(item));
        return true;
    }

    public static int knownCount(SteveMemory memory) {
        int n = STARTING_RECIPES.size();
        for (String key : memory.habitKeys()) if (key.startsWith("knows:")) n++;
        return n;
    }

    /** One way to make an item from the game's recipes: the slots it needs filled, and what comes out. */
    record Plan(List<List<ItemStack>> slots, ItemStack result, boolean needsTable) {}

    /** Looking through every recipe is slow in a big modpack: what he worked out once, he remembers. */
    private static final java.util.Map<Item, List<Plan>> PLANS = new java.util.concurrent.ConcurrentHashMap<>();
    private static int plansFor = -1;

    static List<Plan> plans(ServerLevel level, Item item) {
        int size = level.recipeAccess().getRecipes().size();
        if (size != plansFor) {
            PLANS.clear();
            plansFor = size;
        }
        return PLANS.computeIfAbsent(item, it -> findPlans(level, it));
    }

    private static List<Plan> findPlans(ServerLevel level, Item item) {
        List<Plan> plans = new ArrayList<>();
        ContextMap context = SlotDisplayContext.fromLevel(level);
        for (RecipeHolder<?> holder : level.recipeAccess().getRecipes()) {
            if (holder.value() instanceof CraftingRecipe recipe) plans.addAll(plansOf(context, recipe, item));
        }
        return plans;
    }

    /** Every way one recipe can be made. */
    static List<Plan> plansOf(ServerLevel level, CraftingRecipe recipe) {
        return plansOf(SlotDisplayContext.fromLevel(level), recipe, null);
    }

    private static List<Plan> plansOf(ContextMap context, CraftingRecipe recipe, @Nullable Item only) {
        List<Plan> plans = new ArrayList<>();
        for (RecipeDisplay display : recipe.display()) {
            List<SlotDisplay> ingredients;
            SlotDisplay result;
            boolean table;
            if (display instanceof ShapedCraftingRecipeDisplay shaped) {
                ingredients = shaped.ingredients();
                result = shaped.result();
                table = shaped.width() > 2 || shaped.height() > 2;
            } else if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
                ingredients = shapeless.ingredients();
                result = shapeless.result();
                table = ingredients.size() > 4;
            } else {
                continue;
            }
            ItemStack out = result.resolveForFirstStack(context);
            if (out.isEmpty() || only != null && !out.is(only)) continue;
            List<List<ItemStack>> slots = new ArrayList<>();
            for (SlotDisplay slot : ingredients) {
                List<ItemStack> options = slot.resolveForStacks(context);
                if (!options.isEmpty()) slots.add(options);
            }
            if (!slots.isEmpty()) plans.add(new Plan(slots, out, table));
        }
        return plans;
    }

    /**
     * Where something is made, when it isn't made at a crafting table or in a furnace: a cooking pot, a stonecutter, whatever
     * a mod brought. The name of that block, or null.
     */
    public static @Nullable String stationFor(ServerLevel level, Item item) {
        ContextMap context = SlotDisplayContext.fromLevel(level);
        for (RecipeHolder<?> holder : level.recipeAccess().getRecipes()) {
            if (holder.value() instanceof CraftingRecipe) continue;
            for (RecipeDisplay display : holder.value().display()) {
                ItemStack out = display.result().resolveForFirstStack(context);
                if (out.isEmpty() || !out.is(item)) continue;
                ItemStack station = display.craftingStation().resolveForFirstStack(context);
                if (!station.isEmpty() && !station.is(Items.CRAFTING_TABLE)) return station.getHoverName().getString().toLowerCase(java.util.Locale.ROOT);
            }
        }
        return null;
    }

    /** The first plan he has everything for, or null. */
    @Nullable Plan plan(ServerLevel level, Item item) {
        for (Plan plan : plans(level, item)) if (canFill(plan)) return plan;
        return null;
    }

    boolean canFill(Plan plan) {
        // Count what each slot would use, greedily, without taking anything yet.
        java.util.Map<Item, Integer> used = new java.util.HashMap<>();
        for (List<ItemStack> options : plan.slots()) {
            boolean found = false;
            for (ItemStack option : options) {
                Item it = option.getItem();
                if (count(it) - used.getOrDefault(it, 0) >= 1) {
                    used.merge(it, 1, Integer::sum);
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    /** Makes one batch. Returns what came out, or empty if he was missing something. */
    ItemStack craft(Plan plan) {
        if (!canFill(plan)) return ItemStack.EMPTY;
        for (List<ItemStack> options : plan.slots()) {
            for (ItemStack option : options) {
                if (count(option.getItem()) >= 1) {
                    take(s -> s.is(option.getItem()), 1);
                    break;
                }
            }
        }
        ItemStack out = plan.result().copy();
        give(out.copy());
        return out;
    }

    // ---- requests from players -------------------------------------------------------

    /** Something can't wait: he looks for what to do now. */
    void hurry() {
        if (job == null) thinkCooldown = 0;
    }

    public void ask(Request r) {
        request = r;
        lookedFor = 0;
        job = null;
        thinkCooldown = 0;
        pausedUntil = 0;
        // Told to stay, and then asked to get something: that's what he does now. (He said yes and stood there for ten minutes.)
        steve.stopStaying();
        // And he doesn't stand there looking at you for another twenty seconds first.
        steve.offToWork();
        if (r.item() == Items.TORCH && r.count() == 0) lightsLeft = 6;
    }

    public @Nullable Request request() {
        return request;
    }

    public @Nullable Offer offer(UUID player, long now) {
        Offer o = offer;
        return o != null && o.player().equals(player) && now < o.until() ? o : null;
    }

    public void offer(UUID player, Item item, int count, boolean craft, long now) {
        offer = new Offer(player, item, count, craft, now + 1200);
    }

    public void clearOffer() {
        offer = null;
    }

    /** "Stop working": he stands down for a while, unless someone asks him for something. */
    public void pause(long now, int ticks) {
        request = null;
        lightsLeft = 0;
        stop();
        pausedUntil = now + ticks;
    }

    /** Think again right away (a new trip, a new order). */
    void soon() {
        thinkCooldown = 0;
        pausedUntil = 0;
    }

    /** "Never mind": drops what he was asked and what he was doing. */
    public void cancel() {
        request = null;
        lightsLeft = 0;
        stop();
    }

    /** Can he get this from the world himself (a tree, stone, an ore, a block)? */
    public boolean canGather(Item item) {
        return sourceOf(item) != null;
    }

    /** What he'd still need to make an item, said the way a person would ("3 planks and 2 sticks"), or null if he has it all. */
    public @Nullable String missingFor(ServerLevel level, Item item) {
        List<Plan> all = plans(level, item);
        if (all.isEmpty()) return "a way to make it";
        for (Plan p : all) if (canFill(p)) return null;
        Plan plan = all.getFirst();
        java.util.Map<Item, Integer> used = new java.util.HashMap<>();
        java.util.Map<String, Integer> missing = new java.util.LinkedHashMap<>();
        for (List<ItemStack> options : plan.slots()) {
            boolean found = false;
            for (ItemStack option : options) {
                Item it = option.getItem();
                if (count(it) - used.getOrDefault(it, 0) >= 1) {
                    used.merge(it, 1, Integer::sum);
                    found = true;
                    break;
                }
            }
            if (!found) missing.merge(describe(options), 1, Integer::sum);
        }
        return listOf(missing);
    }

    /** How to make something with the game's recipe ("3 cobblestone and 2 sticks, at a crafting table"), or null if it isn't crafted. */
    public static @Nullable String describeRecipe(ServerLevel level, Item item) {
        List<Plan> all = new ArrayList<>(plans(level, item));
        // Dyeing one that you already have isn't how you make one.
        all.removeIf(p -> p.slots().stream().anyMatch(options -> options.stream().allMatch(s -> s.is(item))));
        if (all.isEmpty()) return null;
        Plan plan = all.getFirst();
        java.util.Map<String, Integer> parts = new java.util.LinkedHashMap<>();
        for (List<ItemStack> options : plan.slots()) parts.merge(describe(options), 1, Integer::sum);
        String out = listOf(parts);
        if (plan.result().getCount() > 1) out += ", and you get " + plan.result().getCount();
        return out + (plan.needsTable() ? ", at a crafting table" : ". You don't even need a table");
    }

    private static String describe(List<ItemStack> options) {
        ItemStack first = options.getFirst();
        if (options.size() > 1) {
            if (first.is(ItemTags.PLANKS)) return "planks";
            if (first.is(ItemTags.LOGS)) return "logs";
            if (first.is(ItemTags.COALS)) return "coal";
            if (first.is(ItemTags.STONE_TOOL_MATERIALS)) return "cobblestone";
            if (first.is(ItemTags.WOOL)) return "wool";
        }
        return first.getHoverName().getString().toLowerCase(java.util.Locale.ROOT);
    }

    private static String listOf(java.util.Map<String, Integer> parts) {
        List<String> words = new ArrayList<>();
        for (var e : parts.entrySet()) {
            String name = e.getKey();
            int n = e.getValue();
            if (n > 1) name = plural(name);
            words.add((n == 1 && !name.equals("coal") && !name.equals("cobblestone") ? (startsWithVowel(name) ? "an " : "a ") : n + " ") + name);
        }
        if (words.size() == 1) return words.getFirst();
        return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
    }

    /** "2 oak logs", "3 sticks", but "8 cobblestone" and "4 coal". */
    static String plural(String name) {
        if (name.endsWith("s") || name.equals("coal") || name.endsWith("cobblestone") || name.endsWith("wool") || name.endsWith("dust")
                || name.endsWith("glass") || name.endsWith("iron") || name.endsWith("gold") || name.endsWith("copper") || name.endsWith("redstone")
                || name.endsWith("lapis lazuli") || name.endsWith("dirt") || name.endsWith("sand") || name.endsWith("gravel")) {
            return name;
        }
        if (name.endsWith("y") && !name.endsWith("ey")) return name.substring(0, name.length() - 1) + "ies";
        if (name.endsWith("ch") || name.endsWith("sh") || name.endsWith("x")) return name + "es";
        return name + "s";
    }

    private static boolean startsWithVowel(String s) {
        return !s.isEmpty() && "aeiou".indexOf(s.charAt(0)) >= 0;
    }

    // ---- the loop ---------------------------------------------------------------------

    /** Can he work right now? Called by the work goal. */
    boolean wantsToWork(ServerLevel level, SteveMemory memory) {
        if (job != null) return true;
        // From before 0.6 he always held a wooden axe. It goes in his pockets now.
        ItemStack held = steve.getMainHandItem();
        if (held.is(Items.WOODEN_AXE) && count(Items.WOODEN_AXE) == 0 && !memory.flag("axe_pocketed")) {
            memory.setFlag("axe_pocketed");
            give(held.copy());
        }
        // You've just started on something: he looks up now, not whenever he'd have thought about it next.
        ServerPlayer you = anchor(level, memory);
        Company.Doing doing = you == null ? Company.Doing.REST : Company.doing(you);
        if (doing != lastDoing) {
            lastDoing = doing;
            if (doing != Company.Doing.REST) thinkCooldown = Math.min(thinkCooldown, 10);
        }
        if (--thinkCooldown > 0) return false;
        // Places he couldn't reach get another chance now and then (a door opens, a hole gets filled).
        if (level.getGameTime() - unreachableSince > 12000) {
            unreachable.clear();
            unreachableSince = level.getGameTime();
        }
        thinkCooldown = 40 + steve.getRandom().nextInt(40);
        if (level.getGameTime() < pausedUntil && request == null) return false;
        Request asked = request;
        job = choose(level, memory);
        if (job != null && !job.name().equals(lastJob)) {
            LeftBehind.LOGGER.info("Steve starts {} at {}", job.name(), steve.blockPosition().toShortString());
        }
        lastJob = job == null ? "" : job.name();
        if (asked != null) {
            // What he does about what you asked for goes in the log, so a stuck request can be seen.
            String note = BuiltInRegistries.ITEM.getKey(asked.item()).getPath() + " -> " + (job == null ? "nothing" : job.name())
                    + (request == null ? " (done)" : "");
            if (!note.equals(lastNote)) LeftBehind.LOGGER.info("Steve, asked for {}", note);
            lastNote = note;
        }
        return job != null;
    }

    void tick(ServerLevel level, SteveMemory memory) {
        Job j = job;
        if (j == null) return;
        j.ticks++;
        boolean done;
        try {
            done = j.tick(level, memory);
        } catch (RuntimeException e) {
            LeftBehind.LOGGER.warn("Steve's {} went wrong", j.name(), e);
            done = true;
        }
        if (done || j.ticks > j.limit) {
            if (j.ticks > j.limit && j.target != null) {
                // The whole trunk, not just the one log: the next log up is just as far out of reach.
                for (int dy = -4; dy <= 4; dy++) unreachable.add(j.target.offset(0, dy, 0).asLong());
            }
            level.destroyBlockProgress(steve.getId(), j.target == null ? steve.blockPosition() : j.target, -1);
            if (job == j) job = null;
            thinkCooldown = Math.min(thinkCooldown, 20);
        }
    }

    void stop() {
        if (job != null && steve.level() instanceof ServerLevel level && job.target != null) {
            level.destroyBlockProgress(steve.getId(), job.target, -1);
        }
        job = null;
        thinkCooldown = 60;
    }

    /** Jobs that are about you, not about him: these he finishes even when you walk off. */
    private static boolean forYou(String name) {
        return name.equals("hand") || name.equals("look out") || name.equals("sleep") || name.equals("hide") || name.equals("sunset")
                || name.equals("asking to play") || name.startsWith("show ");
    }

    /** Once a second while he's working: you're walking away or fighting, so he leaves his own things and stays with you. */
    void comeAlong(ServerLevel level, SteveMemory memory) {
        Job j = job;
        if (j == null || request != null || goals.trip() != null || forYou(j.name()) || chores.build().building()) return;
        ServerPlayer you = anchor(level, memory);
        if (you == null) return;
        Company.Doing doing = Company.doing(you);
        boolean leaving = doing == Company.Doing.TRAVEL && steve.distanceToSqr(you) > 7 * 7;
        if (!leaving && doing != Company.Doing.FIGHT) return;
        LeftBehind.LOGGER.info("Steve leaves his {}: you're {}", j.name(), leaving ? "on the move" : "in a fight");
        stop();
        steve.getNavigation().stop();
        steve.moves().reset();
    }

    /** What he can do about what you're doing: dig where you dig, chop where you chop, hand you what you're building with. */
    private @Nullable Job join(ServerLevel level, SteveMemory memory, ServerPlayer you, Company.Doing doing, boolean griefing) {
        long now = level.getGameTime();
        String id = you.getUUID().toString();
        boolean near = steve.distanceToSqr(you) < 16 * 16;
        // He shares what he got next to you.
        if (near && shareLogs >= 6 && count(s -> s.is(ItemTags.LOGS)) >= 6 && doing != Company.Doing.CHOP) {
            shareLogs = 0;
            return new Hand(you, s -> s.is(ItemTags.LOGS), Math.max(4, count(s -> s.is(ItemTags.LOGS)) / 2), Lines.SHARE_WOOD);
        }
        if (near && shareOre >= 4 && doing != Company.Doing.MINE) {
            shareOre = 0;
            Predicate<ItemStack> ore = s -> s.is(Items.RAW_IRON) || s.is(ItemTags.COALS) || s.is(Items.RAW_COPPER) || s.is(Items.RAW_GOLD);
            int half = count(ore) / 2;
            if (half >= 2) return new Hand(you, ore, half, Lines.SHARE_ORE);
        }
        if (!griefing) return null;
        switch (doing) {
            case CHOP -> {
                int before = count(s -> s.is(ItemTags.LOGS));
                if (before >= 40) return null;
                Job chop = gather(level, you, SteveWork::naturalLog, 5, memory.cooldown("join_chop_" + id, now, 6000) ? pick(Lines.JOIN_CHOP) : null);
                if (chop != null) shareLogs += 5;
                return chop;
            }
            case MINE -> {
                // The ore in the wall you walked past, then light for the tunnel behind you.
                Job ore = gather(level, you, (l, p, st) -> p.distSqr(you.blockPosition()) < 12 * 12 && p.distSqr(you.blockPosition()) > 2 * 2
                        && (st.is(COAL) || st.is(IRON) || st.is(GOLD) || st.is(DIAMOND) || st.is(EMERALD) || st.is(LAPIS) || st.is(REDSTONE))
                        && exposed(l, p) && canMine(st), 4, memory.cooldown("join_mine_" + id, now, 6000) ? pick(Lines.JOIN_MINE) : null);
                if (ore != null) {
                    shareOre += 4;
                    return ore;
                }
                return null;
            }
            case BUILD -> {
                net.minecraft.world.level.block.Block with = Company.buildingWith(you);
                Item item = with == null ? Items.AIR : with.asItem();
                if (item == Items.AIR || you.getAbilities().instabuild) return null;
                int yours = 0;
                for (int i = 0; i < you.getInventory().getContainerSize(); i++) if (you.getInventory().getItem(i).is(item)) yours += you.getInventory().getItem(i).getCount();
                if (yours < 10 && count(item) >= 8 && near && memory.cooldown("join_build_" + id, now, 400)) {
                    return new Hand(you, s -> s.is(item), 32, Lines.JOIN_BUILD);
                }
                return null;
            }
            default -> {
                return null;
            }
        }
    }

    private Company.Doing lastDoing = Company.Doing.REST;
    private int shareLogs;
    private int shareOre;

    /** Decides what to do next, the way a player would: the thing that unlocks the next thing. */
    private @Nullable Job choose(ServerLevel level, SteveMemory memory) {
        thought = "nobody near";
        ServerPlayer anchor = anchor(level, memory);
        if (anchor == null) return null;
        thought = "packing up or a request";
        boolean griefing = StoryDirector.griefingAllowed(level);
        // In the World That Left Behind he doesn't get on with his life: he does what you ask, and stays close.
        boolean dreaming = dev.leftbehind.dream.Crossing.dreaming(level);

        // Underground on a trip, he finishes it (or turns back) before anything up here.
        if (goals.trip() != null && request == null && !dreaming) {
            Job trip = goals.next(level, memory, anchor);
            if (trip != null) return trip;
        }

        // You moved on, or he did: he packs up his table and furnace and takes them with him, like anyone would.
        Job packUp = dreaming ? null : packUp(level, anchor);
        if (packUp != null) return packUp;

        // Someone asked.
        if (request != null) {
            Job asked = forRequest(level, memory, anchor, griefing);
            if (asked != null) return asked;
        }
        thought = "in the other world";
        if (dreaming) return null;

        // You first. What are you in the middle of?
        Company.Doing doing = Company.doing(anchor);
        thought = "you: " + doing;
        if (doing == Company.Doing.TRAVEL || doing == Company.Doing.FIGHT) {
            // Walking somewhere, or fighting: he's with you, not picking flowers. (Food when you're hurt still comes first.)
            return chores.together().lookOutNow(level, memory, anchor);
        }
        Job joined = join(level, memory, anchor, doing, griefing);
        if (joined != null) return joined;
        // You asked him to follow you: no plans of his own until you say so. (What you asked him to build isn't his own plan.)
        if (steve.followingId() != null && request == null && !chores.build().forYou() && !anchor.isSleeping()) return chores.together().lookOutNow(level, memory, anchor);

        // Something rare: bring it to whoever he trusts.
        Predicate<ItemStack> spare = s -> (RARE.contains(s.getItem()) || SteveGear.foreignTreasure(s))
                && !(s.is(Items.DIAMOND) && goals.needsDiamonds(level, memory));
        if (count(spare) > 0 && memory.trust(anchor.getUUID()) >= 30f && steve.distanceToSqr(anchor) < 32 * 32) {
            return new Hand(anchor, spare, 64, Lines.FOUND_SOMETHING);
        }

        // You told him what you like. He kept some for you.
        String liked = memory.relationship(anchor.getUUID()).note("likes_item");
        if (liked != null) {
            Identifier likedId = Identifier.tryParse(liked);
            Item li = likedId == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(likedId);
            if (li != Items.AIR && !WORK_MATERIALS.contains(li) && countFor(li) > 0 && steve.distanceToSqr(anchor) < 32 * 32
                    && memory.cooldown("liked_" + anchor.getUUID(), level.getGameTime(), 2400)) {
                return new Hand(anchor, matchFor(li), 64, Lines.YOU_LIKE);
            }
        }

        // The things around him: beds, chests, crops, signs, note blocks, flowers, anything new. And building, when asked.
        thought = "chores and building";
        Job chore = chores.choose(level, memory, anchor);
        if (chore != null) return chore;
        thought = "nothing to build (" + chores.build().progress() + ")";

        // At night, the dark around you gets smaller.
        if (level.isDarkOutside() || anchor.getY() < 50) {
            if (count(Items.TORCH) == 0 && count(ItemTags.COALS) > 0 && count(Items.STICK) > 0) return new Craft(Items.TORCH, anchor);
            BlockPos dark = darkSpotNear(level, anchor, false);
            if (dark != null && count(Items.TORCH) > 0 && steve.tickCount - lastTorch > 300) return new Light(dark);
        }

        // Down in the rock with you: he keeps you company and keeps the light on. His own plans wait for daylight.
        if (Company.underground(anchor) && goals.trip() == null) return null;

        // He does what he has seen you do. After a few minutes with you, or by the next day, he remembers the rest on his own.
        boolean remembers = level.getOverworldClockTime() / 24000L >= 1 || memory.counter("steve_age") > 20 * 60 * 3;
        boolean sawChop = remembers || memory.habit("chop_wood") > 0;
        boolean sawMine = remembers || memory.habit("mine") > 0;
        if (!sawChop) return null;

        int planks = count(s -> s.is(ItemTags.PLANKS));
        int logs = count(s -> s.is(ItemTags.LOGS));
        int sticks = count(Items.STICK);
        // A table near by, or his own in his pockets. He only puts it down when he needs it.
        boolean table = hasTable(level);
        boolean woodPick = goals.tier("pickaxe") >= 1;
        boolean stonePick = goals.tier("pickaxe") >= 2;

        // Wood first. Everything starts with wood.
        if (logs + planks / 4 < 2 && griefing) {
            Job chop = gather(level, anchor, SteveWork::naturalLog, 6, pick(Lines.WOOD));
            if (chop != null) return chop;
        }
        if (planks < 8 && logs > 0) return new Craft(plankFor(), anchor);
        if (!table && planks >= 4) return new Craft(Items.CRAFTING_TABLE, anchor);
        if (sticks < 4 && planks >= 2) return new Craft(Items.STICK, anchor);
        if (!woodPick && table && planks >= 3 && sticks >= 2) return new Craft(Items.WOODEN_PICKAXE, anchor);
        if (!griefing || !sawMine) return null;

        // From here it's his own road through the game: better tools, a furnace, food, torches, iron, a bed, a house,
        // armour, diamonds. It doesn't run out. See SteveGoals.
        thought = "his own goals";
        Job next = goals.next(level, memory, anchor);
        if (next != null) return next;
        thought = "nothing left to do";

        // Ores he can see, best first.
        if (stonePick) {
            Job ore = gather(level, anchor, (l, p, st) -> (st.is(DIAMOND) || st.is(EMERALD) || st.is(GOLD) || st.is(LAPIS) || st.is(REDSTONE))
                    && exposed(l, p) && canMine(st), 4, pick(Lines.SHINY));
            if (ore != null) return ore;
            // Something a mod put in the rock: he doesn't know it, but it came out of the ground, so you'll want it.
            Job strange = gather(level, anchor, (l, p, st) -> SteveGear.foreignOre(st) && exposed(l, p) && canMine(st), 4,
                    dev.leftbehind.today.TodayBook.get().any("mod_ore", steve.getRandom()));
            if (strange != null) return strange;
        }
        if (woodPick && count(ItemTags.COALS) < 8) {
            Job coal = gather(level, anchor, (l, p, st) -> st.is(COAL) && exposed(l, p), 4, pick(Lines.COAL));
            if (coal != null) return coal;
        }
        // Keep a little wood in stock, like anyone would.
        if (logs + planks / 4 < 6 && steve.getRandom().nextInt(3) == 0) {
            return gather(level, anchor, SteveWork::naturalLog, 4, null);
        }
        // Nothing he can do right now. He asks you instead of standing there.
        if (stonePick && steve.distanceToSqr(anchor) < 10 * 10 && memory.cooldown("idle_offer", level.getGameTime(), 12000)) {
            Reactions.remark(steve, "idle_offer", 7200, Lines.IDLE_OFFER);
        }
        return null;
    }

    /** What to do about the thing a player asked for. Null when it's done or can't be done (he says so). */
    private @Nullable Job forRequest(ServerLevel level, SteveMemory memory, ServerPlayer anchor, boolean griefing) {
        Request r = request;
        if (r == null) return null;
        ServerPlayer asker = level.getServer().getPlayerList().getPlayer(r.player());
        if (asker == null || asker.level() != level) {
            request = null;
            return null;
        }
        // "Light it up."
        if (r.item() == Items.TORCH && r.count() == 0) {
            if (lightsLeft > 0 && count(Items.TORCH) > 0) {
                BlockPos dark = darkSpotNear(level, asker, true);
                if (dark != null) return new Light(dark);
            }
            if (lightsLeft > 0 && count(Items.TORCH) == 0) {
                Job make = prepare(level, memory, Items.TORCH, anchor, griefing, 0);
                if (make != null) return make;
                request = null;
                lightsLeft = 0;
                SteveVoice.steve(steve, Lines.NO_COAL);
                return null;
            }
            request = null;
            lightsLeft = 0;
            SteveVoice.steve(steve, Lines.BRIGHT_ENOUGH);
            return null;
        }
        Predicate<ItemStack> match = matchFor(r.item());
        int have = count(match);
        if (have >= r.count()) {
            request = null;
            // Something he made for you: the whole batch is yours (a recipe for ladders makes three).
            return new Hand(asker, match, r.craft() ? have : r.count(), r.craft() ? Lines.MADE_IT : Lines.HERE_YOU_GO);
        }
        if (r.craft()) {
            Job make = prepare(level, memory, r.item(), anchor, griefing, 0);
            if (make != null) return make;
            request = null;
            SteveVoice.steve(steve, Lines.CANT_MAKE);
            return null;
        }
        Job fetch = fetch(level, memory, anchor, r.item(), r.count() - have, griefing);
        if (fetch != null) return fetch;
        if (knows(memory, r.item())) {
            Job make = prepare(level, memory, r.item(), anchor, griefing, 0);
            if (make != null) return make;
        }
        request = null;
        if (have > 0) return new Hand(asker, match, have, Lines.ALL_I_FOUND);
        SteveVoice.steve(steve, steve.getRandom(), "I looked. I can't find any. I'm sorry.", "There isn't any near here. I'll keep an eye out.");
        return null;
    }

    /** The next step toward making an item: craft it, or make or find what it needs first, or set up a table. */
    private @Nullable Job prepare(ServerLevel level, SteveMemory memory, Item item, ServerPlayer anchor, boolean griefing, int depth) {
        if (depth > 4) return null;
        if (item == Items.IRON_INGOT || item == Items.GOLD_INGOT || item == Items.COPPER_INGOT) {
            Job smelt = smelting(level, memory, anchor, item, griefing, depth);
            if (smelt != null) return smelt;
        }
        List<Plan> all = plans(level, item);
        if (all.isEmpty()) return null;
        for (Plan p : all) {
            if (!canFill(p)) continue;
            if (p.needsTable() && !hasTable(level)) return table(level, memory, anchor, griefing, depth);
            return new Craft(item, anchor);
        }
        // Try the plans he is closest to finishing first (sticks from planks before sticks from bamboo he can't find).
        List<Plan> sorted = new ArrayList<>(all);
        sorted.sort(java.util.Comparator.comparingInt(p -> missingSlots(p).size()));
        for (Plan plan : sorted) {
            List<List<ItemStack>> missing = missingSlots(plan);
            if (missing.isEmpty()) continue;
            List<ItemStack> options = missing.getFirst();
            // Something he could make right now from what he has (birch planks from birch logs).
            for (ItemStack option : options) {
                Item it = option.getItem();
                Plan p = knows(memory, it) ? plan(level, it) : null;
                if (p == null) continue;
                if (p.needsTable() && !hasTable(level)) return table(level, memory, anchor, griefing, depth);
                return new Craft(it, anchor);
            }
            int tried = 0;
            for (ItemStack option : options) {
                if (++tried > 4) break;
                Item it = option.getItem();
                Job deeper = knows(memory, it) ? prepare(level, memory, it, anchor, griefing, depth + 1) : null;
                if (deeper != null) return deeper;
                Job found = fetch(level, memory, anchor, it, Math.max(2, missing.size()), griefing);
                if (found != null) return found;
            }
        }
        return null;
    }

    private List<List<ItemStack>> missingSlots(Plan plan) {
        java.util.Map<Item, Integer> used = new java.util.HashMap<>();
        List<List<ItemStack>> missing = new ArrayList<>();
        for (List<ItemStack> options : plan.slots()) {
            boolean found = false;
            for (ItemStack option : options) {
                Item it = option.getItem();
                if (count(it) - used.getOrDefault(it, 0) >= 1) {
                    used.merge(it, 1, Integer::sum);
                    found = true;
                    break;
                }
            }
            if (!found) missing.add(options);
        }
        return missing;
    }

    /** The next step toward making an item, for his own goals. */
    @Nullable Job prepareFor(ServerLevel level, SteveMemory memory, Item item, ServerPlayer anchor) {
        return prepare(level, memory, item, anchor, StoryDirector.griefingAllowed(level), 0);
    }

    /** Cooks or smelts something at a furnace (his own, put down, if there isn't one). Null if he has no fuel or nothing to cook. */
    @Nullable Job smeltJob(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Item raw, Item result) {
        if (count(raw) == 0 || !hasFuel()) return null;
        BlockPos furnace = furnaceNear(level, steve.blockPosition(), 24);
        if (furnace != null || count(Items.FURNACE) > 0) return new Smelt(furnace, raw, result);
        // His own furnace, back where he left it: he walks back rather than making another one.
        BlockPos own = ownFurnace(level);
        if (own != null) return new Smelt(own, raw, result);
        return prepare(level, memory, Items.FURNACE, anchor, StoryDirector.griefingAllowed(level), 1);
    }

    /** A gathering job for blocks in reach, or null. */
    @Nullable Job gatherNear(ServerLevel level, ServerPlayer anchor, BlockMatch match, int count, @Nullable String line) {
        if (!StoryDirector.griefingAllowed(level)) return null;
        return gather(level, anchor, match, Math.max(1, count), line);
    }

    boolean hasFurnaceNear(ServerLevel level) {
        return furnaceNear(level, steve.blockPosition(), 24) != null || ownFurnace(level) != null;
    }

    /** The furnace he put down himself, if it's still there and not too far to walk back to. */
    private @Nullable BlockPos ownFurnace(ServerLevel level) {
        if (myFurnace == null || !level.isLoaded(myFurnace)) return null;
        if (!level.getBlockState(myFurnace).is(Blocks.FURNACE)) {
            myFurnace = null;
            return null;
        }
        if (unreachable.contains(myFurnace.asLong()) || myFurnace.distSqr(steve.blockPosition()) > 64 * 64) return null;
        return myFurnace;
    }

    /** Coal, charcoal, or enough wood to keep a furnace going. */
    boolean hasFuel() {
        return count(ItemTags.COALS) > 0 || count(s -> s.is(ItemTags.PLANKS)) >= 2 || count(s -> s.is(ItemTags.LOGS)) > 0;
    }

    private boolean takeFuel() {
        if (count(ItemTags.COALS) > 0) {
            take(s -> s.is(ItemTags.COALS), 1);
            return true;
        }
        if (count(s -> s.is(ItemTags.PLANKS)) >= 2) {
            take(s -> s.is(ItemTags.PLANKS), 2);
            return true;
        }
        if (count(s -> s.is(ItemTags.LOGS)) > 0) {
            take(s -> s.is(ItemTags.LOGS), 1);
            return true;
        }
        return false;
    }

    /** He needs a crafting table and has none: he makes one, once, and keeps it. */
    private @Nullable Job table(ServerLevel level, SteveMemory memory, ServerPlayer anchor, boolean griefing, int depth) {
        return prepare(level, memory, Items.CRAFTING_TABLE, anchor, griefing, depth + 1);
    }

    /** Is there a table he can use: one near by, or his own in his pockets? */
    private boolean hasTable(ServerLevel level) {
        return count(Items.CRAFTING_TABLE) > 0 || tableNear(level, steve.blockPosition(), 24) != null;
    }

    /** His table or furnace is behind: go back and pick it up before following on. */
    private @Nullable Job packUp(ServerLevel level, ServerPlayer anchor) {
        if (myTable != null && !level.getBlockState(myTable).is(Blocks.CRAFTING_TABLE)) myTable = null;
        if (myFurnace != null && !level.getBlockState(myFurnace).is(Blocks.FURNACE)) myFurnace = null;
        BlockPos left = myTable != null ? myTable : myFurnace;
        if (left == null) return null;
        // Still where you are both working: leave it be.
        if (anchor.blockPosition().distSqr(left) < 14 * 14 && steve.blockPosition().distSqr(left) < 18 * 18) return null;
        // Too far behind to walk back for: it stays where it is (somebody will find it).
        if (steve.blockPosition().distSqr(left) > 48 * 48) {
            if (left == myTable) myTable = null;
            else myFurnace = null;
            return null;
        }
        return new PackUp(left);
    }

    /** Puts one of his own blocks down right next to him. Returns where, or null if there's no room. */
    private @Nullable BlockPos putDown(ServerLevel level, Item item) {
        BlockPos spot = null;
        for (int attempt = 0; attempt < 6 && spot == null; attempt++) {
            spot = groundNear(level, steve.blockPosition(), 1, 3);
            // Not on the other side of a wall.
            if (spot != null && !Reach.touches(level, steve, spot, Reach.ARM)) spot = null;
        }
        if (spot == null) return null;
        Block block = ((net.minecraft.world.item.BlockItem) item).getBlock();
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) {
            Direction facing = Direction.getApproximateNearest(steve.getX() - spot.getX(), 0, steve.getZ() - spot.getZ());
            if (facing.getAxis().isHorizontal()) state = state.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, facing);
        }
        steve.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        steve.getLookControl().setLookAt(Vec3.atCenterOf(spot));
        level.setBlock(spot, state, 3);
        level.playSound(null, spot, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 0.9f);
        steve.swingArm();
        take(s -> s.is(item), 1);
        return spot;
    }

    /** Ingots: smelt the raw ore he has, with coal, at a furnace (his own if there isn't one). */
    private @Nullable Job smelting(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Item ingot, boolean griefing, int depth) {
        Item raw = ingot == Items.IRON_INGOT ? Items.RAW_IRON : ingot == Items.GOLD_INGOT ? Items.RAW_GOLD : Items.RAW_COPPER;
        if (count(raw) == 0) return fetch(level, memory, anchor, raw, 3, griefing);
        if (count(ItemTags.COALS) == 0) return fetch(level, memory, anchor, Items.COAL, 2, griefing);
        BlockPos furnace = furnaceNear(level, steve.blockPosition(), 24);
        if (furnace != null || count(Items.FURNACE) > 0) return new Smelt(furnace, raw, ingot);
        return prepare(level, memory, Items.FURNACE, anchor, griefing, depth + 1);
    }

    /** Goes and gets something from the world, with the right tool (he makes the tool first if he has to). */
    private @Nullable Job fetch(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Item item, int need, boolean griefing) {
        if (!griefing) return null;
        BlockMatch match = sourceOf(item);
        if (match == null) return null;
        Item pick = pickaxeFor(item);
        if (pick != null && !hasPickaxe(pick)) {
            return knows(memory, pick) ? prepare(level, memory, pick, anchor, griefing, 1) : null;
        }
        int count = Math.max(1, Math.min(need, 16));
        Job near = gather(level, anchor, match, count, Lines.ON_IT);
        if (near != null) return near;
        BlockPos known = recall(level, anchor, match);
        if (known != null) return new Gather(known, match, count, anchor, Lines.ON_IT).seen(level);
        return request != null && request.item() == item && lookedFor < 4 ? lookFor(anchor, match) : null;
    }

    /** Where in the world an item comes from, if he can get it himself. */
    static @Nullable BlockMatch sourceOf(Item item) {
        if (item == Items.COAL || item == Items.CHARCOAL) return new Ore(COAL);
        if (item == Items.RAW_IRON || item == Items.IRON_INGOT) return new Ore(IRON);
        if (item == Items.RAW_COPPER || item == Items.COPPER_INGOT) return new Ore(COPPER);
        if (item == Items.RAW_GOLD || item == Items.GOLD_INGOT) return new Ore(GOLD);
        if (item == Items.DIAMOND) return new Ore(DIAMOND);
        if (item == Items.EMERALD) return new Ore(EMERALD);
        if (item == Items.LAPIS_LAZULI) return new Ore(LAPIS);
        if (item == Items.REDSTONE) return new Ore(REDSTONE);
        if (item == Items.COBBLESTONE || item == Items.COBBLED_DEEPSLATE || item == Items.BLACKSTONE) {
            return (l, p, st) -> st.is(BlockTags.BASE_STONE_OVERWORLD) && exposed(l, p);
        }
        if (new ItemStack(item).is(ItemTags.LOGS)) return SteveWork::naturalLog;
        if (item == Items.STICK) return null;
        if (item instanceof net.minecraft.world.item.BlockItem blockItem) {
            Block target = blockItem.getBlock();
            if (!natural(target.defaultBlockState())) return null;
            return (l, p, st) -> st.is(target) && exposed(l, p);
        }
        return null;
    }

    /** What he will dig through to get somewhere: the ground itself, never a build. */
    static boolean diggable(BlockState st) {
        return natural(st) || st.is(COAL) || st.is(IRON) || st.is(COPPER) || st.is(GOLD) || st.is(DIAMOND) || st.is(EMERALD)
                || st.is(LAPIS) || st.is(REDSTONE) || st.is(BlockTags.TERRACOTTA) || st.is(Blocks.SANDSTONE) || st.is(Blocks.RED_SANDSTONE)
                || st.is(Blocks.MYCELIUM) || SteveGear.ground(st) || SteveGear.foreignOre(st) || st.is(Blocks.SMOOTH_BASALT) || st.is(Blocks.BASALT) || st.is(Blocks.MAGMA_BLOCK)
                || st.is(BlockTags.REPLACEABLE);
    }

    private static final List<Item> CHEAP = List.of(Items.DIRT, Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.NETHERRACK, Items.COARSE_DIRT,
            Items.STONE, Items.ANDESITE, Items.DIORITE, Items.GRANITE, Items.TUFF, Items.DEEPSLATE, Items.BLACKSTONE, Items.SANDSTONE);

    static boolean buildsWith(ItemStack stack) {
        return CHEAP.contains(stack.getItem());
    }

    /** What he builds with when he has to get up, down or across: cheap blocks first. */
    public @Nullable Item buildingBlock() {
        for (Item item : CHEAP) if (count(item) > 0) return item;
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (s.is(ItemTags.PLANKS) && s.getCount() > 4) return s.getItem();
        }
        return null;
    }

    /** Something to eat, out of his pockets (never the things that make you sick). */
    public ItemStack takeFood() {
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (s.isEmpty() || !s.has(net.minecraft.core.component.DataComponents.FOOD)) continue;
            if (SteveGear.sickening(s)) continue;
            ItemStack one = s.split(1);
            stash.setChanged();
            return one;
        }
        return ItemStack.EMPTY;
    }

    /** Blocks that grow or lie around in the world, which he can take without wrecking anyone's build. */
    static boolean natural(BlockState st) {
        return st.is(BlockTags.SUBSTRATE_OVERWORLD) || st.is(BlockTags.DIRT) || st.is(BlockTags.SAND) || st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.BASE_STONE_NETHER)
                || st.is(BlockTags.FLOWERS) || st.is(BlockTags.ICE) || st.is(BlockTags.LEAVES) || st.is(BlockTags.SNOW)
                || st.is(Blocks.GRAVEL) || st.is(Blocks.CLAY) || st.is(Blocks.OBSIDIAN) || st.is(Blocks.PUMPKIN) || st.is(Blocks.MELON)
                || st.is(Blocks.SUGAR_CANE) || st.is(Blocks.CACTUS) || st.is(Blocks.BAMBOO) || st.is(Blocks.AMETHYST_CLUSTER)
                || st.is(Blocks.GLOWSTONE) || st.is(Blocks.SOUL_SAND) || st.is(Blocks.MUD) || st.is(Blocks.DRIPSTONE_BLOCK)
                || st.is(Blocks.POINTED_DRIPSTONE) || st.is(Blocks.CALCITE) || st.is(Blocks.TUFF) || st.is(Blocks.MOSS_BLOCK)
                // What came later (sulfur caves, the pale garden), and the stone of other mods.
                || st.is(Blocks.SULFUR) || st.is(Blocks.CINNABAR) || st.is(Blocks.PALE_MOSS_BLOCK) || SteveGear.foreignStone(st);
    }

    /** The weakest pickaxe that gets the item, or null if hands will do. */
    private static @Nullable Item pickaxeFor(Item item) {
        if (item == Items.COAL || item == Items.COBBLESTONE || item == Items.COBBLED_DEEPSLATE || item == Items.BLACKSTONE) return Items.WOODEN_PICKAXE;
        if (item == Items.RAW_IRON || item == Items.IRON_INGOT || item == Items.RAW_COPPER || item == Items.COPPER_INGOT || item == Items.LAPIS_LAZULI) {
            return Items.STONE_PICKAXE;
        }
        if (item == Items.RAW_GOLD || item == Items.GOLD_INGOT || item == Items.DIAMOND || item == Items.EMERALD || item == Items.REDSTONE) {
            return Items.IRON_PICKAXE;
        }
        if (item == Items.OBSIDIAN) return Items.DIAMOND_PICKAXE;
        return null;
    }

    private boolean hasPickaxe(Item atLeast) {
        return goals.tier("pickaxe") >= SteveGear.tierOf(new ItemStack(atLeast), "pickaxe");
    }

    /** Whatever it takes to get some of an item: chop, craft planks, dig, or make it. Used by building. */
    @Nullable Job obtain(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Item item, int need) {
        boolean griefing = StoryDirector.griefingAllowed(level);
        ItemStack probe = new ItemStack(item);
        if (probe.is(ItemTags.PLANKS)) return griefing ? gather(level, anchor, SteveWork::naturalLog, Math.min(16, need / 4 + 1), null) : null;
        if (probe.is(ItemTags.LOGS)) return griefing ? gather(level, anchor, SteveWork::naturalLog, Math.min(16, need), null) : null;
        if (item == Items.DIRT) {
            return griefing ? gather(level, anchor, (l, p, st) -> (st.is(Blocks.DIRT) || st.is(Blocks.GRASS_BLOCK)) && exposed(l, p), Math.min(32, need), null) : null;
        }
        Job found = fetch(level, memory, anchor, item, need, griefing);
        if (found != null) return found;
        if (craftable(level, item)) return prepare(level, memory, item, anchor, griefing, 0);
        return null;
    }

    /** Turns a number of logs into planks, one after the other, like anyone does before they start building. */
    Job planks(Item planks, int logs, ServerPlayer anchor) {
        Craft job = new Craft(planks, anchor);
        job.times = Math.max(1, logs);
        return job;
    }

    /** The logs he carries that make these planks. */
    int logsFor(Item planks) {
        return count(s -> s.is(ItemTags.LOGS) && planksFrom(s) == planks);
    }

    /** Every kind of planks he has or could make from his logs. */
    java.util.Set<Item> woods() {
        java.util.Set<Item> out = new java.util.LinkedHashSet<>();
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            Item planks = s.is(ItemTags.PLANKS) ? s.getItem() : s.is(ItemTags.LOGS) ? planksFrom(s) : null;
            if (planks != null) out.add(planks);
        }
        return out;
    }

    /** The planks he would make from the logs he has (oak if he has none). */
    Item planksType() {
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (s.is(ItemTags.PLANKS)) return s.getItem();
        }
        return plankFor();
    }

    /** Can it be made with a crafting recipe at all? */
    public static boolean craftable(ServerLevel level, Item item) {
        return !plans(level, item).isEmpty();
    }

    // ---- jobs --------------------------------------------------------------------------

    abstract class Job {
        int ticks;
        int limit = 600;
        @Nullable BlockPos target;

        abstract String name();

        /** One tick. Returns true when finished. */
        abstract boolean tick(ServerLevel level, SteveMemory memory);

        private int stuck;
        private @Nullable BlockPos walkingTo;
        private double best;
        private int sinceBetter;
        /** How often his own way there (digging, climbing, bridging) was refused since he last got any closer. */
        int refused;

        boolean walkTo(BlockPos pos, double reach, double speed) {
            // Like a player: what counts is how far it is from his eyes (he can reach up a tree trunk).
            Vec3 center = Vec3.atCenterOf(pos);
            if (steve.position().distanceToSqr(center) < reach * reach || steve.getEyePosition().distanceToSqr(center) < reach * reach) {
                steve.getNavigation().stop();
                steve.moves().reset();
                stuck = 0;
                return true;
            }
            // Getting no closer, though the path says he can (a cave under his feet he can't get into): he stops
            // trusting the path and digs or climbs his own way.
            double d = steve.position().distanceTo(center);
            if (!pos.equals(walkingTo)) {
                walkingTo = pos.immutable();
                best = d;
                sinceBetter = 0;
                refused = 0;
            } else if (d < best - 0.7) {
                best = d;
                sinceBetter = 0;
                refused = 0;
            } else if (++sinceBetter > 120 && stuck <= 60) {
                stuck = 61;
                sinceBetter = 0;
            }
            // No way to walk there: build up, dig down, bridge across, like you would. For things far off, a few
            // blocks at a time in that direction (out of the pit he dug, through the hill), until there's a path again.
            if (stuck > 60 && steve.level() instanceof ServerLevel level && steve.memory() != null
                    && Math.abs(pos.getY() - steve.getBlockY()) <= 16) {
                BlockPos aim = pos;
                if (center.distanceToSqr(steve.position()) > 12 * 12) {
                    BlockPos feet = steve.blockPosition();
                    aim = feet.offset(Math.max(-4, Math.min(4, pos.getX() - feet.getX())), Math.max(-3, Math.min(3, pos.getY() - feet.getY())),
                            Math.max(-4, Math.min(4, pos.getZ() - feet.getZ())));
                }
                if (steve.moves().toward(level, steve.memory(), aim)) return false;
                refused++;
                stuck = 0;
            }
            if (steve.getNavigation().isDone() || ticks % 40 == 0) {
                net.minecraft.world.level.pathfinder.Path path = steve.getNavigation().createPath(pos, 1);
                if (path == null || !path.canReach()) stuck += 40;
                else stuck = 0;
                steve.getNavigation().moveTo(path, speed);
            }
            return false;
        }

        private @Nullable BlockPos handsOn;
        private @Nullable BlockPos stand;
        private int standTicks;
        private Vec3 standFrom = Vec3.ZERO;
        private int standFor;
        /** How many blocks he puts under himself there. */
        private int raise;
        private int noStand;
        private int lookAgain;
        private int rest;
        private int handsTicks;
        private final Set<Long> stoodAt = new HashSet<>();

        /**
         * Like walkTo, for a block he's going to break, use or put down: being close to it isn't enough, nothing may be in
         * between (see {@link Reach}). He walks round to where he can get at it. If there's no such place he takes away
         * what's on top of it first (dig), or makes his own way to it.
         */
        boolean getAt(BlockPos pos, double reach, double speed, boolean dig) {
            if (!(steve.level() instanceof ServerLevel level) || steve.memory() == null) return false;
            if (!pos.equals(handsOn)) {
                handsOn = pos.immutable();
                stand = null;
                noStand = 0;
                lookAgain = 0;
                rest = 0;
                handsTicks = 0;
                stoodAt.clear();
            }
            // In the middle of a jump to put a block under himself he can reach further than he will in a moment.
            boolean busy = steve.moves().digging()
                    || steve.moves().active() && !steve.onGround() && !steve.isInWater() && !steve.onClimbable();
            // Where he went to stand may be a long arm away. That's still an arm. What he's standing on he doesn't break
            // when there's nothing under it: he steps off first.
            if (!busy && !(dig && steve.moves().holdsHim(level, pos)) && Reach.touches(level, steve, pos, stand != null || noStand > 0 ? Reach.ARM : reach)) {
                steve.getNavigation().stop();
                steve.moves().reset();
                stuck = 0;
                handsTicks = 0;
                return true;
            }
            if (++handsTicks % 160 == 0) {
                LeftBehind.LOGGER.info("Steve's {}: still not at {} {}, he's at {}, {}, {}", name(), level.getBlockState(pos).getBlock().getName().getString(),
                        pos.toShortString(), steve.blockPosition().toShortString(), stand == null ? "nowhere to stand" : "going to stand at " + stand.toShortString(),
                        steve.moves().describe());
            }
            // On his way to where he'll stand the door may be further off than that. Then he goes on, he doesn't turn back.
            double far = Vec3.atCenterOf(pos).distanceToSqr(steve.getEyePosition());
            if (far > 7 * 7 && (stand == null || far > 24 * 24)) {
                stand = null;
                return walkTo(pos, 1.0, speed) && Reach.touches(level, steve, pos, Reach.ARM);
            }
            SteveMemory memory = steve.memory();
            if (busy) {
                if (!steve.moves().toward(level, memory, pos)) refused++;
                return false;
            }
            BlockPos cover = dig ? Reach.inTheWay(level, steve, pos) : null;
            if (cover != null && !Reach.touches(level, steve, cover, Reach.ARM)) cover = null;
            // Leaves: nobody walks round a tree for those.
            if (cover != null && level.getBlockState(cover).is(BlockTags.LEAVES) && steve.moves().mineAt(level, memory, cover)) return false;
            // Every second or so, and not in the middle of a jump: from there no way leads anywhere.
            if (stand == null && --lookAgain <= 0 && (steve.onGround() || steve.isInWater() || steve.onClimbable())) {
                lookAgain = 25;
                // Not at the very end of his arm: he never stands exactly in the middle.
                List<BlockPos> places = Reach.stands(level, steve, pos, Reach.ARM - 0.4, 16, stoodAt);
                net.minecraft.world.level.pathfinder.Path path = places.isEmpty() ? null
                        : steve.getNavigation().createPath(new HashSet<>(places), 0);
                raise = 0;
                if ((path == null || !path.canReach()) && buildingBlock() != null) {
                    // Too high to see from down here: right next to it, and a block or two under himself.
                    List<Reach.Step> steps = Reach.steps(level, steve, pos, Reach.ARM - 0.4, stoodAt,
                            q -> chores.build().doorway(memory, q) || chores.build().ownHouse(memory, q));
                    for (int up = 1; up <= 3 && (path == null || !path.canReach()); up++) {
                        Set<BlockPos> at = new HashSet<>();
                        for (Reach.Step step : steps) if (step.up() == up && at.size() < 12) at.add(step.at());
                        path = at.isEmpty() ? null : steve.getNavigation().createPath(at, 0);
                        raise = up;
                    }
                }
                if (path == null || !path.canReach()) stoodAt.clear();
                else {
                    stand = path.getTarget().immutable();
                    standTicks = 0;
                    standFrom = Vec3.ZERO;
                    // Out of a valley and round the back takes longer than two steps to the side.
                    standFor = 100 + path.getNodeCount() * 12;
                    noStand = 0;
                    steve.moves().reset();
                    steve.getNavigation().moveTo(path, speed);
                }
            }
            if (stand != null) {
                double dx = stand.getX() + 0.5 - steve.getX();
                double dz = stand.getZ() + 0.5 - steve.getZ();
                // The path ends a little short of the middle, and sometimes that's what's between him and it.
                double off = dx * dx + dz * dz;
                boolean done = steve.getNavigation().isDone();
                standTicks++;
                boolean lost = standTicks > standFor;
                if (raise > 0 && done && off < 0.3 * 0.3 && standTicks < standFor && steve.getY() > stand.getY() - 0.1
                        && steve.getY() < stand.getY() + raise - 0.1) {
                    if (steve.moves().raise(level, memory)) return false;
                    lost = true;
                } else if (raise > 0 && steve.getY() > stand.getY() + raise - 0.1) {
                    lost = true; // up there, and it's still no good
                }
                if (done && standTicks % 15 == 0 && (off > 1 || Math.abs(stand.getY() - steve.getY()) > 0.6)) {
                    // Something stopped him on the way: he sets off again.
                    net.minecraft.world.level.pathfinder.Path path = steve.getNavigation().createPath(stand, 0);
                    if (path != null && path.canReach()) steve.getNavigation().moveTo(path, speed);
                    else lost = true;
                } else if (done) {
                    steve.getMoveControl().setWantedPosition(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, speed);
                }
                if (standTicks % 40 == 0) {
                    // Two seconds on the same spot: this one isn't going to work, the next then.
                    if (steve.position().distanceToSqr(standFrom) < 0.2 * 0.2) lost = true;
                    standFrom = steve.position();
                }
                if (lost || done && off < 0.15 * 0.15) {
                    stoodAt.add(stand.asLong());
                    stand = null;
                    noStand = 0;
                    lookAgain = 0;
                }
                return false;
            }
            noStand++;
            if (rest > 0) {
                rest--;
                return false;
            }
            // Nowhere to stand: what's on top of it comes away first. A digging, climbing, bridging sort of way otherwise.
            if (cover != null && steve.moves().mineAt(level, memory, cover)) return false;
            if (!steve.moves().toward(level, memory, pos)) {
                refused++;
                rest = 20;
            }
            return false;
        }
    }

    /** One tick of a job written elsewhere (chores, building). Returns true when finished. */
    public interface Step {
        boolean tick(ServerLevel level, SteveMemory memory, Task task);
    }

    /** A job written elsewhere: it gets the walking (with climbing, digging and bridging) and the timing. */
    public final class Task extends Job {
        private final String name;
        private final Step step;
        /** Free for the step to use. */
        public int stage;
        public int counter;

        public Task(String name, @Nullable BlockPos target, int limit, Step step) {
            this.name = name;
            this.step = step;
            this.target = target;
            this.limit = limit;
        }

        @Override
        String name() {
            return name;
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            return step.tick(level, memory, this);
        }

        public boolean walk(BlockPos pos, double reach, double speed) {
            return walkTo(pos, reach, speed);
        }

        /** To a block he's going to use, break or put down: close enough, and with nothing in between. */
        public boolean hands(BlockPos pos, double reach, double speed) {
            return getAt(pos, reach, speed, false);
        }

        public int ticks() {
            return ticks;
        }

        public @Nullable BlockPos target() {
            return target;
        }

        public void target(@Nullable BlockPos pos) {
            target = pos;
        }
    }

    interface BlockMatch {
        boolean test(ServerLevel level, BlockPos pos, BlockState state);
    }

    /** Ore that shows. What he has seen of it he goes back for, also when something has been put in front of it since. */
    record Ore(TagKey<Block> kind) implements BlockMatch {
        @Override
        public boolean test(ServerLevel level, BlockPos pos, BlockState state) {
            return state.is(kind) && exposed(level, pos);
        }
    }

    /** Breaks blocks like a player: walks up, swings, the crack spreads, it breaks, and the drops go in his pockets. */
    class Gather extends Job {
        private final BlockMatch match;
        private int left;
        private final ServerPlayer anchor;
        private @Nullable BlockPos sawAt;
        private Block saw = Blocks.AIR;
        private int progress;
        private int needed;
        private final @Nullable String line;
        private boolean spoke;

        Gather(BlockPos first, BlockMatch match, int count, ServerPlayer anchor, @Nullable String line) {
            this.target = first;
            this.match = match;
            this.left = count;
            this.anchor = anchor;
            this.line = line;
            this.limit = Math.max(1600, count * 100);
        }

        /** He remembers this one from earlier. */
        Gather seen(ServerLevel level) {
            sawAt = target;
            saw = target == null ? Blocks.AIR : level.getBlockState(target).getBlock();
            return this;
        }

        @Override
        String name() {
            return "gather";
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            BlockPos pos = target;
            if (pos == null) return true;
            BlockState state = level.getBlockState(pos);
            // He saw it, so he knows it's there, also when something has fallen on top of it since.
            if (!pos.equals(sawAt)) {
                if (!match.test(level, pos, state)) return next(level);
                sawAt = pos;
                saw = state.getBlock();
            } else if (!state.is(saw)) {
                return next(level);
            }
            if (!spoke && line != null) {
                spoke = true;
                Reactions.work(steve, "gather", line);
            }
            if (!getAt(pos, 4.0, 1.0, true)) {
                if (refused >= 4 || ticks % 200 == 199 && steve.getNavigation().isDone() && !steve.moves().active()) {
                    // The whole trunk: the next log up is just as far out of reach.
                    for (int dy = -4; dy <= 4; dy++) unreachable.add(pos.offset(0, dy, 0).asLong());
                    refused = 0;
                    return next(level);
                }
                return false;
            }
            ItemStack tool = bestTool(state);
            steve.setItemSlot(EquipmentSlot.MAINHAND, tool.isEmpty() ? ItemStack.EMPTY : tool.copyWithCount(1));
            steve.getLookControl().setLookAt(Vec3.atCenterOf(pos));
            if (needed == 0) needed = breakTicks(level, pos, state, tool);
            progress++;
            if (progress % 5 == 0) {
                steve.swingArm();
                level.playSound(null, pos, state.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.5f, 0.8f);
            }
            level.destroyBlockProgress(steve.getId(), pos, Math.min(9, progress * 10 / Math.max(1, needed)));
            if (progress < needed) return false;
            level.destroyBlockProgress(steve.getId(), pos, -1);
            // Like a player: the wrong tool breaks it, but nothing drops.
            boolean harvest = !state.requiresCorrectToolForDrops() || (!tool.isEmpty() && tool.isCorrectToolForDrops(state));
            List<ItemStack> drops = harvest ? Block.getDrops(state, level, pos, level.getBlockEntity(pos), steve, tool) : List.of();
            level.destroyBlock(pos, false, steve);
            for (ItemStack drop : drops) give(drop);
            onBroke(level, memory, state);
            left -= 1 + theRest(level, memory, pos, state, tool);
            return left <= 0 || next(level);
        }

        private boolean next(ServerLevel level) {
            progress = 0;
            needed = 0;
            BlockPos more = find(level, anchor, match, 10);
            if (more == null) return true;
            target = more;
            return false;
        }
    }

    /** Fells one tree, starting at this log: every log the match takes, as long as he can get to them. */
    Job fell(BlockPos log, ServerPlayer anchor, BlockMatch match) {
        return new Gather(log, match, 24, anchor, null);
    }

    /** Crafts something, at a table if it needs one. */
    class Craft extends Job {
        private final Item item;
        private final ServerPlayer anchor;
        private int swings;
        /** How often he makes it before he gets up. */
        private int times = 1;

        Craft(Item item, ServerPlayer anchor) {
            this.item = item;
            this.anchor = anchor;
            this.limit = 500;
        }

        @Override
        String name() {
            return "craft " + BuiltInRegistries.ITEM.getKey(item).getPath();
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            Plan plan = plan(level, item);
            if (plan == null) return true;
            if (plan.needsTable()) {
                BlockPos table = tableNear(level, steve.blockPosition(), 24);
                if (table == null && count(Items.CRAFTING_TABLE) > 0) {
                    // His own table, out of his pockets, right where he stands. Only the first time is worth a word.
                    table = putDown(level, Items.CRAFTING_TABLE);
                    if (table == null) return true;
                    myTable = table;
                    if (memory.setFlag("steve_table")) {
                        Reactions.work(steve, "table", Lines.TABLE);
                        Journal.unlock(level.getServer(), "mem_wood");
                    }
                }
                if (table == null) return true;
                target = table;
                if (!getAt(table, 3.0, 0.9, false)) return false;
                steve.getLookControl().setLookAt(Vec3.atCenterOf(table));
            }
            if (ticks % 6 == 0) steve.swingArm();
            if (++swings < 12) return false;
            ItemStack made = craft(plan);
            if (made.isEmpty()) return true;
            level.playSound(null, steve.blockPosition(), net.minecraft.sounds.SoundEvents.WOOD_PLACE, SoundSource.NEUTRAL, 0.5f, 1.3f);
            onCrafted(level, memory, made, anchor);
            // The next one goes quicker: his hands are already at it.
            swings = 6;
            return --times <= 0;
        }
    }

    /** Puts a block down: his crafting table, a furnace. */
    class Place extends Job {
        private final Item item;
        private final String line;

        Place(BlockPos at, Item item, String line) {
            this.target = at;
            this.item = item;
            this.line = line;
        }

        @Override
        String name() {
            return "place " + BuiltInRegistries.ITEM.getKey(item).getPath();
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            BlockPos at = target;
            if (at == null || count(item) == 0) return true;
            if (!getAt(at, 3.5, 0.9, false)) return false;
            if (!level.getBlockState(at).canBeReplaced()) return true;
            Block block = ((net.minecraft.world.item.BlockItem) item).getBlock();
            BlockState state = block.defaultBlockState();
            if (state.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) {
                Direction facing = Direction.getApproximateNearest(steve.getX() - at.getX(), 0, steve.getZ() - at.getZ());
                if (facing.getAxis().isHorizontal()) state = state.setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, facing);
            }
            level.setBlock(at, state, 3);
            level.playSound(null, at, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 0.9f);
            steve.swingArm();
            take(s -> s.is(item), 1);
            Reactions.work(steve, "place", line);
            if (item == Items.CRAFTING_TABLE && memory.setFlag("steve_table")) Journal.unlock(level.getServer(), "mem_wood");
            return true;
        }
    }

    /** Picks his table or furnace back up. */
    class PackUp extends Job {
        PackUp(BlockPos at) {
            this.target = at;
            this.limit = 400;
        }

        @Override
        String name() {
            return "pack up";
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            BlockPos at = target;
            if (at == null) return true;
            BlockState state = level.getBlockState(at);
            Item item = state.is(Blocks.CRAFTING_TABLE) ? Items.CRAFTING_TABLE : state.is(Blocks.FURNACE) ? Items.FURNACE : null;
            if (item == null) return true;
            if (!getAt(at, 3.5, 1.1, false)) return false;
            steve.getLookControl().setLookAt(Vec3.atCenterOf(at));
            if (ticks % 5 == 0) steve.swingArm();
            if (ticks < 24) return false;
            // A furnace keeps what was in it: that comes along too.
            if (level.getBlockEntity(at) instanceof net.minecraft.world.Container container) {
                for (int i = 0; i < container.getContainerSize(); i++) {
                    ItemStack inside = container.removeItemNoUpdate(i);
                    if (!inside.isEmpty()) give(inside);
                }
            }
            level.playSound(null, at, state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 1f, 1f);
            level.removeBlock(at, false);
            give(new ItemStack(item));
            if (at.equals(myTable)) myTable = null;
            if (at.equals(myFurnace)) myFurnace = null;
            return true;
        }
    }

    /** Lights a dark spot near you. */
    class Light extends Job {
        Light(BlockPos at) {
            this.target = at;
            this.limit = 300;
        }

        @Override
        String name() {
            return "torch";
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            BlockPos at = target;
            if (at == null || count(Items.TORCH) == 0) return true;
            if (!getAt(at, 3.5, 1.0, false)) return false;
            if (!level.getBlockState(at).isAir() || !Blocks.TORCH.defaultBlockState().canSurvive(level, at)) return true;
            steve.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TORCH));
            level.setBlock(at, Blocks.TORCH.defaultBlockState(), 3);
            level.playSound(null, at, Blocks.TORCH.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1f, 1f);
            steve.swingArm();
            take(s -> s.is(Items.TORCH), 1);
            lastTorch = steve.tickCount;
            if (lightsLeft > 0) lightsLeft--;
            memory.addSanity(0.5f);
            Reactions.work(steve, "torch", Lines.TORCH);
            return true;
        }
    }

    /** Smelts raw iron at a furnace (anyone's furnace: he only borrows the fire). */
    class Smelt extends Job {
        private int burning;
        private final Item raw;
        private final Item ingot;

        Smelt(@Nullable BlockPos furnace, Item raw, Item ingot) {
            this.target = furnace;
            this.raw = raw;
            this.ingot = ingot;
            this.limit = 900;
        }

        @Override
        String name() {
            return "smelt";
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            BlockPos at = target;
            if (at == null) {
                if (count(Items.FURNACE) == 0) return true;
                at = putDown(level, Items.FURNACE);
                if (at == null) return true;
                target = at;
                myFurnace = at;
                if (memory.setFlag("steve_furnace")) Reactions.work(steve, "furnace", Lines.FURNACE);
            }
            if (!getAt(at, 3.0, 0.9, false)) return false;
            steve.getLookControl().setLookAt(Vec3.atCenterOf(at));
            if (burning == 0) {
                if (count(raw) == 0 || !takeFuel()) return true;
                steve.swingArm();
                level.playSound(null, at, net.minecraft.sounds.SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1f, 1f);
            }
            burning++;
            if (burning % 40 == 0) level.playSound(null, at, net.minecraft.sounds.SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 0.8f, 1f);
            if (burning < 160) return false;
            int n = Math.min(8, count(raw));
            take(s -> s.is(raw), n);
            give(new ItemStack(ingot, n));
            if (ingot == Items.IRON_INGOT) Reactions.work(steve, "iron_done", Lines.IRON_DONE);
            else if (ingot.components().has(net.minecraft.core.component.DataComponents.FOOD)) Reactions.work(steve, "cooked", Lines.COOKED);
            return true;
        }
    }

    /** Brings things to a player and tosses them over. */
    class Hand extends Job {
        private final ServerPlayer to;
        private final Predicate<ItemStack> what;
        private final int amount;
        private final String[] lines;

        Hand(ServerPlayer to, Predicate<ItemStack> what, int amount, String[] lines) {
            this.to = to;
            this.what = what;
            this.amount = amount;
            this.lines = lines;
            this.limit = 900;
        }

        @Override
        String name() {
            return "hand";
        }

        @Override
        boolean tick(ServerLevel level, SteveMemory memory) {
            if (!to.isAlive() || to.level() != level) return true;
            // Not through a wall either.
            boolean sees = steve.getSensing().hasLineOfSight(to);
            if (steve.distanceToSqr(to) > 3.2 * 3.2 || !sees && ticks < limit - 200) {
                walkTo(to.blockPosition(), sees ? 3.0 : 1.2, 1.1);
                return false;
            }
            steve.getNavigation().stop();
            steve.getLookControl().setLookAt(to, 30f, 30f);
            List<ItemStack> items = take(what, amount);
            if (items.isEmpty()) return true;
            for (ItemStack stack : items) chores.toss(level, to, stack);
            // What you asked for, or a present: a word with it. Half of the wood goes over without one.
            if (lines == Lines.SHARE_WOOD || lines == Lines.SHARE_ORE || lines == Lines.JOIN_BUILD) {
                if (!Reactions.work(steve, "share", lines)) Manners.gesture(steve, "nod");
            } else {
                SteveVoice.steve(steve, steve.getRandom(), lines);
            }
            memory.relationship(to.getUUID()).addTrust(1f);
            return true;
        }
    }

    /**
     * With some mods, one cut brings the whole tree down, or one hit empties a whole vein. He doesn't look at the mod list for
     * that: he saw it happen when you did it (see Today), and from then on it works for him too. Returns how many blocks came along.
     */
    private int theRest(ServerLevel level, SteveMemory memory, BlockPos from, BlockState state, ItemStack tool) {
        boolean tree = state.is(BlockTags.LOGS) && memory.flag("trees_fall") && SteveGear.isKind(tool, "axe");
        boolean vein = SteveMining.isOre(state) && memory.flag("veins_fall") && tool.isCorrectToolForDrops(state);
        if (!tree && !vein) return 0;
        java.util.ArrayDeque<BlockPos> open = new java.util.ArrayDeque<>(List.of(from));
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(open);
        List<BlockPos> rest = new ArrayList<>();
        int most = tree ? 48 : 16;
        while (!open.isEmpty() && rest.size() < most) {
            BlockPos at = open.poll();
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-1, tree ? 0 : -1, -1), at.offset(1, 1, 1))) {
                if (rest.size() >= most || Math.abs(p.getX() - from.getX()) > 6 || Math.abs(p.getZ() - from.getZ()) > 6) continue;
                BlockPos next = p.immutable();
                if (!seen.add(next) || !level.getBlockState(next).is(state.getBlock())) continue;
                rest.add(next);
                open.add(next);
            }
        }
        for (BlockPos p : rest) {
            BlockState st = level.getBlockState(p);
            for (ItemStack drop : Block.getDrops(st, level, p, level.getBlockEntity(p), steve, tool)) give(drop);
            level.destroyBlock(p, false, steve);
        }
        if (!rest.isEmpty()) dev.leftbehind.today.Lessons.hisOwn();
        if (tree && rest.size() >= 2 && memory.setFlag("trees_fall_said")) {
            Reactions.work(steve, "tree_mine", dev.leftbehind.today.TodayBook.get().any("tree_mine", steve.getRandom()));
        }
        return rest.size();
    }

    // ---- reactions to his own work --------------------------------------------------------

    private void onBroke(ServerLevel level, SteveMemory memory, BlockState state) {
        if (state.is(BlockTags.LOGS) && memory.setFlag("imitated_wood")) {
            Reactions.remark(steve, "imitated_wood", 5, "Like this? This is how you do it, right?");
        }
        if (state.is(DIAMOND) && memory.setFlag("steve_diamond")) {
            Reactions.tell(steve, "blue_ones", 5, "Oh. Oh, these are the blue ones. People used to fight over these.");
        }
    }

    private void onCrafted(ServerLevel level, SteveMemory memory, ItemStack made, ServerPlayer anchor) {
        Item item = made.getItem();
        Request r = request;
        if (r != null && r.item() == item) {
            // It's for you: the request hands it over next.
            thinkCooldown = 0;
            return;
        }
        String line = item == Items.CRAFTING_TABLE ? null
                : item == Items.WOODEN_PICKAXE ? Lines.WOOD_PICK
                : item == Items.STONE_PICKAXE ? Lines.STONE_PICK
                : item == Items.IRON_PICKAXE ? Lines.IRON_PICK
                : item == Items.TORCH ? Lines.TORCHES_MADE
                : item == Items.STONE_AXE ? Lines.STONE_AXE
                : item == Items.FURNACE ? Lines.FURNACE_MADE
                : item == Items.CHEST ? Lines.CHEST_MADE
                : made.is(ItemTags.SWORDS) ? Lines.SWORD_MADE
                : null;
        if (line != null) Reactions.work(steve, "made", line);
        // Hold the best thing he has.
        ItemStack best = bestHeld();
        if (!best.isEmpty()) steve.setItemSlot(EquipmentSlot.MAINHAND, best);
    }

    // ---- finding things ---------------------------------------------------------------

    /** The player he works for: whoever he trusts most nearby, or anyone close. */
    @Nullable ServerPlayer anchor(ServerLevel level, SteveMemory memory) {
        ServerPlayer best = null;
        // Trust only decides between players. It used to start at -1 here, so with 20 trust he put everything down as soon
        // as you were 21 blocks away.
        double bestScore = Double.NEGATIVE_INFINITY;
        // In the middle of building he doesn't stop because you went for a walk.
        int reach = chores.build().site() != null ? 128 : 48;
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            double dx = player.getX() - steve.getX();
            double dz = player.getZ() - steve.getZ();
            double d = dx * dx + dz * dz;
            // Sideways distance: on a mining trip he is far below you, and still with you.
            if (d > reach * reach) continue;
            if (memory.anger(player.getUUID()).atLeast(dev.leftbehind.memory.AngerStage.RESENTMENT)) continue;
            double score = memory.trust(player.getUUID()) - Math.sqrt(d);
            if (score > bestScore) {
                bestScore = score;
                best = player;
            }
        }
        return best;
    }

    private @Nullable Job gather(ServerLevel level, ServerPlayer anchor, BlockMatch match, int count, @Nullable String line) {
        BlockPos first = find(level, anchor, match, 14);
        return first == null ? null : new Gather(first, match, count, anchor, line);
    }

    /** A look around as he goes: ore that shows in a wall, near enough to make out. */
    void lookAround(ServerLevel level) {
        BlockPos at = steve.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-12, -6, -12), at.offset(12, 8, 12))) {
            if (!SteveMining.isOre(level.getBlockState(p)) || noted.contains(p.asLong()) || !exposed(level, p) || !Reach.sees(level, steve, p, 16)) continue;
            noted.add(p.asLong());
            if (noted.size() > 96) noted.remove(noted.iterator().next());
        }
    }

    /** The nearest of the ore he has seen that would do, further off than he can see from here. */
    private @Nullable BlockPos recall(ServerLevel level, ServerPlayer anchor, BlockMatch match) {
        BlockPos best = null;
        for (var it = noted.iterator(); it.hasNext(); ) {
            BlockPos p = BlockPos.of(it.next());
            if (!level.isLoaded(p)) continue;
            BlockState state = level.getBlockState(p);
            if (!SteveMining.isOre(state)) {
                it.remove();
                continue;
            }
            if (unreachable.contains(p.asLong()) || p.distSqr(steve.blockPosition()) > 40 * 40 || p.distSqr(anchor.blockPosition()) > 40 * 40
                    || SteveMoves.nearHome(level, p) || !(match instanceof Ore ore ? state.is(ore.kind()) : match.test(level, p, state))) continue;
            if (best == null || p.distSqr(steve.blockPosition()) < best.distSqr(steve.blockPosition())) best = p;
        }
        return best;
    }

    /** Where he was when you asked, and which way he went to look first. */
    private BlockPos lookedFrom = BlockPos.ZERO;
    private double lookedWay;

    /** You asked, and there's none in sight from where he stands: he goes and has a look, once in every direction. */
    private Job lookFor(ServerPlayer anchor, BlockMatch match) {
        if (lookedFor == 0) {
            lookedFrom = steve.blockPosition();
            lookedWay = steve.getRandom().nextDouble() * Math.PI * 2;
        }
        // The other side first, then the two in between.
        double way = lookedWay + new double[] {0, Math.PI, Math.PI / 2, Math.PI * 1.5}[lookedFor % 4];
        lookedFor++;
        BlockPos out = lookedFrom.offset((int) Math.round(Math.cos(way) * 11), 0, (int) Math.round(Math.sin(way) * 11));
        return new Task("look for", null, 400, (l, m, t) -> {
            if (t.target() == null) {
                BlockPos p = StoryDirector.surfaceNear(l, out, 0, 4);
                if (p == null || Math.abs(p.getY() - lookedFrom.getY()) > 12) return t.ticks() > 5;
                t.target(p);
            }
            if (t.ticks() % 10 == 0 && find(l, anchor, match, 14) != null) return true;
            return t.walk(t.target(), 2.0, 1.15);
        });
    }

    /** The nearest matching block he could reach, near him and not too far from the player, away from anyone's home. */
    private @Nullable BlockPos find(ServerLevel level, ServerPlayer anchor, BlockMatch match, int radius) {
        BlockPos origin = steve.blockPosition();
        List<BlockPos> homes = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            BlockPos home = StoryDirector.homeOf(p, level);
            if (home != null) homes.add(home);
        }
        // While he's building, what he needs comes from around the site, wherever you are.
        BlockPos site = chores.build().site();
        BlockPos middle = site != null ? site : anchor.blockPosition();
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -6, -radius), origin.offset(radius, 8, radius))) {
            if (unreachable.contains(pos.asLong())) continue;
            int ax = pos.getX() - middle.getX();
            int az = pos.getZ() - middle.getZ();
            if (ax * ax + az * az > 36 * 36) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !match.test(level, pos, state)) continue;
            boolean nearHome = false;
            for (BlockPos home : homes) if (home.distSqr(pos) < 10 * 10) nearHome = true;
            // Not his own corner posts either: with leaves close by, they look just like a tree.
            if (nearHome || steve.memory() != null && chores.build().ownHouse(steve.memory(), pos)) continue;
            found.add(pos.immutable());
        }
        found.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(origin)));
        // A tree is a tree, leaves or no leaves. Anything in the ground he has to have seen: he doesn't know what's in a
        // cave under his feet any more than you do.
        int looks = 0;
        for (BlockPos p : found) {
            if (level.getBlockState(p).is(BlockTags.LOGS) || noted.contains(p.asLong()) || Reach.sees(level, steve, p, radius * 1.8)) return p;
            if (++looks >= 60) break;
        }
        return null;
    }

    /** A log that is part of a tree (leaves close by), not part of somebody's house. */
    static boolean naturalLog(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.is(BlockTags.LOGS) || state.is(BlockTags.LOGS) && state.getBlock().getDescriptionId().contains("stripped")) return false;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 4, 2))) {
            if (level.getBlockState(p).is(BlockTags.LEAVES)) return true;
        }
        return false;
    }

    static boolean exposed(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            if (level.getBlockState(pos.relative(d)).isAir()) return true;
        }
        return false;
    }

    private @Nullable BlockPos darkSpotNear(ServerLevel level, ServerPlayer anchor, boolean asked) {
        BlockPos c = anchor.blockPosition();
        for (int attempt = 0; attempt < 12; attempt++) {
            BlockPos pos = c.offset(steve.getRandom().nextInt(13) - 6, steve.getRandom().nextInt(3) - 1, steve.getRandom().nextInt(13) - 6);
            if (pos.distSqr(c) < 3 * 3) continue;
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                    && level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) < 5
                    && (asked || level.isDarkOutside() || !level.canSeeSky(pos))) {
                return pos;
            }
        }
        return null;
    }

    @Nullable BlockPos tableNear(ServerLevel level, BlockPos center, int r) {
        return blockNear(level, center, r, st -> st.is(Blocks.CRAFTING_TABLE));
    }

    @Nullable BlockPos furnaceNear(ServerLevel level, BlockPos center, int r) {
        return blockNear(level, center, r, st -> st.is(Blocks.FURNACE) || st.is(Blocks.BLAST_FURNACE));
    }

    /** The nearest one he hasn't already failed to reach. */
    private @Nullable BlockPos blockNear(ServerLevel level, BlockPos center, int r, Predicate<BlockState> test) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -4, -r), center.offset(r, 4, r))) {
            if (!test.test(level.getBlockState(pos)) || unreachable.contains(pos.asLong())) continue;
            double d = pos.distSqr(center);
            if (d < bestDist) {
                bestDist = d;
                best = pos.immutable();
            }
        }
        return best;
    }

    private @Nullable BlockPos groundNear(ServerLevel level, BlockPos center, int min, int max) {
        for (int attempt = 0; attempt < 20; attempt++) {
            int dx = steve.getRandom().nextInt(max * 2 + 1) - max;
            int dz = steve.getRandom().nextInt(max * 2 + 1) - max;
            if (dx * dx + dz * dz < min * min) continue;
            for (int dy = 2; dy >= -2; dy--) {
                BlockPos pos = center.offset(dx, dy, dz);
                if (level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()
                        && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                    return pos;
                }
            }
        }
        return null;
    }

    private Item plankFor() {
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            Item planks = s.is(ItemTags.LOGS) ? planksFrom(s) : null;
            if (planks != null) return planks;
        }
        return Items.OAK_PLANKS;
    }

    /** What a log is sawn into. */
    private static @Nullable Item planksFrom(ItemStack log) {
        Identifier id = BuiltInRegistries.ITEM.getKey(log.getItem());
        String wood = id.getPath().replace("stripped_", "").replace("_log", "").replace("_wood", "").replace("_stem", "").replace("_hyphae", "");
        Item planks = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(id.getNamespace(), wood + "_planks"));
        return planks == Items.AIR ? SteveGear.sawn(log.getItem()) : planks;
    }

    private String pick(String[] lines) {
        return lines[steve.getRandom().nextInt(lines.length)];
    }

    // ---- tools ------------------------------------------------------------------------

    /** How much faster than a player he breaks blocks. */
    static final float WORK_SPEED = 2.0f;

    ItemStack bestTool(BlockState state) {
        ItemStack best = ItemStack.EMPTY;
        float bestSpeed = 1f;
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            if (s.isEmpty()) continue;
            float speed = s.getDestroySpeed(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = s;
            }
        }
        return best;
    }

    public boolean canMine(BlockState state) {
        if (!state.requiresCorrectToolForDrops()) return true;
        for (int i = 0; i < stash.getContainerSize(); i++) {
            if (stash.getItem(i).isCorrectToolForDrops(state)) return true;
        }
        return false;
    }

    static int breakTicks(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0) return Integer.MAX_VALUE;
        float speed = tool.isEmpty() ? 1f : Math.max(1f, tool.getDestroySpeed(state));
        boolean right = !state.requiresCorrectToolForDrops() || (!tool.isEmpty() && tool.isCorrectToolForDrops(state));
        // He's quicker at it than you are. You said that was fine.
        return Math.max(3, (int) Math.ceil(hardness * (right ? 30f : 100f) / speed / WORK_SPEED));
    }

    /** What to hold when he's not using anything: his best pickaxe, else his best axe. */
    ItemStack bestHeld() {
        ItemStack pick = best("pickaxe");
        return pick.isEmpty() ? best("axe") : pick;
    }

    /** What to fight with: his best sword, else his best axe. */
    ItemStack bestWeapon() {
        ItemStack sword = best("sword");
        return sword.isEmpty() ? best("axe") : sword;
    }

    private ItemStack best(String kind) {
        ItemStack best = ItemStack.EMPTY;
        int tier = 0;
        for (int i = 0; i < stash.getContainerSize(); i++) {
            ItemStack s = stash.getItem(i);
            int t = SteveGoals.tierOf(s, kind);
            if (t > tier) {
                tier = t;
                best = s;
            }
        }
        return best.isEmpty() ? ItemStack.EMPTY : best.copyWithCount(1);
    }

    /** What he says while he works. All of these are recorded. */
    static final class Lines {
        static final String[] JOIN_CHOP = {"I'll take this one. You take that one.", "Two of us. Half the trees. Twice as fast.", "I'll help. I like this part."};
        static final String[] JOIN_MINE = {"I'll get this one.", "You missed one. I've got it.", "There's more in the wall here."};
        static final String[] JOIN_BUILD = {"You're running out. Here.", "Here, take mine. Keep going."};
        static final String[] SHARE_WOOD = {"Here. Half of what I cut.", "Your half of the wood. It's fair."};
        static final String[] SHARE_ORE = {"Here. Your half.", "I picked these up on the way. Half of it is yours."};

        static final String[] WOOD = {"I need wood. Everything starts with wood.", "Wood first. Always wood first.",
                "I'll get some wood. Trees don't mind. I asked one once.", "Let me get logs. We'll need lots."};
        static final String[] STONE = {"Stone. Stone tools are better. I remember that much.", "Time for stone. Wood breaks too fast.",
                "I'm getting cobblestone. Lots of it. You can never have enough."};
        static final String[] IRON = {"Iron. This is where it starts getting good.", "I see iron. The orange spots. Hold on.",
                "Iron ore. I'll dig it out."};
        static final String[] COAL = {"Coal. Torches. Then the dark gets smaller.", "Coal. Black spots in the stone. That's light, later.",
                "I'll take that coal. We'll need torches tonight."};
        static final String[] SHINY = {"Something's shining in there. Hold on.", "Wait. Something in the rock. Something good.",
                "Ooh. Hold on. That's not stone."};
        static final String[] IDLE_OFFER = {"I've got my tools. Do you want me to get anything? Wood, stone, iron. Just say.",
                "I'm not doing anything. Tell me what you need. I'll find it.",
                "Do you need anything? I can make things now. Ask me."};
        static final String ON_IT = "Alright. Give me a minute.";
        static final String NO_COAL = "I can't make torches. No coal anywhere I can reach.";
        static final String BRIGHT_ENOUGH = "There. It's bright enough now. Bright enough for me.";
        static final String CANT_MAKE = "I can't make it here. Something's missing, and I can't find it.";
        static final String[] COOKED = {"There. Cooked. It smells like a home.", "Dinner. Don't tell the cows."};
        static final String[] ALL_I_FOUND = {"This is all I could find. Here.", "It's not as many as you wanted. It's all there was."};
        static final String TABLE = "There. A table. Now I can make real things.";
        static final String FURNACE = "A furnace. I'll borrow its fire.";
        static final String WOOD_PICK = "A pickaxe. Wood, but it's a start.";
        static final String STONE_PICK = "Stone pickaxe. Better. Much better.";
        static final String STONE_AXE = "A stone axe. Trees, beware.";
        static final String FURNACE_MADE = "A furnace. Now we can cook. And smelt. Mostly smelt.";
        static final String CHEST_MADE = "A chest. Somewhere to keep things safe. Safer.";
        static final String SWORD_MADE = "A sword. I hope I don't need it. I hope you don't either.";
        static final String IRON_PICK = "Iron. Look at it. I made that.";
        static final String TORCHES_MADE = "Torches. Good. I don't like the dark.";
        static final String IRON_DONE = "Iron. It came out right. It doesn't always.";
        static final String[] TORCH = {"There. Better.", "Light. He doesn't like light.", "One more. You can never have one too many."};
        static final String[] YOU_LIKE = {"You said you like these. I kept them for you.", "Here. You like these. I remembered."};
        static final String[] HERE_YOU_GO = {"Here. That's what you asked for.", "Here you go. I counted them twice."};
        static final String[] MADE_IT = {"I made it. Here. Is it right?", "Here. I made it the way you did."};
        static final String[] FOUND_SOMETHING = {"I found these. I don't know what they're for. You'll know.",
                "Here. These were shining in the rock. You should have them.", "For you. I don't need shiny things. You like them."};

        private Lines() {}
    }
}
