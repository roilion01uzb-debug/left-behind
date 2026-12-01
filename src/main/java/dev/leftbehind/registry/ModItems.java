package dev.leftbehind.registry;

import dev.leftbehind.LeftBehind;
import dev.leftbehind.item.FadedCompassItem;
import dev.leftbehind.item.ReturnBellItem;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/** The mod's items: the things you find in the World That Left Behind. */
public final class ModItems {
    public static final Item OLD_ROSE = register("old_rose", p -> new BlockItem(ModBlocks.OLD_ROSE, p), new Item.Properties().useBlockDescriptionPrefix());
    /** Points at the next place in the dream that still holds together. In the waking world it only spins. */
    public static final Item FADED_COMPASS = register("faded_compass", FadedCompassItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
    /** Rings towards the crossing point that is awake, and calls the others to you. It can't carry anyone out. */
    public static final Item RETURN_BELL = register("return_bell", ReturnBellItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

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
                })
                .build());
    }
}
