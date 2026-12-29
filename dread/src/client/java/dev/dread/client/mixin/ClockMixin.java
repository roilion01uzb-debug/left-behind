package dev.dread.client.mixin;

import dev.dread.client.Midnight;
import java.util.Map;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** When he sets the time to midnight, this is where the sky hears about it. */
@Mixin(ClientClockManager.class)
public abstract class ClockMixin {
    @ModifyVariable(method = "handleUpdates", at = @At("HEAD"), argsOnly = true)
    private Map<Holder<WorldClock>, ClockNetworkState> dread$midnight(Map<Holder<WorldClock>, ClockNetworkState> said, long gameTime) {
        return Midnight.see(gameTime, said);
    }
}
