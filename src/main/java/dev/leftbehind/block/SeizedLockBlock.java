package dev.leftbehind.block;

import dev.leftbehind.fx.Fx;
import dev.leftbehind.registry.ModItems;
import dev.leftbehind.registry.ModSounds;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A seized lock: iron gone to rust around a mechanism with a gear missing. Nothing breaks it. Put an Old Gear in
 * and the whole thing turns, and the lock, and every lock joined to it, opens.
 */
public class SeizedLockBlock extends Block {
    public SeizedLockBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(ModItems.BLACK_STEVES_HAMMER)) {
            // His hammer knows his locks. It costs the hammer, though.
            if (level instanceof ServerLevel server) {
                int opened = open(server, pos);
                stack.hurtAndBreak(32, player, hand);
                Fx.sound(server, Vec3.atCenterOf(pos), ModSounds.HAMMER_BLOCK, SoundSource.BLOCKS, 1.4f, 0.7f);
                if (player instanceof ServerPlayer sp && opened > 0) {
                    sp.sendSystemMessage(Component.literal("Three blows, exactly where he would have hit it. The rust gives.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
                }
            }
            return InteractionResult.SUCCESS;
        }
        if (!stack.is(ModItems.OLD_GEAR)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level instanceof ServerLevel server) {
            stack.consume(1, player);
            int opened = open(server, pos);
            Fx.sound(server, Vec3.atCenterOf(pos), ModSounds.GEAR_FIT, SoundSource.BLOCKS, 1.2f, 1.0f);
            if (player instanceof ServerPlayer sp && opened > 0) {
                sp.sendSystemMessage(Component.literal("The gear catches. Something turns, a long way inside the wall.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel && player instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.literal("Rusted solid. There's a gap in the mechanism where a gear should be.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        return InteractionResult.SUCCESS;
    }

    /** Every lock touching this one opens with it. */
    public static int open(ServerLevel level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        int n = 0;
        while (!todo.isEmpty() && n < 24) {
            BlockPos p = todo.poll();
            if (!seen.add(p) || !(level.getBlockState(p).getBlock() instanceof SeizedLockBlock)) continue;
            level.removeBlock(p, false);
            level.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.01);
            n++;
            for (Direction d : Direction.values()) todo.add(p.relative(d));
        }
        return n;
    }
}
