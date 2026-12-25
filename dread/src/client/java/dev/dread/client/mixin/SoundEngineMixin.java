package dev.dread.client.mixin;

import dev.dread.DreadMod;
import dev.dread.client.Hush;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Everything except Dread's own sounds steps back when he speaks, and stops when he says so. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"), cancellable = true)
    private void dread$hush(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        float gain = Hush.gain();
        if (gain < 1.0F && !DreadMod.MOD_ID.equals(sound.getIdentifier().getNamespace())) cir.setReturnValue(cir.getReturnValueF() * gain);
    }
}
