package dev.leftbehind.item;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Black Steve's hammer: iron head, the handle wrapped where his hands wore it. It mines like an iron pickaxe, it
 * mends the supports of his bridge, and it knows his locks well enough to beat the rust out of them.
 */
public class BlackStevesHammerItem extends Item {
    public BlackStevesHammerItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.literal("It still knows how to fix things.").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.literal("Mends bridge supports. Opens seized locks.").withStyle(ChatFormatting.DARK_GRAY));
    }
}
