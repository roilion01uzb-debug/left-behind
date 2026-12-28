package dev.dread.client.mixin;

import dev.dread.client.DreadShake;
import dev.dread.client.Stare;
import dev.dread.client.Turn;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The stare narrows the view and turns it toward him; strikes shake it. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private float xRot;
    @Shadow
    private float yRot;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void dread$fov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        float k = Stare.fov(partialTicks);
        if (k != 1.0F) cir.setReturnValue(cir.getReturnValueF() * k);
    }

    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void dread$pull(float partialTicks, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !mc.isPaused()) {
            Stare.pull(mc.player, partialTicks);
            Turn.pull(mc.player, partialTicks);
        }
    }

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void dread$shake(float partialTicks, CallbackInfo ci) {
        float[] s = DreadShake.offset(partialTicks);
        if (s[0] != 0.0F || s[1] != 0.0F) this.setRotation(this.yRot + s[0], this.xRot + s[1]);
    }
}
