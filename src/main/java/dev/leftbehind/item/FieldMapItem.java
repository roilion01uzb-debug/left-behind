package dev.leftbehind.item;

import dev.leftbehind.ClientHooks;
import dev.leftbehind.dream.Expedition;
import dev.leftbehind.registry.ModComponents;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Beast Boy's field map of the World That Left Behind, drawn from the Lookout. It marks the four quarters and the
 * walls, every place that has been found since, and, in red, everywhere he saw the man with no eyes. It fills in
 * by itself as you find things.
 */
public class FieldMapItem extends Item {
    public FieldMapItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) ClientHooks.openFieldMap.accept(player.getItemInHand(hand));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (owner.tickCount % 40 != 0) return;
        Expedition ex = Expedition.get(level.getServer());
        List<String> have = stack.getOrDefault(ModComponents.FOUND_PLACES, List.of());
        if (have.size() != ex.found.size() || !have.containsAll(ex.found)) {
            stack.set(ModComponents.FOUND_PLACES, List.copyOf(new ArrayList<>(ex.found)));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        int n = stack.getOrDefault(ModComponents.FOUND_PLACES, List.of()).size();
        builder.accept(Component.literal("Everywhere he's been. And everywhere he hasn't, yet.").withStyle(ChatFormatting.GRAY));
        builder.accept(Component.literal(n + " places marked").withStyle(ChatFormatting.DARK_GRAY));
    }
}
