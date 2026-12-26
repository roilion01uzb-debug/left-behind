package dev.leftbehind.entity;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * How good a thing is, judged by what it does instead of by what it's called: what a pickaxe can dig, how hard a sword
 * hits, how much armour a chestplate gives. So he knows what to do with things from newer versions and from other mods.
 */
public final class SteveGear {
    private SteveGear() {}

    /** Mods put their own kinds of ground in here (the game used to have this group itself). */
    private static final TagKey<Block> GROUND = TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace("overworld_carver_replaceables"));

    /** Something another mod added (not the game's own, and not ours). */
    public static boolean foreign(Identifier id) {
        return switch (id.getNamespace()) {
            case "minecraft", "leftbehind", "dread" -> false;
            default -> true;
        };
    }

    public static boolean foreign(Item item) {
        return foreign(BuiltInRegistries.ITEM.getKey(item));
    }

    public static boolean foreign(BlockState state) {
        return foreign(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    // ---- tools -----------------------------------------------------------------------------------

    static boolean isKind(ItemStack s, String kind) {
        TagKey<Item> tag = switch (kind) {
            case "pickaxe" -> ItemTags.PICKAXES;
            case "axe" -> ItemTags.AXES;
            case "sword" -> ItemTags.SWORDS;
            case "shovel" -> ItemTags.SHOVELS;
            case "hoe" -> ItemTags.HOES;
            default -> null;
        };
        return tag != null && s.is(tag) || BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().endsWith("_" + kind);
    }

    /**
     * 0 it isn't one, 1 wood or gold, 2 stone or copper, 3 iron, 4 diamond, 5 netherite, more for what mods make.
     * A copper pickaxe is quick, but it doesn't get gold or diamonds out: that's a 2.
     */
    public static int tierOf(ItemStack s, String kind) {
        if (s.isEmpty() || !isKind(s, kind)) return 0;
        // Gold is quick and soft, whatever its numbers say.
        if (s.getMaxDamage() > 0 && s.getMaxDamage() < 50) return 1;
        return switch (kind) {
            case "pickaxe" -> {
                if (digs(s, Blocks.OBSIDIAN)) {
                    float speed = s.getDestroySpeed(Blocks.STONE.defaultBlockState());
                    yield speed > 9.5f ? 6 : speed > 8.5f ? 5 : 4;
                }
                yield digs(s, Blocks.DIAMOND_ORE) ? 3 : digs(s, Blocks.IRON_ORE) ? 2 : 1;
            }
            case "sword" -> Math.clamp(Math.round(hit(s)) - 3, 1, 9);
            case "shovel" -> bySpeed(s.getDestroySpeed(Blocks.DIRT.defaultBlockState()));
            case "hoe" -> bySpeed(s.getDestroySpeed(Blocks.HAY_BLOCK.defaultBlockState()));
            default -> bySpeed(s.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()));
        };
    }

    private static boolean digs(ItemStack s, Block block) {
        return s.isCorrectToolForDrops(block.defaultBlockState());
    }

    private static int bySpeed(float speed) {
        return speed < 3f ? 1 : speed < 5.5f ? 2 : speed < 7f ? 3 : speed < 8.5f ? 4 : speed < 9.5f ? 5 : 6;
    }

    /** How hard it hits in a player's hand. */
    public static double hit(ItemStack s) {
        return s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
    }

    // ---- armour ----------------------------------------------------------------------------------

    /** Something for your head, chest, legs or feet that keeps you alive. */
    public static boolean wearable(ItemStack s) {
        EquipmentSlot slot = SteveGoals.slotOf(s);
        return slot != null && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && armorValue(s, slot) > 0;
    }

    static double armorValue(ItemStack s, EquipmentSlot slot) {
        if (s.isEmpty()) return 0;
        ItemAttributeModifiers m = s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return m.compute(Attributes.ARMOR, 0, slot) + m.compute(Attributes.ARMOR_TOUGHNESS, 0, slot) * 0.5;
    }

    /** 0 nothing, 1 leather, 2 gold or copper, 3 iron or chain, 4 diamond, 5 netherite or better. */
    public static int armorTier(ItemStack s) {
        if (s.isEmpty()) return 0;
        Identifier id = BuiltInRegistries.ITEM.getKey(s.getItem());
        String path = id.getPath();
        if (!foreign(id)) {
            if (path.startsWith("netherite_")) return 5;
            if (path.startsWith("diamond_")) return 4;
            if (path.startsWith("iron_") || path.startsWith("chainmail_")) return 3;
            if (path.startsWith("golden_") || path.startsWith("copper_")) return 2;
            return 1;
        }
        EquipmentSlot slot = SteveGoals.slotOf(s);
        if (slot == null) return 1;
        double v = armorValue(s, slot);
        Item[] set = switch (slot) {
            case HEAD -> new Item[]{Items.NETHERITE_HELMET, Items.DIAMOND_HELMET, Items.IRON_HELMET, Items.LEATHER_HELMET};
            case CHEST -> new Item[]{Items.NETHERITE_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.IRON_CHESTPLATE, Items.LEATHER_CHESTPLATE};
            case LEGS -> new Item[]{Items.NETHERITE_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.IRON_LEGGINGS, Items.LEATHER_LEGGINGS};
            default -> new Item[]{Items.NETHERITE_BOOTS, Items.DIAMOND_BOOTS, Items.IRON_BOOTS, Items.LEATHER_BOOTS};
        };
        if (v >= armorValue(new ItemStack(set[0]), slot)) return 5;
        if (v >= armorValue(new ItemStack(set[1]), slot)) return 4;
        if (v >= armorValue(new ItemStack(set[2]), slot)) return 3;
        return v > armorValue(new ItemStack(set[3]), slot) ? 2 : 1;
    }

    // ---- ground, ore and treasure ----------------------------------------------------------------

    /** The ground as the world made it: sulfur and cinnabar caves, and the stone and soil of other mods too. */
    static boolean ground(BlockState st) {
        return st.is(BlockTags.SCULK_REPLACEABLE) || st.is(ConventionalBlockTags.STONES) || st.is(GROUND) && st.getFluidState().isEmpty();
    }

    /** Plain stone, as another mod has it. */
    static boolean foreignStone(BlockState st) {
        return foreign(st) && (st.is(ConventionalBlockTags.STONES) || st.is(GROUND));
    }

    /** An ore another mod put in the rock. */
    public static boolean foreignOre(BlockState st) {
        return foreign(st) && (st.is(ConventionalBlockTags.ORES) || BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath().endsWith("_ore"));
    }

    /** What comes out of another mod's ore: raw metal, gems. He doesn't know what it's for, so it's yours. */
    static boolean foreignTreasure(ItemStack s) {
        return foreign(s.getItem()) && (s.is(ConventionalItemTags.RAW_MATERIALS) || s.is(ConventionalItemTags.GEMS) || s.is(ConventionalItemTags.ORES));
    }

    // ---- food --------------------------------------------------------------------------------------

    /** Food that makes you sick: raw chicken, rotten flesh, and whatever another mod says is bad for you. */
    public static boolean sickening(ItemStack s) {
        if (s.is(Items.SUSPICIOUS_STEW) || s.is(ConventionalItemTags.FOOD_POISONING_FOODS)) return true;
        Consumable eat = s.get(DataComponents.CONSUMABLE);
        if (eat == null) return false;
        for (ConsumeEffect effect : eat.onConsumeEffects()) {
            if (!(effect instanceof ApplyStatusEffectsConsumeEffect status)) continue;
            for (MobEffectInstance e : status.effects()) if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) return true;
        }
        return false;
    }

    private static final Map<Item, Item> COOKED = new HashMap<>();
    private static final Map<Item, Item> SAWN = new HashMap<>();
    private static int recipesFor = -1;

    /** What every raw food turns into in a furnace, and every log at a table: read from the recipes the world really has. */
    static void learnRecipes(ServerLevel level) {
        int size = level.recipeAccess().getRecipes().size();
        if (size == recipesFor) return;
        recipesFor = size;
        COOKED.clear();
        SAWN.clear();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack raw = new ItemStack(item);
            if (!raw.has(DataComponents.FOOD)) continue;
            level.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(raw), level).ifPresent(holder -> {
                ItemStack done = holder.value().assemble(new SingleRecipeInput(raw));
                if (done.has(DataComponents.FOOD)) COOKED.put(item, done.getItem());
            });
        }
        for (RecipeHolder<?> holder : level.recipeAccess().getRecipes()) {
            if (!(holder.value() instanceof CraftingRecipe recipe) || !holder.id().identifier().getPath().contains("planks")) continue;
            for (SteveWork.Plan plan : SteveWork.plansOf(level, recipe)) {
                if (plan.slots().size() != 1 || !plan.result().is(ItemTags.PLANKS)) continue;
                for (ItemStack log : plan.slots().getFirst()) if (log.is(ItemTags.LOGS)) SAWN.putIfAbsent(log.getItem(), plan.result().getItem());
            }
        }
    }

    static @Nullable Item cooked(Item raw) {
        return COOKED.get(raw);
    }

    /** The planks a log makes, or null when no recipe says. */
    static @Nullable Item sawn(Item log) {
        return SAWN.get(log);
    }
}
