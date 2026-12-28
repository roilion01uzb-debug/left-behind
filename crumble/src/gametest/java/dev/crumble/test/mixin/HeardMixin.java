package dev.crumble.test.mixin;

import dev.crumble.test.CrumbleTest;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** There is no sound card here: what would have been heard is written down, and mixed into the film later. */
@Mixin(SoundManager.class)
abstract class HeardMixin {
    @Inject(method = "play", at = @At("HEAD"))
    private void heard(SoundInstance sound, CallbackInfoReturnable<?> cir) {
        CrumbleTest.heard((SoundManager) (Object) this, sound);
    }
}
