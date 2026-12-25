package dev.dread.client.mixin;

import dev.dread.client.DreadPost;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Asks for Dread's screen effect for this frame while something is happening. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private List<Identifier> requestedPostEffects;

    @Inject(method = "update", at = @At("TAIL"))
    private void dread$post(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (DreadPost.active()) this.requestedPostEffects.add(DreadPost.EFFECT);
    }
}
