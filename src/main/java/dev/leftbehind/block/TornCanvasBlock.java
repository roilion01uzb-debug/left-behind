package dev.leftbehind.block;

import dev.leftbehind.ClientHooks;
import dev.leftbehind.dream.LoreLedger;
import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.registry.ModSounds;
import dev.leftbehind.story.Journal;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Torn Canvas: a painting of the four of them, in the House of Four, torn into strips. Each strip comes back
 * when the one in it is remembered properly (see {@link LoreLedger#canvas()}), and tears again if they are lost.
 * It hangs two blocks wide and two high from this one block.
 */
public class TornCanvasBlock extends HorizontalDirectionalBlock {
    /** Which strips are whole: bit 0 Steve, 1 Rana, 2 Black Steve, 3 Beast Boy. */
    public static final IntegerProperty RESTORED = IntegerProperty.create("restored", 0, 15);
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Block.box(-8.0, 0.0, 15.0, 24.0, 16.0, 16.0));

    public TornCanvasBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(RESTORED, 0));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.CANVAS_STRIP)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer sp) {
            LoreLedger ledger = LoreLedger.get(server.getServer());
            if (!ledger.steveStrip()) {
                stack.consume(1, player);
                ledger.placeSteveStrip();
                server.setBlockAndUpdate(pos, state.setValue(RESTORED, ledger.canvas()));
                Fx.sound(server, Vec3.atCenterOf(pos), ModSounds.CANVAS_MEND, SoundSource.BLOCKS, 1.0f, 1.0f);
                server.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 30, 0.6, 0.6, 0.6, 0.4);
                sp.sendSystemMessage(Component.literal("The strip fits exactly. It was always his.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                Journal.unlock(server.getServer(), "canvas_steve");
                if (ledger.canvas() == 15) Journal.unlock(server.getServer(), "canvas_whole");
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) ClientHooks.openCanvas.accept(state.getValue(RESTORED));
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RESTORED);
    }
}
