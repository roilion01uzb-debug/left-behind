package dev.leftbehind.item;

import dev.leftbehind.registry.ModBlocks;
import dev.leftbehind.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Cartographer's chalk. Draw an arrow on the ground and it points the way you were facing. In the Woods,
 * when something big is close, the arrows turn on their own. Never towards the way out.
 */
public class SurveyorsChalkItem extends Item {
    public SurveyorsChalkItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getClickedFace() != Direction.UP) return InteractionResult.PASS;
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos().above();
        if (!level.getBlockState(pos).canBeReplaced()) return InteractionResult.FAIL;
        Direction facing = context.getHorizontalDirection();
        BlockState mark = ModBlocks.CHALK_MARK.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing);
        if (!mark.canSurvive(level, pos)) return InteractionResult.FAIL;
        if (!level.isClientSide()) {
            level.setBlock(pos, mark, 3);
            level.playSound(null, pos, ModSounds.CHALK.value(), SoundSource.BLOCKS, 0.7F, 0.9F + level.getRandom().nextFloat() * 0.2F);
            Player player = context.getPlayer();
            ItemStack stack = context.getItemInHand();
            if (player != null) stack.hurtAndBreak(1, player, context.getHand());
        }
        return InteractionResult.SUCCESS;
    }
}
