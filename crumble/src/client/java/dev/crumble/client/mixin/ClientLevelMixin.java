package dev.crumble.client.mixin;

import dev.crumble.client.CrumbleClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
    @Shadow
    protected abstract void playBreakingSound(BlockPos pos, BlockState state);

    @Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true)
    private void crumble$broken(BlockPos pos, BlockState state, CallbackInfo ci) {
        if (CrumbleClient.broken(pos, state)) ci.cancel();
    }

    @Inject(method = "addBreakingBlockEffects", at = @At("HEAD"), cancellable = true)
    private void crumble$hit(BlockPos pos, Direction side, boolean sound, CallbackInfo ci) {
        BlockState state = ((ClientLevel) (Object) this).getBlockState(pos);
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE || !state.shouldSpawnTerrainParticles()) return;
        if (!CrumbleClient.hit(pos, side, state, sound)) return;
        if (sound) playBreakingSound(pos, state);
        ci.cancel();
    }
}
