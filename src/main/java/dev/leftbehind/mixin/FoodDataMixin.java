package dev.leftbehind.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.leftbehind.dream.LastCrossingRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The Last Crossing: no natural healing in the World That Left Behind while an encounter has you. */
@Mixin(FoodData.class)
abstract class FoodDataMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/gamerules/GameRules;get(Lnet/minecraft/world/level/gamerules/GameRule;)Ljava/lang/Object;"))
    private Object leftbehind$noHealingNearHim(Object regen, ServerPlayer player) {
        if (Boolean.TRUE.equals(regen) && LastCrossingRules.noNaturalHealing(player)) return Boolean.FALSE;
        return regen;
    }
}
