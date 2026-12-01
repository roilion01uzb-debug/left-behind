package dev.leftbehind.item;

import dev.leftbehind.dream.Crossing;
import java.util.Optional;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import org.jspecify.annotations.Nullable;

/**
 * Found in the House of Four. In the World That Left Behind it points at the crossing point that has woken up, or,
 * before the dream starts to end, at the next place that still holds together. Out here the needle only spins: what
 * it points at isn't in this world.
 */
public class FadedCompassItem extends Item {
    public FadedCompassItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (level.getGameTime() % 10 != 0) return;
        GlobalPos target = Crossing.compassTarget(level.getServer());
        LodestoneTracker now = stack.get(DataComponents.LODESTONE_TRACKER);
        if (now != null && now.target().isPresent() && now.target().get().equals(target)) return;
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(target), false));
    }
}
