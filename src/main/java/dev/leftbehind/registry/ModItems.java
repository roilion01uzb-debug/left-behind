package dev.leftbehind.registry;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.item.BlackStevesHammerItem;
import dev.leftbehind.item.FadedCompassItem;
import dev.leftbehind.item.FieldMapItem;
import dev.leftbehind.item.KeepsakeLocketItem;
import dev.leftbehind.item.ReturnBellItem;
import dev.leftbehind.item.SurveyorsChalkItem;
import dev.leftbehind.item.WovenBandageItem;
import dev.leftbehind.block.OldMapBlock;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;

/** The mod's items: the things you find in the World That Left Behind. */
public final class ModItems {
    public static final ResourceKey<JukeboxSong> QUIET_LAKE_SONG = ResourceKey.create(Registries.JUKEBOX_SONG, Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "quiet_lake"));

    public static final Item OLD_ROSE = register("old_rose", p -> new BlockItem(ModBlocks.OLD_ROSE, p), new Item.Properties().useBlockDescriptionPrefix());
    /** Points at the next place in the dream that still holds together. In the waking world it only spins. */
    public static final Item FADED_COMPASS = register("faded_compass", FadedCompassItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    /** Rings towards the crossing point that is awake, and calls the others to you. It can't carry anyone out. */
    public static final Item RETURN_BELL = register("return_bell", ReturnBellItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    public static final Item AMBER_LANTERN = register("amber_lantern", p -> new BlockItem(ModBlocks.AMBER_LANTERN, p), new Item.Properties().useBlockDescriptionPrefix());
    public static final Item OLD_MAP = register("old_map", p -> new BlockItem(ModBlocks.OLD_MAP, p), new Item.Properties().useBlockDescriptionPrefix().rarity(Rarity.UNCOMMON));
    /** A brass gear, still oiled. Somebody kept it for a lock that rusted shut. */
    public static final Item OLD_GEAR = register("old_gear", Item::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));
    public static final Item WOVEN_BANDAGE = register("woven_bandage", WovenBandageItem::new, new Item.Properties().stacksTo(16));
    public static final Item SURVEYORS_CHALK = register("surveyors_chalk", SurveyorsChalkItem::new, new Item.Properties().durability(64));
    /** A disc with nothing on it. Something in the dream might want to be remembered on it. */
    public static final Item BLANK_MUSIC_DISC = register("blank_music_disc", Item::new, new Item.Properties().stacksTo(1));
    /** What the blank disc kept from the Quiet Lake. */
    public static final Item MEMORY_DISC_QUIET_LAKE = register("memory_disc_quiet_lake", Item::new, new Item.Properties().stacksTo(1)
            .rarity(Rarity.RARE).jukeboxPlayable(QUIET_LAKE_SONG));

    // ---- what the witnesses give ----
    /** Rana's locket, kept for when he came back. */
    public static final Item KEEPSAKE_LOCKET = register("keepsake_locket", KeepsakeLocketItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
    /** Black Steve's hammer: mines like iron, mends his bridge, opens his locks. */
    public static final Item BLACK_STEVES_HAMMER = register("black_steves_hammer", BlackStevesHammerItem::new,
            new Item.Properties().pickaxe(ToolMaterial.IRON, 2.0F, -3.0F).durability(512).rarity(Rarity.RARE));
    /** Beast Boy's map of the dream, with his marks on it. */
    public static final Item FIELD_MAP = register("field_map", FieldMapItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE)
            .component(ModComponents.FOUND_PLACES, java.util.List.of()));
    /** Steve's strip of the Torn Canvas, found in a drawer of things that were never filed. */
    public static final Item CANVAS_STRIP = register("canvas_strip", Item::new, new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());

    public static final ResourceKey<CreativeModeTab> TAB = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, "left_behind"));

    private ModItems() {}

    private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(LeftBehind.MOD_ID, name));
        Item item = factory.apply(properties.setId(key));
        if (item instanceof BlockItem blockItem) blockItem.registerBlocks(Item.BY_BLOCK, item);
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    public static void init() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB, FabricCreativeModeTab.builder()
                .title(Component.translatable("itemGroup.leftbehind"))
                .icon(() -> new ItemStack(OLD_ROSE))
                .displayItems((params, output) -> {
                    output.accept(OLD_ROSE);
                    output.accept(FADED_COMPASS);
                    output.accept(RETURN_BELL);
                    output.accept(AMBER_LANTERN);
                    output.accept(OLD_GEAR);
                    output.accept(WOVEN_BANDAGE);
                    output.accept(SURVEYORS_CHALK);
                    output.accept(BLANK_MUSIC_DISC);
                    output.accept(MEMORY_DISC_QUIET_LAKE);
                    for (int v = 0; v < 6; v++) output.accept(OldMapBlock.stack(v));
                    output.accept(KEEPSAKE_LOCKET);
                    output.accept(BLACK_STEVES_HAMMER);
                    output.accept(FIELD_MAP);
                    output.accept(CANVAS_STRIP);
                })
                .build());
    }
}
