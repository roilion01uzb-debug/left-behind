package dev.crumble.client.mixin;

import net.minecraft.client.renderer.entity.FallingBlockRenderer;
import net.minecraft.client.renderer.entity.state.FallingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A block that slides off a heap is really beside it from the start; it is drawn on its way there. */
@Mixin(FallingBlockRenderer.class)
abstract class FallingBlockRendererMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/FallingBlockEntity;Lnet/minecraft/client/renderer/entity/state/FallingBlockRenderState;F)V", at = @At("TAIL"))
    private void crumble$slide(FallingBlockEntity entity, FallingBlockRenderState state, float partial, CallbackInfo ci) {
        float t = (entity.tickCount + partial) / 7.0F;
        if (t >= 1.0F || entity.getDeltaMovement().horizontalDistanceSqr() > 1.0E-6) return;
        BlockPos from = entity.getStartPos();
        double dx = from.getX() + 0.5 - entity.getX(), dz = from.getZ() + 0.5 - entity.getZ();
        if (Math.abs(Math.abs(dx) + Math.abs(dz) - 1.0) > 0.01) return;
        double left = (1.0 - t) * (1.0 - t * 0.4);
        state.x += dx * left;
        state.z += dz * left;
    }
}
