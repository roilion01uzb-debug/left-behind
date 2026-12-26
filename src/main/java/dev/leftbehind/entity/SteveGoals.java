package dev.leftbehind.entity;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.memory.SteveMemory;
import dev.leftbehind.story.Reactions;
import dev.leftbehind.story.SteveVoice;
import dev.leftbehind.story.StoryDirector;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Steve's own way through the game, the way a player goes: stone tools, a furnace, food, torches, an iron pickaxe,
 * a sword, a bed, a house of his own, a shield, iron armour, then diamonds and diamond gear. When all of that is done,
 * he goes looking for diamonds and gold to bring you. It never runs out.
 *
 * <p>Each goal is checked against what he really carries and wears. When one can't move right now (no sheep for a bed,
 * no iron in reach), he works on the next one instead of standing still. Iron and diamonds he digs for himself on
 * {@link SteveMining mining trips}. Everything here is game code; no AI service is involved.
 */
public final class SteveGoals {
    /** The ladder, in order. */
    public enum Goal {
        STONE_TOOLS("stone tools", "Making stone tools. Wood breaks too fast."),
        FURNACE("a furnace", "Getting stone for a furnace. We'll need fire."),
        FOOD("food", "Getting food. Hunting, then cooking. We have to eat."),
        TORCHES("torches", "Torches. I want enough for the nights. And the caves."),
        IRON_PICKAXE("an iron pickaxe", "I'm working on an iron pickaxe. Iron first, then everything else."),
        IRON_SWORD("an iron sword", "Making an iron sword. Things come out at night."),
        BED("a bed", "Getting wool for a bed. A real bed."),
        HOME("a house of my own", "Building my own house. Near yours."),
        SHIELD("a shield", "A shield. One iron and some wood."),
        IRON_ARMOR("iron armour", "Iron armour. A whole set. It takes a lot of iron, so I'm digging for it."),
        DIAMOND_PICKAXE("a diamond pickaxe", "Diamonds. For a diamond pickaxe. They're deep down."),
        DIAMOND_SWORD("a diamond sword", "Diamonds again. For a sword this time."),
        DIAMOND_ARMOR("diamond armour", "Diamonds. Enough for armour. That's a lot of diamonds."),
        TREASURE("diamonds and gold for you", "Looking for diamonds and gold. For you, this time.");

        public final String what;
        public final String doing;

        Goal(String what, String doing) {
            this.what = what;
            this.doing = doing;
        }
    }

    static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Item[] IRON_ARMOR = {Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_HELMET, Items.IRON_BOOTS};
    private static final Item[] DIAMOND_ARMOR = {Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_HELMET, Items.DIAMOND_BOOTS};

    private final OriginalSteve steve;
    private final SteveWork work;
    private @Nullable Goal goal;
    private @Nullable SteveMining trip;
    /** Game time before which he won't try again: hunting (no animals), trips (just came back). */
    private long huntRest;
    private long tripRest;
    private long treasureRest;
    private long lastAnnounced = -1;
    /** When he started on the current goal, and goals he gave up on for a while because they went nowhere. */
    private long goalSince;
    /** Animals that got away, for a while. */
    private final java.util.Set<java.util.UUID> missed = new java.util.HashSet<>();
    private long missedUntil;
    private final java.util.EnumMap<Goal, Long> resting = new java.util.EnumMap<>(Goal.class);
    /** The goal being worked out right now (for the reason he gives for a trip). */
    private @Nullable Goal pursuing;
    /** A trip he has told you about and is about to start: you can still tell him not to. */
    private @Nullable Proposal proposal;

    private record Proposal(String what, int depth, Item item, int want, long at, UUID to) {}

    /** He said he's going down: "no", "don't", "stay" in the next few seconds and he doesn't. True if there was one. */
    public boolean declineTrip(ServerLevel level, UUID player) {
        if (proposal == null) return false;
        proposal = null;
        tripRest = level.getGameTime() + 12000;
        SteveMemory.get(level.getServer()).setCounter("trip_declined_until", tripRest);
        SteveVoice.steve(steve, steve.getRandom(), "Alright. I'll stay up here. Tomorrow, then.", "Okay. Not today. I'll find something to do up here.");
        return true;
    }

    public boolean tripProposed() {
        return proposal != null;
    }

    SteveGoals(OriginalSteve steve, SteveWork work) {
        this.steve = steve;
        this.work = work;
    }

    /** What he is working toward right now, or null. */
    public @Nullable Goal goal() {
        return goal;
    }

    public @Nullable SteveMining trip() {
        return trip;
    }

    /** "Follow me", "stop": a trip in progress is over. */
    public void abort() {
        if (trip != null) LeftBehind.LOGGER.info("Steve's {} trip was called off", trip.what());
        trip = null;
    }

    // ---- the ladder ----------------------------------------------------------------------------

    /** The next step toward the first goal he can make progress on. Null if there is nothing he can do right now. */
    @Nullable SteveWork.Job next(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        equip(level, memory);
        long now = level.getGameTime();
        if (trip != null && !trip.asked && !trip.finished() && level.isBrightOutside() == false) trip.dusk(level);
        if (trip != null) {
            if (trip.finished()) {
                trip = null;
                tripRest = now + 600;
                // Back from a trip is progress: the goal gets a fresh start.
                goalSince = now;
            } else {
                return trip.job();
            }
        }
        for (Goal g : Goal.values()) {
            if (done(level, memory, g)) continue;
            if (resting.getOrDefault(g, 0L) > now) continue;
            // Stuck on one thing too long (a furnace he can't reach, an animal he can't catch): he moves on and comes back to it.
            if (g == goal && now - goalSince > budget(g)) {
                LeftBehind.LOGGER.info("Steve sets {} aside for now; it went nowhere", g.what);
                resting.put(g, now + 6000);
                goal = null;
                continue;
            }
            SteveWork.Job job;
            pursuing = g;
            try {
                job = pursue(level, memory, anchor, g);
            } catch (RuntimeException e) {
                LeftBehind.LOGGER.warn("Steve's goal {} went wrong", g, e);
                job = null;
            }
            if (job == null) continue;
            if (goal != g) {
                LeftBehind.LOGGER.info("Steve works toward {}", g.what);
                memory.observe("goal:" + g.name().toLowerCase(Locale.ROOT));
                goalSince = now;
            }
            goal = g;
            return job;
        }
        goal = null;
        return null;
    }

    /** How long one goal may take before he tries something else for a while. */
    private static long budget(Goal g) {
        return switch (g) {
            case STONE_TOOLS, FURNACE, TORCHES, SHIELD -> 6000;
            case FOOD, BED -> 7200;
            default -> 14000;
        };
    }

    /** Does he still need diamonds for his own gear? Then he keeps the ones he finds. */
    public boolean needsDiamonds(ServerLevel level, SteveMemory memory) {
        return !done(level, memory, Goal.DIAMOND_PICKAXE) || !done(level, memory, Goal.DIAMOND_SWORD) || !done(level, memory, Goal.DIAMOND_ARMOR);
    }

    /** Has he got this already? */
    public boolean done(ServerLevel level, SteveMemory memory, Goal g) {
        return switch (g) {
            case STONE_TOOLS -> tier("pickaxe") >= 2 && tier("sword") >= 2 && tier("axe") >= 2;
            case FURNACE -> work.count(Items.FURNACE) > 0 || work.hasFurnaceNear(level);
            case FOOD -> food() >= 4 || level.getGameTime() < huntRest && work.count(this::raw) == 0;
            case TORCHES -> work.count(Items.TORCH) >= 8;
            case IRON_PICKAXE -> tier("pickaxe") >= 3;
            case IRON_SWORD -> tier("sword") >= 3;
            case BED -> work.count(s -> s.is(ItemTags.BEDS)) > 0 || memory.flag("steve_bed");
            case HOME -> SteveHome.built(memory) ? homeStanding(level, memory)
                    // Tried a few times and there's nowhere: he lets it go for the day, not for good. You may have moved.
                    : SteveHome.origin(memory) == null && memory.counter("home_tries") >= 4
                            && level.getGameTime() - memory.counter("home_tried_at") < 24000;
            case SHIELD -> work.count(Items.SHIELD) > 0 || steve.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD);
            case IRON_ARMOR -> armorTier() >= 3;
            case DIAMOND_PICKAXE -> tier("pickaxe") >= 4;
            case DIAMOND_SWORD -> tier("sword") >= 4;
            case DIAMOND_ARMOR -> armorTier() >= 4;
            case TREASURE -> level.getGameTime() < treasureRest;
        };
    }

    private @Nullable SteveWork.Job pursue(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Goal g) {
        return switch (g) {
            case STONE_TOOLS -> stoneTools(level, memory, anchor);
            case FURNACE -> orStone(level, memory, anchor, work.prepareFor(level, memory, Items.FURNACE, anchor));
            case FOOD -> food(level, memory, anchor);
            case TORCHES -> torches(level, memory, anchor);
            case IRON_PICKAXE -> metal(level, memory, anchor, Items.IRON_PICKAXE, Items.IRON_INGOT, 3);
            case IRON_SWORD -> metal(level, memory, anchor, Items.IRON_SWORD, Items.IRON_INGOT, 2);
            case BED -> bed(level, memory, anchor);
            case HOME -> home(level, memory, anchor);
            case SHIELD -> metal(level, memory, anchor, Items.SHIELD, Items.IRON_INGOT, 1);
            case IRON_ARMOR -> armor(level, memory, anchor, IRON_ARMOR, Items.IRON_INGOT, 3);
            case DIAMOND_PICKAXE -> metal(level, memory, anchor, Items.DIAMOND_PICKAXE, Items.DIAMOND, 3);
            case DIAMOND_SWORD -> metal(level, memory, anchor, Items.DIAMOND_SWORD, Items.DIAMOND, 2);
            case DIAMOND_ARMOR -> armor(level, memory, anchor, DIAMOND_ARMOR, Items.DIAMOND, 4);
            case TREASURE -> treasure(level, memory, anchor);
        };
    }

    // ---- tools ---------------------------------------------------------------------------------

    private @Nullable SteveWork.Job stoneTools(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        for (Item tool : new Item[]{Items.STONE_PICKAXE, Items.STONE_SWORD, Items.STONE_AXE}) {
            String kind = kindOf(tool);
            if (tier(kind) >= 2) continue;
            return orStone(level, memory, anchor, work.prepareFor(level, memory, tool, anchor));
        }
        return null;
    }

    /** A step toward something made of stone, or, with no stone in sight, a short dig for some. */
    private @Nullable SteveWork.Job orStone(ServerLevel level, SteveMemory memory, ServerPlayer anchor, @Nullable SteveWork.Job job) {
        if (job != null) return job;
        if (work.count(s -> s.is(ItemTags.STONE_TOOL_MATERIALS)) >= 8 || tier("pickaxe") < 1) return null;
        return startTrip(level, memory, anchor, "stone", Math.max(level.getSeaLevel() - 12, steve.getBlockY() - 8), Items.COBBLESTONE, 16);
    }

    /** Best tier he has of a kind of tool: 0 none, 1 wood or gold, 2 stone, 3 iron (and copper), 4 diamond, 5 netherite. */
    public int tier(String kind) {
        int best = 0;
        for (int i = 0; i < work.stash.getContainerSize(); i++) best = Math.max(best, tierOf(work.stash.getItem(i), kind));
        return best;
    }

    static int tierOf(ItemStack s, String kind) {
        if (s.isEmpty()) return 0;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (!id.endsWith("_" + kind)) return 0;
        if (id.startsWith("netherite_")) return 5;
        if (id.startsWith("diamond_")) return 4;
        if (id.startsWith("iron_") || id.startsWith("copper_")) return 3;
        if (id.startsWith("stone_")) return 2;
        return 1;
    }

    private static String kindOf(Item tool) {
        String id = BuiltInRegistries.ITEM.getKey(tool).getPath();
        return id.substring(id.lastIndexOf('_') + 1);
    }

    /** Something made of iron or diamonds: get the metal first (digging for it if he has to), then make it. */
    private @Nullable SteveWork.Job metal(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Item item, Item metal, int need) {
        if (work.count(metal) < need) return metal == Items.IRON_INGOT ? iron(level, memory, anchor, need) : diamonds(level, memory, anchor, need);
        return work.prepareFor(level, memory, item, anchor);
    }

    private @Nullable SteveWork.Job iron(ServerLevel level, SteveMemory memory, ServerPlayer anchor, int need) {
        int ingots = work.count(Items.IRON_INGOT);
        if (work.count(Items.RAW_IRON) > 0) {
            SteveWork.Job smelt = work.smeltJob(level, memory, anchor, Items.RAW_IRON, Items.IRON_INGOT);
            if (smelt != null) return smelt;
            SteveWork.Job fuel = fuel(level, memory, anchor);
            if (fuel != null) return fuel;
        }
        if (ingots + work.count(Items.RAW_IRON) >= need) return null;
        SteveWork.Job near = work.gatherNear(level, anchor, (l, p, st) -> st.is(SteveWork.IRON) && SteveWork.exposed(l, p), need - ingots, null);
        if (near != null) return near;
        if (tier("pickaxe") < 2) return null;
        return startTrip(level, memory, anchor, "iron", 16, Items.RAW_IRON, Math.max(need - ingots, 8));
    }

    private @Nullable SteveWork.Job diamonds(ServerLevel level, SteveMemory memory, ServerPlayer anchor, int need) {
        if (tier("pickaxe") < 3) return null;
        int have = work.count(Items.DIAMOND);
        SteveWork.Job near = work.gatherNear(level, anchor, (l, p, st) -> st.is(SteveWork.DIAMOND) && SteveWork.exposed(l, p), need - have, null);
        if (near != null) return near;
        return startTrip(level, memory, anchor, "diamonds", level.getMinY() + 10, Items.DIAMOND, need);
    }

    /** Coal, or charcoal from logs in a furnace, so the fire never goes out. */
    private @Nullable SteveWork.Job fuel(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        if (work.hasFuel()) return null;
        SteveWork.Job coal = work.gatherNear(level, anchor, (l, p, st) -> st.is(SteveWork.COAL) && SteveWork.exposed(l, p), 6, null);
        if (coal != null) return coal;
        return work.gatherNear(level, anchor, SteveWork::naturalLog, 4, null);
    }

    /** Torches: coal and sticks. No coal in sight: charcoal from logs, or a short dig. */
    private @Nullable SteveWork.Job torches(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        if (work.count(ItemTags.COALS) > 0) return work.prepareFor(level, memory, Items.TORCH, anchor);
        SteveWork.Job coal = work.gatherNear(level, anchor, (l, p, st) -> st.is(SteveWork.COAL) && SteveWork.exposed(l, p), 6, null);
        if (coal != null) return coal;
        // Charcoal: a log in the furnace, with planks to burn.
        for (int i = 0; i < work.stash.getContainerSize(); i++) {
            ItemStack s = work.stash.getItem(i);
            if (!s.is(ItemTags.LOGS) || work.count(s.getItem()) < 2) continue;
            SteveWork.Job burn = work.smeltJob(level, memory, anchor, s.getItem(), Items.CHARCOAL);
            if (burn != null) {
                Reactions.remark(steve, "charcoal", 1200, "No coal anywhere. I'll burn wood for it. It works the same.");
                return burn;
            }
        }
        if (tier("pickaxe") < 1) return null;
        return startTrip(level, memory, anchor, "coal", Math.max(level.getMinY() + 70, steve.getBlockY() - 14), Items.COAL, 8);
    }

    // ---- armour ---------------------------------------------------------------------------------

    private @Nullable SteveWork.Job armor(ServerLevel level, SteveMemory memory, ServerPlayer anchor, Item[] set, Item metal, int tier) {
        for (Item piece : set) {
            EquipmentSlot slot = slotOf(new ItemStack(piece));
            if (slot == null || armorTier(steve.getItemBySlot(slot)) >= tier || work.count(piece) > 0) continue;
            int cost = piece == set[0] ? 8 : piece == set[1] ? 7 : piece == set[2] ? 5 : 4;
            return metal(level, memory, anchor, piece, metal, cost);
        }
        return null;
    }

    /** The weakest piece he is wearing, as a tier (0 when a slot is empty). */
    public int armorTier() {
        int min = 9;
        for (EquipmentSlot slot : ARMOR) min = Math.min(min, armorTier(steve.getItemBySlot(slot)));
        return min;
    }

    static int armorTier(ItemStack s) {
        if (s.isEmpty()) return 0;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (id.startsWith("netherite_")) return 5;
        if (id.startsWith("diamond_")) return 4;
        if (id.startsWith("iron_") || id.startsWith("chainmail_") || id.startsWith("copper_")) return 3;
        if (id.startsWith("golden_")) return 2;
        return 1;
    }

    static @Nullable EquipmentSlot slotOf(ItemStack s) {
        Equippable e = s.get(DataComponents.EQUIPPABLE);
        if (e == null) return null;
        for (EquipmentSlot slot : ARMOR) if (e.slot() == slot) return slot;
        return null;
    }

    private static double armorValue(ItemStack s, EquipmentSlot slot) {
        if (s.isEmpty()) return 0;
        return s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ARMOR, 0, slot)
                + s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ARMOR_TOUGHNESS, 0, slot) * 0.5;
    }

    /** Puts on the best armour he carries, and a shield in his other hand. Like you would, the moment you make it. */
    void equip(ServerLevel level, SteveMemory memory) {
        for (EquipmentSlot slot : ARMOR) {
            ItemStack worn = steve.getItemBySlot(slot);
            int best = -1;
            double bestValue = armorValue(worn, slot);
            for (int i = 0; i < work.stash.getContainerSize(); i++) {
                ItemStack s = work.stash.getItem(i);
                if (slotOf(s) != slot) continue;
                double v = armorValue(s, slot);
                if (v > bestValue) {
                    bestValue = v;
                    best = i;
                }
            }
            if (best < 0) continue;
            ItemStack on = work.stash.removeItem(best, 1);
            steve.setItemSlot(slot, on);
            if (!worn.isEmpty()) work.give(worn);
            work.stash.setChanged();
            level.playSound(null, steve.blockPosition(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_IRON.value(),
                    net.minecraft.sounds.SoundSource.NEUTRAL, 1f, 1f);
            int tier = armorTier(on);
            if (tier >= 4 && memory.setFlag("steve_wore_diamond")) {
                SteveVoice.steve(steve, "Diamond. I'm wearing diamonds. Don't tell anyone.");
            } else if (tier == 3 && memory.setFlag("steve_wore_iron")) {
                SteveVoice.steve(steve, "Iron armour. I feel heavier. Safer.");
            } else if (armorTier() >= 3 && tier == 3 && memory.setFlag("steve_full_iron")) {
                SteveVoice.steve(steve, "A whole set. Look at me. Nothing's getting through this.");
            }
        }
        ItemStack off = steve.getItemBySlot(EquipmentSlot.OFFHAND);
        if (off.isEmpty() && work.count(Items.SHIELD) > 0) {
            work.take(s -> s.is(Items.SHIELD), 1);
            steve.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            if (memory.setFlag("steve_shield")) SteveVoice.steve(steve, "A shield. For when the arrows come.");
        }
    }

    // ---- food -------------------------------------------------------------------------------------

    /** Food he would eat (cooked, or safe raw), counted in pieces. */
    public int food() {
        return work.count(s -> s.has(DataComponents.FOOD) && !raw(s) && !s.is(Items.ROTTEN_FLESH) && !s.is(Items.SPIDER_EYE)
                && !s.is(Items.POISONOUS_POTATO) && !s.is(Items.PUFFERFISH) && !s.is(Items.SUSPICIOUS_STEW));
    }

    boolean raw(ItemStack s) {
        return cooked(s.getItem()) != null;
    }

    static @Nullable Item cooked(Item raw) {
        if (raw == Items.BEEF) return Items.COOKED_BEEF;
        if (raw == Items.PORKCHOP) return Items.COOKED_PORKCHOP;
        if (raw == Items.CHICKEN) return Items.COOKED_CHICKEN;
        if (raw == Items.MUTTON) return Items.COOKED_MUTTON;
        if (raw == Items.RABBIT) return Items.COOKED_RABBIT;
        if (raw == Items.COD) return Items.COOKED_COD;
        if (raw == Items.SALMON) return Items.COOKED_SALMON;
        if (raw == Items.POTATO) return Items.BAKED_POTATO;
        return null;
    }

    private @Nullable SteveWork.Job food(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        for (int i = 0; i < work.stash.getContainerSize(); i++) {
            ItemStack s = work.stash.getItem(i);
            Item done = cooked(s.getItem());
            if (done == null) continue;
            SteveWork.Job cook = work.smeltJob(level, memory, anchor, s.getItem(), done);
            if (cook != null) {
                Reactions.remark(steve, "cook", 300, "I'll cook this. Raw is for wolves.", "Cooking. It smells like a home.");
                return cook;
            }
            SteveWork.Job fuel = fuel(level, memory, anchor);
            if (fuel != null) return fuel;
            break;
        }
        // Bread, if he has the wheat.
        if (work.count(Items.WHEAT) >= 3) return work.prepareFor(level, memory, Items.BREAD, anchor);
        if (level.getGameTime() < huntRest) return null;
        SteveWork.Job hunt = hunt(level, anchor, a -> a instanceof Cow || a instanceof Pig || a instanceof Sheep || a instanceof Chicken
                || a instanceof Rabbit, Lines.HUNT);
        if (hunt == null) huntRest = level.getGameTime() + 2400;
        return hunt;
    }

    // ---- bed and home ----------------------------------------------------------------------------

    private @Nullable SteveWork.Job bed(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        // Three wool of one colour and three planks.
        for (int i = 0; i < work.stash.getContainerSize(); i++) {
            ItemStack s = work.stash.getItem(i);
            if (!s.is(ItemTags.WOOL) || work.count(s.getItem()) < 3) continue;
            String color = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().replace("_wool", "");
            Item bed = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(color + "_bed"));
            if (bed == Items.AIR) continue;
            SteveWork.Job make = work.prepareFor(level, memory, bed, anchor);
            if (make != null) Reactions.remark(steve, "bed_make", 600, "A bed. My own bed. I'll put it somewhere safe.");
            return make;
        }
        if (level.getGameTime() < huntRest) return null;
        SteveWork.Job sheep = hunt(level, anchor, a -> a instanceof Sheep sh && !sh.isSheared(), Lines.WOOL);
        if (sheep == null) huntRest = level.getGameTime() + 2400;
        return sheep;
    }

    /** Is his house still standing? Looked at once a minute, while it's loaded. */
    private boolean homeStanding(ServerLevel level, SteveMemory memory) {
        SteveBuild build = work.chores().build();
        long now = level.getGameTime();
        if (build.homeChecked < 0 || now - build.homeChecked > 1200) {
            build.homeChecked = now;
            build.homeIntactLast = build.homeIntact(level, memory);
        }
        return build.homeIntactLast >= 0.8f;
    }

    private @Nullable SteveWork.Job home(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        SteveBuild build = work.chores().build();
        if (build.building()) return null;
        // He already has a spot: back to it, to finish it or mend it. Never a second house somewhere else.
        BlockPos site = SteveHome.origin(memory);
        if (site != null) {
            if (steve.blockPosition().distSqr(site) > 56 * 56) return null;
            if (!memory.cooldown("home_try", level.getGameTime(), 1200)) return null;
            if (!build.startHome(level, memory, anchor, site)) return null;
            return build.next(level, memory, anchor);
        }
        // Near your home, if you have one and you're there. Otherwise wherever you've settled, after a few days.
        BlockPos yours = StoryDirector.homeOf(anchor, level);
        long day = level.getOverworldClockTime() / 24000L;
        BlockPos near;
        if (yours != null && yours.distSqr(anchor.blockPosition()) < 40 * 40) near = yours;
        else if (day >= 3 && level.isBrightOutside()) near = anchor.blockPosition();
        else return null;
        if (!memory.cooldown("home_try", level.getGameTime(), 6000)) return null;
        memory.addCounter("home_tries", 1);
        memory.setCounter("home_tried_at", level.getGameTime());
        if (!build.startHome(level, memory, anchor, near)) return null;
        return build.next(level, memory, anchor);
    }

    // ---- when everything is done ------------------------------------------------------------------

    private @Nullable SteveWork.Job treasure(ServerLevel level, SteveMemory memory, ServerPlayer anchor) {
        if (tier("pickaxe") < 3) return null;
        treasureRest = level.getGameTime() + 24000;
        return startTrip(level, memory, anchor, "treasure", level.getMinY() + 12, Items.DIAMOND, work.count(Items.DIAMOND) + 3);
    }

    // ---- mining trips -----------------------------------------------------------------------------

    /** Someone asked him to go mining ("go get diamonds"). True if he set off (or already is on that trip). */
    public boolean goMine(ServerLevel level, SteveMemory memory, ServerPlayer player, String what) {
        if (trip != null && !trip.finished() && trip.what().equals(what)) return true;
        if (tier("pickaxe") < 1) return false;
        // Diamonds need an iron pickaxe. Without one, iron comes first.
        if (what.equals("diamonds") && tier("pickaxe") < 3) what = "iron";
        if (what.equals("iron") && tier("pickaxe") < 2) what = "stone";
        abort();
        work.cancel();
        steve.orderNothing();
        tripRest = 0;
        asking = true;
        SteveWork.Job job = switch (what) {
            case "diamonds" -> startTrip(level, memory, player, "diamonds", level.getMinY() + 10, Items.DIAMOND, 3);
            case "coal" -> startTrip(level, memory, player, "coal", Math.max(level.getMinY() + 70, steve.getBlockY() - 14), Items.COAL, 12);
            case "stone" -> startTrip(level, memory, player, "stone", Math.max(level.getSeaLevel() - 12, steve.getBlockY() - 8), Items.COBBLESTONE, 16);
            default -> startTrip(level, memory, player, "iron", 16, Items.RAW_IRON, 8);
        };
        asking = false;
        if (job == null) return false;
        work.soon();
        return true;
    }

    /** Set while a trip someone asked for is being started. */
    private boolean asking;

    private @Nullable SteveWork.Job startTrip(ServerLevel level, SteveMemory memory, ServerPlayer anchor, String what, int depth, Item item, int want) {
        if (level.getGameTime() < tripRest || !StoryDirector.griefingAllowed(level)) return null;
        if (steve.getHealth() < steve.getMaxHealth() * 0.6f) return null;
        boolean asked = asking;
        if (!asked && level.getGameTime() < memory.counter("trip_declined_until")) return null;
        if (!asked) {
            // His own idea: only in the morning or early afternoon, so he's back up before dark, and never in the
            // middle of something happening around you.
            long tod = level.getOverworldClockTime() % 24000L;
            if (!level.isBrightOutside() || tod > 8000 || dev.leftbehind.story.Scenes.busy()) return null;
            // And only once you've settled somewhere for a while: he doesn't go off while you're on your way somewhere.
            if (Company.settledFor(anchor) < 20 * 90) return null;
            // He tells you first, and why, and gives you a moment to say no.
            Proposal waiting = proposal;
            long now = level.getGameTime();
            if (waiting == null || !waiting.what().equals(what) || now - waiting.at() > 20 * 60) {
                proposal = new Proposal(what, depth, item, want, now, anchor.getUUID());
                SteveVoice.steve(steve, reason(what));
                SteveVoice.steve(steve, steve.getRandom(), "I'll dig down right here and be back before dark. Want to come? Or tell me not to.",
                        "I'll be back up before it gets dark. Come with me if you want. Or say no.");
                LeftBehind.LOGGER.info("Steve wants to go on a {} trip ({}), and says so first", what, pursuing == null ? "no goal" : pursuing.what);
                return work.new Task("about to go", null, 260, (l, m, t) -> {
                    ServerPlayer p = l.getServer().getPlayerList().getPlayer(anchor.getUUID());
                    if (p != null) steve.getLookControl().setLookAt(p);
                    steve.getNavigation().stop();
                    return proposal == null || t.ticks() > 200;
                });
            }
            if (now - waiting.at() < 200) return null;
            proposal = null;
        }
        BlockPos start = SteveMining.entrance(level, steve, anchor);
        if (start == null) {
            tripRest = level.getGameTime() + 1200;
            return null;
        }
        int have = work.countFor(item);
        trip = new SteveMining(steve, work, what, depth, item, have + want, start, level.getGameTime());
        trip.asked = asked;
        LeftBehind.LOGGER.info("Steve sets off on a {} trip from {} down to y={} (wants {} {}, {})", what, start.toShortString(), depth,
                want, BuiltInRegistries.ITEM.getKey(item).getPath(), asked ? "asked" : "his own idea");
        if (asked && level.getGameTime() - lastAnnounced > 1200) {
            lastAnnounced = level.getGameTime();
            SteveVoice.steve(steve, switch (what) {
                case "iron" -> pick(Lines.GO_IRON);
                case "diamonds" -> pick(Lines.GO_DIAMONDS);
                case "treasure" -> pick(Lines.GO_TREASURE);
                case "coal" -> "We need coal. I'll dig a little. Not far.";
                default -> "I need stone. It's just under the grass. Always is.";
            });
        } else if (!asked) {
            lastAnnounced = level.getGameTime();
            SteveVoice.steve(steve, steve.getRandom(), "Okay. Going down. See you before dark.", "Here I go. Keep the light on.");
        }
        memory.observe("trip:" + what);
        return trip.job();
    }

    /** Why he wants to go down, from what he's working toward. */
    private String reason(String what) {
        Goal g = pursuing;
        if (what.equals("stone")) return "I need stone. For tools, and a furnace. There's always stone under the grass.";
        if (what.equals("coal")) return "We're out of coal. Torches don't make themselves. I want light for the nights.";
        if (what.equals("treasure")) return "I've got everything I need. Now I want to find something for you. Diamonds. Gold. Something good.";
        if (what.equals("diamonds")) {
            if (g == Goal.DIAMOND_SWORD) return "I want a diamond sword. Diamonds are deep, so I have to go deep.";
            if (g == Goal.DIAMOND_ARMOR) return "Diamond armour. It takes a lot of diamonds. I'm going to look for them.";
            return "I need diamonds for a diamond pickaxe. They're really deep down.";
        }
        if (g == Goal.IRON_SWORD) return "I want an iron sword. The nights are getting worse. I need iron for it.";
        if (g == Goal.SHIELD) return "I need one piece of iron for a shield. Just one.";
        if (g == Goal.IRON_ARMOR) return "Iron armour takes a lot of iron. More than is lying around up here.";
        return "I need iron for a pickaxe. A stone one won't get me to the good things.";
    }

    // ---- hunting ----------------------------------------------------------------------------------

    /** An animal it's fair to take: grown, wild, nobody's pet, and not from the pen by your house. */
    static boolean fairGame(ServerLevel level, Animal a) {
        if (!a.isAlive() || a.isBaby() || a.hasCustomName() || a.isLeashed()) return false;
        for (ServerPlayer p : level.players()) {
            BlockPos home = StoryDirector.homeOf(p, level);
            if (home != null && home.distSqr(a.blockPosition()) < 20 * 20) return false;
        }
        return true;
    }

    private @Nullable SteveWork.Job hunt(ServerLevel level, ServerPlayer anchor, Predicate<Animal> which, String[] lines) {
        Animal prey = null;
        double best = Double.MAX_VALUE;
        if (level.getGameTime() > missedUntil) missed.clear();
        for (Animal a : level.getEntitiesOfClass(Animal.class, steve.getBoundingBox().inflate(28, 10, 28), a -> which.test(a) && fairGame(level, a))) {
            if (a.distanceToSqr(anchor) > 56 * 56 || missed.contains(a.getUUID())) continue;
            double d = a.distanceToSqr(steve);
            if (d < best) {
                best = d;
                prey = a;
            }
        }
        if (prey == null) return null;
        final Animal target = prey;
        final Vec3[] fell = {null};
        Reactions.remark(steve, "hunt", 900, lines);
        return work.new Task("hunt", target.blockPosition(), 1200, (l, m, t) -> {
            if (!target.isAlive()) {
                if (fell[0] == null) fell[0] = target.position();
                // What it dropped: he picks it up like you would, walking over it.
                List<ItemEntity> drops = l.getEntitiesOfClass(ItemEntity.class, new AABB(fell[0], fell[0]).inflate(5), ItemEntity::isAlive);
                if (drops.isEmpty() || t.counter++ > 120) return true;
                ItemEntity first = drops.getFirst();
                if (steve.distanceToSqr(first) < 1.8 * 1.8) {
                    for (ItemEntity drop : drops) {
                        if (steve.distanceToSqr(drop) > 2.5 * 2.5) continue;
                        work.give(drop.getItem().copy());
                        steve.take(drop, drop.getItem().getCount());
                        drop.discard();
                    }
                } else if (t.ticks() % 10 == 0) {
                    steve.getNavigation().moveTo(first, 1.0);
                }
                return false;
            }
            steve.getLookControl().setLookAt(target, 30f, 30f);
            if (steve.distanceToSqr(target) > 2.3 * 2.3) {
                // Couldn't catch it: that one gets away, he tries another.
                if (t.ticks() > 1100) {
                    missed.add(target.getUUID());
                    missedUntil = l.getGameTime() + 6000;
                    return true;
                }
                // Walking, and if there's no way, climbing out or digging through like anyone would.
                t.walk(target.blockPosition(), 2.0, 1.2);
                return false;
            }
            if (t.stage-- <= 0) {
                t.stage = 12;
                steve.setItemSlot(EquipmentSlot.MAINHAND, work.bestWeapon());
                steve.swingArm();
                steve.doHurtTarget(l, target);
            }
            return false;
        });
    }

    // ---- for talking ------------------------------------------------------------------------------

    /** "What are you doing?" from where he really is. Every line here is recorded. */
    public @Nullable String doingLine() {
        SteveMining t = trip;
        if (t != null && !t.finished()) return t.doingLine();
        Goal g = goal;
        return g == null ? null : g.doing;
    }

    /** What he's wearing and holding, said plainly ("iron armour, a diamond pickaxe and a shield"). */
    public String gear() {
        List<String> parts = new ArrayList<>();
        int armor = armorTier();
        int worn = 0;
        for (EquipmentSlot slot : ARMOR) if (!steve.getItemBySlot(slot).isEmpty()) worn++;
        if (worn == 4) parts.add(new String[]{"", "leather armour", "gold armour", "iron armour", "diamond armour", "netherite armour"}[armor]);
        else if (worn > 0) parts.add("bits of armour");
        String[] names = {"", "wooden", "stone", "iron", "diamond", "netherite"};
        int pick = tier("pickaxe");
        int sword = tier("sword");
        if (pick > 0) parts.add((names[pick].startsWith("i") ? "an " : "a ") + names[pick] + " pickaxe");
        if (sword > 0) parts.add((names[sword].startsWith("i") ? "an " : "a ") + names[sword] + " sword");
        if (steve.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.SHIELD)) parts.add("a shield");
        if (parts.isEmpty()) return "nothing yet";
        if (parts.size() == 1) return parts.getFirst();
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
    }

    /** For the journal and the status command: the ladder with what's done. */
    public List<String> ladder(ServerLevel level, SteveMemory memory) {
        List<String> out = new ArrayList<>();
        for (Goal g : Goal.values()) {
            if (g == Goal.TREASURE) continue;
            out.add((done(level, memory, g) ? "+" : g == goal ? ">" : "-") + g.what);
        }
        return out;
    }

    private String pick(String[] lines) {
        return lines[steve.getRandom().nextInt(lines.length)];
    }

    /** What he says about his own goals. All of these are recorded. */
    static final class Lines {
        static final String[] HUNT = {"I'm hungry. I'm going to find something to eat. Sorry, cow.", "Food. We need food. I'll hunt something.",
                "We're out of food. I'll find some. Don't watch."};
        static final String[] WOOL = {"I want a bed. A real one. I need wool for that.", "Sheep. Three of them. For a bed. I'm sorry, sheep."};
        static final String[] GO_IRON = {"I'm going down for iron. I'll be back before you miss me.",
                "Iron's under us. I'm going to dig for it. Wait here, or don't.", "I need iron. I'm going down. Stairs, not straight down."};
        static final String[] GO_DIAMONDS = {"Diamonds are deep. Really deep. I'm going down. I'll be back soon.",
                "I'm going down for diamonds. All the way down. Keep the light on."};
        static final String[] GO_TREASURE = {"I'm going down again. Maybe something shiny this time. For you.",
                "I'll dig for a while. If I find diamonds, they're yours."};

        private Lines() {}
    }
}
