package dev.leftbehind.item;

import dev.leftbehind.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;

/**
 * Grass and string, wound the way Beast Boy showed everyone. You hold it against yourself for a moment and the
 * bleeding slows. Given to Steve, he lets you wrap his hands, which he never did for anyone else.
 */
public class WovenBandageItem extends Item {
    public WovenBandageItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player.getHealth() >= player.getMaxHealth() && !player.hasEffect(MobEffects.POISON)) return InteractionResult.PASS;
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 30;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide()) {
            entity.heal(4.0F);
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0));
            entity.removeEffect(MobEffects.POISON);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), ModSounds.BANDAGE, SoundSource.PLAYERS, 0.8F, 1.0F);
            if (entity instanceof Player p) p.getCooldowns().addCooldown(stack, 60);
        }
        if (!(entity instanceof Player p && p.getAbilities().instabuild)) stack.shrink(1);
        return stack;
    }
}
