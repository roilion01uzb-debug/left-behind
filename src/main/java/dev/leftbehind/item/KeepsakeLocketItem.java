package dev.leftbehind.item;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModSounds;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Rana's locket. She kept it for when he came back. It still opens: inside is a pressed rose petal, and a drawing
 * of four people on a roof, too small to have faces. Show it to Steve. Show it to her, if he takes her.
 */
public class KeepsakeLocketItem extends Item {
    public KeepsakeLocketItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            Fx.soundTo(sp, ModSounds.LOCKET_OPEN, SoundSource.PLAYERS, 0.8f, 1.0f);
            sp.sendSystemMessage(Component.literal("Inside: a pressed rose petal, and a drawing of four people on a roof, too small to have faces. "
                    + "On the back, in her handwriting: \"For when you come back.\"").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.literal("Rana kept it for when he came back.").withStyle(ChatFormatting.GRAY));
    }
}
