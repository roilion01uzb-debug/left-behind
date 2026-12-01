package dev.leftbehind.item;

import dev.leftbehind.dream.Crossing;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * A small brass bell Rana kept by the door. In the dream, something answers it from the direction of the way out,
 * and Steve comes when he hears it. It never carried anyone home, and it doesn't now.
 */
public class ReturnBellItem extends Item {
    private static final int COOLDOWN = 200;

    public ReturnBellItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) Crossing.ringBell(serverPlayer);
        player.getCooldowns().addCooldown(stack, COOLDOWN);
        return InteractionResult.SUCCESS;
    }
}
