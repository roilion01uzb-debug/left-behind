package dev.leftbehind;

import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;

/**
 * Things only the client can do (open a screen), asked for from common code. The client fills these in when it
 * starts; on a dedicated server they stay empty and nothing happens.
 */
public final class ClientHooks {
    /** Shows the Torn Canvas with this mask of restored strips. */
    public static Consumer<Integer> openCanvas = mask -> { };
    /** Opens Beast Boy's field map. */
    public static Consumer<ItemStack> openFieldMap = stack -> { };

    private ClientHooks() {}
}
