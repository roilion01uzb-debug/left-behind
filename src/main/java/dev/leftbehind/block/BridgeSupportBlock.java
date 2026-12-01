package dev.leftbehind.block;

import dev.leftbehind.dream.Possession;
import dev.leftbehind.registry.ModItems;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One of the three supports Black Steve braced his bridge with: a post, a cross-brace and a rope. When he has
 * him, he breaks them. His own hammer mends them.
 */
public class BridgeSupportBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty BROKEN = BooleanProperty.create("broken");
    private static final VoxelShape WHOLE = Block.box(4.0, 0.0, 4.0, 12.0, 16.0, 12.0);
    private static final Map<Direction, VoxelShape> SNAPPED = Shapes.rotateHorizontal(Block.box(4.0, 0.0, 4.0, 12.0, 7.0, 12.0));

    public BridgeSupportBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BROKEN, false));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(BROKEN) ? SNAPPED.get(state.getValue(FACING)) : WHOLE;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.BLACK_STEVES_HAMMER) || !state.getValue(BROKEN)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer sp && Possession.repair(server, pos, sp)) {
            stack.hurtAndBreak(8, player, hand);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BROKEN);
    }
}
